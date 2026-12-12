import type {
  AlarmItem,
  AutomationRoutine,
  ContactItem,
  DeviceState,
  NoteItem,
  OfflineModelOption,
  TaskItem,
  ThemeId,
  ThemePalette,
  YaduSettings,
} from './types';

export const THEME_PALETTES: Record<Exclude<ThemeId, 'custom'>, ThemePalette> = {
  'siri-prism': {
    id: 'siri-prism',
    name: 'Apple Siri Prism',
    accent: '#60a5fa',
    accentSecondary: '#c084fc',
    glow: 'rgba(168, 85, 247, 0.42)',
  },
  'classic-jarvis': {
    id: 'classic-jarvis',
    name: 'Ocean Blue',
    accent: '#00d2ff',
    accentSecondary: '#2563eb',
    glow: 'rgba(0, 210, 255, 0.35)',
  },
  'neon-cyan': {
    id: 'neon-cyan',
    name: 'Aqua Cyan',
    accent: '#22d3ee',
    accentSecondary: '#06b6d4',
    glow: 'rgba(34, 211, 238, 0.38)',
  },
  'purple-ai': {
    id: 'purple-ai',
    name: 'Orchid Violet',
    accent: '#a855f7',
    accentSecondary: '#ec4899',
    glow: 'rgba(168, 85, 247, 0.35)',
  },
  'red-iron': {
    id: 'red-iron',
    name: 'Sunset Coral',
    accent: '#fb7185',
    accentSecondary: '#f97316',
    glow: 'rgba(251, 113, 133, 0.35)',
  },
  'green-matrix': {
    id: 'green-matrix',
    name: 'Mint Aurora',
    accent: '#34d399',
    accentSecondary: '#06b6d4',
    glow: 'rgba(52, 211, 153, 0.35)',
  },
};

export function resolveThemePalette(settings: YaduSettings): ThemePalette {
  if (settings.themeId === 'custom') {
    return {
      id: 'custom',
      name: 'Custom Colors',
      accent: settings.customAccent || '#60a5fa',
      accentSecondary: settings.customSecondary || '#c084fc',
      glow: `${settings.customAccent || '#60a5fa'}55`,
    };
  }
  return THEME_PALETTES[settings.themeId] || THEME_PALETTES['siri-prism'];
}

export const OFFLINE_MODELS: OfflineModelOption[] = [
  {
    id: 'yadu-rule-core',
    name: 'YADU Hybrid Core + Vosk ASR',
    sizeLabel: '48 MB',
    ramRequiredMb: 180,
    description: 'Ultra-lightweight deterministic NLP, Hinglish intent engine, and offline voice pipeline.',
    downloaded: true,
  },
  {
    id: 'qwen2.5-0.5b-q4',
    name: 'Qwen 2.5 0.5B Instruct (Q4_K_M GGUF)',
    sizeLabel: '398 MB',
    ramRequiredMb: 720,
    description: 'Compact quantized local LLM for llama.cpp on devices with 3GB+ RAM.',
    downloaded: false,
  },
  {
    id: 'llama-3.2-1b-q4',
    name: 'Llama 3.2 1B Instruct (Q4_K_M GGUF)',
    sizeLabel: '745 MB',
    ramRequiredMb: 1350,
    description: 'Balanced conversational reasoning & multilingual Hinglish understanding for 6GB+ RAM.',
    downloaded: false,
  },
  {
    id: 'gemma-2-2b-q4',
    name: 'Gemma 2 2B Instruct (Q4_K_M GGUF)',
    sizeLabel: '1.52 GB',
    ramRequiredMb: 2400,
    description: 'High-capability local model for flagship Android devices with 8GB+ RAM.',
    downloaded: false,
  },
];

export const DEFAULT_CONTACTS: ContactItem[] = [
  { id: 'c-1', name: 'Mummy', aliases: ['mom', 'mother', 'maa', 'ma'], phone: '+91 98765 00001', hasWhatsApp: true },
  { id: 'c-2', name: 'Papa', aliases: ['dad', 'father', 'pitaji'], phone: '+91 98765 00002', hasWhatsApp: true },
  { id: 'c-3', name: 'Rahul Sharma', aliases: ['rahul'], phone: '+91 98765 00003', hasWhatsApp: true },
  { id: 'c-4', name: 'Rahul Verma', aliases: ['rahul'], phone: '+91 98765 00004', hasWhatsApp: true },
  { id: 'c-5', name: 'Amit Kumar', aliases: ['amit'], phone: '+91 98765 00005', hasWhatsApp: true },
  { id: 'c-6', name: 'Ankit Yadav', aliases: ['ankit'], phone: '+91 98765 00006', hasWhatsApp: true },
];

export const DEFAULT_SETTINGS: YaduSettings = {
  uiStyleVersion: 2,
  assistantName: 'YADU',
  wakeWord: 'Yadu',
  wakeWordEnabled: true,
  wakeWordSensitivity: 0.75,
  voiceName: '',
  speechRate: 1.0,
  speechPitch: 1.0,
  language: 'auto',
  personality: 'respectful',
  responseLength: 'balanced',
  darkMode: true,
  themeId: 'siri-prism',
  customAccent: '#60a5fa',
  customSecondary: '#c084fc',
  animationSpeed: 1.0,
  soundEffects: true,
  activationSound: true,
  backgroundListening: false,
  offlineModel: 'yadu-rule-core',
  memoryEnabled: true,
  notificationsEnabled: true,
  autoListenOnStartup: false,
  privacyNoCloudAudio: true,
  permissions: {
    microphone: true,
    autoFollowUp: true,
    appLaunch: true,
    onlineAccess: true,
    contacts: true,
    phoneCall: true,
    whatsapp: true,
    notifications: true,
  },
};

export const DEFAULT_DEVICE_STATE: DeviceState = {
  flashlight: false,
  wifi: true,
  bluetooth: false,
  dnd: false,
  bedtimeMode: false,
  volume: 65,
  brightness: 80,
  batteryLevel: 88,
  batteryCharging: false,
  storageUsedGb: 46.2,
  storageTotalGb: 128,
  ramAvailableMb: 3840,
  ramTotalMb: 8192,
  simAvailable: true,
  whatsappInstalled: true,
  lastOpenedApp: null,
};

export const DEFAULT_ROUTINES: AutomationRoutine[] = [
  {
    id: 'study-mode',
    name: 'Study Mode',
    triggerPhrase: 'study mode',
    description: 'Enables Do Not Disturb, opens study workspace, and starts a 25-minute focus timer.',
    enabled: true,
    actions: [
      { type: 'set_dnd', value: 'true', label: 'Enable Do Not Disturb' },
      { type: 'open_app', value: 'Study Notes', label: 'Open Study Workspace' },
      { type: 'start_timer', value: '1500', label: 'Start 25 min timer' },
    ],
  },
  {
    id: 'good-night',
    name: 'Good Night',
    triggerPhrase: 'good night',
    description: 'Speaks good-night briefing, checks battery level, and enables bedtime mode.',
    enabled: true,
    actions: [
      { type: 'speak', value: 'Good night Sir. Battery checked and bedtime mode activated.', label: 'Speak good-night briefing' },
      { type: 'check_battery', value: 'true', label: 'Read battery status' },
      { type: 'set_bedtime', value: 'true', label: 'Activate Bedtime Mode' },
    ],
  },
  {
    id: 'gaming-mode',
    name: 'Gaming Mode',
    triggerPhrase: 'gaming mode',
    description: 'Enables DND notifications filter and launches your configured game environment.',
    enabled: true,
    actions: [
      { type: 'set_dnd', value: 'true', label: 'Silence distracting alerts' },
      { type: 'open_app', value: 'Game Launcher', label: 'Launch Game Space' },
    ],
  },
];

export const DEFAULT_NOTES: NoteItem[] = [
  {
    id: 'note-1',
    title: 'YADU Identity & Core Principle',
    content: 'Developed by Ankit Yadav (Nawada district, Bihar, India). Zero cloud AI API dependency.',
    createdAt: Date.now() - 86400000,
    updatedAt: Date.now() - 86400000,
  },
];

export const DEFAULT_TASKS: TaskItem[] = [
  {
    id: 'task-1',
    title: 'Test voice command: "Yadu, mummy ko call karo"',
    completed: false,
    createdAt: Date.now() - 3600000,
  },
];

export const DEFAULT_ALARMS: AlarmItem[] = [
  {
    id: 'alarm-1',
    timeLabel: '06:30 AM',
    label: 'Morning Briefing',
    enabled: true,
  },
];

export const STORAGE_KEY = 'yadu_assistant_state_v2';
