import test from 'node:test';
import assert from 'node:assert/strict';
import { zipSync, unzipSync, strToU8, strFromU8 } from 'fflate';
import {
  DEFAULT_CONTACTS,
  DEFAULT_DEVICE_STATE,
  DEFAULT_ROUTINES,
  DEFAULT_SETTINGS,
} from './defaults';
import {
  generatePdfInstructionsBytes,
  generateSampleExcelBytes,
  TEMPLATE_SHEET_SPECS,
} from './knowledgeTemplates';
import { parseUploadedKnowledgeFile } from './documentParser';
import { queryPersonalKnowledgeBase, rebuildKnowledgeIndexForRecords } from './personalRagEngine';
import { processYaduCommand } from './yaduBrain';
import type { BrainContext } from './types';

function makeMinimalXlsx(sheets: Array<{ name: string; rows: string[][] }>): Uint8Array {
  const esc = (s: string) =>
    s.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;').replace(/"/g, '&quot;');
  const colLetter = (i: number) => String.fromCharCode(65 + i);

  const files: Record<string, Uint8Array> = {
    '[Content_Types].xml': strToU8(`<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
  ${sheets
    .map(
      (_s, i) =>
        `<Override PartName="/xl/worksheets/sheet${i + 1}.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>`,
    )
    .join('')}
</Types>`),
    '_rels/.rels': strToU8(`<?xml version="1.0" encoding="UTF-8"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>`),
    'xl/workbook.xml': strToU8(`<?xml version="1.0" encoding="UTF-8"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <sheets>${sheets.map((s, i) => `<sheet name="${esc(s.name)}" sheetId="${i + 1}" r:id="rId${i + 1}"/>`).join('')}</sheets>
</workbook>`),
    'xl/_rels/workbook.xml.rels': strToU8(`<?xml version="1.0" encoding="UTF-8"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  ${sheets
    .map(
      (_s, i) =>
        `<Relationship Id="rId${i + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet${i + 1}.xml"/>`,
    )
    .join('')}
</Relationships>`),
  };

  sheets.forEach((sheet, idx) => {
    const rowsXml = sheet.rows
      .map((row, ri) => {
        const rNum = ri + 1;
        const cells = row
          .map((val, ci) => `<c r="${colLetter(ci)}${rNum}" t="inlineStr"><is><t>${esc(val)}</t></is></c>`)
          .join('');
        return `<row r="${rNum}">${cells}</row>`;
      })
      .join('');
    files[`xl/worksheets/sheet${idx + 1}.xml`] = strToU8(
      `<?xml version="1.0" encoding="UTF-8"?><worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>${rowsXml}</sheetData></worksheet>`,
    );
  });

  return zipSync(files);
}

function makeMinimalDocx(bodyXml: string): Uint8Array {
  return zipSync({
    '[Content_Types].xml': strToU8(`<?xml version="1.0" encoding="UTF-8"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
</Types>`),
    '_rels/.rels': strToU8(`<?xml version="1.0" encoding="UTF-8"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>
</Relationships>`),
    'word/document.xml': strToU8(
      `<?xml version="1.0" encoding="UTF-8"?><w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:body>${bodyXml}</w:body></w:document>`,
    ),
  });
}

function createSamplePopulatedWorkbook(): Uint8Array {
  return makeMinimalXlsx([
    {
      name: 'Basic Profile',
      rows: [
        ['Field', 'Value', 'Description'],
        ['Full Name', 'Riya Verma', 'Full name'],
        ['City', 'Pune', 'Residence city'],
        ['Education', 'B.Tech in Computer Science (2025)', 'Highest qualification'],
      ],
    },
    {
      name: 'Education',
      rows: [
        ['Institution', 'NIT Pune', 'Course', 'Specialization', 'Start Year', 'End Year', 'Status', 'Achievements', 'Additional Information'],
        ['NIT Pune', 'B.Tech', 'Computer Science & AI', '2021', '2025', 'Completed', '9.1 CGPA', 'Dean Merit List'],
      ],
    },
    {
      name: 'Skills',
      rows: [
        ['Skill Name', 'Category', 'Proficiency', 'Experience', 'Description'],
        ['Kotlin', 'Mobile', 'Advanced', '3 years', 'Jetpack Compose & Room DB apps'],
        ['TypeScript', 'Web', 'Advanced', '3 years', 'Full-stack React & Node apps'],
      ],
    },
    {
      name: 'Projects',
      rows: [
        ['Project Name', 'Project Description', 'Technologies Used', 'Role', 'Start Date', 'End Date', 'Current Status', 'Achievements', 'GitHub URL', 'Project URL'],
        ['Smart Campus Bot', 'Offline campus query assistant', 'Kotlin, Room DB, Vosk ASR', 'Lead Dev', '2024-02', '2024-06', 'Completed', 'First Prize Hackathon', '', ''],
        ['EcoGrid Monitor', 'Solar telemetry dashboard', 'React, TypeScript, WebSockets', 'Frontend Dev', '2024-08', '2025-01', 'Completed', 'Deployed to 5 labs', '', ''],
      ],
    },
    {
      name: 'Work Experience',
      rows: [
        ['Company', 'Job Title', 'Responsibilities', 'Start Date', 'End Date', 'Salary (optional)', 'Experience', 'Additional Notes'],
        ['Nimbus Labs', 'Android Engineering Intern', 'Built offline Room sync and voice pipelines', '2024-05', '2024-11', '', '6 months', 'Received PPO'],
      ],
    },
    {
      name: 'Goals and Plans',
      rows: [
        ['Goal', 'Category', 'Description', 'Target Date', 'Status', 'Priority'],
        ['Build Privacy-First Edge AI Kit', 'Career', 'Release open-source on-device Android RAG library', '2026-12-01', 'In Progress', 'High'],
      ],
    },
    {
      name: 'Custom Fitness Log',
      rows: [
        ['Workout Type', 'Schedule', 'Duration'],
        ['Morning Run', 'Daily 6:00 AM', '35 mins'],
      ],
    },
  ]);
}

function createBrainContext(overrides: Partial<BrainContext> = {}): BrainContext {
  return {
    isOnline: false,
    now: new Date('2026-12-13T10:00:00'),
    settings: DEFAULT_SETTINGS,
    device: DEFAULT_DEVICE_STATE,
    contacts: DEFAULT_CONTACTS,
    notes: [],
    tasks: [],
    reminders: [],
    timers: [],
    routines: DEFAULT_ROUTINES,
    history: [],
    pendingFlow: null,
    ...overrides,
  };
}

test('Sample Excel template generates 8 required sheets + Instructions with freeze panes, styles, and zero real PII', () => {
  const bytes = generateSampleExcelBytes();
  const entries = unzipSync(bytes);

  const workbookXml = strFromU8(entries['xl/workbook.xml']);
  const expectedSheets = [
    'Basic Profile',
    'Education',
    'Skills',
    'Projects',
    'Work Experience',
    'Goals and Plans',
    'Preferences',
    'Important Information',
    'Instructions',
  ];
  for (const sheetName of expectedSheets) {
    assert.ok(workbookXml.includes(`name="${sheetName}"`), `Missing sheet: ${sheetName}`);
  }
  assert.equal(TEMPLATE_SHEET_SPECS.length, 9);

  const sheet1Xml = strFromU8(entries['xl/worksheets/sheet1.xml']);
  assert.ok(sheet1Xml.includes('ySplit="1"'), 'Expected frozen header row ySplit="1"');
  assert.ok(sheet1Xml.includes('<autoFilter'), 'Expected autoFilter support');

  const sharedStringsXml = strFromU8(entries['xl/sharedStrings.xml']);
  assert.doesNotMatch(sharedStringsXml, /Ankit|Nawada|Bihar|Spark KHOJ|Health Heaven/i);

  // Parsing the blank template cleanly skips placeholder rows so zero fake facts enter KB
  const parsedBlank = parseUploadedKnowledgeFile({
    fileName: 'Yadu_Personal_Profile_Template.xlsx',
    bytes,
    profileScopeId: 'default',
  });
  assert.equal(parsedBlank.records.length, 0);
  assert.ok(parsedBlank.skippedEmptyRows > 0);
});

test('PDF Instructions guide generates valid multi-page PDF covering all 13 sections and ChatGPT prompt', () => {
  const pdfBytes = generatePdfInstructionsBytes();
  const raw = strFromU8(pdfBytes);

  assert.ok(raw.startsWith('%PDF-1.4'));
  assert.ok(raw.includes('%%EOF'));
  assert.ok(raw.includes('1. What is Personal Yadu Customization?'));
  assert.ok(raw.includes('8. How to Use ChatGPT or Any AI Assistant'));
  assert.ok(raw.includes('Yadu_Personal_Profile_Template.xlsx'));
  assert.ok(raw.includes('13. Privacy Best Practices'));

  // Round-trip our own PDF generator through our PDF ingestion parser
  const parsedGuide = parseUploadedKnowledgeFile({
    fileName: 'Yadu_Personal_Data_Guide.pdf',
    bytes: pdfBytes,
    profileScopeId: 'guide-check',
  });
  assert.ok(parsedGuide.records.length >= 10);
});

test('Document parser supports multi-sheet Excel (including custom columns), DOCX tables/paragraphs, CSV, and rejects invalid/malformed files', () => {
  const xlsxBytes = createSamplePopulatedWorkbook();
  const xlsxParsed = parseUploadedKnowledgeFile({
    fileName: 'Riya_Personal.xlsx',
    bytes: xlsxBytes,
    profileScopeId: 'riya',
    now: 1700000000000,
  });

  assert.equal(xlsxParsed.document.fileType, 'xlsx');
  assert.ok(xlsxParsed.records.some((r) => r.normalizedCategory === 'education' && /NIT Pune/.test(r.content)));
  assert.ok(xlsxParsed.records.some((r) => r.normalizedCategory === 'projects' && /Smart Campus Bot/.test(r.content)));
  assert.ok(xlsxParsed.records.some((r) => r.worksheetOrSection === 'Custom Fitness Log' && /Morning Run/.test(r.content)));

  // DOCX headings + paragraph + table extraction
  const docxBytes = makeMinimalDocx(`
    <w:p><w:pPr><w:pStyle w:val="Heading1"/></w:pPr><w:r><w:t>Preferences</w:t></w:r></w:p>
    <w:p><w:r><w:t>Favorite Tea: Masala Chai without sugar</w:t></w:r></w:p>
    <w:p><w:pPr><w:pStyle w:val="Heading1"/></w:pPr><w:r><w:t>Important Information</w:t></w:r></w:p>
    <w:tbl>
      <w:tr><w:tc><w:p><w:r><w:t>Category</w:t></w:r></w:p></w:tc><w:tc><w:p><w:r><w:t>Information Title</w:t></w:r></w:p></w:tc><w:tc><w:p><w:r><w:t>Details</w:t></w:r></w:p></w:tc></w:tr>
      <w:tr><w:tc><w:p><w:r><w:t>Medical</w:t></w:r></w:p></w:tc><w:tc><w:p><w:r><w:t>Blood Group</w:t></w:r></w:p></w:tc><w:tc><w:p><w:r><w:t>O Positive</w:t></w:r></w:p></w:tc></w:tr>
    </w:tbl>
  `);
  const docxParsed = parseUploadedKnowledgeFile({
    fileName: 'Riya_Notes.docx',
    bytes: docxBytes,
    profileScopeId: 'riya',
    existingRecords: xlsxParsed.records,
  });
  assert.equal(docxParsed.records.length, 2);
  assert.ok(docxParsed.records.some((r) => /Masala Chai/.test(r.content)));
  assert.ok(docxParsed.records.some((r) => /Information Title: Blood Group \| Details: O Positive/.test(r.content)));

  // Validation guards
  assert.throws(
    () => parseUploadedKnowledgeFile({ fileName: 'malware.exe', bytes: new Uint8Array([1, 2]), profileScopeId: 'riya' }),
    /Unsupported file format/,
  );
  assert.throws(
    () => parseUploadedKnowledgeFile({ fileName: 'empty.csv', bytes: new Uint8Array(0), profileScopeId: 'riya' }),
    /empty/,
  );
  assert.throws(
    () => parseUploadedKnowledgeFile({ fileName: 'broken.xlsx', bytes: strToU8('not-a-zip'), profileScopeId: 'riya' }),
    /Malformed or corrupted/,
  );
});

test('Deduplication, conflict detection, recency ordering, and RAG Q&A (all 5 example queries + non-hallucination + user isolation)', () => {
  const xlsx1 = parseUploadedKnowledgeFile({
    fileName: 'Riya_v1.xlsx',
    bytes: createSamplePopulatedWorkbook(),
    profileScopeId: 'riya',
    now: 1700000000000,
  });

  // Duplicate upload yields duplicateCount == total rows and 0 new records
  const dupUpload = parseUploadedKnowledgeFile({
    fileName: 'Riya_v1_copy.xlsx',
    bytes: createSamplePopulatedWorkbook(),
    profileScopeId: 'riya',
    existingRecords: xlsx1.records,
    now: 1700000005000,
  });
  assert.equal(dupUpload.records.length, 0);
  assert.equal(dupUpload.duplicateCount, xlsx1.records.length);

  // Conflicting city update in newer file triggers conflict detection
  const updateXlsx = makeMinimalXlsx([
    {
      name: 'Basic Profile',
      rows: [
        ['Field', 'Value', 'Description'],
        ['City', 'Bengaluru', 'Relocated in 2026-01'],
      ],
    },
  ]);
  const updatedParsed = parseUploadedKnowledgeFile({
    fileName: 'Riya_2026_Update.xlsx',
    bytes: updateXlsx,
    profileScopeId: 'riya',
    existingRecords: xlsx1.records,
    now: 1700000010000,
  });
  assert.equal(updatedParsed.conflicts.length, 1);
  assert.equal(updatedParsed.conflicts[0].factKey, 'basic_profile.city');

  const docs = [xlsx1.document, updatedParsed.document];
  const recs = [...xlsx1.records, ...updatedParsed.records];

  // Query 1: Education qualification
  const q1 = queryPersonalKnowledgeBase({
    query: 'Yadu, meri education qualification kya hai?',
    profileScopeId: 'riya',
    personalKnowledgeEnabled: true,
    documents: docs,
    records: recs,
    language: 'hi',
  });
  assert.equal(q1.matched, true);
  assert.match(q1.answerText, /NIT Pune/);
  assert.match(q1.answerText, /Source: Riya_v1\.xlsx/);

  // Query 2: Project technologies
  const q2 = queryPersonalKnowledgeBase({
    query: 'Mere projects mein kaun-kaun si technologies use hui hain?',
    profileScopeId: 'riya',
    personalKnowledgeEnabled: true,
    documents: docs,
    records: recs,
    language: 'hi',
  });
  assert.equal(q2.matched, true);
  assert.match(q2.answerText, /Kotlin, Room DB, Vosk ASR/);
  assert.match(q2.answerText, /React, TypeScript, WebSockets/);

  // Query 3: Structured project count
  const q3 = queryPersonalKnowledgeBase({
    query: 'Mere kitne projects hain?',
    profileScopeId: 'riya',
    personalKnowledgeEnabled: true,
    documents: docs,
    records: recs,
    language: 'hi',
  });
  assert.equal(q3.matched, true);
  assert.equal(q3.intent, 'knowledge_structured_count');
  assert.match(q3.answerText, /\b2\b/);
  assert.match(q3.answerText, /Smart Campus Bot/);
  assert.match(q3.answerText, /EcoGrid Monitor/);

  // Query 4: Current goal
  const q4 = queryPersonalKnowledgeBase({
    query: 'Mera current goal kya hai?',
    profileScopeId: 'riya',
    personalKnowledgeEnabled: true,
    documents: docs,
    records: recs,
    language: 'hi',
  });
  assert.equal(q4.matched, true);
  assert.match(q4.answerText, /Build Privacy-First Edge AI Kit/);

  // Query 5: Work experience
  const q5 = queryPersonalKnowledgeBase({
    query: 'Mere previous work experience ke baare mein batao.',
    profileScopeId: 'riya',
    personalKnowledgeEnabled: true,
    documents: docs,
    records: recs,
    language: 'hi',
  });
  assert.equal(q5.matched, true);
  assert.match(q5.answerText, /Nimbus Labs/);

  // Non-hallucination for missing data
  const missing = queryPersonalKnowledgeBase({
    query: 'What is my passport number?',
    profileScopeId: 'riya',
    personalKnowledgeEnabled: true,
    documents: docs,
    records: recs,
    language: 'en',
  });
  assert.equal(missing.matched, false);
  assert.match(missing.answerText, /could not find/i);

  // User isolation: another profile must NOT see Riya's files or records
  const otherUser = queryPersonalKnowledgeBase({
    query: 'Mere kitne projects hain?',
    profileScopeId: 'another-user',
    personalKnowledgeEnabled: true,
    documents: docs,
    records: recs,
    language: 'hi',
  });
  assert.equal(otherUser.matched, false);

  // Rebuild index preserves tokens & categories
  const rebuilt = rebuildKnowledgeIndexForRecords(recs);
  assert.equal(rebuilt.length, recs.length);
  assert.ok(rebuilt.every((r) => r.tokens.length > 0));
});

test('yaduBrain answers Personal Knowledge queries seamlessly without breaking voice calls or app launches', () => {
  const parsed = parseUploadedKnowledgeFile({
    fileName: 'Riya_Personal.xlsx',
    bytes: createSamplePopulatedWorkbook(),
    profileScopeId: 'default',
  });

  const ctx = createBrainContext({
    knowledgeDocuments: [parsed.document],
    knowledgeRecords: parsed.records,
  });

  const kbAns = processYaduCommand('Yadu, meri education qualification kya hai?', ctx);
  assert.match(kbAns.replyText, /NIT Pune/);

  const myProjectsAns = processYaduCommand('What are my projects?', ctx);
  assert.match(myProjectsAns.replyText, /Smart Campus Bot/);
  assert.match(myProjectsAns.replyText, /Source: Riya_Personal\.xlsx/);

  const callCheck = processYaduCommand('Call Mummy', ctx);
  assert.equal(callCheck.intent, 'call_confirm_prompt');

  const ytCheck = processYaduCommand('Open YouTube', ctx);
  assert.equal(ytCheck.intent, 'open_app');
});
