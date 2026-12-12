import React, { useEffect, useState } from 'react';
import {
  Bluetooth,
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
  Wifi,
  WifiOff,
  X,
} from 'lucide-react';
import { THEME_PALETTES } from '../engine/defaults';
import type {
  AlarmItem,
  AssistantLanguage,
  AssistantPersonality,
  AutomationRoutine,
  ContactItem,
  ConversationTurn,
  DeviceState,
  NoteItem,
  OfflineModelId,
  OfflineModelOption,
  ReminderItem,
  ResponseLength,
  TaskItem,
  ThemeId,
  ThemePalette,
  TimerItem,
  YaduSettings,
} from '../engine/types';

export type SettingsSection = 'permissions' | 'voice' | 'themes' | 'phone' | 'memory' | 'android';

interface AndroidFileEntry {
  path: string;
  size: number;
}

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
  onUpdateSettings: (patch: Partial<YaduSettings>) => void;
  onToggleDevice: (key: 'flashlight' | 'wifi' | 'bluetooth' | 'dnd' | 'simAvailable' | 'whatsappInstalled') => void;
  onChangeVolume: (vol: number) => void;
  onAddContact: (name: string, phone: string) => void;
  onDeleteContact: (id: string) => void;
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
  history,
  onUpdateSettings,
  onToggleDevice,
  onChangeVolume,
  onAddContact,
  onDeleteContact,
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
  const [newContactName, setNewContactName] = useState('');
  const [newContactPhone, setNewContactPhone] = useState('');
  const [androidFiles, setAndroidFiles] = useState<AndroidFileEntry[]>([]);
  const [selectedAndroidPath, setSelectedAndroidPath] = useState('');
  const [androidCode, setAndroidCode] = useState('');
  const [browserMicState, setBrowserMicState] = useState<'checking' | 'granted' | 'prompt' | 'denied' | 'unsupported'>('checking');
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

  return (
    <div
      role="dialog"
      aria-modal="true"
      aria-label="YADU Settings"
      className="fixed inset-0 z-50 bg-[#040509] flex flex-col"
    >
      {/* Top Settings Header */}
      <div className="border-b border-slate-800 px-4 sm:px-6 h-16 flex items-center justify-between gap-4 shrink-0">
        <div className="flex items-center gap-3">
          <h2 className="font-display text-lg font-semibold text-white">Settings</h2>
          <span className="text-xs font-mono-tabular text-slate-400">
            {isOnline ? 'Online Mode' : 'Offline Mode'}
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

      {/* Settings Navigation Tabs */}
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

              {/* Quick Permission Presets */}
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

              {/* Browser Microphone Hardware Access */}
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

              {/* Individual Customizable Permission Switches */}
              <div className="space-y-3 border-t border-slate-800/80 pt-5">
                <h4 className="text-xs font-medium text-slate-400">
                  Individual App & Device Permissions
                </h4>
                <div className="grid grid-cols-1 sm:grid-cols-2 gap-3 text-xs">
                  {(
                    [
                      {
                        key: 'microphone',
                        label: 'Microphone Voice Input',
                        desc: 'Listen to spoken commands via mic',
                      },
                      {
                        key: 'autoFollowUp',
                        label: 'Hands-Free Follow-Up',
                        desc: 'Auto-listen for next command after reply',
                      },
                      {
                        key: 'appLaunch',
                        label: 'Open Apps & Websites',
                        desc: 'Launch YouTube, Google, Gmail & Maps',
                      },
                      {
                        key: 'onlineAccess',
                        label: 'Online Search & Weather',
                        desc: 'Allow Google/YouTube searches & weather',
                      },
                      {
                        key: 'contacts',
                        label: 'Contacts Access',
                        desc: 'Look up saved contacts by voice',
                      },
                      {
                        key: 'phoneCall',
                        label: 'Phone Calling',
                        desc: 'Dial saved numbers after confirmation',
                      },
                      {
                        key: 'whatsapp',
                        label: 'WhatsApp Messaging',
                        desc: 'Open chats & prepare WhatsApp messages',
                      },
                      {
                        key: 'notifications',
                        label: 'Timers & Alert Chimes',
                        desc: 'Play completion tones & reminders',
                      },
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
                <h4 className="text-xs font-medium text-slate-400">
                  Device Environment Conditions
                </h4>
                <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
                  <button
                    type="button"
                    onClick={() => onToggleDevice('simAvailable')}
                    className="flex items-center justify-between px-4 py-3 rounded-xl border border-slate-800 bg-[#0b0e18] text-slate-200 min-h-[44px]"
                  >
                    <span>SIM / Cellular Network</span>
                    <span className="font-mono-tabular text-sky-400">
                      {device.simAvailable ? 'Active' : 'Missing'}
                    </span>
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
            </div>
          )}

          {section === 'voice' && (
            <div className="rounded-2xl border border-slate-800 bg-[#0b0e18] p-5 sm:p-6 space-y-4">
              <h3 className="text-base font-semibold text-white">Voice, Language & Wake-Word</h3>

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
                    Wake Word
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
                    Personality
                  </label>
                  <select
                    id="s-pers"
                    value={settings.personality}
                    onChange={(e) => onUpdateSettings({ personality: e.target.value as AssistantPersonality })}
                    className="w-full rounded-xl border border-slate-700 bg-slate-900 px-3 py-2 text-xs text-white"
                  >
                    <option value="respectful">Respectful (Sir)</option>
                    <option value="friendly">Friendly</option>
                    <option value="concise">Concise</option>
                  </select>
                </div>
                <div>
                  <label htmlFor="s-len" className="block text-xs text-slate-400 mb-1">
                    Response Length
                  </label>
                  <select
                    id="s-len"
                    value={settings.responseLength}
                    onChange={(e) => onUpdateSettings({ responseLength: e.target.value as ResponseLength })}
                    className="w-full rounded-xl border border-slate-700 bg-slate-900 px-3 py-2 text-xs text-white"
                  >
                    <option value="brief">Brief</option>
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
                    <option
                      key={`${v.voiceURI || v.name}::${v.lang}::${idx}`}
                      value={v.voiceURI || v.name}
                    >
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
              <h3 className="text-base font-semibold text-white">Orb Themes, Animation & Offline Models</h3>
              <div className="grid grid-cols-2 sm:grid-cols-3 gap-2.5">
                {(Object.values(THEME_PALETTES) as ThemePalette[]).map((t) => (
                  <button
                    key={t.id}
                    type="button"
                    onClick={() => onUpdateSettings({ themeId: t.id })}
                    className={`flex items-center gap-2.5 px-3 py-2.5 rounded-xl border text-xs ${
                      settings.themeId === t.id
                        ? 'border-sky-400 bg-sky-500/10 text-white'
                        : 'border-slate-800 text-slate-300'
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
                <h4 className="text-xs font-medium text-slate-400">
                  Local On-Device Models (Zero API Keys)
                </h4>
                {models.map((m) => (
                  <div
                    key={m.id}
                    className="rounded-xl border border-slate-800 p-3 flex flex-col sm:flex-row sm:items-center justify-between gap-2"
                  >
                    <div>
                      <div className="text-xs font-semibold text-white">{m.name}</div>
                      <div className="text-[11px] font-mono-tabular text-slate-400">
                        {m.sizeLabel} · Min RAM {m.ramRequiredMb} MB
                      </div>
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
                ))}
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

              <div className="rounded-2xl border border-slate-800 bg-[#0b0e18] p-5 space-y-3">
                <h3 className="text-base font-semibold text-white">Local Contacts (Calling & WhatsApp)</h3>
                <form
                  onSubmit={(e) => {
                    e.preventDefault();
                    if (!newContactName.trim() || !newContactPhone.trim()) return;
                    onAddContact(newContactName.trim(), newContactPhone.trim());
                    setNewContactName('');
                    setNewContactPhone('');
                  }}
                  className="flex flex-wrap gap-2"
                >
                  <input
                    type="text"
                    value={newContactName}
                    onChange={(e) => setNewContactName(e.target.value)}
                    placeholder="Contact name..."
                    className="flex-1 min-w-[140px] rounded-xl border border-slate-700 bg-slate-900 px-3 py-2 text-xs text-white"
                  />
                  <input
                    type="text"
                    value={newContactPhone}
                    onChange={(e) => setNewContactPhone(e.target.value)}
                    placeholder="+91 98765..."
                    className="flex-1 min-w-[140px] rounded-xl border border-slate-700 bg-slate-900 px-3 py-2 text-xs font-mono-tabular text-white"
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
                  {contacts.map((c) => (
                    <div
                      key={c.id}
                      className="flex items-center justify-between px-3 py-2 rounded-xl border border-slate-800 text-xs"
                    >
                      <div>
                        <div className="font-medium text-white">{c.name}</div>
                        <div className="font-mono-tabular text-slate-400">{c.phone}</div>
                      </div>
                      <button
                        type="button"
                        onClick={() => onDeleteContact(c.id)}
                        aria-label={`Delete contact ${c.name}`}
                        className="text-slate-400 hover:text-rose-400"
                      >
                        <Trash2 className="w-3.5 h-3.5" />
                      </button>
                    </div>
                  ))}
                </div>
              </div>

              <div className="rounded-2xl border border-slate-800 bg-[#0b0e18] p-5 space-y-3">
                <h3 className="text-base font-semibold text-white">
                  Custom Commands, Notes ({notes.length}) & Reminders ({reminders.length})
                </h3>
                <div className="space-y-2">
                  {routines.map((r) => (
                    <div
                      key={r.id}
                      className="flex items-center justify-between px-3 py-2.5 rounded-xl border border-slate-800 text-xs"
                    >
                      <div>
                        <div className="font-medium text-white">{r.name}</div>
                        <div className="text-slate-400 font-mono-tabular">Say &ldquo;Yadu, {r.triggerPhrase}&rdquo;</div>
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
                    <button
                      type="button"
                      onClick={() => onDeleteNoteRequest(n)}
                      className="text-rose-400"
                    >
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
            </div>
          )}

          {section === 'memory' && (
            <div className="rounded-2xl border border-slate-800 bg-[#0b0e18] p-5 sm:p-6 space-y-4">
              <div className="flex flex-wrap items-center justify-between gap-3">
                <h3 className="text-base font-semibold text-white flex items-center gap-2">
                  <ShieldCheck className="w-4 h-4 text-emerald-400" />
                  Conversation History & Local Memory ({history.length})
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

              <div className="max-h-[260px] overflow-y-auto space-y-2">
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
                          {turn.role === 'user' ? 'Sir' : settings.assistantName} ·{' '}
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
          )}

          {section === 'android' && (
            <div className="space-y-4">
              <div className="rounded-2xl border border-slate-800 bg-[#0b0e18] p-5 flex flex-col sm:flex-row sm:items-center justify-between gap-4">
                <div>
                  <h3 className="text-base font-semibold text-white">
                    Native Android Kotlin Project (Siri UI + Voice Fixes)
                  </h3>
                  <p className="text-xs text-slate-400 mt-1">
                    Updated `android-yadu/` codebase. Download the ZIP and commit to `ankitdevlopersource/Yadu-personal-AI-assistant` to build a fresh APK via GitHub Actions.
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
                    <pre className="text-xs font-mono-tabular text-slate-200 whitespace-pre">
                      {androidCode}
                    </pre>
                  </div>
                </div>
              ) : (
                <div className="rounded-2xl border border-slate-800 bg-[#0b0e18] p-5 text-xs text-slate-400">
                  Android Kotlin source modules are maintained in the repository (`android-yadu/`) for Gradle & GitHub Actions APK builds.
                </div>
              )}
            </div>
          )}
        </div>
      </div>
    </div>
  );
};
