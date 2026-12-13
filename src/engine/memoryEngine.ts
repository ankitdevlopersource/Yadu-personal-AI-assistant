import type {
  MemoryCategory,
  MemoryItem,
  PendingMemorySuggestion,
  UserProfile,
} from './types';

export const FRESH_USER_PROFILE: UserProfile = {
  name: '',
  role: '',
  skills: [],
  projects: [],
  learningFocus: [],
  preferredLanguage: 'auto',
  preferredExplanationStyle: 'Practical step-by-step with clear examples',
  isOwnerPreset: false,
  updatedAt: 0,
};

export function createAnkitOwnerProfile(now = Date.now()): UserProfile {
  return {
    name: 'Ankit',
    role: 'Computer Science Engineering Student & AI/Full-Stack Builder',
    skills: [
      'Python',
      'JavaScript',
      'C++',
      'DSA',
      'React',
      'Node.js',
      'Machine Learning & AI',
      'Data Analytics',
      'SQL',
      'Excel',
      'Power BI',
      'Arduino & Robotics',
    ],
    projects: ['Spark KHOJ', 'Health Heaven', 'YADU AI', 'Arduino & IoT Robotics Builds'],
    learningFocus: ['On-device Local AI', 'System Design', 'Full-Stack Architecture', 'DSA Mastery'],
    preferredLanguage: 'hi',
    preferredExplanationStyle:
      'Hinglish, practical step-by-step explanations with core logic and working code',
    isOwnerPreset: true,
    updatedAt: now,
  };
}

export function createAnkitOwnerMemories(now = Date.now()): MemoryItem[] {
  return [
    {
      id: 'mem-owner-profile',
      category: 'profile',
      key: 'user.identity',
      content: 'User is Ankit, a Computer Science engineering student building practical software and hardware systems.',
      confidence: 0.98,
      relevanceScore: 0.96,
      sensitive: false,
      createdAt: now,
      updatedAt: now,
    },
    {
      id: 'mem-owner-skills',
      category: 'knowledge',
      key: 'user.tech_stack',
      content: 'Skills: Python, JavaScript, C++, DSA, React, Node.js, ML/AI, Data Analytics, SQL, Excel, Power BI, Arduino and robotics.',
      confidence: 0.97,
      relevanceScore: 0.94,
      sensitive: false,
      createdAt: now,
      updatedAt: now,
    },
    {
      id: 'mem-owner-projects',
      category: 'episodic',
      key: 'user.projects',
      content: 'Active engineering projects: Spark KHOJ, Health Heaven, YADU AI, and Arduino/IoT experiments.',
      confidence: 0.96,
      relevanceScore: 0.92,
      sensitive: false,
      createdAt: now,
      updatedAt: now,
    },
    {
      id: 'mem-owner-behavior',
      category: 'behavior',
      key: 'user.explanation_style',
      content: 'Prefers practical step-by-step Hinglish explanations focused on core logic and working code.',
      confidence: 0.98,
      relevanceScore: 0.95,
      sensitive: false,
      createdAt: now,
      updatedAt: now,
    },
  ];
}

export interface MemoryExtractionResult {
  autoSaved: MemoryItem[];
  pendingSuggestions: PendingMemorySuggestion[];
  ignoredEphemeral: boolean;
}

const EPHEMERAL_PATTERNS = [
  /^(hi|hello|hey|namaste|ok|okay|yes|no|haan|nahi|thanks|thank you|stop|cancel)\b/i,
  /\b(weather|mausam|time|date|samay|battery|flashlight|torch|volume|open youtube|open chrome)\b/i,
];

function tokenize(text: string): string[] {
  return text
    .toLowerCase()
    .replace(/[^a-z0-9\s]/g, ' ')
    .split(/\s+/)
    .filter((w) => w.length >= 2);
}

export function jaccardSimilarity(a: string, b: string): number {
  const sa = new Set(tokenize(a));
  const sb = new Set(tokenize(b));
  if (sa.size === 0 || sb.size === 0) return 0;
  let inter = 0;
  sa.forEach((tok) => {
    if (sb.has(tok)) inter++;
  });
  return inter / (sa.size + sb.size - inter);
}

export function analyzeTurnForMemory(
  rawUserTurn: string,
  existingMemories: MemoryItem[],
  options: { requireApproval?: boolean; now?: number } = {},
): MemoryExtractionResult {
  const now = options.now ?? Date.now();
  const trimmed = rawUserTurn.trim();
  const autoSaved: MemoryItem[] = [];
  const pendingSuggestions: PendingMemorySuggestion[] = [];

  if (trimmed.length < 6 || EPHEMERAL_PATTERNS.some((p) => p.test(trimmed))) {
    return { autoSaved, pendingSuggestions, ignoredEphemeral: true };
  }

  const candidates: Array<{
    category: MemoryCategory;
    key: string;
    content: string;
    confidence: number;
    sensitive: boolean;
    reason: string;
  }> = [];

  // 1. Profile extraction ("my name is X", "mera naam X hai", "i am a CS student")
  const nameMatch = trimmed.match(/(?:my\s+name\s+is|mera\s+naam)\s+([a-zA-Z\s]{2,24}?)(?:\s+hai|[.,!]|$)/i);
  if (nameMatch) {
    const userName = nameMatch[1].trim();
    candidates.push({
      category: 'profile',
      key: 'user.name',
      content: `User's name is ${userName}.`,
      confidence: 0.94,
      sensitive: false,
      reason: 'Detected explicit user name declaration',
    });
  }

  // 2. Explicit "remember that..." / "yaad rakhna..."
  const explicitMem = trimmed.match(/(?:remember\s+that|remember|yaad\s+rakhna\s+ki|yaad\s+rakhna)\s+(.+)/i);
  if (explicitMem) {
    const fact = explicitMem[1].trim();
    const isSensitive = /\b(password|pin|otp|bank|card|aadhaar|pan|address|salary|medical|health)\b/i.test(fact);
    candidates.push({
      category: isSensitive ? 'profile' : 'knowledge',
      key: `note.${tokenize(fact).slice(0, 3).join('_') || 'fact'}`,
      content: fact,
      confidence: isSensitive ? 0.72 : 0.9,
      sensitive: isSensitive,
      reason: isSensitive
        ? 'Contains potentially sensitive details — ask permission before saving'
        : 'User explicitly asked assistant to remember this fact',
    });
  }

  // 3. Preference / Behaviour extraction ("explain in hinglish", "prefer short answers", "i like step by step")
  if (/\b(prefer|always\s+explain|explain\s+in|hinglish|english\s+only|step\s+by\s+step|short\s+answers|brief\s+answers)\b/i.test(trimmed)) {
    candidates.push({
      category: 'behavior',
      key: 'user.style_preference',
      content: `Communication preference: ${trimmed}`,
      confidence: 0.86,
      sensitive: false,
      reason: 'Detected communication or learning style preference',
    });
  }

  // 4. Project / Skill / Study goal extraction
  const projectOrGoal = trimmed.match(/(?:i\s+am\s+building|working\s+on|my\s+project\s+is|learning|preparing\s+for)\s+(.+)/i);
  if (projectOrGoal) {
    const subj = projectOrGoal[1].trim();
    candidates.push({
      category: 'episodic',
      key: `project.${tokenize(subj).slice(0, 3).join('_') || 'work'}`,
      content: `Working on / learning: ${subj}`,
      confidence: 0.81,
      sensitive: false,
      reason: 'Detected active project or learning goal',
    });
  }

  // 5. Task extraction
  const taskMatch = trimmed.match(/(?:i\s+need\s+to|todo|my\s+goal\s+today\s+is)\s+(.+)/i);
  if (taskMatch) {
    candidates.push({
      category: 'task',
      key: `task.${tokenize(taskMatch[1]).slice(0, 3).join('_') || 'item'}`,
      content: `Task/Goal: ${taskMatch[1].trim()}`,
      confidence: 0.78,
      sensitive: false,
      reason: 'Detected personal task or daily goal',
    });
  }

  for (const cand of candidates) {
    // Deduplicate identical or near-identical memories
    const duplicate = existingMemories.find(
      (m) => jaccardSimilarity(m.content, cand.content) >= 0.82,
    );
    if (duplicate) continue;

    // Detect conflicts on the same key (e.g., user.name or user.style_preference changed)
    const conflict = existingMemories.find(
      (m) => m.key === cand.key && jaccardSimilarity(m.content, cand.content) < 0.75,
    );

    const needsApproval =
      Boolean(options.requireApproval) ||
      cand.sensitive ||
      cand.confidence < 0.84 ||
      Boolean(conflict);

    if (needsApproval) {
      pendingSuggestions.push({
        id: `memsug-${now}-${Math.random().toString(36).slice(2, 6)}`,
        category: cand.category,
        key: cand.key,
        content: cand.content,
        confidence: cand.confidence,
        sensitive: cand.sensitive,
        conflictWithId: conflict?.id,
        conflictSummary: conflict ? `Replaces "${conflict.content}"` : undefined,
        reason: conflict ? 'Conflicts with an existing saved memory — confirm update' : cand.reason,
        createdAt: now,
      });
    } else {
      autoSaved.push({
        id: `mem-${now}-${Math.random().toString(36).slice(2, 6)}`,
        category: cand.category,
        key: cand.key,
        content: cand.content,
        confidence: cand.confidence,
        relevanceScore: 0.85,
        sensitive: cand.sensitive,
        sourceTurnText: trimmed,
        createdAt: now,
        updatedAt: now,
      });
    }
  }

  return { autoSaved, pendingSuggestions, ignoredEphemeral: false };
}

export function retrieveRelevantMemories(
  query: string,
  memories: MemoryItem[],
  limit = 4,
): MemoryItem[] {
  const qTokens = new Set(tokenize(query));
  const scored = memories.map((m) => {
    const mTokens = tokenize(`${m.key} ${m.content}`);
    let overlap = 0;
    mTokens.forEach((tok) => {
      if (qTokens.has(tok)) overlap++;
    });
    const lexical = qTokens.size > 0 ? overlap / Math.sqrt(qTokens.size * Math.max(1, mTokens.length)) : 0;
    const categoryBoost = m.category === 'profile' || m.category === 'behavior' ? 0.2 : 0;
    const score = lexical * 0.65 + m.confidence * 0.2 + m.relevanceScore * 0.15 + categoryBoost;
    return { item: m, score };
  });

  return scored
    .sort((a, b) => b.score - a.score)
    .slice(0, limit)
    .map((s) => s.item);
}
