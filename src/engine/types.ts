export type AssistantCoreState = 'sleeping' | 'listening' | 'processing' | 'speaking' | 'offline';

export type AssistantLanguage = 'auto' | 'en' | 'hi';

export type AssistantPersonality = 'respectful' | 'friendly' | 'formal' | 'concise';

export type ResponseLength = 'brief' | 'balanced' | 'detailed';

export type ThemeId =
  | 'siri-prism'
  | 'classic-jarvis'
  | 'neon-cyan'
  | 'purple-ai'
  | 'red-iron'
  | 'green-matrix'
  | 'custom';

export interface ThemePalette {
  id: ThemeId;
  name: string;
  accent: string;
  accentSecondary: string;
  glow: string;
}

export type OfflineModelId =
  | 'yadu-rule-core'
  | 'qwen2.5-1.5b-q4'
  | 'gemma-3-1b-q4'
  | 'functiongemma-270m-q4'
  | 'embeddinggemma-q4';

export interface OfflineModelOption {
  id: OfflineModelId;
  name: string;
  sizeLabel: string;
  sizeMb: number;
  ramRequiredMb: number;
  storageRequiredMb: number;
  quantization: string;
  sha256Prefix: string;
  description: string;
  downloaded: boolean;
}

export type MemoryCategory =
  | 'profile'
  | 'conversation'
  | 'knowledge'
  | 'behavior'
  | 'task'
  | 'episodic';

export interface UserProfile {
  name: string;
  role: string;
  skills: string[];
  projects: string[];
  learningFocus: string[];
  preferredLanguage: AssistantLanguage;
  preferredExplanationStyle: string;
  isOwnerPreset: boolean;
  updatedAt: number;
}

export interface MemoryItem {
  id: string;
  category: MemoryCategory;
  key: string;
  content: string;
  confidence: number; // 0.0 - 1.0
  relevanceScore: number; // 0.0 - 1.0
  sensitive: boolean;
  sourceTurnText?: string;
  createdAt: number;
  updatedAt: number;
}

export interface PendingMemorySuggestion {
  id: string;
  category: MemoryCategory;
  key: string;
  content: string;
  confidence: number;
  sensitive: boolean;
  conflictWithId?: string;
  conflictSummary?: string;
  reason: string;
  createdAt: number;
}

export interface ContactItem {
  id: string;
  name: string;
  nickname?: string;
  aliases: string[];
  phone: string;
  hasWhatsApp: boolean;
  enabled?: boolean;
  trusted?: boolean;
}

export interface PermissionSettings {
  microphone: boolean;
  autoFollowUp: boolean;
  appLaunch: boolean;
  onlineAccess: boolean;
  contacts: boolean;
  phoneCall: boolean;
  whatsapp: boolean;
  notifications: boolean;
}

export interface YaduSettings {
  uiStyleVersion?: number;
  assistantName: string;
  wakeWord: string;
  wakeWordEnabled: boolean;
  wakeWordSensitivity: number;
  voiceName: string;
  voiceStyle?: 'natural' | 'warm' | 'crisp';
  preferredGreeting?: string;
  speechRate: number;
  speechPitch: number;
  language: AssistantLanguage;
  personality: AssistantPersonality;
  responseLength: ResponseLength;
  darkMode: boolean;
  themeId: ThemeId;
  customAccent: string;
  customSecondary: string;
  animationSpeed: number;
  soundEffects: boolean;
  activationSound: boolean;
  backgroundListening: boolean;
  offlineModel: OfflineModelId;
  offlineOnlyMode?: boolean;
  memoryEnabled: boolean;
  memoryApprovalRequired?: boolean;
  personalKnowledgeEnabled?: boolean;
  activeProfileScopeId?: string;
  notificationsEnabled: boolean;
  autoListenOnStartup: boolean;
  privacyNoCloudAudio: boolean;
  customWakeupMessage?: string;
  customSleepMessage?: string;
  customReminderMessage?: string;
  permissions: PermissionSettings;
}

export interface NoteItem {
  id: string;
  title: string;
  content: string;
  createdAt: number;
  updatedAt: number;
}

export interface TaskItem {
  id: string;
  title: string;
  completed: boolean;
  createdAt: number;
}

export interface ReminderItem {
  id: string;
  title: string;
  dueLabel: string;
  completed: boolean;
  createdAt: number;
}

export interface TimerItem {
  id: string;
  label: string;
  totalSeconds: number;
  remainingSeconds: number;
  running: boolean;
  createdAt: number;
}

export type AlarmCategory = 'wakeup' | 'sleep' | 'study' | 'work' | 'announcement';

export interface AlarmItem {
  id: string;
  timeLabel: string;
  hour?: number; // 0-23
  minute?: number; // 0-59
  label: string;
  category?: AlarmCategory;
  days?: number[]; // 0=Sun..6=Sat
  repeatDaily?: boolean;
  customVoiceMessage?: string;
  snoozeMinutes?: number;
  volume?: number; // 0-100
  speechRate?: number;
  enabled: boolean;
  lastTriggeredKey?: string;
}

export type RoutineActionType =
  | 'set_dnd'
  | 'open_app'
  | 'start_timer'
  | 'speak'
  | 'check_battery'
  | 'set_flashlight'
  | 'set_bedtime';

export interface RoutineAction {
  type: RoutineActionType;
  value: string;
  label: string;
}

export interface AutomationRoutine {
  id: string;
  name: string;
  triggerPhrase: string;
  description: string;
  actions: RoutineAction[];
  enabled: boolean;
}

export interface DeviceState {
  flashlight: boolean;
  wifi: boolean;
  bluetooth: boolean;
  dnd: boolean;
  bedtimeMode: boolean;
  volume: number;
  brightness: number;
  batteryLevel: number;
  batteryCharging: boolean;
  storageUsedGb: number;
  storageTotalGb: number;
  ramAvailableMb: number;
  ramTotalMb: number;
  simAvailable: boolean;
  whatsappInstalled: boolean;
  lastOpenedApp: string | null;
}

export interface ConversationTurn {
  id: string;
  role: 'user' | 'assistant';
  text: string;
  timestamp: number;
  intent?: string;
  mode: 'offline' | 'online';
  actionSummary?: string;
}

export type PendingConversationFlow =
  | {
      type: 'call_disambiguate';
      matches: ContactItem[];
    }
  | {
      type: 'call_confirm';
      contactName: string;
      phone: string;
    }
  | {
      type: 'whatsapp_disambiguate';
      matches: ContactItem[];
      draftMessage?: string;
    }
  | {
      type: 'whatsapp_await_message';
      contact: ContactItem;
    }
  | {
      type: 'whatsapp_confirm_send';
      contact: ContactItem;
      message: string;
    };

export interface PendingConfirmation {
  id: string;
  actionType: 'call' | 'whatsapp' | 'delete_note' | 'clear_history';
  description: string;
  payload: string;
}

export interface OnlineActionRequest {
  type: 'google_search' | 'youtube_search' | 'weather' | 'news' | 'maps' | 'open_url';
  query: string;
  url?: string;
}

export type KnowledgeFileType = 'xlsx' | 'csv' | 'docx' | 'txt' | 'pdf';

export type KnowledgeCategory =
  | 'basic_profile'
  | 'education'
  | 'skills'
  | 'projects'
  | 'work_experience'
  | 'goals_plans'
  | 'preferences'
  | 'important_info'
  | 'general_document';

export interface KnowledgeDocument {
  id: string;
  profileScopeId: string;
  fileName: string;
  fileType: KnowledgeFileType;
  fileSizeBytes: number;
  uploadedAt: number;
  updatedAt: number;
  status: 'indexed' | 'error' | 'disabled';
  indexStatus: 'indexed' | 'stale' | 'pending';
  enabled: boolean;
  recordCount: number;
  worksheetNames: string[];
  errorMessage?: string;
}

export interface KnowledgeRecord {
  id: string;
  profileScopeId: string;
  documentId: string;
  documentName: string;
  fileType: KnowledgeFileType;
  worksheetOrSection: string;
  rowNumber: number;
  fieldKey: string;
  factKey: string;
  normalizedCategory: KnowledgeCategory;
  entityTitle: string;
  content: string;
  structuredFields: Record<string, string>;
  tags: string[];
  tokens: string[];
  dateHint?: string;
  approved: boolean;
  enabled: boolean;
  createdAt: number;
  updatedAt: number;
}

export interface KnowledgeConflict {
  id: string;
  incomingRecordId: string;
  existingRecordId: string;
  factKey: string;
  existingContent: string;
  existingSource: string;
  incomingContent: string;
  incomingSource: string;
  newerPreference: 'incoming' | 'existing' | 'equal';
}

export interface ParsedDocumentPreview {
  document: KnowledgeDocument;
  records: KnowledgeRecord[];
  duplicateCount: number;
  skippedEmptyRows: number;
  conflicts: KnowledgeConflict[];
}

export interface KnowledgeRagCitation {
  sourceLabel: string;
  documentName: string;
  worksheetOrSection: string;
  rowNumber: number;
  category: KnowledgeCategory;
  score: number;
  content: string;
}

export interface KnowledgeRagResult {
  matched: boolean;
  answerText: string;
  speechText: string;
  intent: string;
  citations: KnowledgeRagCitation[];
  conflictsDetected: string[];
  usedMemoryFallback: boolean;
}

export type SpotifyConnectionStatus = 'DISCONNECTED' | 'CONNECTING' | 'CONNECTED' | 'ERROR';

export interface SpotifyUserMusicConfig {
  id: string;
  userId: string;
  playlistUrl: string;
  playlistUri: string;
  playlistId: string;
  playlistName: string;
  isDefault: boolean;
  isEnabled: boolean;
  connectionStatus: SpotifyConnectionStatus;
  createdAt: number;
  updatedAt: number;
}

export interface SpotifyPlaybackState {
  isPlaying: boolean;
  isPaused: boolean;
  isShuffling: boolean;
  activePlaylistId: string | null;
  trackTitle: string;
  trackArtist: string;
  lastError: string;
}

export interface BrainContext {
  settings: YaduSettings;
  device: DeviceState;
  isOnline: boolean;
  contacts: ContactItem[];
  notes: NoteItem[];
  tasks: TaskItem[];
  reminders: ReminderItem[];
  timers: TimerItem[];
  routines: AutomationRoutine[];
  history: ConversationTurn[];
  userProfile?: UserProfile;
  memories?: MemoryItem[];
  knowledgeDocuments?: KnowledgeDocument[];
  knowledgeRecords?: KnowledgeRecord[];
  spotifyConfigs?: Record<string, SpotifyUserMusicConfig>;
  spotifyPlayback?: SpotifyPlaybackState;
  pendingFlow: PendingConversationFlow | null;
  now?: Date;
}

export type BrainSideEffect =
  | { type: 'wake_only' }
  | { type: 'open_app'; appName: string; url?: string }
  | { type: 'place_call'; contactName: string; phone: string }
  | { type: 'open_whatsapp_chat'; contact: ContactItem; message?: string }
  | { type: 'toggle_flashlight'; value: boolean }
  | { type: 'toggle_wifi'; value: boolean }
  | { type: 'toggle_bluetooth'; value: boolean }
  | { type: 'toggle_dnd'; value: boolean }
  | { type: 'set_bedtime'; value: boolean }
  | { type: 'adjust_volume'; delta: number }
  | { type: 'start_timer'; label: string; seconds: number }
  | { type: 'stop_timers' }
  | { type: 'add_alarm'; timeLabel: string; label: string; hour?: number; minute?: number; category?: AlarmCategory; customVoiceMessage?: string }
  | { type: 'add_note'; title: string; content: string }
  | { type: 'add_task'; title: string }
  | { type: 'add_reminder'; title: string; dueLabel: string }
  | { type: 'run_routine'; routineId: string }
  | { type: 'play_music'; mood?: string }
  | {
      type: 'spotify_action';
      action:
        | 'PLAY_FAVOURITE_PLAYLIST'
        | 'RESUME_MUSIC'
        | 'PAUSE_MUSIC'
        | 'STOP_MUSIC'
        | 'NEXT_SONG'
        | 'PREVIOUS_SONG'
        | 'SHUFFLE_PLAYLIST';
      playlistId: string;
      playlistUri: string;
      playlistUrl: string;
      playlistName: string;
    }
  | { type: 'request_confirmation'; confirmation: PendingConfirmation }
  | { type: 'online_action'; request: OnlineActionRequest };

export interface BrainOutput {
  intent: string;
  language: 'en' | 'hi';
  replyText: string;
  speechText: string;
  nextPendingFlow: PendingConversationFlow | null;
  sideEffects: BrainSideEffect[];
  actionSummary?: string;
  missingPermission?: keyof PermissionSettings;
}
