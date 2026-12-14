import { tokenizeKnowledgeText, normalizeCategory } from './documentParser';
import { retrieveRelevantMemories } from './memoryEngine';
import type {
  KnowledgeCategory,
  KnowledgeDocument,
  KnowledgeRagCitation,
  KnowledgeRagResult,
  KnowledgeRecord,
  MemoryItem,
  UserProfile,
} from './types';

function formatCitationSource(rec: KnowledgeRecord): string {
  return `Source: ${rec.documentName} · Worksheet/Section: ${rec.worksheetOrSection} · Row: ${rec.rowNumber}`;
}

function detectQueryCategories(lower: string): Set<KnowledgeCategory> {
  const cats = new Set<KnowledgeCategory>();
  if (/\b(education|qualification|college|university|degree|study|cgpa|course|school)\b/.test(lower)) {
    cats.add('education');
    cats.add('basic_profile');
  }
  if (/\b(skills?|tech\s*stack|tools|languages?|programming|know|aata)\b/.test(lower)) {
    cats.add('skills');
  }
  if (/\b(projects?|built|banaya|technologies|tech\s*used|github)\b/.test(lower)) {
    cats.add('projects');
  }
  if (/\b(work|experience|company|job|intern|career|salary|previous)\b/.test(lower)) {
    cats.add('work_experience');
  }
  if (/\b(goals?|plans?|target|aim|banne|sapna|future)\b/.test(lower)) {
    cats.add('goals_plans');
  }
  if (/\b(preferences?|prefer|style|habit|like|pasand)\b/.test(lower)) {
    cats.add('preferences');
    cats.add('basic_profile');
  }
  if (/\b(important|emergency|certificate|medical|blood|passport)\b/.test(lower)) {
    cats.add('important_info');
  }
  if (/\b(name|naam|city|country|who am i|mere baare|about me|introduction|profession|profile)\b/.test(lower)) {
    cats.add('basic_profile');
  }
  return cats;
}

export function isPersonalKnowledgeQuestion(query: string): boolean {
  const lower = query.toLowerCase();
  const asksAboutUser =
    /\b(my|mere|meri|mera|mujhe|me|about me|mere baare|i have|do i|what do you know)\b/.test(lower) ||
    /\b(education qualification|work experience|current goal|previous work|skills list|kitne projects|how many projects|kitne skills|technologies use hui|technologies used)\b/.test(
      lower,
    );
  const excludesActionCommands =
    /^(?:open|launch|start|kholo|call|dial|whatsapp|set timer|set alarm|flashlight|torch|volume|battery|solve|calculate|convert|weather|navigate)\b/.test(
      lower.trim(),
    );
  return asksAboutUser && !excludesActionCommands;
}

export function rebuildKnowledgeIndexForRecords(records: KnowledgeRecord[]): KnowledgeRecord[] {
  const now = Date.now();
  return records.map((r) => ({
    ...r,
    normalizedCategory: normalizeCategory(r.worksheetOrSection, r.content),
    tags: Array.from(
      new Set([
        r.normalizedCategory,
        ...tokenizeKnowledgeText(r.worksheetOrSection),
        ...tokenizeKnowledgeText(r.entityTitle),
      ]),
    ),
    tokens: Array.from(
      new Set([
        ...tokenizeKnowledgeText(r.content),
        ...tokenizeKnowledgeText(r.worksheetOrSection),
        ...tokenizeKnowledgeText(r.fieldKey),
      ]),
    ),
    updatedAt: now,
  }));
}

export function queryPersonalKnowledgeBase(params: {
  query: string;
  profileScopeId: string;
  personalKnowledgeEnabled: boolean;
  documents: KnowledgeDocument[];
  records: KnowledgeRecord[];
  memories?: MemoryItem[];
  userProfile?: UserProfile;
  memoryEnabled?: boolean;
  language?: 'en' | 'hi';
}): KnowledgeRagResult {
  const lang = params.language ?? 'en';

  if (!params.personalKnowledgeEnabled) {
    return {
      matched: false,
      intent: 'knowledge_disabled',
      answerText: 'Personal Knowledge Base is turned off in Settings.',
      speechText: 'Personal Knowledge Base is turned off in Settings.',
      citations: [],
      conflictsDetected: [],
      usedMemoryFallback: false,
    };
  }

  const enabledDocIds = new Set(
    params.documents
      .filter((d) => d.profileScopeId === params.profileScopeId && d.enabled && d.status !== 'disabled')
      .map((d) => d.id),
  );

  const scopedRecords = params.records.filter(
    (r) =>
      r.profileScopeId === params.profileScopeId &&
      r.approved &&
      r.enabled &&
      enabledDocIds.has(r.documentId),
  );

  const lower = params.query.toLowerCase();
  const targetCategories = detectQueryCategories(lower);

  // 1. Exact SQL-like structured count & listing queries
  if (/\b(how many|kitne|count|total)\b/.test(lower) && /\b(projects?|skills?|goals?|jobs?|experiences?)\b/.test(lower)) {
    const targetCat: KnowledgeCategory = /\bskills?\b/.test(lower)
      ? 'skills'
      : /\bgoals?\b/.test(lower)
        ? 'goals_plans'
        : /\b(jobs?|experiences?)\b/.test(lower)
          ? 'work_experience'
          : 'projects';

    const matched = scopedRecords.filter((r) => r.normalizedCategory === targetCat);
    if (matched.length > 0) {
      const names = matched.map((r) => r.entityTitle).join(', ');
      const citations = matched.map<KnowledgeRagCitation>((r) => ({
        sourceLabel: formatCitationSource(r),
        documentName: r.documentName,
        worksheetOrSection: r.worksheetOrSection,
        rowNumber: r.rowNumber,
        category: r.normalizedCategory,
        score: 1,
        content: r.content,
      }));
      const answer =
        lang === 'hi'
          ? `Aapke Personal Knowledge Base mein ${matched.length} ${targetCat.replace('_', ' ')} records saved hain: ${names}. (${citations[0].sourceLabel})`
          : `You have ${matched.length} ${targetCat.replace('_', ' ')} records in your Personal Knowledge Base: ${names}. (${citations[0].sourceLabel})`;
      return {
        matched: true,
        intent: 'knowledge_structured_count',
        answerText: answer,
        speechText: answer,
        citations,
        conflictsDetected: [],
        usedMemoryFallback: false,
      };
    }
  }

  // 2. Technologies used in projects aggregation
  if (/\b(technologies|tech|stack|tools)\b/.test(lower) && /\b(projects?|use|used)\b/.test(lower)) {
    const projectRecords = scopedRecords.filter((r) => r.normalizedCategory === 'projects');
    if (projectRecords.length > 0) {
      const techPerProject = projectRecords.map((r) => {
        const tech =
          r.structuredFields['Technologies Used'] ||
          r.structuredFields['Technologies'] ||
          r.structuredFields['Tech Stack'] ||
          r.content;
        return `${r.entityTitle}: ${tech} (${formatCitationSource(r)})`;
      });
      const answer =
        lang === 'hi'
          ? `Aapke projects mein ye technologies use hui hain: ${techPerProject.join(' ; ')}`
          : `Technologies used across your projects: ${techPerProject.join(' ; ')}`;
      return {
        matched: true,
        intent: 'knowledge_project_technologies',
        answerText: answer,
        speechText: answer,
        citations: projectRecords.map((r) => ({
          sourceLabel: formatCitationSource(r),
          documentName: r.documentName,
          worksheetOrSection: r.worksheetOrSection,
          rowNumber: r.rowNumber,
          category: r.normalizedCategory,
          score: 0.98,
          content: r.content,
        })),
        conflictsDetected: [],
        usedMemoryFallback: false,
      };
    }
  }

  // 3. Semantic TF-IDF + category-boost retrieval
  const qTokens = tokenizeKnowledgeText(params.query).filter(
    (t) =>
      !['what', 'which', 'kya', 'hai', 'hain', 'mera', 'meri', 'mere', 'mein', 'kaun', 'baare', 'batao', 'about', 'tell', 'have', 'the', 'are', 'used', 'hui'].includes(
        t,
      ),
  );
  const qTokenSet = new Set(qTokens);

  // IDF weighting over scoped records
  const totalDocs = Math.max(1, scopedRecords.length);
  const docFreq = new Map<string, number>();
  for (const r of scopedRecords) {
    for (const tok of new Set(r.tokens)) {
      docFreq.set(tok, (docFreq.get(tok) || 0) + 1);
    }
  }

  const scored = scopedRecords
    .map((rec) => {
      let tfidfOverlap = 0;
      const recTokenSet = new Set(rec.tokens);
      for (const qt of qTokenSet) {
        if (recTokenSet.has(qt)) {
          const df = docFreq.get(qt) || 1;
          const idf = Math.log(1 + totalDocs / df);
          tfidfOverlap += idf;
        }
      }
      const normFactor = Math.max(1, Math.sqrt(Math.max(1, qTokenSet.size) * Math.max(1, recTokenSet.size)));
      const lexicalScore = qTokenSet.size > 0 ? tfidfOverlap / normFactor : 0;
      const catBoost = targetCategories.has(rec.normalizedCategory) ? 0.55 : 0;
      const recencyBoost = Math.min(0.05, rec.updatedAt / 1e15);
      const totalScore = lexicalScore + catBoost + recencyBoost;
      return { rec, totalScore, lexicalScore };
    })
    .filter((item) => item.totalScore >= 0.35 || item.lexicalScore > 0.14)
    .sort((a, b) => {
      if (Math.abs(b.totalScore - a.totalScore) > 0.05) return b.totalScore - a.totalScore;
      // Prefer explicit newer dateHint when scores tie closely
      const dA = a.rec.dateHint || '';
      const dB = b.rec.dateHint || '';
      if (dA !== dB) return dB.localeCompare(dA);
      return b.rec.updatedAt - a.rec.updatedAt;
    });

  // Detect conflicting facts among top matches sharing same factKey
  const byFactKey = new Map<string, KnowledgeRecord[]>();
  for (const item of scored) {
    const arr = byFactKey.get(item.rec.factKey) || [];
    arr.push(item.rec);
    byFactKey.set(item.rec.factKey, arr);
  }
  const conflictsDetected: string[] = [];
  for (const [fk, group] of byFactKey.entries()) {
    if (group.length > 1) {
      const sortedLatest = [...group].sort((a, b) => {
        const dCmp = (b.dateHint || '').localeCompare(a.dateHint || '');
        return dCmp !== 0 ? dCmp : b.updatedAt - a.updatedAt;
      });
      conflictsDetected.push(
        `Multiple sources for "${fk}": newest is [${formatCitationSource(sortedLatest[0])}] vs earlier [${formatCitationSource(sortedLatest[1])}]`,
      );
    }
  }

  if (scored.length > 0) {
    const top = scored.slice(0, 4);
    const citations: KnowledgeRagCitation[] = top.map((item) => ({
      sourceLabel: formatCitationSource(item.rec),
      documentName: item.rec.documentName,
      worksheetOrSection: item.rec.worksheetOrSection,
      rowNumber: item.rec.rowNumber,
      category: item.rec.normalizedCategory,
      score: Number(item.totalScore.toFixed(3)),
      content: item.rec.content,
    }));

    const bullets = top.map((t) => `${t.rec.content} [${formatCitationSource(t.rec)}]`).join(' ; ');
    const conflictNote =
      conflictsDetected.length > 0 ? ` Note: Conflicting entries found (${conflictsDetected[0]}).` : '';
    const answerText =
      lang === 'hi'
        ? `Aapke Personal Knowledge Base ke mutabik: ${bullets}.${conflictNote}`
        : `From your Personal Knowledge Base: ${bullets}.${conflictNote}`;

    return {
      matched: true,
      intent: 'knowledge_rag_answer',
      answerText,
      speechText: answerText,
      citations,
      conflictsDetected,
      usedMemoryFallback: false,
    };
  }

  // 4. Optional Personal Memory fallback ONLY if relevant (without inventing missing facts!)
  if (params.memoryEnabled) {
    const memHits = retrieveRelevantMemories(params.query, params.memories || [], 3).filter((m) =>
      qTokens.some((qt) => tokenizeKnowledgeText(m.content).includes(qt)),
    );
    if (memHits.length > 0) {
      const text = memHits.map((m) => m.content).join(' ; ');
      const answer = `From Personal Memory (no matching uploaded file entry): ${text}`;
      return {
        matched: true,
        intent: 'memory_rag_fallback',
        answerText: answer,
        speechText: answer,
        citations: [],
        conflictsDetected: [],
        usedMemoryFallback: true,
      };
    }
    if (
      params.userProfile?.name &&
      /\b(who am i|my name|mera naam|my profile)\b/.test(lower)
    ) {
      const answer = `From Personal Profile: Name is ${params.userProfile.name}${params.userProfile.role ? ` (${params.userProfile.role})` : ''}.`;
      return {
        matched: true,
        intent: 'memory_rag_fallback',
        answerText: answer,
        speechText: answer,
        citations: [],
        conflictsDetected: [],
        usedMemoryFallback: true,
      };
    }
  }

  // 5. Never invent facts when missing!
  const missingMsg =
    lang === 'hi'
      ? `Is sawaal ke baare mein aapke Personal Knowledge Base mein koi saved jaankari nahi mili. Aap Settings -> Personal Yadu Customization mein updated Excel ya DOCX file upload kar sakte hain.`
      : `I could not find this information in your Personal Knowledge Base. You can add it via Settings -> Personal Yadu Customization.`;
  return {
    matched: false,
    intent: 'knowledge_not_found',
    answerText: missingMsg,
    speechText: missingMsg,
    citations: [],
    conflictsDetected: [],
    usedMemoryFallback: false,
  };
}
