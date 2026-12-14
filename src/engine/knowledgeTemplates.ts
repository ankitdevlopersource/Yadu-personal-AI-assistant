import { zipSync, strToU8 } from 'fflate';

export interface SheetSpec {
  name: string;
  headerBgRgb: string; // ARGB hex e.g. 'FF1D4ED8'
  headers: string[];
  colWidths: number[];
  sampleRows: string[][];
}

export const TEMPLATE_SHEET_SPECS: SheetSpec[] = [
  {
    name: 'Basic Profile',
    headerBgRgb: 'FF1E3A8A',
    headers: ['Field', 'Value', 'Description'],
    colWidths: [28, 42, 46],
    sampleRows: [
      ['Full Name', '[Enter your full name]', 'Your full name (example: Priya Sharma)'],
      ['Preferred Name', '[How YADU should address you]', 'Short name or nickname YADU uses when replying'],
      ['Date of Birth (optional)', '[YYYY-MM-DD (optional)]', 'Optional birth date for age or birthday queries'],
      ['City', '[Enter your city]', 'Current city where you live or study'],
      ['Country', '[Enter your country]', 'Current country of residence'],
      ['Profession', '[e.g. Software Developer / Student]', 'Current role, profession, or major'],
      ['Education', '[Highest degree or ongoing study]', 'Summary of your academic qualification'],
      ['Languages', '[e.g. English, Hindi]', 'Languages you speak and understand'],
      ['Introduction', '[Write 2-3 sentences about yourself]', 'Brief personal introduction for YADU context'],
      ['Personal Preferences', '[e.g. Practical Hinglish explanations]', 'How you prefer YADU to communicate with you'],
    ],
  },
  {
    name: 'Education',
    headerBgRgb: 'FF0F766E',
    headers: [
      'Institution',
      'Course',
      'Specialization',
      'Start Year',
      'End Year',
      'Status',
      'Achievements',
      'Additional Information',
    ],
    colWidths: [28, 22, 24, 14, 14, 16, 30, 32],
    sampleRows: [
      [
        '[University / College Name]',
        '[e.g. B.Tech / BCA / B.Sc]',
        '[e.g. Computer Science & AI]',
        '[2022]',
        '[2026]',
        '[Ongoing / Completed]',
        '[CGPA, honors, scholarships]',
        '[Add more education rows below as needed]',
      ],
    ],
  },
  {
    name: 'Skills',
    headerBgRgb: 'FF4338CA',
    headers: ['Skill Name', 'Category', 'Proficiency', 'Experience', 'Description'],
    colWidths: [24, 20, 18, 18, 44],
    sampleRows: [
      [
        '[e.g. Python]',
        '[Programming / AI / Design]',
        '[Beginner / Intermediate / Advanced]',
        '[e.g. 2 years]',
        '[Briefly describe where you applied this skill]',
      ],
    ],
  },
  {
    name: 'Projects',
    headerBgRgb: 'FF6D28D9',
    headers: [
      'Project Name',
      'Project Description',
      'Technologies Used',
      'Role',
      'Start Date',
      'End Date',
      'Current Status',
      'Achievements',
      'GitHub URL',
      'Project URL',
    ],
    colWidths: [24, 38, 28, 18, 14, 14, 18, 28, 28, 28],
    sampleRows: [
      [
        '[Enter Project Name]',
        '[Describe what the project solves and key features]',
        '[e.g. Kotlin, React, Python, Room DB]',
        '[Lead Developer / Solo]',
        '[YYYY-MM]',
        '[YYYY-MM or Ongoing]',
        '[Active / Completed / Planned]',
        '[Users, hackathon wins, key milestones]',
        '[https://github.com/username/repo]',
        '[https://example.com]',
      ],
    ],
  },
  {
    name: 'Work Experience',
    headerBgRgb: 'FF0369A1',
    headers: [
      'Company',
      'Job Title',
      'Responsibilities',
      'Start Date',
      'End Date',
      'Salary (optional)',
      'Experience',
      'Additional Notes',
    ],
    colWidths: [24, 24, 38, 14, 14, 18, 16, 30],
    sampleRows: [
      [
        '[Company / Organization]',
        '[e.g. Android Developer Intern]',
        '[Key responsibilities and deliverables]',
        '[YYYY-MM]',
        '[YYYY-MM or Present]',
        '[Optional]',
        '[e.g. 6 months]',
        '[Mentors, tools, or promotions]',
      ],
    ],
  },
  {
    name: 'Goals and Plans',
    headerBgRgb: 'FFB45309',
    headers: ['Goal', 'Category', 'Description', 'Target Date', 'Status', 'Priority'],
    colWidths: [26, 18, 40, 16, 16, 14],
    sampleRows: [
      [
        '[Enter a personal or career goal]',
        '[Career / Learning / Health / Finance]',
        '[Concrete milestones and why it matters]',
        '[YYYY-MM-DD]',
        '[In Progress / Planned / Completed]',
        '[High / Medium / Low]',
      ],
    ],
  },
  {
    name: 'Preferences',
    headerBgRgb: 'FFBE185D',
    headers: ['Preference Category', 'Preference', 'Description'],
    colWidths: [24, 30, 46],
    sampleRows: [
      [
        '[Communication / Routine / Diet / Learning]',
        '[e.g. Concise bullet answers in Hinglish]',
        '[Details so YADU adapts to your style]',
      ],
    ],
  },
  {
    name: 'Important Information',
    headerBgRgb: 'FF15803D',
    headers: ['Category', 'Information Title', 'Details', 'Date', 'Notes'],
    colWidths: [20, 26, 42, 16, 32],
    sampleRows: [
      [
        '[Emergency / Medical / Academic / Document]',
        '[Title for quick recall]',
        '[Important factual details stored locally only]',
        '[YYYY-MM-DD]',
        '[Extra reminders — avoid passwords or PINs]',
      ],
    ],
  },
  {
    name: 'Instructions',
    headerBgRgb: 'FF334155',
    headers: ['Step', 'Topic', 'Guidance'],
    colWidths: [12, 28, 72],
    sampleRows: [
      ['1', 'Privacy & Local Storage', 'All files uploaded to YADU stay encrypted on your device and are never uploaded to external AI servers.'],
      ['2', 'Placeholder Text', 'Replace any text inside [square brackets] with your real details, or delete sample rows you do not need.'],
      ['3', 'Adding Extra Rows', 'Add as many rows as you want in Education, Skills, Projects, Work Experience, Goals and Plans, Preferences, or Important Information.'],
      ['4', 'Keep Sheet Names Intact', 'Do not rename the 8 main sheet tabs or their column headers so YADU maps categories accurately.'],
      ['5', 'Custom Sheets Supported', 'If you upload another custom Excel file, YADU will automatically detect headers on row 1 and index every non-empty row.'],
      ['6', 'AI-Assisted Filling', 'Download Yadu_Personal_Data_Guide.pdf from Settings and upload both this Excel template and the PDF into ChatGPT to fill your data automatically.'],
    ],
  },
];

function escapeXml(value: string): string {
  return value
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
    .replace(/'/g, '&apos;');
}

function colIndexToLetter(zeroBasedIndex: number): string {
  let n = zeroBasedIndex + 1;
  let result = '';
  while (n > 0) {
    const rem = (n - 1) % 26;
    result = String.fromCharCode(65 + rem) + result;
    n = Math.floor((n - 1) / 26);
  }
  return result;
}

/**
 * Generates a valid, styled multi-sheet OOXML .xlsx template (`Yadu_Personal_Profile_Template.xlsx`)
 * with colored headers, freeze panes, column widths, auto-filters, and zero real PII.
 */
export function generateSampleExcelBytes(): Uint8Array {
  const sharedStrings: string[] = [];
  const sharedIndexMap = new Map<string, number>();

  const internString = (text: string): number => {
    const existing = sharedIndexMap.get(text);
    if (existing !== undefined) return existing;
    const idx = sharedStrings.length;
    sharedStrings.push(text);
    sharedIndexMap.set(text, idx);
    return idx;
  };

  // Pre-intern all strings across sheets
  for (const sheet of TEMPLATE_SHEET_SPECS) {
    sheet.headers.forEach(internString);
    sheet.sampleRows.forEach((row) => row.forEach(internString));
  }

  // Build styles.xml:
  // Fill 0 = none, Fill 1 = gray125, Fill 2 = body placeholder zebra, Fills 3..(3+N-1) = sheet header colors
  // XF 0 = default, XF 1 = data cell, XF 2 = italic placeholder hint, XF 3..(3+N-1) = bold white colored header
  const fillsXml = [
    '<fill><patternFill patternType="none"/></fill>',
    '<fill><patternFill patternType="gray125"/></fill>',
    '<fill><patternFill patternType="solid"><fgColor rgb="FFF8FAFC"/></patternFill></fill>',
    ...TEMPLATE_SHEET_SPECS.map(
      (s) => `<fill><patternFill patternType="solid"><fgColor rgb="${s.headerBgRgb}"/></patternFill></fill>`,
    ),
  ].join('');

  const xfsXml = [
    '<xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>',
    '<xf numFmtId="0" fontId="0" fillId="0" borderId="1" xfId="0" applyBorder="1" applyAlignment="1"><alignment vertical="top" wrapText="1"/></xf>',
    '<xf numFmtId="0" fontId="2" fillId="2" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment vertical="top" wrapText="1"/></xf>',
    ...TEMPLATE_SHEET_SPECS.map(
      (_s, idx) =>
        `<xf numFmtId="0" fontId="1" fillId="${idx + 3}" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="left" vertical="center" wrapText="1"/></xf>`,
    ),
  ].join('');

  const stylesXml = `<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <fonts count="3">
    <font><sz val="11"/><color rgb="FF0F172A"/><name val="Calibri"/></font>
    <font><b/><sz val="11"/><color rgb="FFFFFFFF"/><name val="Calibri"/></font>
    <font><i/><sz val="10"/><color rgb="FF475569"/><name val="Calibri"/></font>
  </fonts>
  <fills count="${3 + TEMPLATE_SHEET_SPECS.length}">${fillsXml}</fills>
  <borders count="2">
    <border><left/><right/><top/><bottom/><diagonal/></border>
    <border>
      <left style="thin"><color rgb="FFCBD5E1"/></left>
      <right style="thin"><color rgb="FFCBD5E1"/></right>
      <top style="thin"><color rgb="FFCBD5E1"/></top>
      <bottom style="thin"><color rgb="FFCBD5E1"/></bottom>
      <diagonal/>
    </border>
  </borders>
  <cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>
  <cellXfs count="${3 + TEMPLATE_SHEET_SPECS.length}">${xfsXml}</cellXfs>
</styleSheet>`;

  const sharedStringsXml = `<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<sst xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" count="${sharedStrings.length}" uniqueCount="${sharedStrings.length}">
${sharedStrings.map((s) => `  <si><t xml:space="preserve">${escapeXml(s)}</t></si>`).join('\n')}
</sst>`;

  const files: Record<string, Uint8Array> = {
    '[Content_Types].xml': strToU8(`<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
  <Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>
  <Override PartName="/xl/sharedStrings.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sharedStrings+xml"/>
  ${TEMPLATE_SHEET_SPECS.map(
    (_s, i) =>
      `<Override PartName="/xl/worksheets/sheet${i + 1}.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>`,
  ).join('\n  ')}
</Types>`),
    '_rels/.rels': strToU8(`<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>`),
    'xl/workbook.xml': strToU8(`<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <sheets>
    ${TEMPLATE_SHEET_SPECS.map(
      (s, i) => `<sheet name="${escapeXml(s.name)}" sheetId="${i + 1}" r:id="rId${i + 1}"/>`,
    ).join('\n    ')}
  </sheets>
</workbook>`),
    'xl/_rels/workbook.xml.rels': strToU8(`<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  ${TEMPLATE_SHEET_SPECS.map(
    (_s, i) =>
      `<Relationship Id="rId${i + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet${i + 1}.xml"/>`,
  ).join('\n  ')}
  <Relationship Id="rId${TEMPLATE_SHEET_SPECS.length + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
  <Relationship Id="rId${TEMPLATE_SHEET_SPECS.length + 2}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/sharedStrings" Target="sharedStrings.xml"/>
</Relationships>`),
    'xl/styles.xml': strToU8(stylesXml),
    'xl/sharedStrings.xml': strToU8(sharedStringsXml),
  };

  TEMPLATE_SHEET_SPECS.forEach((sheet, sheetIdx) => {
    const headerStyleId = 3 + sheetIdx;
    const colsXml = sheet.colWidths
      .map((w, ci) => `<col min="${ci + 1}" max="${ci + 1}" width="${w}" customWidth="1"/>`)
      .join('');

    const lastColLetter = colIndexToLetter(sheet.headers.length - 1);
    const totalRows = 1 + sheet.sampleRows.length;

    const headerCells = sheet.headers
      .map((h, ci) => {
        const ref = `${colIndexToLetter(ci)}1`;
        const idx = internString(h);
        return `<c r="${ref}" t="s" s="${headerStyleId}"><v>${idx}</v></c>`;
      })
      .join('');
    const rowsXml: string[] = [`<row r="1" ht="24" customHeight="1">${headerCells}</row>`];

    sheet.sampleRows.forEach((rowVals, ri) => {
      const rowNum = ri + 2;
      const cells = sheet.headers
        .map((_h, ci) => {
          const val = rowVals[ci] ?? '';
          const ref = `${colIndexToLetter(ci)}${rowNum}`;
          const styleId = val.startsWith('[') ? 2 : 1;
          const idx = internString(val);
          return `<c r="${ref}" t="s" s="${styleId}"><v>${idx}</v></c>`;
        })
        .join('');
      rowsXml.push(`<row r="${rowNum}" ht="22" customHeight="1">${cells}</row>`);
    });

    files[`xl/worksheets/sheet${sheetIdx + 1}.xml`] = strToU8(`<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <sheetViews>
    <sheetView tabSelected="${sheetIdx === 0 ? 1 : 0}" workbookViewId="0">
      <pane ySplit="1" topLeftCell="A2" activePane="bottomLeft" state="frozen"/>
    </sheetView>
  </sheetViews>
  <sheetFormatPr defaultRowHeight="20"/>
  <cols>${colsXml}</cols>
  <sheetData>
    ${rowsXml.join('\n    ')}
  </sheetData>
  <autoFilter ref="A1:${lastColLetter}${Math.max(2, totalRows)}"/>
</worksheet>`);
  });

  return zipSync(files, { level: 6 });
}

interface PdfLine {
  text: string;
  bold?: boolean;
  size?: number;
  indent?: number;
  spaceBefore?: number;
}

const PDF_GUIDE_SECTIONS: Array<{ title: string; paragraphs: string[] }> = [
  {
    title: '1. What is Personal Yadu Customization?',
    paragraphs: [
      'Personal Yadu Customization upgrades YADU AI with an offline-first, document-based Personal Knowledge Base. By uploading your own structured Excel workbooks (.xlsx / .csv) or DOCX documents (.docx / .txt), YADU learns your education, skills, projects, experience, goals, preferences, and key facts directly on your device.',
      'Unlike ordinary chat histories, Personal Knowledge stores clean factual records tagged with exact citations (file name, worksheet or section, and row number) so YADU answers personal questions accurately without guessing.',
    ],
  },
  {
    title: '2. Privacy and Local Storage Guarantee',
    paragraphs: [
      '100% On-Device Privacy: YADU NEVER uploads your uploaded Excel, DOCX, PDF, or text files to external AI servers, OpenAI, Gemini, or any cloud storage.',
      'On Android, extracted knowledge records are protected inside an encrypted local Room database secured by Android Keystore AES-256-GCM hardware-backed keys. In Chrome Preview, data stays inside browser localStorage only.',
      'Zero external AI API calls are made for indexing or answering personal knowledge questions.',
    ],
  },
  {
    title: '3. Supported File Types',
    paragraphs: [
      '- Microsoft Excel (.xlsx) — Multi-sheet structured workbooks (recommended for maximum accuracy).',
      '- Comma-Separated Values (.csv) — Single-table personal records.',
      '- Microsoft Word (.docx) — Headings, paragraphs, and tables supported.',
      '- Plain Text (.txt) — Structured notes, Key: Value lists, or Markdown sections.',
      '- Text-based PDF (.pdf) — Selectable-text PDFs (scanned image-only PDFs are rejected safely).',
    ],
  },
  {
    title: '4. How to Fill Yadu_Personal_Profile_Template.xlsx',
    paragraphs: [
      'Download Yadu_Personal_Profile_Template.xlsx from Settings -> Personal Yadu Customization -> Download Sample Excel. Replace bracketed hints such as [Enter your full name] with your real details.',
      'Do not rename the 8 core worksheet tabs or header row columns. Leave unused optional cells empty rather than writing "N/A". Add as many new rows below row 2 as you need.',
    ],
  },
  {
    title: '5. Detailed Explanation of All 8 Excel Sheets',
    paragraphs: [
      '- Sheet 1 (Basic Profile): Field, Value, Description (Full Name, Preferred Name, Date of Birth (optional), City, Country, Profession, Education, Languages, Introduction, Personal Preferences).',
      '- Sheet 2 (Education): Institution, Course, Specialization, Start Year, End Year, Status, Achievements, Additional Information.',
      '- Sheet 3 (Skills): Skill Name, Category, Proficiency, Experience, Description.',
      '- Sheet 4 (Projects): Project Name, Project Description, Technologies Used, Role, Start Date, End Date, Current Status, Achievements, GitHub URL, Project URL.',
      '- Sheet 5 (Work Experience): Company, Job Title, Responsibilities, Start Date, End Date, Salary (optional), Experience, Additional Notes.',
      '- Sheet 6 (Goals and Plans): Goal, Category, Description, Target Date, Status, Priority.',
      '- Sheet 7 (Preferences): Preference Category, Preference, Description.',
      '- Sheet 8 (Important Information): Category, Information Title, Details, Date, Notes.',
    ],
  },
  {
    title: '6. How to Create and Format Personal DOCX Documents',
    paragraphs: [
      'For narrative documents such as resumes, project write-ups, or life notes, use clear headings (e.g., "Education", "Projects", "Goals", "Personal Preferences") and "Key: Value" lines or structured Word tables. Keep one topic per paragraph or table row so YADU extracts clean, searchable chunks.',
    ],
  },
  {
    title: '7. Rules for Best AI Understanding',
    paragraphs: [
      '- Put one clear project, skill, or job per row in Excel.',
      '- Use consistent dates (YYYY-MM or YYYY-MM-DD) so YADU knows which record is most recent.',
      '- Include exact technology names (e.g., Kotlin, Jetpack Compose, Room DB, React, Python) in the Technologies Used column.',
      '- Avoid storing raw banking PINs, passwords, or OTP secrets.',
    ],
  },
  {
    title: '8. How to Use ChatGPT or Any AI Assistant to Fill Your Excel or DOCX File',
    paragraphs: [
      'You can quickly prepare your personal file using ChatGPT, Claude, or another AI assistant by following these 4 steps:',
      'Step 1: Download BOTH Yadu_Personal_Data_Guide.pdf and Yadu_Personal_Profile_Template.xlsx from YADU Settings.',
      'Step 2: Open ChatGPT or your preferred AI assistant and upload BOTH files into the chat.',
      'Step 3: Paste this exact prompt:',
      '"Use the uploaded PDF instructions and fill the uploaded Yadu_Personal_Profile_Template.xlsx file using the personal details I provide below. IMPORTANT: Keep all 8 worksheet names, all column headers, and the exact workbook structure unchanged. Do not rename sheets, do not merge cells, and do not invent missing facts — ask me clarifying questions if any required detail is missing. Return a clean downloadable .xlsx file (or structured .docx) ready for YADU AI."',
      'Step 4: Open the generated file, verify every row carefully, then upload it inside YADU -> Settings -> Personal Yadu Customization.',
    ],
  },
  {
    title: '9. Step-by-Step Guide to Uploading Files into YADU',
    paragraphs: [
      '1) Open YADU Settings -> Personal Yadu Customization.',
      '2) Review the on-device privacy notice.',
      '3) Tap Upload Personal Excel (.xlsx / .csv) or Upload DOCX Document (.docx / .txt / .pdf).',
      '4) Select your file using Android Storage Access Framework (SAF) or your browser file picker.',
    ],
  },
  {
    title: '10. Previewing & Approving Extracted Information',
    paragraphs: [
      'Before any uploaded data becomes active in YADU memory, the Preview Extracted Information panel shows every extracted record, worksheet/section label, row number, duplicate skips, and any detected conflicts with existing records. Approve the extracted batch or deselect items before saving.',
    ],
  },
  {
    title: '11. Managing, Replacing & Deleting Files',
    paragraphs: [
      'Inside My Knowledge Files you can inspect each file name, upload date, record count, index state, toggle individual documents ON/OFF, Preview extracted rows, Reprocess after edits, Replace an older version cleanly (cascading replacement of prior records), or Delete a document permanently along with its derived records.',
    ],
  },
  {
    title: '12. Example Questions Users Can Ask YADU',
    paragraphs: [
      '- "Yadu, meri education qualification kya hai?"',
      '- "Mere projects mein kaun-kaun si technologies use hui hain?"',
      '- "Mere kitne projects hain?"',
      '- "Mera current goal kya hai?"',
      '- "Mere previous work experience ke baare mein batao."',
      '- "Meri skills list dikhao."',
    ],
  },
  {
    title: '13. Privacy Best Practices & Recommendations',
    paragraphs: [
      '- Keep Personal Knowledge isolated per user profile scope.',
      '- Re-upload or Replace your master Excel workbook whenever you finish a new project or job.',
      '- Use Rebuild Knowledge Index after toggling multiple documents or importing large files.',
      '- Never include sensitive passwords, ATM PINs, or private banking tokens inside personal documents.',
    ],
  },
];

function wrapParagraph(text: string, maxChars: number): string[] {
  const words = text.split(/\s+/).filter(Boolean);
  const lines: string[] = [];
  let current = '';
  for (const w of words) {
    if (!current) {
      current = w;
    } else if (current.length + 1 + w.length <= maxChars) {
      current += ` ${w}`;
    } else {
      lines.push(current);
      current = w;
    }
  }
  if (current) lines.push(current);
  return lines;
}

function escapePdfString(text: string): string {
  // Strip non-printable or non-Latin1 safely for standard Helvetica Type1 encoding
  const asciiSafe = text
    .replace(/[\u2018\u2019]/g, "'")
    .replace(/[\u201C\u201D]/g, '"')
    .replace(/[\u2013\u2014]/g, '-')
    .replace(/[^\x20-\x7E]/g, ' ');
  return asciiSafe
    .replace(/\\/g, '\\\\')
    .replace(/\(/g, '\\(')
    .replace(/\)/g, '\\)');
}

/**
 * Generates a real, standards-compliant multi-page PDF (`Yadu_Personal_Data_Guide.pdf`)
 * containing all 13 detailed user instructions sections including the ChatGPT workflow.
 */
export function generatePdfInstructionsBytes(): Uint8Array {
  const lines: PdfLine[] = [
    { text: 'YADU AI - Personal Data Guide & Setup Instructions', bold: true, size: 15, spaceBefore: 0 },
    {
      text: 'Offline-First Personal Knowledge Base · Local Storage · User Control',
      bold: false,
      size: 10,
      spaceBefore: 4,
    },
  ];

  for (const section of PDF_GUIDE_SECTIONS) {
    lines.push({ text: section.title, bold: true, size: 11.5, spaceBefore: 12 });
    for (const para of section.paragraphs) {
      const wrapped = wrapParagraph(para, 84);
      wrapped.forEach((wLine, idx) => {
        lines.push({
          text: wLine,
          bold: false,
          size: 9.8,
          indent: para.startsWith('- ') || para.startsWith('"') ? 10 : 0,
          spaceBefore: idx === 0 ? 4 : 1,
        });
      });
    }
  }

  // Paginate lines across US Letter / A4 pages (595 x 842 pts)
  const pageWidth = 595;
  const pageHeight = 842;
  const topY = 790;
  const bottomY = 55;
  const leftX = 48;

  const pagesContent: string[] = [];
  let currentOps: string[] = [];
  let y = topY;

  const flushPage = (pageNum: number) => {
    currentOps.push(
      `BT /F1 8 Tf ${leftX} 28 Td (YADU AI Personal Knowledge Guide - 100% Local & Private - Page ${pageNum}) Tj ET`,
    );
    pagesContent.push(currentOps.join('\n'));
    currentOps = [];
    y = topY;
  };

  let pageNumber = 1;
  for (const line of lines) {
    const lineHeight = (line.size ?? 10) + 4;
    const needed = (line.spaceBefore ?? 0) + lineHeight;
    if (y - needed < bottomY) {
      flushPage(pageNumber++);
    }
    y -= line.spaceBefore ?? 0;
    const fontKey = line.bold ? '/F2' : '/F1';
    const fontSize = line.size ?? 10;
    const xPos = leftX + (line.indent ?? 0);
    currentOps.push(`BT ${fontKey} ${fontSize} Tf ${xPos} ${y.toFixed(1)} Td (${escapePdfString(line.text)}) Tj ET`);
    y -= lineHeight;
  }
  if (currentOps.length > 0) {
    flushPage(pageNumber);
  }

  // Assemble PDF objects
  // Obj 1: Catalog, Obj 2: Pages, Obj 3: Helvetica (/F1), Obj 4: Helvetica-Bold (/F2)
  // Then for each page i: Obj (5 + 2*i) = Page, Obj (6 + 2*i) = Contents stream
  const objects: string[] = [];
  const pageObjIds = pagesContent.map((_, i) => 5 + i * 2);

  objects.push(`1 0 obj\n<< /Type /Catalog /Pages 2 0 R >>\nendobj\n`);
  objects.push(
    `2 0 obj\n<< /Type /Pages /Kids [${pageObjIds.map((id) => `${id} 0 R`).join(' ')}] /Count ${pagesContent.length} >>\nendobj\n`,
  );
  objects.push(`3 0 obj\n<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>\nendobj\n`);
  objects.push(`4 0 obj\n<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica-Bold >>\nendobj\n`);

  pagesContent.forEach((streamText, idx) => {
    const pageId = 5 + idx * 2;
    const contentId = pageId + 1;
    objects.push(
      `${pageId} 0 obj\n<< /Type /Page /Parent 2 0 R /MediaBox [0 0 ${pageWidth} ${pageHeight}] /Resources << /Font << /F1 3 0 R /F2 4 0 R >> >> /Contents ${contentId} 0 R >>\nendobj\n`,
    );
    objects.push(
      `${contentId} 0 obj\n<< /Length ${streamText.length} >>\nstream\n${streamText}\nendstream\nendobj\n`,
    );
  });

  const chunks: string[] = ['%PDF-1.4\n%\xFF\xFF\xFF\xFF\n'];
  const offsets: number[] = [0];
  let byteOffset = strToU8(chunks[0]).length;

  for (const objStr of objects) {
    offsets.push(byteOffset);
    chunks.push(objStr);
    byteOffset += strToU8(objStr).length;
  }

  const xrefOffset = byteOffset;
  let xref = `xref\n0 ${objects.length + 1}\n0000000000 65535 f \n`;
  for (let i = 1; i < offsets.length; i++) {
    xref += `${String(offsets[i]).padStart(10, '0')} 00000 n \n`;
  }
  const trailer = `trailer\n<< /Size ${objects.length + 1} /Root 1 0 R >>\nstartxref\n${xrefOffset}\n%%EOF\n`;
  chunks.push(xref + trailer);

  return strToU8(chunks.join(''));
}

export const CHATGPT_FILL_PROMPT = `Use the uploaded Yadu_Personal_Data_Guide.pdf instructions and fill the uploaded Yadu_Personal_Profile_Template.xlsx file using the personal details I provide below.
IMPORTANT:
1. Keep all 8 worksheet names, column headers, and workbook structure completely unchanged.
2. Do not invent or guess facts — ask clarifying questions if any required detail is missing.
3. Keep each project, skill, education item, experience, goal, and preference on its own clean row.
4. Return the completed file as a clean downloadable .xlsx workbook (or structured .docx).`;
