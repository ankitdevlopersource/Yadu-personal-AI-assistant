import { unzipSync, unzlibSync, strFromU8 } from 'fflate';
import type {
  KnowledgeCategory,
  KnowledgeConflict,
  KnowledgeDocument,
  KnowledgeFileType,
  KnowledgeRecord,
  ParsedDocumentPreview,
} from './types';

export const MAX_KNOWLEDGE_FILE_BYTES = 10 * 1024 * 1024; // 10 MB

export const SUPPORTED_KNOWLEDGE_EXTENSIONS: KnowledgeFileType[] = ['xlsx', 'csv', 'docx', 'txt', 'pdf'];

export function tokenizeKnowledgeText(text: string): string[] {
  return text
    .toLowerCase()
    .replace(/[^a-z0-9+.#\s-]/g, ' ')
    .split(/\s+/)
    .map((t) => t.replace(/^[.-]+|[.-]+$/g, ''))
    .filter((t) => t.length >= 2);
}

export function isPlaceholderOrTemplateHint(value: string): boolean {
  const trimmed = value.trim();
  if (!trimmed) return true;
  if (/^\[[^\]]{3,}\]$/.test(trimmed)) return true;
  if (/^(n\/a|none|null|placeholder|sample|-+)$/i.test(trimmed)) return true;
  return false;
}

export function normalizeCategory(sheetOrSection: string, fallbackText = ''): KnowledgeCategory {
  const s = `${sheetOrSection} ${fallbackText}`.toLowerCase();
  if (/\b(basic\s*profile|profile|bio|about\s*me|identity|contact\s*info)\b/.test(s)) return 'basic_profile';
  if (/\b(education|academic|college|university|school|degree|qualification|b\.?tech|b\.?ca|m\.?tech)\b/.test(s))
    return 'education';
  if (/\b(skills?|tech\s*stack|competenc|proficienc|tools|languages?)\b/.test(s)) return 'skills';
  if (/\b(projects?|portfolio|github|capstone|builds?)\b/.test(s)) return 'projects';
  if (/\b(work\s*experience|experience|employment|internship|career|job|company)\b/.test(s)) return 'work_experience';
  if (/\b(goals?|plans?|roadmap|targets?|objectives?|milestones?)\b/.test(s)) return 'goals_plans';
  if (/\b(preferences?|routine|habits?|style)\b/.test(s)) return 'preferences';
  if (/\b(important|emergency|medical|documents?|certs?|certificates?)\b/.test(s)) return 'important_info';
  return 'general_document';
}

export function detectFileType(fileName: string): KnowledgeFileType | null {
  const ext = fileName.trim().split('.').pop()?.toLowerCase() || '';
  if (SUPPORTED_KNOWLEDGE_EXTENSIONS.includes(ext as KnowledgeFileType)) {
    return ext as KnowledgeFileType;
  }
  return null;
}

function decodeXmlEntities(text: string): string {
  return text
    .replace(/&lt;/g, '<')
    .replace(/&gt;/g, '>')
    .replace(/&quot;/g, '"')
    .replace(/&apos;/g, "'")
    .replace(/&#(\d+);/g, (_m, dec) => String.fromCharCode(Number(dec)))
    .replace(/&#x([0-9a-fA-F]+);/g, (_m, hex) => String.fromCharCode(parseInt(hex, 16)))
    .replace(/&amp;/g, '&');
}

function colLettersToZeroIndex(letters: string): number {
  let idx = 0;
  for (let i = 0; i < letters.length; i++) {
    idx = idx * 26 + (letters.charCodeAt(i) - 64);
  }
  return idx - 1;
}

function excelSerialToIsoDate(serial: number): string {
  // Excel epoch starts 1899-12-30 (accounts for 1900 leap bug cleanly)
  const utcDays = Math.floor(serial - 25569);
  const date = new Date(utcDays * 86400 * 1000);
  if (Number.isNaN(date.getTime())) return String(serial);
  return date.toISOString().slice(0, 10);
}

function parseXmlAttr(attrBlock: string, attrName: string): string | undefined {
  const m = new RegExp(`(?:^|\\s)${attrName}=["']([^"']*)["']`).exec(attrBlock);
  return m ? decodeXmlEntities(m[1]) : undefined;
}

function extractXmlTagText(xmlFragment: string, tagName: string): string {
  const re = new RegExp(`<${tagName}(?:\\s[^>]*)?>([\\s\\S]*?)</${tagName}>`, 'g');
  const parts: string[] = [];
  let m: RegExpExecArray | null;
  while ((m = re.exec(xmlFragment)) !== null) {
    parts.push(decodeXmlEntities(m[1].replace(/<[^>]+>/g, '')));
  }
  return parts.join('');
}

function parseSharedStrings(xmlText: string): string[] {
  const strings: string[] = [];
  const siRegex = /<si(?:\s[^>]*)?>([\s\S]*?)<\/si>/g;
  let m: RegExpExecArray | null;
  while ((m = siRegex.exec(xmlText)) !== null) {
    strings.push(extractXmlTagText(m[1], 't'));
  }
  return strings;
}

function resolveZipFile(entries: Record<string, Uint8Array>, targetPath: string): Uint8Array | undefined {
  const clean = targetPath.replace(/^\/+/, '');
  if (entries[clean]) return entries[clean];
  const lower = clean.toLowerCase();
  for (const key of Object.keys(entries)) {
    if (key.toLowerCase() === lower) return entries[key];
  }
  return undefined;
}

function parseXlsxWorkbook(bytes: Uint8Array): Array<{ sheetName: string; rows: string[][] }> {
  let entries: Record<string, Uint8Array>;
  try {
    entries = unzipSync(bytes);
  } catch {
    throw new Error('Malformed or corrupted Excel (.xlsx) ZIP archive.');
  }

  const workbookBytes = resolveZipFile(entries, 'xl/workbook.xml');
  if (!workbookBytes) {
    throw new Error('Invalid Excel (.xlsx) file: missing xl/workbook.xml.');
  }
  const workbookXml = strFromU8(workbookBytes);

  const relsBytes = resolveZipFile(entries, 'xl/_rels/workbook.xml.rels');
  const relsMap = new Map<string, string>();
  if (relsBytes) {
    const relsXml = strFromU8(relsBytes);
    const relRegex = /<Relationship\s+([^>]+?)\/?>/g;
    let rm: RegExpExecArray | null;
    while ((rm = relRegex.exec(relsXml)) !== null) {
      const id = parseXmlAttr(rm[1], 'Id');
      const target = parseXmlAttr(rm[1], 'Target');
      if (id && target) {
        const normalized = target.startsWith('/') ? target.slice(1) : target.startsWith('xl/') ? target : `xl/${target}`;
        relsMap.set(id, normalized);
      }
    }
  }

  const ssBytes = resolveZipFile(entries, 'xl/sharedStrings.xml');
  const sharedStrings = ssBytes ? parseSharedStrings(strFromU8(ssBytes)) : [];

  const sheets: Array<{ sheetName: string; rows: string[][] }> = [];
  const sheetRegex = /<sheet\s+([^>]+?)\/?>/g;
  let sm: RegExpExecArray | null;
  let seqIdx = 1;
  while ((sm = sheetRegex.exec(workbookXml)) !== null) {
    const sheetName = parseXmlAttr(sm[1], 'name') || `Sheet ${seqIdx}`;
    const rId = parseXmlAttr(sm[1], 'r:id') || parseXmlAttr(sm[1], 'id');
    const targetPath = (rId && relsMap.get(rId)) || `xl/worksheets/sheet${seqIdx}.xml`;
    seqIdx++;

    // Skip template guide/instructions sheet
    if (/^instructions?$/i.test(sheetName.trim())) continue;

    const sheetBytes = resolveZipFile(entries, targetPath);
    if (!sheetBytes) continue;
    const sheetXml = strFromU8(sheetBytes);

    const parsedRows: string[][] = [];
    const rowRegex = /<row(?:\s+([^>]*))?>([\s\S]*?)<\/row>/g;
    let rowMatch: RegExpExecArray | null;
    while ((rowMatch = rowRegex.exec(sheetXml)) !== null) {
      const rowBody = rowMatch[2];
      const rowCells: string[] = [];
      let fallbackCol = 0;

      const cellRegex = /<c\s+([^>]*?)(?:\/>|>([\s\S]*?)<\/c>)/g;
      let cellMatch: RegExpExecArray | null;
      while ((cellMatch = cellRegex.exec(rowBody)) !== null) {
        const attrs = cellMatch[1];
        const inner = cellMatch[2] || '';
        const ref = parseXmlAttr(attrs, 'r');
        let colIdx = fallbackCol;
        if (ref) {
          const letterPart = ref.replace(/\d+$/, '');
          if (letterPart) colIdx = colLettersToZeroIndex(letterPart);
        }
        fallbackCol = colIdx + 1;

        const cellType = parseXmlAttr(attrs, 't') || '';
        let val = '';
        if (cellType === 'inlineStr') {
          val = extractXmlTagText(inner, 't');
        } else {
          const vMatch = /<v(?:\s[^>]*)?>([\s\S]*?)<\/v>/.exec(inner);
          const rawV = vMatch ? decodeXmlEntities(vMatch[1]) : '';
          if (cellType === 's') {
            const ssIdx = Number(rawV);
            val = Number.isInteger(ssIdx) && sharedStrings[ssIdx] !== undefined ? sharedStrings[ssIdx] : rawV;
          } else if (cellType === 'b') {
            val = rawV === '1' ? 'Yes' : 'No';
          } else {
            val = rawV;
          }
        }
        rowCells[colIdx] = val.trim();
      }
      if (rowCells.some((c) => Boolean(c && c.trim()))) {
        parsedRows.push(rowCells.map((c) => c ?? ''));
      }
    }
    sheets.push({ sheetName, rows: parsedRows });
  }

  if (sheets.length === 0) {
    throw new Error('Excel workbook contains no readable worksheets.');
  }
  return sheets;
}

function parseCsvRows(text: string): string[][] {
  const rows: string[][] = [];
  let row: string[] = [];
  let current = '';
  let inQuotes = false;

  for (let i = 0; i < text.length; i++) {
    const ch = text[i];
    const next = text[i + 1];
    if (inQuotes) {
      if (ch === '"' && next === '"') {
        current += '"';
        i++;
      } else if (ch === '"') {
        inQuotes = false;
      } else {
        current += ch;
      }
    } else if (ch === '"') {
      inQuotes = true;
    } else if (ch === ',') {
      row.push(current.trim());
      current = '';
    } else if (ch === '\r' && next === '\n') {
      row.push(current.trim());
      if (row.some((c) => c.length > 0)) rows.push(row);
      row = [];
      current = '';
      i++;
    } else if (ch === '\n' || ch === '\r') {
      row.push(current.trim());
      if (row.some((c) => c.length > 0)) rows.push(row);
      row = [];
      current = '';
    } else {
      current += ch;
    }
  }
  row.push(current.trim());
  if (row.some((c) => c.length > 0)) rows.push(row);
  return rows;
}

interface DocxExtractedSection {
  sectionName: string;
  rowNumber: number;
  fieldKey: string;
  entityTitle: string;
  content: string;
  structuredFields: Record<string, string>;
}

function extractParagraphText(pXml: string): string {
  const tokens: string[] = [];
  const tokenRegex = /<w:t(?:\s[^>]*)?>([\s\S]*?)<\/w:t>|<w:tab\s*\/>|<w:br\s*\/>/g;
  let m: RegExpExecArray | null;
  while ((m = tokenRegex.exec(pXml)) !== null) {
    if (m[1] !== undefined) {
      tokens.push(decodeXmlEntities(m[1]));
    } else if (m[0].includes('w:tab')) {
      tokens.push(' ');
    } else {
      tokens.push('\n');
    }
  }
  return tokens.join('').replace(/[ \t]+/g, ' ').trim();
}

function parseDocxDocument(bytes: Uint8Array): DocxExtractedSection[] {
  let entries: Record<string, Uint8Array>;
  try {
    entries = unzipSync(bytes);
  } catch {
    throw new Error('Malformed or corrupted Word (.docx) archive.');
  }

  const docBytes = resolveZipFile(entries, 'word/document.xml');
  if (!docBytes) {
    throw new Error('Invalid Word (.docx) document: missing word/document.xml.');
  }

  const xml = strFromU8(docBytes);
  const results: DocxExtractedSection[] = [];
  let currentHeading = 'Document Overview';
  let rowIndex = 1;

  // Walk body direct-style blocks (<w:tbl> or <w:p> outside tables) cleanly
  // Remove inner tables temporarily while parsing top-level paragraphs, and parse tables explicitly in document order
  const blockRegex = /(<w:tbl\b[\s\S]*?<\/w:tbl>|<w:p\b[\s\S]*?<\/w:p>)/g;
  let blockMatch: RegExpExecArray | null;
  while ((blockMatch = blockRegex.exec(xml)) !== null) {
    const block = blockMatch[1];
    if (block.startsWith('<w:tbl')) {
      const rows: string[][] = [];
      const trRegex = /<w:tr\b[\s\S]*?<\/w:tr>/g;
      let trMatch: RegExpExecArray | null;
      while ((trMatch = trRegex.exec(block)) !== null) {
        const cells: string[] = [];
        const tcRegex = /<w:tc\b[\s\S]*?<\/w:tc>/g;
        let tcMatch: RegExpExecArray | null;
        while ((tcMatch = tcRegex.exec(trMatch[0])) !== null) {
          const pTexts: string[] = [];
          const pRegex = /<w:p\b[\s\S]*?<\/w:p>/g;
          let pm: RegExpExecArray | null;
          while ((pm = pRegex.exec(tcMatch[0])) !== null) {
            const pt = extractParagraphText(pm[0]);
            if (pt) pTexts.push(pt);
          }
          cells.push(pTexts.join(' ').trim());
        }
        if (cells.some(Boolean)) rows.push(cells);
      }

      if (rows.length >= 2) {
        const headers = rows[0].map((h, i) => h || `Column ${i + 1}`);
        for (let ri = 1; ri < rows.length; ri++) {
          const cells = rows[ri];
          const structuredFields: Record<string, string> = {};
          const parts: string[] = [];
          headers.forEach((h, ci) => {
            const val = (cells[ci] ?? '').trim();
            if (val && !isPlaceholderOrTemplateHint(val)) {
              structuredFields[h] = val;
              parts.push(`${h}: ${val}`);
            }
          });
          if (parts.length > 0) {
            const entityTitle = Object.values(structuredFields)[0] || `Table Row ${ri + 1}`;
            results.push({
              sectionName: currentHeading,
              rowNumber: rowIndex++,
              fieldKey: headers[0] || currentHeading,
              entityTitle,
              content: `${currentHeading} -> ${parts.join(' | ')}`,
              structuredFields,
            });
          }
        }
      } else if (rows.length === 1) {
        const line = rows[0].filter(Boolean).join(' | ');
        if (line && !isPlaceholderOrTemplateHint(line)) {
          results.push({
            sectionName: currentHeading,
            rowNumber: rowIndex++,
            fieldKey: currentHeading,
            entityTitle: rows[0][0] || currentHeading,
            content: `${currentHeading}: ${line}`,
            structuredFields: { [currentHeading]: line },
          });
        }
      }
      continue;
    }

    const pText = extractParagraphText(block);
    if (!pText || isPlaceholderOrTemplateHint(pText)) continue;

    const isHeadingStyle = /<w:pStyle\s+w:val=["'](?:Heading|Title|Subtitle)[^"']*["']/i.test(block);
    const looksLikeShortHeading = pText.length <= 54 && !/[.;!?]$/.test(pText) && !pText.includes(':');
    if (isHeadingStyle || looksLikeShortHeading) {
      currentHeading = pText.replace(/:$/, '').trim();
      continue;
    }

    const kvMatch = /^([^:\n]{2,36}):\s+(.+)$/.exec(pText);
    if (kvMatch) {
      const k = kvMatch[1].trim();
      const v = kvMatch[2].trim();
      results.push({
        sectionName: currentHeading,
        rowNumber: rowIndex++,
        fieldKey: k,
        entityTitle: k,
        content: `${currentHeading} -> ${k}: ${v}`,
        structuredFields: { [k]: v },
      });
    } else {
      results.push({
        sectionName: currentHeading,
        rowNumber: rowIndex++,
        fieldKey: currentHeading,
        entityTitle: currentHeading,
        content: `${currentHeading}: ${pText}`,
        structuredFields: { Section: currentHeading, Details: pText },
      });
    }
  }

  return results;
}

function parsePlainTextDocument(text: string): DocxExtractedSection[] {
  const lines = text.split(/\r?\n/);
  const results: DocxExtractedSection[] = [];
  let currentHeading = 'Personal Notes';
  let rowIndex = 1;

  for (const raw of lines) {
    const trimmed = raw.trim();
    if (!trimmed || isPlaceholderOrTemplateHint(trimmed)) continue;

    if (/^#{1,4}\s+/.test(trimmed) || (/^[A-Z][A-Za-z0-9\s&/-]{2,42}$/.test(trimmed) && !trimmed.includes(':'))) {
      currentHeading = trimmed.replace(/^#+\s*/, '').trim();
      continue;
    }

    const cleanLine = trimmed.replace(/^[-*•]\s+/, '');
    const kv = /^([^:]{2,36}):\s+(.+)$/.exec(cleanLine);
    if (kv) {
      results.push({
        sectionName: currentHeading,
        rowNumber: rowIndex++,
        fieldKey: kv[1].trim(),
        entityTitle: kv[1].trim(),
        content: `${currentHeading} -> ${kv[1].trim()}: ${kv[2].trim()}`,
        structuredFields: { [kv[1].trim()]: kv[2].trim() },
      });
    } else {
      results.push({
        sectionName: currentHeading,
        rowNumber: rowIndex++,
        fieldKey: currentHeading,
        entityTitle: currentHeading,
        content: `${currentHeading}: ${cleanLine}`,
        structuredFields: { Details: cleanLine },
      });
    }
  }
  return results;
}

function unescapePdfText(raw: string): string {
  return raw
    .replace(/\\n/g, ' ')
    .replace(/\\r/g, ' ')
    .replace(/\\t/g, ' ')
    .replace(/\\\(/g, '(')
    .replace(/\\\)/g, ')')
    .replace(/\\\\/g, '\\')
    .replace(/\s+/g, ' ')
    .trim();
}

function extractTextOperatorsFromStream(streamText: string): string[] {
  const lines: string[] = [];
  const tjRegex = /\(([^()\\]*(?:\\.[^()\\]*)*)\)\s*Tj/g;
  const arrayTjRegex = /\[((?:[^[\]]|\([^)]*\))*)\]\s*TJ/g;

  // Preserve rough reading order by matching both forms together
  const combined = new RegExp(`${tjRegex.source}|${arrayTjRegex.source}`, 'g');
  let m: RegExpExecArray | null;
  while ((m = combined.exec(streamText)) !== null) {
    if (m[1] !== undefined) {
      const cleaned = unescapePdfText(m[1]);
      if (cleaned) lines.push(cleaned);
    } else if (m[2] !== undefined) {
      const innerParts: string[] = [];
      const litRe = /\(([^()\\]*(?:\\.[^()\\]*)*)\)/g;
      let lm: RegExpExecArray | null;
      while ((lm = litRe.exec(m[2])) !== null) {
        innerParts.push(unescapePdfText(lm[1]));
      }
      const joined = innerParts.join('').replace(/\s+/g, ' ').trim();
      if (joined) lines.push(joined);
    }
  }
  return lines;
}

function parsePdfText(bytes: Uint8Array): DocxExtractedSection[] {
  const header = strFromU8(bytes.slice(0, Math.min(16, bytes.length)));
  if (!header.startsWith('%PDF-')) {
    throw new Error('Malformed PDF file: missing %PDF- header.');
  }

  // Decode raw bytes in Latin-1 so binary compressed stream bytes remain intact for indexing
  let latin1 = '';
  for (let i = 0; i < bytes.length; i++) {
    latin1 += String.fromCharCode(bytes[i]);
  }

  const allTextLines: string[] = [];
  const streamRegex = /<<([\s\S]*?)>>\s*stream\r?\n([\s\S]*?)\r?\nendstream/g;
  let sm: RegExpExecArray | null;
  while ((sm = streamRegex.exec(latin1)) !== null) {
    const dict = sm[1];
    const bodyStr = sm[2];
    let decodedStream = bodyStr;
    if (/\/FlateDecode/.test(dict)) {
      try {
        const compressed = new Uint8Array(bodyStr.length);
        for (let i = 0; i < bodyStr.length; i++) {
          compressed[i] = bodyStr.charCodeAt(i) & 0xff;
        }
        decodedStream = strFromU8(unzlibSync(compressed));
      } catch {
        continue;
      }
    }
    const lines = extractTextOperatorsFromStream(decodedStream);
    allTextLines.push(...lines);
  }

  // Also scan top-level uncompressed PDF content if any
  if (allTextLines.length === 0) {
    allTextLines.push(...extractTextOperatorsFromStream(latin1));
  }

  const joined = allTextLines.join('\n').trim();
  if (!joined) {
    throw new Error('No selectable text found in PDF. Scanned image-only or encrypted PDFs are not supported.');
  }

  return parsePlainTextDocument(joined);
}

function buildFactKey(
  category: KnowledgeCategory,
  sheetOrSection: string,
  fieldKey: string,
  structuredFields: Record<string, string>,
): string {
  if (category === 'basic_profile') {
    const k = (structuredFields['Field'] || fieldKey || 'profile').toLowerCase().replace(/[^a-z0-9]+/g, '_');
    return `basic_profile.${k}`;
  }
  const titleCandidate =
    structuredFields['Project Name'] ||
    structuredFields['Skill Name'] ||
    structuredFields['Institution'] ||
    structuredFields['Company'] ||
    structuredFields['Goal'] ||
    structuredFields['Preference'] ||
    structuredFields['Information Title'] ||
    Object.values(structuredFields)[0] ||
    fieldKey ||
    sheetOrSection;
  const slug = titleCandidate.toLowerCase().replace(/[^a-z0-9]+/g, '_').replace(/^_|_$/g, '').slice(0, 48);
  return `${category}.${slug || 'entry'}`;
}

function extractDateHint(structuredFields: Record<string, string>, content: string): string | undefined {
  for (const [k, v] of Object.entries(structuredFields)) {
    if (/date|year|updated/i.test(k) && /\d{4}/.test(v)) {
      return v.trim();
    }
  }
  const iso = /\b(20\d{2}(?:-\d{2}(?:-\d{2})?)?)\b/.exec(content);
  return iso?.[1];
}

function compareDateHints(a?: string, b?: string): 'a' | 'b' | 'equal' {
  if (!a && !b) return 'equal';
  if (a && !b) return 'a';
  if (!a && b) return 'b';
  if (a === b) return 'equal';
  return (a as string) > (b as string) ? 'a' : 'b';
}

export function parseUploadedKnowledgeFile(params: {
  fileName: string;
  bytes: Uint8Array;
  profileScopeId: string;
  existingRecords?: KnowledgeRecord[];
  now?: number;
  replacingDocumentId?: string;
}): ParsedDocumentPreview {
  const now = params.now ?? Date.now();
  const fileName = params.fileName.trim();
  const fileType = detectFileType(fileName);
  if (!fileType) {
    throw new Error(`Unsupported file format "${fileName}". Allowed: .xlsx, .csv, .docx, .txt, .pdf.`);
  }
  if (params.bytes.length === 0) {
    throw new Error(`File "${fileName}" is empty (0 bytes).`);
  }
  if (params.bytes.length > MAX_KNOWLEDGE_FILE_BYTES) {
    throw new Error(`File "${fileName}" exceeds the 10 MB safety limit.`);
  }

  const documentId = params.replacingDocumentId || `kdoc-${now}-${Math.random().toString(36).slice(2, 7)}`;
  const existingForScope = (params.existingRecords || []).filter(
    (r) => r.profileScopeId === params.profileScopeId && r.documentId !== documentId,
  );
  const existingSignatures = new Set(existingForScope.map((r) => `${r.factKey}::${r.content.toLowerCase()}`));

  const records: KnowledgeRecord[] = [];
  const worksheetNames: string[] = [];
  const conflicts: KnowledgeConflict[] = [];
  let duplicateCount = 0;
  let skippedEmptyRows = 0;

  const pushRecord = (input: {
    worksheetOrSection: string;
    rowNumber: number;
    fieldKey: string;
    entityTitle: string;
    content: string;
    structuredFields: Record<string, string>;
  }) => {
    const cleanContent = input.content.replace(/\s+/g, ' ').trim();
    if (!cleanContent) {
      skippedEmptyRows++;
      return;
    }

    const category = normalizeCategory(input.worksheetOrSection, cleanContent);
    const factKey = buildFactKey(category, input.worksheetOrSection, input.fieldKey, input.structuredFields);
    const sig = `${factKey}::${cleanContent.toLowerCase()}`;
    if (existingSignatures.has(sig) || records.some((r) => `${r.factKey}::${r.content.toLowerCase()}` === sig)) {
      duplicateCount++;
      return;
    }

    const dateHint = extractDateHint(input.structuredFields, cleanContent);
    const tags = Array.from(
      new Set([
        category,
        ...tokenizeKnowledgeText(input.worksheetOrSection),
        ...tokenizeKnowledgeText(input.entityTitle),
      ]),
    );
    const tokens = Array.from(
      new Set([
        ...tokenizeKnowledgeText(cleanContent),
        ...tokenizeKnowledgeText(input.worksheetOrSection),
        ...tokenizeKnowledgeText(input.fieldKey),
      ]),
    );

    const rec: KnowledgeRecord = {
      id: `krec-${now}-${records.length + 1}-${Math.random().toString(36).slice(2, 6)}`,
      profileScopeId: params.profileScopeId,
      documentId,
      documentName: fileName,
      fileType,
      worksheetOrSection: input.worksheetOrSection,
      rowNumber: input.rowNumber,
      fieldKey: input.fieldKey,
      factKey,
      normalizedCategory: category,
      entityTitle: input.entityTitle,
      content: cleanContent,
      structuredFields: input.structuredFields,
      tags,
      tokens,
      dateHint,
      approved: true,
      enabled: true,
      createdAt: now,
      updatedAt: now,
    };

    // Conflict check: same factKey exists in this profile with meaningfully different text
    const conflictingExisting = existingForScope.find(
      (ex) => ex.factKey === rec.factKey && ex.content.toLowerCase() !== rec.content.toLowerCase(),
    );
    if (conflictingExisting) {
      const dateCmp = compareDateHints(rec.dateHint, conflictingExisting.dateHint);
      conflicts.push({
        id: `kconf-${rec.id}`,
        incomingRecordId: rec.id,
        existingRecordId: conflictingExisting.id,
        factKey: rec.factKey,
        existingContent: conflictingExisting.content,
        existingSource: `${conflictingExisting.documentName} · ${conflictingExisting.worksheetOrSection} · Row ${conflictingExisting.rowNumber}`,
        incomingContent: rec.content,
        incomingSource: `${rec.documentName} · ${rec.worksheetOrSection} · Row ${rec.rowNumber}`,
        newerPreference: dateCmp === 'a' ? 'incoming' : dateCmp === 'b' ? 'existing' : 'incoming',
      });
    }

    records.push(rec);
  };

  if (fileType === 'xlsx' || fileType === 'csv') {
    const sheets =
      fileType === 'xlsx'
        ? parseXlsxWorkbook(params.bytes)
        : [{ sheetName: fileName.replace(/\.csv$/i, ''), rows: parseCsvRows(strFromU8(params.bytes)) }];

    for (const sheet of sheets) {
      worksheetNames.push(sheet.sheetName);
      if (sheet.rows.length === 0) continue;

      const headers = sheet.rows[0].map((h, idx) => h.trim() || `Column ${idx + 1}`);
      for (let rIdx = 1; rIdx < sheet.rows.length; rIdx++) {
        const rowVals = sheet.rows[rIdx];
        const rowNum = rIdx + 1;
        const structuredFields: Record<string, string> = {};
        const pairs: string[] = [];

        headers.forEach((header, ci) => {
          let cellVal = (rowVals[ci] ?? '').trim();
          if (!cellVal || isPlaceholderOrTemplateHint(cellVal)) return;
          if (/date/i.test(header) && /^\d{5}$/.test(cellVal)) {
            const num = Number(cellVal);
            if (num > 20000 && num < 70000) {
              cellVal = excelSerialToIsoDate(num);
            }
          }
          structuredFields[header] = cellVal;
          pairs.push(`${header}: ${cellVal}`);
        });

        // Basic Profile sheets often contain Field/Value/Description rows:
        // If Value is empty/placeholder even when Field + Description exist, skip unfilled template row!
        const isFieldValueTemplate =
          headers[0]?.toLowerCase() === 'field' && headers[1]?.toLowerCase() === 'value';
        if (isFieldValueTemplate && !structuredFields[headers[1]]) {
          skippedEmptyRows++;
          continue;
        }

        if (pairs.length === 0) {
          skippedEmptyRows++;
          continue;
        }

        const entityTitle =
          structuredFields[headers[0]] || Object.values(structuredFields)[0] || `Row ${rowNum}`;
        const fieldKey = isFieldValueTemplate
          ? structuredFields[headers[0]] || headers[0]
          : headers[0];

        pushRecord({
          worksheetOrSection: sheet.sheetName,
          rowNumber: rowNum,
          fieldKey,
          entityTitle,
          content: `${sheet.sheetName} (Row ${rowNum}) -> ${pairs.join(' | ')}`,
          structuredFields,
        });
      }
    }
  } else {
    if (fileType === 'txt' || fileType === 'pdf') {
      const sampleHead = params.bytes.slice(0, 512);
      if (fileType === 'txt' && sampleHead.includes(0)) {
        throw new Error(`File "${fileName}" appears to contain binary data, not plain text.`);
      }
    }
    const sections =
      fileType === 'docx'
        ? parseDocxDocument(params.bytes)
        : fileType === 'pdf'
          ? parsePdfText(params.bytes)
          : parsePlainTextDocument(strFromU8(params.bytes));

    const seenSections = new Set<string>();
    for (const sec of sections) {
      seenSections.add(sec.sectionName);
      pushRecord({
        worksheetOrSection: sec.sectionName,
        rowNumber: sec.rowNumber,
        fieldKey: sec.fieldKey,
        entityTitle: sec.entityTitle,
        content: sec.content,
        structuredFields: sec.structuredFields,
      });
    }
    worksheetNames.push(...Array.from(seenSections));
  }

  const document: KnowledgeDocument = {
    id: documentId,
    profileScopeId: params.profileScopeId,
    fileName,
    fileType,
    fileSizeBytes: params.bytes.length,
    uploadedAt: now,
    updatedAt: now,
    status: 'indexed',
    indexStatus: 'indexed',
    enabled: true,
    recordCount: records.length,
    worksheetNames,
  };

  return {
    document,
    records,
    duplicateCount,
    skippedEmptyRows,
    conflicts,
  };
}
