import React, { useEffect, useState } from 'react';
import {
  Bell,
  Bluetooth,
  Check,
  Download,
  FileCode2,
  Flashlight,
  Globe,
  Moon,
  Plus,
  Search,
  ShieldCheck,
  Trash2,
  Upload,
  Volume2,
  Wifi,
  WifiOff,
  X,
} from 'lucide-react';
import { THEME_PALETTES } from '../engine/defaults';
import { resolveSpotifyConfigForUser } from '../engine/spotifyMusic';
import { MyFavouriteMusicCard } from './MyFavouriteMusicCard';
import { PersonalKnowledgeCard } from './PersonalKnowledgeCard';
import type {
  AlarmCategory,
  AlarmItem,
  AssistantLanguage,
  AssistantPersonality,
  AutomationRoutine,
  ContactItem,
  ConversationTurn,
  DeviceState,
  KnowledgeDocument,
  KnowledgeRecord,
  MemoryCategory,
  MemoryItem,
  NoteItem,
  OfflineModelId,
  OfflineModelOption,
  PendingMemorySuggestion,
  ReminderItem,
  ResponseLength,
  SpotifyPlaybackState,
  SpotifyUserMusicConfig,
  TaskItem,
  ThemeId,
  ThemePalette,
  TimerItem,
  UserProfile,
  YaduSettings,
} from '../engine/types';

export type SettingsSection = 'permissions' | 'voice' | 'themes' | 'phone' | 'memory' | 'android';

interface AndroidFileEntry {
  path: string;
  size: number;
}

const WEEKDAY_LABELS = ['Sun', 'Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat'];

interface SettingsModalProps {
  open: boolean;
  initialSection?: SettingsSection;
  onClose: () => void;
  settings: YaduSettings;
  palette: ThemePalette;
  isOnline: boolean;
  onToggleOnline: () => void;
  device: DeviceState;
  contacts: ContactItem[];
  models: OfflineModelOption[];
  routines: AutomationRoutine[];
  notes: NoteItem[];
  tasks: TaskItem[];
  reminders: ReminderItem[];
  timers: TimerItem[];
  alarms: AlarmItem[];
  history: ConversationTurn[];
  userProfile: UserProfile;
  memories: MemoryItem[];
  pendingMemories: PendingMemorySuggestion[];
  knowledgeDocuments: KnowledgeDocument[];
  knowledgeRecords: KnowledgeRecord[];
  spotifyConfigs: Record<string, SpotifyUserMusicConfig>;
  spotifyPlayback: SpotifyPlaybackState;
  onSaveSpotifyPlaylist: (parsed: {
    playlistUrl: string;
    playlistUri: string;
    playlistId: string;
    playlistName: string;
  }) => void;
  onToggleSpotifyDefault: (isDefault: boolean) => void;
  onConnectSpotify: () => void;
  onDisconnectSpotify: () => void;
  onRemoveSpotifyPlaylist: () => void;
  onPlayFavouritePlaylist: () => void;
  onPauseOrResumeSpotify: () => void;
  onNextSpotifyTrack: () => void;
  onPreviousSpotifyTrack: () => void;
  onShuffleSpotifyPlaylist: () => void;
  onUpdateSettings: (patch: Partial<YaduSettings>) => void;
  onToggleDevice: (key: 'flashlight' | 'wifi' | 'bluetooth' | 'dnd' | 'simAvailable' | 'whatsappInstalled') => void;
  onChangeVolume: (vol: number) => void;
  onAddContact: (name: string, phone: string, nickname?: string) => void;
  onToggleContact: (id: string, enabled: boolean) => void;
  onDeleteContact: (id: string) => void;
  onAddAlarm: (alarm: Omit<AlarmItem, 'id'>) => void;
  onToggleAlarm: (id: string, enabled: boolean) => void;
  onDeleteAlarm: (id: string) => void;
  onPreviewVoice: () => void;
  onUpdateProfile: (profile: UserProfile) => void;
  onInstallOwnerPreset: () => void;
  onResetFreshProfile: () => void;
  onApprovePendingMemory: (id: string) => void;
  onRejectPendingMemory: (id: string) => void;
  onDeleteMemory: (id: string) => void;
  onApproveKnowledgeBatch: (doc: KnowledgeDocument, records: KnowledgeRecord[], replacingDocId?: string) => void;
  onToggleKnowledgeDoc: (docId: string, enabled: boolean) => void;
  onReprocessKnowledgeDoc: (docId: string) => void;
  onDeleteKnowledgeDoc: (docId: string, deleteRecords: boolean) => void;
  onDeleteKnowledgeRecord: (recordId: string) => void;
  onRebuildKnowledgeIndex: () => void;
  onClearKnowledgeBase: () => void;
  onRunRoutine: (routine: AutomationRoutine) => void;
  onDeleteNoteRequest: (note: NoteItem) => void;
  onDeleteTurn: (id: string) => void;
  onClearHistory: () => void;
  onDownloadModel: (id: OfflineModelId) => void;
  onRemoveModel: (id: OfflineModelId) => void;
  onExportBackup: () => void;
  onImportBackup: (json: string) => void;
  onClearAllData: () => void;
}

export const SettingsModal: React.FC<SettingsModalProps> = ({
  open,
  initialSection = 'permissions',
  onClose,
  settings,
  palette,
  isOnline,
  onToggleOnline,
  device,
  contacts,
  models,
  routines,
  notes,
  reminders,
  timers,
  alarms,
  history,
  userProfile,
  memories,
  pendingMemories,
  knowledgeDocuments,
  knowledgeRecords,
  spotifyConfigs,
  spotifyPlayback,
  onSaveSpotifyPlaylist,
  onToggleSpotifyDefault,
  onConnectSpotify,
  onDisconnectSpotify,
  onRemoveSpotifyPlaylist,
  onPlayFavouritePlaylist,
  onPauseOrResumeSpotify,
  onNextSpotifyTrack,
  onPreviousSpotifyTrack,
  onShuffleSpotifyPlaylist,
  onUpdateSettings,
  onToggleDevice,
  onChangeVolume,
  onAddContact,
  onToggleContact,
  onDeleteContact,
  onAddAlarm,
  onToggleAlarm,
  onDeleteAlarm,
  onPreviewVoice,
  onUpdateProfile,
  onInstallOwnerPreset,
  onResetFreshProfile,
  onApprovePendingMemory,
  onRejectPendingMemory,
  onDeleteMemory,
  onApproveKnowledgeBatch,
  onToggleKnowledgeDoc,
  onReprocessKnowledgeDoc,
  onDeleteKnowledgeDoc,
  onDeleteKnowledgeRecord,
  onRebuildKnowledgeIndex,
  onClearKnowledgeBase,
  onRunRoutine,
  onDeleteNoteRequest,
  onDeleteTurn,
  onClearHistory,
  onDownloadModel,
  onRemoveModel,
  onExportBackup,
  onImportBackup,
  onClearAllData,
}) => {
  const [section, setSection] = useState<SettingsSection>(initialSection);
  const [voices, setVoices] = useState<SpeechSynthesisVoice[]>([]);
  const [historySearch, setHistorySearch] = useState('');
  const [memorySearch, setMemorySearch] = useState('');
  const [memoryCatFilter, setMemoryCatFilter] = useState<'all' | MemoryCategory>('all');
  const [contactSearch, setContactSearch] = useState('');
  const [newContactName, setNewContactName] = useState('');
  const [newContactNick, setNewContactNick] = useState('');
  const [newContactPhone, setNewContactPhone] = useState('');

  // Alarm composer state
  const [newAlarmTime, setNewAlarmTime] = useState('06:30');
  const [newAlarmLabel, setNewAlarmLabel] = useState('Morning Wake-Up');
  const [newAlarmCat, setNewAlarmCat] = useState<AlarmCategory>('wakeup');
  const [newAlarmDays, setNewAlarmDays] = useState<number[]>([0, 1, 2, 3, 4, 5, 6]);
  const [newAlarmMsg, setNewAlarmMsg] = useState(
    settings.customWakeupMessage || 'Good morning! Time to start your day.',
  );
  const [newAlarmSnooze, setNewAlarmSnooze] = useState(5);

  const [androidFiles, setAndroidFiles] = useState<AndroidFileEntry[]>([]);
  const [selectedAndroidPath, setSelectedAndroidPath] = useState('');
  const [androidCode, setAndroidCode] = useState('');
  const [browserMicState, setBrowserMicState] = useState<
    'checking' | 'granted' | 'prompt' | 'denied' | 'unsupported'
  >('checking');
  const [micCheckNote, setMicCheckNote] = useState('');

  useEffect(() => {
    if (open) {
      setSection(initialSection);
    }
  }, [open, initialSection]);

  useEffect(() => {
    if (!open) return;
    if (typeof window !== 'undefined' && 'speechSynthesis' in window) {
      const load = () => setVoices(window.speechSynthesis.getVoices());
      load();
      window.speechSynthesis.onvoiceschanged = load;
      return () => {
        window.speechSynthesis.onvoiceschanged = null;
      };
    }
  }, [open]);

  useEffect(() => {
    if (!open || section !== 'permissions') return;
    setMicCheckNote('');
    if (typeof navigator === 'undefined' || !navigator.permissions?.query) {
      setBrowserMicState('prompt');
      return;
    }
    navigator.permissions
      .query({ name: 'microphone' as PermissionName })
      .then((res) => {
        if (res.state === 'granted' || res.state === 'denied' || res.state === 'prompt') {
          setBrowserMicState(res.state);
        } else {
          setBrowserMicState('prompt');
        }
      })
      .catch(() => setBrowserMicState('prompt'));
  }, [open, section]);

  const handleRequestBrowserMic = async () => {
    if (typeof navigator === 'undefined' || !navigator.mediaDevices?.getUserMedia) {
      setBrowserMicState('unsupported');
      setMicCheckNote('Browser microphone API is unavailable in this environment.');
      return;
    }
    try {
      const stream = await navigator.mediaDevices.getUserMedia({ audio: true });
      stream.getTracks().forEach((t) => t.stop());
      setBrowserMicState('granted');
      onUpdateSettings({ permissions: { ...settings.permissions, microphone: true } });
      setMicCheckNote('Browser microphone access granted.');
    } catch {
      setBrowserMicState('denied');
      setMicCheckNote('Microphone permission blocked in Chrome site settings.');
    }
  };

  useEffect(() => {
    if (!open || section !== 'android' || androidFiles.length > 0) return;
    fetch('/api/android-tree')
      .then((r) => r.json())
      .then((data: { files?: AndroidFileEntry[] }) => {
        const list = data.files || [];
        setAndroidFiles(list);
        const preferred = list.find((f) => f.path.endsWith('MainActivity.kt')) || list[0];
        if (preferred) setSelectedAndroidPath(preferred.path);
      })
      .catch(() => {});
  }, [open, section, androidFiles.length]);

  useEffect(() => {
    if (!selectedAndroidPath) return;
    fetch(`/api/android-file?path=${encodeURIComponent(selectedAndroidPath)}`)
      .then((r) => r.json())
      .then((d: { content?: string }) => setAndroidCode(d.content || ''))
      .catch(() => {});
  }, [selectedAndroidPath]);

  if (!open) return null;

  const filteredHistory = [...history]
    .reverse()
    .filter((h) => !historySearch.trim() || h.text.toLowerCase().includes(historySearch.toLowerCase()));

  const filteredContacts = contacts.filter(
    (c) =>
      !contactSearch.trim() ||
      c.name.toLowerCase().includes(contactSearch.toLowerCase()) ||
      (c.nickname && c.nickname.toLowerCase().includes(contactSearch.toLowerCase())) ||
      c.phone.includes(contactSearch),
  );

  const filteredMemories = memories.filter((m) => {
    const matchesCat = memoryCatFilter === 'all' || m.category === memoryCatFilter;
    const matchesQ =
      !memorySearch.trim() ||
      m.content.toLowerCase().includes(memorySearch.toLowerCase()) ||
      m.key.toLowerCase().includes(memorySearch.toLowerCase());
    return matchesCat && matchesQ;
  });

  const handleCreateAlarm = (e: React.FormEvent) => {
    e.preventDefault();
    const [hhRaw, mmRaw] = newAlarmTime.split(':');
    const hour = Math.max(0, Math.min(23, parseInt(hhRaw || '6', 10) || 0));
    const minute = Math.max(0, Math.min(59, parseInt(mmRaw || '30', 10) || 0));
    const h12 = hour % 12 === 0 ? 12 : hour % 12;
    const ampm = hour >= 12 ? 'PM' : 'AM';
    const timeLabel = `${String(h12).padStart(2, '0')}:${String(minute).padStart(2, '0')} ${ampm}`;
    onAddAlarm({
      timeLabel,
      hour,
      minute,
      label: newAlarmLabel.trim() || 'Personal Alarm',
      category: newAlarmCat,
      days: newAlarmDays.length > 0 ? newAlarmDays : [0, 1, 2, 3, 4, 5, 6],
      repeatDaily: newAlarmDays.length === 7,
      customVoiceMessage: newAlarmMsg.trim(),
      snoozeMinutes: newAlarmSnooze,
      volume: device.volume,
      speechRate: settings.speechRate,
      enabled: true,
    });
  };

  return (
    <div
      role="dialog"
      aria-modal="true"
      aria-label="YADU Settings"
      className="fixed inset-0 z-50 bg-[#040509] flex flex-col"
    >
      {/* Top Settings Header (Preserved) */}
      <div className="border-b border-slate-800 px-4 sm:px-6 h-16 flex items-center justify-between gap-4 shrink-0">
        <div className="flex items-center gap-3">
          <h2 className="font-display text-lg font-semibold text-white">Settings</h2>
          <span className="text-xs font-mono-tabular text-slate-400">
            {isOnline && !settings.offlineOnlyMode ? 'Online Mode' : 'Offline Mode'}
          </span>
        </div>
        <button
          type="button"
          onClick={onClose}
          aria-label="Close Settings"
          className="inline-flex items-center gap-1.5 px-3.5 py-2 rounded-xl border border-slate-700 text-xs font-medium text-slate-200 hover:bg-slate-800 min-h-[40px]"
        >
          <X className="w-4 h-4" />
          <span>Done</span>
        </button>
      </div>

      {/* Settings Navigation Tabs (Preserved) */}
      <div className="border-b border-slate-800 px-4 sm:px-6 py-2.5 flex items-center gap-2 overflow-x-auto shrink-0">
        {(
          [
            { id: 'permissions', label: 'Permissions' },
            { id: 'voice', label: 'Voice & Siri' },
            { id: 'themes', label: 'Orb Themes & Models' },
            { id: 'phone', label: 'Contacts & Controls' },
            { id: 'memory', label: 'Memory & History' },
            { id: 'android', label: 'Android Source' },
          ] as Array<{ id: SettingsSection; label: string }>
        ).map((tab) => {
          const active = section === tab.id;
          return (
            <button
              key={tab.id}
              type="button"
              onClick={() => setSection(tab.id)}
              className={`px-3.5 py-2 rounded-xl text-xs font-medium whitespace-nowrap shrink-0 transition-colors min-h-[40px] ${
                active ? 'text-slate-950' : 'text-slate-400 hover:text-white bg-slate-900/70'
              }`}
              style={active ? { backgroundColor: palette.accent } : undefined}
            >
              {tab.label}
            </button>
          );
        })}
      </div>

      {/* Scrollable Settings Content */}
      <div className="flex-1 overflow-y-auto p-4 sm:p-6">
        <div className="max-w-4xl mx-auto space-y-6">
          {section === 'permissions' && (
            <div className="space-y-6">
              <div className="flex flex-wrap items-center justify-between gap-3">
                <div>
                  <h3 className="text-base font-semibold text-white">Customize Assistant Permissions</h3>
                  <p className="text-xs text-slate-400 mt-0.5">
                    Control exactly what {settings.assistantName} can access on your device and browser.
                  </p>
                </div>
                <button
                  type="button"
                  onClick={onToggleOnline}
                  className="inline-flex items-center gap-2 px-4 py-2 rounded-xl border border-slate-700 bg-slate-900/60 text-xs font-medium text-white min-h-[40px] whitespace-nowrap shrink-0"
                >
                  {isOnline ? <Globe className="w-4 h-4 text-sky-400" /> : <WifiOff className="w-4 h-4 text-amber-400" />}
                  <span>{isOnline ? 'Online Mode' : 'Offline Mode'}</span>
                </button>
              </div>

              <div className="flex flex-wrap items-center gap-2 border-t border-slate-800/80 pt-5">
                <span className="text-xs text-slate-400 mr-1">Quick Presets:</span>
                <button
                  type="button"
                  onClick={() =>
                    onUpdateSettings({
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
                    })
                  }
                  className="px-3 py-2 rounded-xl border border-slate-700 bg-slate-900/50 text-xs font-medium text-slate-200 hover:text-white hover:border-slate-500 min-h-[40px] whitespace-nowrap shrink-0"
                >
                  Allow All
                </button>
                <button
                  type="button"
                  onClick={() =>
                    onUpdateSettings({
                      permissions: {
                        microphone: true,
                        autoFollowUp: true,
                        appLaunch: false,
                        onlineAccess: false,
                        contacts: false,
                        phoneCall: false,
                        whatsapp: false,
                        notifications: true,
                      },
                    })
                  }
                  className="px-3 py-2 rounded-xl border border-slate-700 bg-slate-900/50 text-xs font-medium text-slate-200 hover:text-white hover:border-slate-500 min-h-[40px] whitespace-nowrap shrink-0"
                >
                  Voice Only (Strict Privacy)
                </button>
                <button
                  type="button"
                  onClick={() =>
                    onUpdateSettings({
                      permissions: {
                        ...settings.permissions,
                        microphone: true,
                        onlineAccess: false,
                        appLaunch: true,
                      },
                    })
                  }
                  className="px-3 py-2 rounded-xl border border-slate-700 bg-slate-900/50 text-xs font-medium text-slate-200 hover:text-white hover:border-slate-500 min-h-[40px] whitespace-nowrap shrink-0"
                >
                  Offline Local Only
                </button>
              </div>

              <div className="rounded-xl border border-slate-800 bg-[#0b0e18] p-4 flex flex-wrap items-center justify-between gap-3">
                <div>
                  <div className="text-xs font-semibold text-white">
                    Browser Microphone Status: <span className="capitalize text-sky-300">{browserMicState}</span>
                  </div>
                  <p className="text-xs text-slate-400 mt-0.5">
                    {micCheckNote || 'Grant Chrome microphone permission for reliable voice listening.'}
                  </p>
                </div>
                <button
                  type="button"
                  onClick={handleRequestBrowserMic}
                  className="px-3.5 py-2 rounded-xl text-xs font-semibold text-slate-950 min-h-[40px] whitespace-nowrap shrink-0"
                  style={{ backgroundColor: palette.accent }}
                >
                  Grant / Test Mic
                </button>
              </div>

              <div className="space-y-3 border-t border-slate-800/80 pt-5">
                <h4 className="text-xs font-medium text-slate-400">Individual App & Device Permissions</h4>
                <div className="grid grid-cols-1 sm:grid-cols-2 gap-3 text-xs">
                  {(
                    [
                      { key: 'microphone', label: 'Microphone Voice Input', desc: 'Listen to spoken commands via mic' },
                      { key: 'autoFollowUp', label: 'Hands-Free Follow-Up', desc: 'Auto-listen for next command after reply' },
                      { key: 'appLaunch', label: 'Open Apps & Websites', desc: 'Launch YouTube, Google, Gmail & Maps' },
                      { key: 'onlineAccess', label: 'Online Search & Weather', desc: 'Allow Google/YouTube searches & weather' },
                      { key: 'contacts', label: 'Contacts Access', desc: 'Look up saved contacts by voice' },
                      { key: 'phoneCall', label: 'Phone Calling', desc: 'Dial saved numbers after confirmation' },
                      { key: 'whatsapp', label: 'WhatsApp Messaging', desc: 'Open chats & prepare WhatsApp messages' },
                      { key: 'notifications', label: 'Timers & Alert Chimes', desc: 'Play completion tones & reminders' },
                    ] as const
                  ).map((perm) => {
                    const enabled = settings.permissions[perm.key];
                    return (
                      <label
                        key={perm.key}
                        className="flex items-center justify-between gap-3 px-4 py-3 rounded-xl border border-slate-800 bg-[#0b0e18] text-slate-200 cursor-pointer hover:border-slate-700 min-h-[56px]"
                      >
                        <div className="min-w-0">
                          <div className="font-medium text-white truncate">{perm.label}</div>
                          <div className="text-[11px] text-slate-400 truncate">{perm.desc}</div>
                        </div>
                        <input
                          type="checkbox"
                          aria-label={perm.label}
                          checked={enabled}
                          onChange={(e) =>
                            onUpdateSettings({
                              permissions: { ...settings.permissions, [perm.key]: e.target.checked },
                            })
                          }
                          className="accent-sky-400 w-4 h-4 shrink-0"
                        />
                      </label>
                    );
                  })}
                </div>
              </div>

              <div className="space-y-3 border-t border-slate-800/80 pt-5 text-xs">
                <h4 className="text-xs font-medium text-slate-400">Device Environment Conditions</h4>
                <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
                  <button
                    type="button"
                    onClick={() => onToggleDevice('simAvailable')}
                    className="flex items-center justify-between px-4 py-3 rounded-xl border border-slate-800 bg-[#0b0e18] text-slate-200 min-h-[44px]"
                  >
                    <span>SIM / Cellular Network</span>
                    <span className="font-mono-tabular text-sky-400">{device.simAvailable ? 'Active' : 'Missing'}</span>
                  </button>
                  <button
                    type="button"
                    onClick={() => onToggleDevice('whatsappInstalled')}
                    className="flex items-center justify-between px-4 py-3 rounded-xl border border-slate-800 bg-[#0b0e18] text-slate-200 min-h-[44px]"
                  >
                    <span>WhatsApp Package</span>
                    <span className="font-mono-tabular text-sky-400">
                      {device.whatsappInstalled ? 'Installed' : 'Not Found'}
                    </span>
                  </button>
                </div>
              </div>

              {/* Appended Privacy & Security Section */}
              <div className="rounded-xl border border-slate-800 bg-[#0b0e18] p-4 space-y-3 text-xs">
                <div className="flex items-center justify-between">
                  <div>
                    <div className="font-semibold text-white">Offline-Only Privacy Mode</div>
                    <p className="text-[11px] text-slate-400 mt-0.5">
                      Block all outbound web search & weather requests; stay 100% local.
                    </p>
                  </div>
                  <input
                    type="checkbox"
                    aria-label="Offline-Only Privacy Mode"
                    checked={Boolean(settings.offlineOnlyMode)}
                    onChange={(e) => onUpdateSettings({ offlineOnlyMode: e.target.checked })}
                    className="accent-sky-400 w-4 h-4"
                  />
                </div>
                <p className="text-[11px] text-slate-400">
                  Zero cloud AI API keys. Personal memory is stored locally in browser storage (or Android Room + Keystore AES-256-GCM on mobile).
                </p>
              </div>

              {/* Quick Entry to Personal Yadu Customization */}
              <div className="rounded-xl border border-slate-800 bg-[#0b0e18] p-4 flex flex-wrap items-center justify-between gap-3 text-xs">
                <div>
                  <div className="font-semibold text-white">Personal Yadu Customization</div>
                  <p className="text-[11px] text-slate-400 mt-0.5">
                    Upload personal Excel / DOCX documents, download templates & PDF guide ({knowledgeDocuments.length} files · {knowledgeRecords.length} local facts).
                  </p>
                </div>
                <button
                  type="button"
                  data-testid="open-personal-customization-btn"
                  onClick={() => setSection('memory')}
                  className="px-3.5 py-2 rounded-xl font-semibold text-slate-950 shrink-0"
                  style={{ backgroundColor: palette.accent }}
                >
                  Open Personal Yadu Customization
                </button>
              </div>

              {/* Quick Entry to My Favourite Music (Spotify) */}
              <div className="rounded-xl border border-slate-800 bg-[#0b0e18] p-4 flex flex-wrap items-center justify-between gap-3 text-xs">
                <div>
                  <div className="font-semibold text-white">My Favourite Music</div>
                  <p className="text-[11px] text-slate-400 mt-0.5">
                    Manage your saved Spotify playlist for voice commands (&ldquo;Play music&rdquo;, &ldquo;Yadu music chalao&rdquo;).
                  </p>
                </div>
                <button
                  type="button"
                  data-testid="open-favourite-music-btn"
                  onClick={() => setSection('phone')}
                  className="px-3.5 py-2 rounded-xl font-semibold text-slate-950 shrink-0"
                  style={{ backgroundColor: palette.accent }}
                >
                  Open My Favourite Music
                </button>
              </div>
            </div>
          )}

          {section === 'voice' && (
            <div className="rounded-2xl border border-slate-800 bg-[#0b0e18] p-5 sm:p-6 space-y-4">
              <div className="flex flex-wrap items-center justify-between gap-2">
                <h3 className="text-base font-semibold text-white">Voice, Personality & Wake-Word</h3>
                <button
                  type="button"
                  onClick={onPreviewVoice}
                  className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-xl text-xs font-semibold text-slate-950 min-h-[36px]"
                  style={{ backgroundColor: palette.accent }}
                >
                  <Volume2 className="w-3.5 h-3.5" />
                  <span>Preview Voice</span>
                </button>
              </div>

              <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
                <div>
                  <label htmlFor="s-name" className="block text-xs text-slate-400 mb-1">
                    Assistant Name
                  </label>
                  <input
                    id="s-name"
                    type="text"
                    value={settings.assistantName}
                    onChange={(e) => onUpdateSettings({ assistantName: e.target.value })}
                    className="w-full rounded-xl border border-slate-700 bg-slate-900 px-3 py-2 text-sm text-white"
                  />
                </div>
                <div>
                  <label htmlFor="s-wake" className="block text-xs text-slate-400 mb-1">
                    Wake Word (e.g. Hey Yadu)
                  </label>
                  <input
                    id="s-wake"
                    type="text"
                    value={settings.wakeWord}
                    onChange={(e) => onUpdateSettings({ wakeWord: e.target.value })}
                    className="w-full rounded-xl border border-slate-700 bg-slate-900 px-3 py-2 text-sm text-white"
                  />
                </div>
              </div>

              <div>
                <label htmlFor="s-greet" className="block text-xs text-slate-400 mb-1">
                  Preferred Wake Greeting
                </label>
                <input
                  id="s-greet"
                  type="text"
                  value={settings.preferredGreeting || ''}
                  onChange={(e) => onUpdateSettings({ preferredGreeting: e.target.value })}
                  placeholder="Yes, I am listening."
                  className="w-full rounded-xl border border-slate-700 bg-slate-900 px-3 py-2 text-xs text-white"
                />
              </div>

              <div className="grid grid-cols-1 sm:grid-cols-3 gap-3">
                <div>
                  <label htmlFor="s-lang" className="block text-xs text-slate-400 mb-1">
                    Language
                  </label>
                  <select
                    id="s-lang"
                    value={settings.language}
                    onChange={(e) => onUpdateSettings({ language: e.target.value as AssistantLanguage })}
                    className="w-full rounded-xl border border-slate-700 bg-slate-900 px-3 py-2 text-xs text-white"
                  >
                    <option value="auto">Auto (Hindi / English / Hinglish)</option>
                    <option value="hi">Hindi & Hinglish</option>
                    <option value="en">English</option>
                  </select>
                </div>
                <div>
                  <label htmlFor="s-pers" className="block text-xs text-slate-400 mb-1">
                    Personality Tone
                  </label>
                  <select
                    id="s-pers"
                    value={settings.personality}
                    onChange={(e) => onUpdateSettings({ personality: e.target.value as AssistantPersonality })}
                    className="w-full rounded-xl border border-slate-700 bg-slate-900 px-3 py-2 text-xs text-white"
                  >
                    <option value="friendly">Friendly</option>
                    <option value="formal">Formal</option>
                    <option value="respectful">Respectful</option>
                    <option value="concise">Concise</option>
                  </select>
                </div>
                <div>
                  <label htmlFor="s-len" className="block text-xs text-slate-400 mb-1">
                    Response Depth
                  </label>
                  <select
                    id="s-len"
                    value={settings.responseLength}
                    onChange={(e) => onUpdateSettings({ responseLength: e.target.value as ResponseLength })}
                    className="w-full rounded-xl border border-slate-700 bg-slate-900 px-3 py-2 text-xs text-white"
                  >
                    <option value="brief">Short / Brief</option>
                    <option value="balanced">Balanced</option>
                    <option value="detailed">Detailed</option>
                  </select>
                </div>
              </div>

              <div>
                <label htmlFor="s-voice" className="block text-xs text-slate-400 mb-1">
                  TTS Voice Selection
                </label>
                <select
                  id="s-voice"
                  value={settings.voiceName}
                  onChange={(e) => onUpdateSettings({ voiceName: e.target.value })}
                  className="w-full rounded-xl border border-slate-700 bg-slate-900 px-3 py-2 text-xs text-white"
                >
                  <option value="">System Default (Indian / English)</option>
                  {voices.map((v, idx) => (
                    <option key={`${v.voiceURI || v.name}::${v.lang}::${idx}`} value={v.voiceURI || v.name}>
                      {v.name} ({v.lang})
                    </option>
                  ))}
                </select>
              </div>

              <div className="space-y-2.5 pt-2">
                <div className="flex items-center justify-between text-xs text-slate-300">
                  <span>Voice Speed ({settings.speechRate.toFixed(1)}x)</span>
                  <input
                    type="range"
                    min={0.6}
                    max={1.6}
                    step={0.1}
                    value={settings.speechRate}
                    onChange={(e) => onUpdateSettings({ speechRate: parseFloat(e.target.value) })}
                    className="w-48 accent-sky-400"
                  />
                </div>
                <div className="flex items-center justify-between text-xs text-slate-300">
                  <span>Voice Pitch ({settings.speechPitch.toFixed(1)})</span>
                  <input
                    type="range"
                    min={0.6}
                    max={1.5}
                    step={0.1}
                    value={settings.speechPitch}
                    onChange={(e) => onUpdateSettings({ speechPitch: parseFloat(e.target.value) })}
                    className="w-48 accent-sky-400"
                  />
                </div>
                <div className="flex items-center justify-between text-xs text-slate-300">
                  <span>Wake-Word Sensitivity ({Math.round(settings.wakeWordSensitivity * 100)}%)</span>
                  <input
                    type="range"
                    min={0.2}
                    max={1.0}
                    step={0.05}
                    value={settings.wakeWordSensitivity}
                    onChange={(e) => onUpdateSettings({ wakeWordSensitivity: parseFloat(e.target.value) })}
                    className="w-48 accent-sky-400"
                  />
                </div>
              </div>

              <div className="grid grid-cols-1 sm:grid-cols-2 gap-3 pt-2">
                <div>
                  <label htmlFor="s-wake-msg" className="block text-xs text-slate-400 mb-1">
                    Custom Wake-Up Speech Message
                  </label>
                  <input
                    id="s-wake-msg"
                    type="text"
                    value={settings.customWakeupMessage || ''}
                    onChange={(e) => onUpdateSettings({ customWakeupMessage: e.target.value })}
                    className="w-full rounded-xl border border-slate-700 bg-slate-900 px-3 py-2 text-xs text-white"
                  />
                </div>
                <div>
                  <label htmlFor="s-sleep-msg" className="block text-xs text-slate-400 mb-1">
                    Custom Sleep Reminder Speech
                  </label>
                  <input
                    id="s-sleep-msg"
                    type="text"
                    value={settings.customSleepMessage || ''}
                    onChange={(e) => onUpdateSettings({ customSleepMessage: e.target.value })}
                    className="w-full rounded-xl border border-slate-700 bg-slate-900 px-3 py-2 text-xs text-white"
                  />
                </div>
              </div>

              <div className="grid grid-cols-1 sm:grid-cols-2 gap-2.5 pt-2 text-xs">
                {[
                  { key: 'wakeWordEnabled', label: 'Wake-Word Detection' },
                  { key: 'backgroundListening', label: 'Background Listening Service' },
                  { key: 'activationSound', label: 'Activation Chime' },
                  { key: 'soundEffects', label: 'Sound Effects' },
                ].map((opt) => (
                  <label
                    key={opt.key}
                    className="flex items-center justify-between px-3 py-2.5 rounded-xl border border-slate-800 text-slate-200 cursor-pointer"
                  >
                    <span>{opt.label}</span>
                    <input
                      type="checkbox"
                      checked={Boolean(settings[opt.key as keyof YaduSettings])}
                      onChange={(e) => onUpdateSettings({ [opt.key]: e.target.checked })}
                      className="accent-sky-400 w-4 h-4"
                    />
                  </label>
                ))}
              </div>
            </div>
          )}

          {section === 'themes' && (
            <div className="rounded-2xl border border-slate-800 bg-[#0b0e18] p-5 sm:p-6 space-y-5">
              <h3 className="text-base font-semibold text-white">Orb Themes, Animation & Local Models</h3>
              <div className="grid grid-cols-2 sm:grid-cols-3 gap-2.5">
                {(Object.values(THEME_PALETTES) as ThemePalette[]).map((t) => (
                  <button
                    key={t.id}
                    type="button"
                    onClick={() => onUpdateSettings({ themeId: t.id })}
                    className={`flex items-center gap-2.5 px-3 py-2.5 rounded-xl border text-xs ${
                      settings.themeId === t.id ? 'border-sky-400 bg-sky-500/10 text-white' : 'border-slate-800 text-slate-300'
                    }`}
                  >
                    <span
                      className="w-4 h-4 rounded-full shrink-0"
                      style={{ background: `linear-gradient(135deg, ${t.accent}, ${t.accentSecondary})` }}
                    />
                    <span className="truncate">{t.name}</span>
                  </button>
                ))}
                <button
                  type="button"
                  onClick={() => onUpdateSettings({ themeId: 'custom' as ThemeId })}
                  className={`flex items-center gap-2.5 px-3 py-2.5 rounded-xl border text-xs ${
                    settings.themeId === 'custom'
                      ? 'border-sky-400 bg-sky-500/10 text-white'
                      : 'border-slate-800 text-slate-300'
                  }`}
                >
                  <span
                    className="w-4 h-4 rounded-full shrink-0"
                    style={{ background: `linear-gradient(135deg, ${settings.customAccent}, ${settings.customSecondary})` }}
                  />
                  <span>Custom Colors</span>
                </button>
              </div>

              {settings.themeId === 'custom' && (
                <div className="flex flex-wrap gap-4 rounded-xl border border-slate-800 p-3 text-xs text-slate-300">
                  <label className="flex items-center gap-2">
                    Core Accent
                    <input
                      type="color"
                      value={settings.customAccent}
                      onChange={(e) => onUpdateSettings({ customAccent: e.target.value })}
                      className="w-8 h-8 rounded bg-transparent"
                    />
                  </label>
                  <label className="flex items-center gap-2">
                    Secondary Wave
                    <input
                      type="color"
                      value={settings.customSecondary}
                      onChange={(e) => onUpdateSettings({ customSecondary: e.target.value })}
                      className="w-8 h-8 rounded bg-transparent"
                    />
                  </label>
                </div>
              )}

              <div className="flex items-center justify-between text-xs text-slate-300">
                <span>Animation Speed ({settings.animationSpeed.toFixed(1)}x)</span>
                <input
                  type="range"
                  min={0.5}
                  max={2.0}
                  step={0.1}
                  value={settings.animationSpeed}
                  onChange={(e) => onUpdateSettings({ animationSpeed: parseFloat(e.target.value) })}
                  className="w-48 accent-sky-400"
                />
              </div>

              <div className="border-t border-slate-800 pt-4 space-y-2.5">
                <div className="flex flex-wrap items-center justify-between gap-2">
                  <h4 className="text-xs font-medium text-slate-400">
                    Offline Open-Source AI Models (Zero API Keys)
                  </h4>
                  <span className="text-[11px] font-mono-tabular text-slate-400">
                    Device RAM: {device.ramTotalMb} MB · Free Storage: {(device.storageTotalGb - device.storageUsedGb).toFixed(1)} GB
                  </span>
                </div>
                {models.map((m) => {
                  const ramCompatible = device.ramTotalMb >= m.ramRequiredMb;
                  return (
                    <div
                      key={m.id}
                      className="rounded-xl border border-slate-800 p-3 flex flex-col sm:flex-row sm:items-center justify-between gap-2"
                    >
                      <div>
                        <div className="text-xs font-semibold text-white">{m.name}</div>
                        <div className="text-[11px] font-mono-tabular text-slate-400">
                          {m.sizeLabel} · {m.quantization} · Min RAM {m.ramRequiredMb} MB ·{' '}
                          <span className={ramCompatible ? 'text-emerald-400' : 'text-amber-400'}>
                            {ramCompatible ? 'Compatible' : 'Low RAM'}
                          </span>
                        </div>
                        <div className="text-[11px] text-slate-500 mt-0.5">{m.description}</div>
                      </div>
                      <div className="flex items-center gap-2 shrink-0">
                        {m.downloaded ? (
                          <>
                            <button
                              type="button"
                              onClick={() => onUpdateSettings({ offlineModel: m.id })}
                              className="px-3 py-1.5 rounded-lg text-xs font-medium text-slate-950"
                              style={{ backgroundColor: settings.offlineModel === m.id ? palette.accent : '#94a3b8' }}
                            >
                              {settings.offlineModel === m.id ? 'Active' : 'Select'}
                            </button>
                            {m.id !== 'yadu-rule-core' && (
                              <button
                                type="button"
                                onClick={() => onRemoveModel(m.id)}
                                className="px-2.5 py-1.5 rounded-lg text-xs border border-rose-500/40 text-rose-400"
                              >
                                Remove
                              </button>
                            )}
                          </>
                        ) : (
                          <button
                            type="button"
                            onClick={() => onDownloadModel(m.id)}
                            className="px-3 py-1.5 rounded-lg text-xs border border-slate-700 text-slate-200"
                          >
                            Stage Model
                          </button>
                        )}
                      </div>
                    </div>
                  );
                })}
              </div>
            </div>
          )}

          {section === 'phone' && (
            <div className="space-y-5">
              <div className="rounded-2xl border border-slate-800 bg-[#0b0e18] p-5 space-y-4">
                <div className="flex flex-wrap items-center justify-between gap-2">
                  <h3 className="text-base font-semibold text-white">Phone Controls & System Status</h3>
                  <span className="text-xs font-mono-tabular text-slate-400">
                    Battery {device.batteryLevel}% · RAM {device.ramAvailableMb}/{device.ramTotalMb} MB
                  </span>
                </div>
                <div className="grid grid-cols-2 sm:grid-cols-4 gap-2.5 text-xs">
                  <button
                    type="button"
                    onClick={() => onToggleDevice('flashlight')}
                    className="flex items-center justify-between px-3 py-2.5 rounded-xl border border-slate-800 text-slate-200"
                  >
                    <span className="flex items-center gap-1.5"><Flashlight className="w-3.5 h-3.5" />Flashlight</span>
                    <span className="font-mono-tabular text-sky-400">{device.flashlight ? 'ON' : 'OFF'}</span>
                  </button>
                  <button
                    type="button"
                    onClick={() => onToggleDevice('wifi')}
                    className="flex items-center justify-between px-3 py-2.5 rounded-xl border border-slate-800 text-slate-200"
                  >
                    <span className="flex items-center gap-1.5"><Wifi className="w-3.5 h-3.5" />Wi-Fi</span>
                    <span className="font-mono-tabular text-sky-400">{device.wifi ? 'ON' : 'OFF'}</span>
                  </button>
                  <button
                    type="button"
                    onClick={() => onToggleDevice('bluetooth')}
                    className="flex items-center justify-between px-3 py-2.5 rounded-xl border border-slate-800 text-slate-200"
                  >
                    <span className="flex items-center gap-1.5"><Bluetooth className="w-3.5 h-3.5" />Bluetooth</span>
                    <span className="font-mono-tabular text-sky-400">{device.bluetooth ? 'ON' : 'OFF'}</span>
                  </button>
                  <button
                    type="button"
                    onClick={() => onToggleDevice('dnd')}
                    className="flex items-center justify-between px-3 py-2.5 rounded-xl border border-slate-800 text-slate-200"
                  >
                    <span className="flex items-center gap-1.5"><Moon className="w-3.5 h-3.5" />DND</span>
                    <span className="font-mono-tabular text-sky-400">{device.dnd ? 'ON' : 'OFF'}</span>
                  </button>
                </div>
                <div className="flex items-center justify-between text-xs text-slate-300">
                  <span>Media Volume ({device.volume}%)</span>
                  <input
                    type="range"
                    min={0}
                    max={100}
                    value={device.volume}
                    onChange={(e) => onChangeVolume(Number(e.target.value))}
                    className="w-48 accent-sky-400"
                  />
                </div>
              </div>

              {/* Trusted Contacts & Voice Calling */}
              <div className="rounded-2xl border border-slate-800 bg-[#0b0e18] p-5 space-y-3">
                <div className="flex flex-wrap items-center justify-between gap-2">
                  <h3 className="text-base font-semibold text-white">Trusted Contacts & Voice Calling ({contacts.length})</h3>
                  <input
                    type="text"
                    value={contactSearch}
                    onChange={(e) => setContactSearch(e.target.value)}
                    placeholder="Search name / nickname..."
                    className="rounded-xl border border-slate-800 bg-slate-900 px-3 py-1.5 text-xs text-white"
                  />
                </div>
                <form
                  onSubmit={(e) => {
                    e.preventDefault();
                    if (!newContactName.trim() || !newContactPhone.trim()) return;
                    onAddContact(newContactName.trim(), newContactPhone.trim(), newContactNick.trim());
                    setNewContactName('');
                    setNewContactNick('');
                    setNewContactPhone('');
                  }}
                  className="flex flex-wrap gap-2"
                >
                  <input
                    type="text"
                    value={newContactName}
                    onChange={(e) => setNewContactName(e.target.value)}
                    placeholder="Contact name..."
                    className="flex-1 min-w-[120px] rounded-xl border border-slate-700 bg-slate-900 px-3 py-2 text-xs text-white"
                  />
                  <input
                    type="text"
                    value={newContactNick}
                    onChange={(e) => setNewContactNick(e.target.value)}
                    placeholder="Nickname (optional)"
                    className="w-36 rounded-xl border border-slate-700 bg-slate-900 px-3 py-2 text-xs text-white"
                  />
                  <input
                    type="text"
                    value={newContactPhone}
                    onChange={(e) => setNewContactPhone(e.target.value)}
                    placeholder="+91 98765..."
                    className="flex-1 min-w-[130px] rounded-xl border border-slate-700 bg-slate-900 px-3 py-2 text-xs font-mono-tabular text-white"
                  />
                  <button
                    type="submit"
                    className="inline-flex items-center gap-1 px-3 py-2 rounded-xl text-xs font-medium text-slate-950"
                    style={{ backgroundColor: palette.accent }}
                  >
                    <Plus className="w-3.5 h-3.5" />
                    Add
                  </button>
                </form>

                <div className="grid grid-cols-1 sm:grid-cols-2 gap-2">
                  {filteredContacts.map((c) => {
                    const enabled = c.enabled !== false;
                    return (
                      <div
                        key={c.id}
                        className="flex items-center justify-between px-3 py-2 rounded-xl border border-slate-800 text-xs"
                      >
                        <div>
                          <div className="font-medium text-white">
                            {c.name}
                            {c.nickname ? <span className="text-slate-400"> ({c.nickname})</span> : null}
                          </div>
                          <div className="font-mono-tabular text-slate-400">{c.phone}</div>
                        </div>
                        <div className="flex items-center gap-2">
                          <input
                            type="checkbox"
                            aria-label={`Enable ${c.name}`}
                            checked={enabled}
                            onChange={(e) => onToggleContact(c.id, e.target.checked)}
                            className="accent-sky-400 w-3.5 h-3.5"
                          />
                          <button
                            type="button"
                            onClick={() => onDeleteContact(c.id)}
                            aria-label={`Delete contact ${c.name}`}
                            className="text-slate-400 hover:text-rose-400"
                          >
                            <Trash2 className="w-3.5 h-3.5" />
                          </button>
                        </div>
                      </div>
                    );
                  })}
                </div>
              </div>

              {/* Personal Alarms, Sleep Reminders & Smart Routines */}
              <div className="rounded-2xl border border-slate-800 bg-[#0b0e18] p-5 space-y-3">
                <h3 className="text-base font-semibold text-white flex items-center gap-2">
                  <Bell className="w-4 h-4 text-sky-400" />
                  Personal Alarms, Sleep Reminders & Daily Schedules ({alarms.length})
                </h3>
                <form onSubmit={handleCreateAlarm} className="space-y-2.5 text-xs">
                  <div className="grid grid-cols-2 sm:grid-cols-4 gap-2">
                    <input
                      type="time"
                      value={newAlarmTime}
                      onChange={(e) => setNewAlarmTime(e.target.value)}
                      className="rounded-xl border border-slate-700 bg-slate-900 px-3 py-2 text-white font-mono-tabular"
                    />
                    <select
                      value={newAlarmCat}
                      onChange={(e) => {
                        const cat = e.target.value as AlarmCategory;
                        setNewAlarmCat(cat);
                        if (cat === 'sleep') {
                          setNewAlarmTime('22:30');
                          setNewAlarmLabel('Sleep Reminder');
                          setNewAlarmMsg(settings.customSleepMessage || 'Time to rest.');
                        } else if (cat === 'study') {
                          setNewAlarmTime('17:00');
                          setNewAlarmLabel('Study Block');
                          setNewAlarmMsg(settings.customReminderMessage || 'Time for focused study.');
                        }
                      }}
                      className="rounded-xl border border-slate-700 bg-slate-900 px-3 py-2 text-white"
                    >
                      <option value="wakeup">Wake-Up Alarm</option>
                      <option value="sleep">Sleep Reminder</option>
                      <option value="study">Study Reminder</option>
                      <option value="work">Work Reminder</option>
                      <option value="announcement">Announcement</option>
                    </select>
                    <input
                      type="text"
                      value={newAlarmLabel}
                      onChange={(e) => setNewAlarmLabel(e.target.value)}
                      placeholder="Label..."
                      className="rounded-xl border border-slate-700 bg-slate-900 px-3 py-2 text-white"
                    />
                    <input
                      type="number"
                      min={1}
                      max={60}
                      value={newAlarmSnooze}
                      onChange={(e) => setNewAlarmSnooze(Number(e.target.value) || 5)}
                      placeholder="Snooze min"
                      className="rounded-xl border border-slate-700 bg-slate-900 px-3 py-2 text-white font-mono-tabular"
                    />
                  </div>
                  <input
                    type="text"
                    value={newAlarmMsg}
                    onChange={(e) => setNewAlarmMsg(e.target.value)}
                    placeholder="Custom TTS voice message spoken when triggered..."
                    className="w-full rounded-xl border border-slate-700 bg-slate-900 px-3 py-2 text-white"
                  />
                  <div className="flex flex-wrap items-center justify-between gap-2">
                    <div className="flex flex-wrap gap-1">
                      {WEEKDAY_LABELS.map((lbl, idx) => {
                        const active = newAlarmDays.includes(idx);
                        return (
                          <button
                            key={lbl}
                            type="button"
                            onClick={() =>
                              setNewAlarmDays((prev) =>
                                prev.includes(idx) ? prev.filter((d) => d !== idx) : [...prev, idx].sort(),
                              )
                            }
                            className={`px-2 py-1 rounded-lg border text-[11px] ${
                              active ? 'border-sky-400 text-sky-300 bg-sky-500/10' : 'border-slate-800 text-slate-400'
                            }`}
                          >
                            {lbl}
                          </button>
                        );
                      })}
                    </div>
                    <button
                      type="submit"
                      className="px-3.5 py-2 rounded-xl font-semibold text-slate-950"
                      style={{ backgroundColor: palette.accent }}
                    >
                      Save Schedule
                    </button>
                  </div>
                </form>

                <div className="space-y-2">
                  {alarms.map((al) => (
                    <div
                      key={al.id}
                      className="flex items-center justify-between gap-2 px-3 py-2.5 rounded-xl border border-slate-800 text-xs"
                    >
                      <div className="min-w-0">
                        <div className="font-medium text-white">
                          <span className="font-mono-tabular text-sky-300 mr-2">{al.timeLabel}</span>
                          {al.label}
                        </div>
                        <div className="text-[11px] text-slate-400 truncate">
                          {al.customVoiceMessage || al.category || 'Daily'} · Snooze {al.snoozeMinutes ?? 5}m
                        </div>
                      </div>
                      <div className="flex items-center gap-2 shrink-0">
                        <input
                          type="checkbox"
                          aria-label={`Toggle alarm ${al.label}`}
                          checked={al.enabled}
                          onChange={(e) => onToggleAlarm(al.id, e.target.checked)}
                          className="accent-sky-400 w-4 h-4"
                        />
                        <button
                          type="button"
                          onClick={() => onDeleteAlarm(al.id)}
                          aria-label={`Delete alarm ${al.label}`}
                          className="text-slate-400 hover:text-rose-400"
                        >
                          <Trash2 className="w-3.5 h-3.5" />
                        </button>
                      </div>
                    </div>
                  ))}
                </div>
              </div>

              <div className="rounded-2xl border border-slate-800 bg-[#0b0e18] p-5 space-y-3">
                <h3 className="text-base font-semibold text-white">
                  Smart Routines, Notes ({notes.length}) & Reminders ({reminders.length})
                </h3>
                <div className="space-y-2">
                  {routines.map((r) => (
                    <div
                      key={r.id}
                      className="flex items-center justify-between px-3 py-2.5 rounded-xl border border-slate-800 text-xs"
                    >
                      <div>
                        <div className="font-medium text-white">{r.name}</div>
                        <div className="text-slate-400 font-mono-tabular">Say &ldquo;Hey Yadu, {r.triggerPhrase}&rdquo;</div>
                      </div>
                      <button
                        type="button"
                        onClick={() => {
                          onRunRoutine(r);
                          onClose();
                        }}
                        className="px-3 py-1.5 rounded-lg font-medium text-slate-950"
                        style={{ backgroundColor: palette.accent }}
                      >
                        Run
                      </button>
                    </div>
                  ))}
                </div>
                {notes.map((n) => (
                  <div
                    key={n.id}
                    className="flex items-center justify-between px-3 py-2 rounded-xl border border-slate-800 text-xs"
                  >
                    <div>
                      <div className="font-medium text-white">{n.title}</div>
                      <div className="text-slate-400">{n.content}</div>
                    </div>
                    <button type="button" onClick={() => onDeleteNoteRequest(n)} className="text-rose-400">
                      Delete
                    </button>
                  </div>
                ))}
                {timers.length > 0 && (
                  <div className="text-xs font-mono-tabular text-sky-400 pt-1">
                    Active Timers: {timers.map((t) => `${t.label} (${t.remainingSeconds}s)`).join(', ')}
                  </div>
                )}
              </div>

              {/* My Favourite Music (Spotify Playlist Integration) */}
              <MyFavouriteMusicCard
                palette={palette}
                activeUserId={settings.activeProfileScopeId || 'default'}
                config={resolveSpotifyConfigForUser(spotifyConfigs, settings.activeProfileScopeId || 'default')}
                playback={spotifyPlayback}
                isOnline={isOnline && !settings.offlineOnlyMode}
                onSavePlaylist={onSaveSpotifyPlaylist}
                onToggleDefault={onToggleSpotifyDefault}
                onConnectSpotify={onConnectSpotify}
                onDisconnectSpotify={onDisconnectSpotify}
                onRemovePlaylist={onRemoveSpotifyPlaylist}
                onPlayFavouritePlaylist={onPlayFavouritePlaylist}
                onPauseOrResume={onPauseOrResumeSpotify}
                onNextTrack={onNextSpotifyTrack}
                onPreviousTrack={onPreviousSpotifyTrack}
                onShufflePlaylist={onShuffleSpotifyPlaylist}
              />
            </div>
          )}

          {section === 'memory' && (
            <div className="space-y-5">
              {/* Personal Yadu Customization (Excel, DOCX, PDF Guide & Local RAG) */}
              <PersonalKnowledgeCard
                palette={palette}
                personalKnowledgeEnabled={settings.personalKnowledgeEnabled !== false}
                activeProfileScopeId={settings.activeProfileScopeId || 'default'}
                documents={knowledgeDocuments}
                records={knowledgeRecords}
                memories={memories}
                userProfile={userProfile}
                memoryEnabled={settings.memoryEnabled}
                onToggleEnabled={(enabled) => onUpdateSettings({ personalKnowledgeEnabled: enabled })}
                onChangeProfileScope={(scopeId) => onUpdateSettings({ activeProfileScopeId: scopeId })}
                onApproveDocumentBatch={onApproveKnowledgeBatch}
                onToggleDocumentEnabled={onToggleKnowledgeDoc}
                onReprocessDocument={onReprocessKnowledgeDoc}
                onDeleteDocument={onDeleteKnowledgeDoc}
                onDeleteRecord={onDeleteKnowledgeRecord}
                onRebuildIndex={onRebuildKnowledgeIndex}
                onClearKnowledgeBase={onClearKnowledgeBase}
              />

              {/* Personal Memory & User Profile */}
              <div className="rounded-2xl border border-slate-800 bg-[#0b0e18] p-5 sm:p-6 space-y-4">
                <div className="flex flex-wrap items-center justify-between gap-2">
                  <div>
                    <h3 className="text-base font-semibold text-white">Personal Memory & User Profile</h3>
                    <p className="text-xs text-slate-400">
                      Local-only profile & 6-category memory (Profile, Conversation, Knowledge, Behaviour, Task, Episodic).
                    </p>
                  </div>
                  <div className="flex flex-wrap gap-2 text-xs">
                    <button
                      type="button"
                      onClick={onInstallOwnerPreset}
                      className="px-3 py-1.5 rounded-xl border border-slate-700 text-slate-200 hover:text-white"
                    >
                      Load Owner Profile (Ankit)
                    </button>
                    <button
                      type="button"
                      onClick={onResetFreshProfile}
                      className="px-3 py-1.5 rounded-xl border border-slate-700 text-slate-400 hover:text-white"
                    >
                      Fresh Profile
                    </button>
                  </div>
                </div>

                <div className="grid grid-cols-1 sm:grid-cols-2 gap-3 text-xs">
                  <div>
                    <label className="block text-slate-400 mb-1">Your Name</label>
                    <input
                      type="text"
                      value={userProfile.name}
                      onChange={(e) => onUpdateProfile({ ...userProfile, name: e.target.value, updatedAt: Date.now() })}
                      placeholder="Enter your name..."
                      className="w-full rounded-xl border border-slate-700 bg-slate-900 px-3 py-2 text-white"
                    />
                  </div>
                  <div>
                    <label className="block text-slate-400 mb-1">Role / Study Focus</label>
                    <input
                      type="text"
                      value={userProfile.role}
                      onChange={(e) => onUpdateProfile({ ...userProfile, role: e.target.value, updatedAt: Date.now() })}
                      placeholder="e.g. CS Engineering Student"
                      className="w-full rounded-xl border border-slate-700 bg-slate-900 px-3 py-2 text-white"
                    />
                  </div>
                  <div>
                    <label className="block text-slate-400 mb-1">Skills (comma separated)</label>
                    <input
                      type="text"
                      value={userProfile.skills.join(', ')}
                      onChange={(e) =>
                        onUpdateProfile({
                          ...userProfile,
                          skills: e.target.value.split(',').map((s) => s.trim()).filter(Boolean),
                          updatedAt: Date.now(),
                        })
                      }
                      placeholder="Python, JS, DSA..."
                      className="w-full rounded-xl border border-slate-700 bg-slate-900 px-3 py-2 text-white"
                    />
                  </div>
                  <div>
                    <label className="block text-slate-400 mb-1">Projects (comma separated)</label>
                    <input
                      type="text"
                      value={userProfile.projects.join(', ')}
                      onChange={(e) =>
                        onUpdateProfile({
                          ...userProfile,
                          projects: e.target.value.split(',').map((s) => s.trim()).filter(Boolean),
                          updatedAt: Date.now(),
                        })
                      }
                      placeholder="Spark KHOJ, Health Heaven..."
                      className="w-full rounded-xl border border-slate-700 bg-slate-900 px-3 py-2 text-white"
                    />
                  </div>
                </div>

                {pendingMemories.length > 0 && (
                  <div className="space-y-2 border-t border-slate-800 pt-3">
                    <div className="text-xs font-semibold text-amber-300">
                      Pending Memory Suggestions ({pendingMemories.length})
                    </div>
                    {pendingMemories.map((sug) => (
                      <div
                        key={sug.id}
                        className="flex flex-wrap items-center justify-between gap-2 rounded-xl border border-slate-800 px-3 py-2 text-xs"
                      >
                        <div className="min-w-0 flex-1">
                          <span className="text-sky-300 font-mono-tabular mr-1.5">[{sug.category}]</span>
                          <span className="text-white">{sug.content}</span>
                          <div className="text-[11px] text-slate-400">{sug.reason}</div>
                        </div>
                        <div className="flex items-center gap-1.5">
                          <button
                            type="button"
                            onClick={() => onApprovePendingMemory(sug.id)}
                            className="inline-flex items-center gap-1 px-2.5 py-1 rounded-lg bg-emerald-500/20 text-emerald-300"
                          >
                            <Check className="w-3 h-3" />
                            Approve
                          </button>
                          <button
                            type="button"
                            onClick={() => onRejectPendingMemory(sug.id)}
                            className="px-2.5 py-1 rounded-lg border border-rose-500/30 text-rose-400"
                          >
                            Reject
                          </button>
                        </div>
                      </div>
                    ))}
                  </div>
                )}

                <div className="space-y-2 border-t border-slate-800 pt-3">
                  <div className="flex flex-wrap items-center justify-between gap-2 text-xs">
                    <div className="flex flex-wrap gap-1">
                      {(['all', 'profile', 'knowledge', 'behavior', 'task', 'episodic', 'conversation'] as const).map(
                        (cat) => (
                          <button
                            key={cat}
                            type="button"
                            onClick={() => setMemoryCatFilter(cat)}
                            className={`px-2.5 py-1 rounded-lg border capitalize ${
                              memoryCatFilter === cat ? 'border-sky-400 text-sky-300' : 'border-slate-800 text-slate-400'
                            }`}
                          >
                            {cat}
                          </button>
                        ),
                      )}
                    </div>
                    <input
                      type="text"
                      value={memorySearch}
                      onChange={(e) => setMemorySearch(e.target.value)}
                      placeholder="Filter memories..."
                      className="rounded-xl border border-slate-800 bg-slate-900 px-3 py-1.5 text-xs text-white"
                    />
                  </div>
                  <div className="max-h-[200px] overflow-y-auto space-y-1.5">
                    {filteredMemories.length === 0 ? (
                      <p className="text-xs text-slate-500 py-3 text-center">No saved memories in this category.</p>
                    ) : (
                      filteredMemories.map((m) => (
                        <div
                          key={m.id}
                          className="flex items-start justify-between gap-2 rounded-xl border border-slate-800 px-3 py-2 text-xs"
                        >
                          <div>
                            <span className="font-mono-tabular text-sky-400 mr-1.5">[{m.category}]</span>
                            <span className="text-slate-200">{m.content}</span>
                          </div>
                          <button
                            type="button"
                            onClick={() => onDeleteMemory(m.id)}
                            aria-label={`Delete memory ${m.id}`}
                            className="text-slate-500 hover:text-rose-400"
                          >
                            <Trash2 className="w-3.5 h-3.5" />
                          </button>
                        </div>
                      ))
                    )}
                  </div>
                </div>
              </div>

              <div className="rounded-2xl border border-slate-800 bg-[#0b0e18] p-5 sm:p-6 space-y-4">
                <div className="flex flex-wrap items-center justify-between gap-3">
                  <h3 className="text-base font-semibold text-white flex items-center gap-2">
                    <ShieldCheck className="w-4 h-4 text-emerald-400" />
                    Conversation History & Backup ({history.length})
                  </h3>
                  <div className="flex items-center gap-3 text-xs">
                    <label className="flex items-center gap-2 text-slate-300 cursor-pointer">
                      <input
                        type="checkbox"
                        checked={settings.memoryEnabled}
                        onChange={(e) => onUpdateSettings({ memoryEnabled: e.target.checked })}
                        className="accent-sky-400"
                      />
                      Memory Active
                    </label>
                    {history.length > 0 && (
                      <button type="button" onClick={onClearHistory} className="text-rose-400">
                        Clear History
                      </button>
                    )}
                  </div>
                </div>

                <div className="relative">
                  <Search className="w-3.5 h-3.5 text-slate-400 absolute left-3 top-1/2 -translate-y-1/2" />
                  <input
                    type="text"
                    value={historySearch}
                    onChange={(e) => setHistorySearch(e.target.value)}
                    placeholder="Search conversation history..."
                    className="w-full rounded-xl border border-slate-800 bg-slate-900 pl-9 pr-3 py-2 text-xs text-white"
                  />
                </div>

                <div className="max-h-[220px] overflow-y-auto space-y-2">
                  {filteredHistory.length === 0 ? (
                    <p className="text-xs text-slate-500 py-4 text-center">No saved conversations.</p>
                  ) : (
                    filteredHistory.map((turn) => (
                      <div
                        key={turn.id}
                        className="flex items-start justify-between gap-2 rounded-xl border border-slate-800 px-3.5 py-2.5 text-xs"
                      >
                        <div>
                          <div className="font-mono-tabular text-slate-400 mb-0.5">
                            {turn.role === 'user' ? userProfile.name || 'You' : settings.assistantName} ·{' '}
                            {new Date(turn.timestamp).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' })}
                          </div>
                          <p className="text-slate-200">{turn.text}</p>
                        </div>
                        <button
                          type="button"
                          onClick={() => onDeleteTurn(turn.id)}
                          aria-label={`Delete message ${turn.id}`}
                          className="text-slate-500 hover:text-rose-400"
                        >
                          <X className="w-3.5 h-3.5" />
                        </button>
                      </div>
                    ))
                  )}
                </div>

                <div className="border-t border-slate-800 pt-4 flex flex-wrap gap-2">
                  <button
                    type="button"
                    onClick={onExportBackup}
                    className="inline-flex items-center gap-1.5 px-3 py-2 rounded-xl text-xs border border-slate-700 text-slate-200"
                  >
                    <Download className="w-3.5 h-3.5" />
                    Export Backup (.json)
                  </button>
                  <label className="inline-flex items-center gap-1.5 px-3 py-2 rounded-xl text-xs border border-slate-700 text-slate-200 cursor-pointer">
                    <Upload className="w-3.5 h-3.5" />
                    Import Backup
                    <input
                      type="file"
                      accept=".json"
                      className="hidden"
                      onChange={(e) => {
                        const f = e.target.files?.[0];
                        if (!f) return;
                        const r = new FileReader();
                        r.onload = () => {
                          if (typeof r.result === 'string') onImportBackup(r.result);
                        };
                        r.readAsText(f);
                      }}
                    />
                  </label>
                  <button
                    type="button"
                    onClick={onClearAllData}
                    className="inline-flex items-center gap-1.5 px-3 py-2 rounded-xl text-xs border border-rose-500/40 text-rose-400"
                  >
                    <Trash2 className="w-3.5 h-3.5" />
                    Clear All Local Data
                  </button>
                </div>
              </div>
            </div>
          )}

          {section === 'android' && (
            <div className="space-y-4">
              <div className="rounded-2xl border border-slate-800 bg-[#0b0e18] p-5 flex flex-col sm:flex-row sm:items-center justify-between gap-4">
                <div>
                  <h3 className="text-base font-semibold text-white">
                    Native Android Kotlin Project (YADU AI)
                  </h3>
                  <p className="text-xs text-slate-400 mt-1">
                    Updated `android-yadu/` codebase. Download the ZIP and commit to `ankitdevlopersource/Yadu-personal-AI-assistant` to build a fresh APK/AAB via GitHub Actions.
                  </p>
                </div>
                <a
                  href="/api/android-bundle.zip"
                  download="yadu-android-source.zip"
                  className="inline-flex items-center gap-2 px-4 py-2.5 rounded-xl text-xs font-semibold text-slate-950 whitespace-nowrap shrink-0 min-h-[40px]"
                  style={{ backgroundColor: palette.accent }}
                >
                  <Download className="w-4 h-4" />
                  <span>Download Android Project (.zip)</span>
                </a>
              </div>

              {androidFiles.length > 0 ? (
                <div className="grid grid-cols-1 lg:grid-cols-12 gap-4">
                  <div className="lg:col-span-4 rounded-2xl border border-slate-800 bg-[#0b0e18] p-3 max-h-[380px] overflow-y-auto space-y-1">
                    {androidFiles.map((f) => (
                      <button
                        key={f.path}
                        type="button"
                        onClick={() => setSelectedAndroidPath(f.path)}
                        className={`w-full text-left px-2.5 py-1.5 rounded-lg text-[11px] font-mono-tabular flex items-center gap-1.5 ${
                          selectedAndroidPath === f.path
                            ? 'bg-sky-500/15 text-sky-300'
                            : 'text-slate-300 hover:bg-slate-900'
                        }`}
                      >
                        <FileCode2 className="w-3.5 h-3.5 shrink-0" />
                        <span className="truncate">{f.path}</span>
                      </button>
                    ))}
                  </div>
                  <div className="lg:col-span-8 rounded-2xl border border-slate-800 bg-[#03060d] p-4 max-h-[380px] overflow-auto">
                    <pre className="text-xs font-mono-tabular text-slate-200 whitespace-pre">{androidCode}</pre>
                  </div>
                </div>
              ) : (
                <div className="rounded-2xl border border-slate-800 bg-[#0b0e18] p-5 text-xs text-slate-400">
                  Android Kotlin source modules are maintained in the repository (`android-yadu/`) for Gradle & GitHub Actions APK builds.
                </div>
              )}
            </div>
          )}

          {/* Very Last Settings Card: Developer Information */}
          <div className="rounded-2xl border border-slate-800 bg-[#0b0e18] p-5 space-y-1.5">
            <div className="text-[11px] font-semibold uppercase tracking-wider text-slate-400">
              Developer Information
            </div>
            <div className="text-sm font-semibold text-white">Ankit Yadav</div>
            <div className="text-xs" style={{ color: palette.accent }}>
              Founder & Lead Developer · YADU AI (Yadu)
            </div>
            <div className="text-xs text-slate-400">
              Personal AI Voice Assistant · Local-First AI · Open-Weight Models · Android
            </div>
          </div>
        </div>
      </div>
    </div>
  );
};
