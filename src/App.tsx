import React, { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { Check, Mic, MicOff, Send, Settings, X } from 'lucide-react';
import {
  DEFAULT_ALARMS,
  DEFAULT_CONTACTS,
  DEFAULT_DEVICE_STATE,
  DEFAULT_NOTES,
  DEFAULT_ROUTINES,
  DEFAULT_SETTINGS,
  DEFAULT_TASKS,
  OFFLINE_MODELS,
  STORAGE_KEY,
  resolveThemePalette,
} from './engine/defaults';
import {
  createSpeechListener,
  playActivationChime,
  playTimerAlert,
  speakLocally,
  type SpeechRecognitionHandle,
} from './engine/audioAndVoice';
import { processYaduCommand, stripWakeWord } from './engine/yaduBrain';
import type {
  AlarmItem,
  AssistantCoreState,
  AutomationRoutine,
  BrainSideEffect,
  ContactItem,
  ConversationTurn,
  DeviceState,
  NoteItem,
  OfflineModelId,
  OfflineModelOption,
  PendingConversationFlow,
  ReminderItem,
  TaskItem,
  TimerItem,
  YaduSettings,
} from './engine/types';
import { YaduCoreCanvas } from './components/YaduCoreCanvas';
import { SettingsModal } from './components/SettingsModal';

interface PersistedSnapshot {
  settings: YaduSettings;
  contacts: ContactItem[];
  notes: NoteItem[];
  tasks: TaskItem[];
  reminders: ReminderItem[];
  alarms: AlarmItem[];
  routines: AutomationRoutine[];
  history: ConversationTurn[];
  downloadedModelIds: OfflineModelId[];
}

function loadPersistedState(): Partial<PersistedSnapshot> {
  if (typeof window === 'undefined') return {};
  try {
    const raw = window.localStorage.getItem(STORAGE_KEY);
    if (!raw) return {};
    return JSON.parse(raw) as Partial<PersistedSnapshot>;
  } catch {
    return {};
  }
}

export default function App() {
  const saved = useMemo(() => loadPersistedState(), []);

  const [settingsOpen, setSettingsOpen] = useState(false);
  const [coreState, setCoreState] = useState<AssistantCoreState>('sleeping');
  const [isOnline, setIsOnline] = useState<boolean>(() =>
    typeof navigator !== 'undefined' ? navigator.onLine : false,
  );
  const [settings, setSettings] = useState<YaduSettings>(() => ({
    ...DEFAULT_SETTINGS,
    ...(saved.settings || {}),
    permissions: {
      ...DEFAULT_SETTINGS.permissions,
      ...(saved.settings?.permissions || {}),
    },
  }));
  const [device, setDevice] = useState<DeviceState>(DEFAULT_DEVICE_STATE);
  const [contacts, setContacts] = useState<ContactItem[]>(() => saved.contacts || DEFAULT_CONTACTS);
  const [notes, setNotes] = useState<NoteItem[]>(() => saved.notes || DEFAULT_NOTES);
  const [tasks, setTasks] = useState<TaskItem[]>(() => saved.tasks || DEFAULT_TASKS);
  const [reminders, setReminders] = useState<ReminderItem[]>(() => saved.reminders || []);
  const [timers, setTimers] = useState<TimerItem[]>([]);
  const [alarms, setAlarms] = useState<AlarmItem[]>(() => saved.alarms || DEFAULT_ALARMS);
  const [routines, setRoutines] = useState<AutomationRoutine[]>(() => saved.routines || DEFAULT_ROUTINES);
  const [history, setHistory] = useState<ConversationTurn[]>(() => saved.history || []);
  const [models, setModels] = useState<OfflineModelOption[]>(() => {
    const ids = new Set<OfflineModelId>(saved.downloadedModelIds || ['yadu-rule-core']);
    return OFFLINE_MODELS.map((m) => ({ ...m, downloaded: ids.has(m.id) }));
  });

  const [pendingFlow, setPendingFlow] = useState<PendingConversationFlow | null>(null);
  const [commandInput, setCommandInput] = useState('');
  const [liveTranscript, setLiveTranscript] = useState('');
  const [latestResponse, setLatestResponse] = useState('Say "Yadu" or speak a command, Sir.');
  const [actionBadge, setActionBadge] = useState('');
  const [isMicActive, setIsMicActive] = useState(false);
  const [audioLevel, setAudioLevel] = useState(0.2);
  const [deleteNoteTarget, setDeleteNoteTarget] = useState<NoteItem | null>(null);
  const [confirmClearAll, setConfirmClearAll] = useState(false);

  const speechHandleRef = useRef<SpeechRecognitionHandle | null>(null);
  const palette = useMemo(() => resolveThemePalette(settings), [settings]);

  // Persist local state cleanly
  useEffect(() => {
    try {
      const payload: PersistedSnapshot = {
        settings,
        contacts,
        notes,
        tasks,
        reminders,
        alarms,
        routines,
        history: settings.memoryEnabled ? history : [],
        downloadedModelIds: models.filter((m) => m.downloaded).map((m) => m.id),
      };
      window.localStorage.setItem(STORAGE_KEY, JSON.stringify(payload));
    } catch {}
  }, [settings, contacts, notes, tasks, reminders, alarms, routines, history, models]);

  useEffect(() => {
    const onOnline = () => setIsOnline(true);
    const onOffline = () => setIsOnline(false);
    window.addEventListener('online', onOnline);
    window.addEventListener('offline', onOffline);

    const nav = navigator as unknown as {
      getBattery?: () => Promise<{ level: number; charging: boolean }>;
    };
    nav.getBattery?.().then((b) => {
      setDevice((prev) => ({
        ...prev,
        batteryLevel: Math.round(b.level * 100),
        batteryCharging: b.charging,
      }));
    }).catch(() => {});

    return () => {
      window.removeEventListener('online', onOnline);
      window.removeEventListener('offline', onOffline);
    };
  }, []);

  // Live timer countdown
  useEffect(() => {
    const id = window.setInterval(() => {
      setTimers((prev) =>
        prev.map((t) => {
          if (!t.running || t.remainingSeconds <= 0) return t;
          const next = t.remainingSeconds - 1;
          if (next === 0) {
            if (settings.soundEffects) playTimerAlert();
            setLatestResponse(`Timer "${t.label}" completed, Sir.`);
            return { ...t, remainingSeconds: 0, running: false };
          }
          return { ...t, remainingSeconds: next };
        }),
      );
    }, 1000);
    return () => window.clearInterval(id);
  }, [settings.soundEffects]);

  useEffect(() => {
    if (coreState !== 'listening' && coreState !== 'speaking') {
      setAudioLevel(0.15);
      return;
    }
    const id = window.setInterval(() => {
      setAudioLevel(0.35 + Math.random() * 0.6);
    }, 120);
    return () => window.clearInterval(id);
  }, [coreState]);

  const executeRoutineActions = useCallback((routine: AutomationRoutine) => {
    routine.actions.forEach((act) => {
      if (act.type === 'set_dnd') {
        setDevice((prev) => ({ ...prev, dnd: act.value !== 'false' }));
      } else if (act.type === 'open_app') {
        setDevice((prev) => ({ ...prev, lastOpenedApp: act.value }));
      } else if (act.type === 'start_timer') {
        const secs = Math.max(10, parseInt(act.value, 10) || 1500);
        setTimers((prev) => [
          {
            id: `timer-${Date.now()}-${Math.random().toString(36).slice(2, 6)}`,
            label: `${routine.name} Timer`,
            totalSeconds: secs,
            remainingSeconds: secs,
            running: true,
            createdAt: Date.now(),
          },
          ...prev,
        ]);
      } else if (act.type === 'set_bedtime') {
        setDevice((prev) => ({ ...prev, bedtimeMode: act.value !== 'false', dnd: true }));
      }
    });
  }, []);

  const speakResponse = useCallback(
    (text: string, lang: 'en' | 'hi', afterEndState: AssistantCoreState = 'sleeping') => {
      speakLocally(text, {
        voiceName: settings.voiceName,
        rate: settings.speechRate,
        pitch: settings.speechPitch,
        lang,
        onStart: () => setCoreState('speaking'),
        onEnd: () => setCoreState(isMicActive ? 'listening' : afterEndState),
      });
    },
    [settings.voiceName, settings.speechRate, settings.speechPitch, isMicActive],
  );

  const handleSideEffects = useCallback(
    async (effects: BrainSideEffect[], lang: 'en' | 'hi') => {
      for (const effect of effects) {
        switch (effect.type) {
          case 'wake_only':
            if (settings.activationSound) playActivationChime();
            break;
          case 'open_app':
            setDevice((prev) => ({ ...prev, lastOpenedApp: effect.appName }));
            setActionBadge(`Opened ${effect.appName}`);
            break;
          case 'place_call':
            setActionBadge(`Dialing ${effect.contactName} (${effect.phone})`);
            break;
          case 'open_whatsapp_chat':
            setActionBadge(
              effect.message
                ? `WhatsApp prepared for ${effect.contact.name}`
                : `Opened WhatsApp chat: ${effect.contact.name}`,
            );
            break;
          case 'toggle_flashlight':
            setDevice((prev) => ({ ...prev, flashlight: effect.value }));
            setActionBadge(`Flashlight ${effect.value ? 'ON' : 'OFF'}`);
            break;
          case 'toggle_dnd':
            setDevice((prev) => ({ ...prev, dnd: effect.value }));
            break;
          case 'adjust_volume':
            setDevice((prev) => ({
              ...prev,
              volume: Math.max(0, Math.min(100, prev.volume + effect.delta)),
            }));
            break;
          case 'start_timer':
            setTimers((prev) => [
              {
                id: `timer-${Date.now()}`,
                label: effect.label,
                totalSeconds: effect.seconds,
                remainingSeconds: effect.seconds,
                running: true,
                createdAt: Date.now(),
              },
              ...prev,
            ]);
            setActionBadge(`Timer: ${effect.label}`);
            break;
          case 'stop_timers':
            setTimers((prev) => prev.map((t) => ({ ...t, running: false })));
            break;
          case 'add_alarm':
            setAlarms((prev) => [
              { id: `alarm-${Date.now()}`, timeLabel: effect.timeLabel, label: effect.label, enabled: true },
              ...prev,
            ]);
            break;
          case 'add_note':
            setNotes((prev) => [
              {
                id: `note-${Date.now()}`,
                title: effect.title,
                content: effect.content,
                createdAt: Date.now(),
                updatedAt: Date.now(),
              },
              ...prev,
            ]);
            break;
          case 'add_reminder':
            setReminders((prev) => [
              {
                id: `rem-${Date.now()}`,
                title: effect.title,
                dueLabel: effect.dueLabel,
                completed: false,
                createdAt: Date.now(),
              },
              ...prev,
            ]);
            break;
          case 'run_routine': {
            const target = routines.find((r) => r.id === effect.routineId);
            if (target) executeRoutineActions(target);
            break;
          }
          case 'online_action': {
            if (effect.request.type === 'weather') {
              try {
                const resp = await fetch(`/api/online/weather?city=${encodeURIComponent(effect.request.query)}`);
                if (resp.ok) {
                  const wx = (await resp.json()) as {
                    city: string;
                    country: string;
                    temperatureC: number;
                    humidity: number;
                  };
                  const msg = `Weather in ${wx.city}: ${wx.temperatureC}°C, humidity ${wx.humidity}%, Sir.`;
                  setLatestResponse(msg);
                  speakResponse(msg, lang);
                }
              } catch {}
            }
            break;
          }
        }
      }
    },
    [settings.activationSound, routines, executeRoutineActions, speakResponse],
  );

  const handleSubmitCommand = useCallback(
    (rawText: string) => {
      const cleaned = rawText.trim();
      if (!cleaned) return;

      setLiveTranscript(cleaned);
      setCoreState('processing');
      setActionBadge('');

      const { matchedWakeWord } = stripWakeWord(cleaned, settings.wakeWord);
      if (matchedWakeWord && settings.activationSound) {
        playActivationChime();
      }

      const result = processYaduCommand(cleaned, {
        settings,
        device,
        isOnline,
        contacts,
        notes,
        tasks,
        reminders,
        timers,
        routines,
        history,
        pendingFlow,
      });

      window.setTimeout(() => {
        setLatestResponse(result.replyText);
        setPendingFlow(result.nextPendingFlow);
        if (result.actionSummary) setActionBadge(result.actionSummary);

        if (settings.memoryEnabled) {
          const nowTs = Date.now();
          const modeLabel = isOnline ? 'online' : 'offline';
          setHistory((prev) => [
            ...prev,
            { id: `u-${nowTs}`, role: 'user', text: cleaned, timestamp: nowTs, mode: modeLabel },
            {
              id: `a-${nowTs + 1}`,
              role: 'assistant',
              text: result.replyText,
              timestamp: nowTs + 1,
              intent: result.intent,
              mode: modeLabel,
              actionSummary: result.actionSummary,
            },
          ]);
        }

        handleSideEffects(result.sideEffects, result.language);
        speakResponse(
          result.speechText,
          result.language,
          result.intent === 'wake_word' || result.nextPendingFlow ? 'listening' : 'sleeping',
        );
      }, 200);
    },
    [
      settings,
      device,
      isOnline,
      contacts,
      notes,
      tasks,
      reminders,
      timers,
      routines,
      history,
      pendingFlow,
      handleSideEffects,
      speakResponse,
    ],
  );

  const handleToggleMic = useCallback(() => {
    if (!settings.permissions.microphone) {
      setLatestResponse('Microphone permission is disabled in Settings, Sir.');
      return;
    }

    if (isMicActive) {
      speechHandleRef.current?.stop();
      setIsMicActive(false);
      setCoreState('sleeping');
      return;
    }

    if (settings.activationSound) playActivationChime();
    setCoreState('listening');
    setIsMicActive(true);

    const listener = createSpeechListener({
      continuous: settings.wakeWordEnabled,
      onInterim: (interim) => setLiveTranscript(interim),
      onFinal: (finalPhrase) => {
        setLiveTranscript(finalPhrase);
        const { matchedWakeWord } = stripWakeWord(finalPhrase, settings.wakeWord);
        if (!settings.wakeWordEnabled || matchedWakeWord || coreState === 'listening') {
          handleSubmitCommand(finalPhrase);
        }
      },
      onError: () => {
        setIsMicActive(false);
        setCoreState('sleeping');
      },
      onEnd: () => {
        setIsMicActive(false);
        setCoreState((prev) => (prev === 'listening' ? 'sleeping' : prev));
      },
    });

    speechHandleRef.current = listener;
    if (listener.supported) {
      listener.start();
    }
  }, [
    settings.permissions.microphone,
    settings.activationSound,
    settings.wakeWordEnabled,
    settings.wakeWord,
    isMicActive,
    coreState,
    handleSubmitCommand,
  ]);

  const handleFormSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    if (!commandInput.trim()) return;
    handleSubmitCommand(commandInput.trim());
    setCommandInput('');
  };

  const handleExportBackup = () => {
    const data: PersistedSnapshot = {
      settings,
      contacts,
      notes,
      tasks,
      reminders,
      alarms,
      routines,
      history,
      downloadedModelIds: models.filter((m) => m.downloaded).map((m) => m.id),
    };
    const blob = new Blob([JSON.stringify(data, null, 2)], { type: 'application/json' });
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = `yadu-backup-${new Date().toISOString().slice(0, 10)}.json`;
    a.click();
    URL.revokeObjectURL(url);
  };

  const handleImportBackup = (jsonText: string) => {
    try {
      const parsed = JSON.parse(jsonText) as Partial<PersistedSnapshot>;
      if (parsed.settings) setSettings({ ...DEFAULT_SETTINGS, ...parsed.settings });
      if (parsed.contacts) setContacts(parsed.contacts);
      if (parsed.notes) setNotes(parsed.notes);
      if (parsed.tasks) setTasks(parsed.tasks);
      if (parsed.reminders) setReminders(parsed.reminders);
      if (parsed.alarms) setAlarms(parsed.alarms);
      if (parsed.routines) setRoutines(parsed.routines);
      if (parsed.history) setHistory(parsed.history);
      setLatestResponse('Backup restored locally, Sir.');
    } catch {
      setLatestResponse('Invalid backup JSON file.');
    }
  };

  const needsBinaryConfirmation =
    pendingFlow?.type === 'call_confirm' || pendingFlow?.type === 'whatsapp_confirm_send';

  const displayStatusText =
    coreState === 'sleeping' && !isOnline
      ? 'Local Core'
      : coreState.charAt(0).toUpperCase() + coreState.slice(1);

  return (
    <div className="min-h-screen bg-[#02040a] text-slate-100 flex flex-col justify-between">
      {/* Minimal Top Bar: Brand + Quiet Status on Left, Single Settings Button on Right */}
      <header className="px-5 sm:px-8 h-16 flex items-center justify-between">
        <div className="flex items-center gap-3">
          <span
            className="font-display text-lg font-bold tracking-wide"
            style={{ color: palette.accent }}
          >
            {settings.assistantName}
          </span>
          <span className="text-xs font-mono-tabular text-slate-500">
            {displayStatusText} · {isOnline ? 'Online' : 'Offline'}
          </span>
        </div>

        <button
          type="button"
          onClick={() => setSettingsOpen(true)}
          aria-label="Open Settings"
          className="inline-flex items-center gap-1.5 px-3 py-2 rounded-xl border border-slate-800/90 text-xs font-medium text-slate-300 hover:text-white hover:border-slate-700 transition-colors min-h-[40px]"
        >
          <Settings className="w-4 h-4" />
          <span>Settings</span>
        </button>
      </header>

      {/* Center Stage: Full-Screen JARVIS AI Core + Minimal Voice Response */}
      <main className="flex-1 flex flex-col items-center justify-center px-4 py-4">
        <YaduCoreCanvas
          coreState={coreState}
          isOnline={isOnline}
          palette={palette}
          assistantName={settings.assistantName}
          animationSpeed={settings.animationSpeed}
          audioLevel={audioLevel}
          onCoreClick={handleToggleMic}
        />

        <div className="mt-6 max-w-xl w-full text-center space-y-2.5 min-h-[84px]">
          {liveTranscript && (
            <p className="text-xs font-mono-tabular text-slate-400" data-testid="live-transcript">
              &ldquo;{liveTranscript}&rdquo;
            </p>
          )}

          <p
            className="text-base sm:text-lg font-medium text-slate-100 leading-relaxed"
            data-testid="assistant-response"
          >
            {latestResponse}
          </p>

          {actionBadge && (
            <p className="text-xs font-mono-tabular" style={{ color: palette.accent }}>
              {actionBadge}
            </p>
          )}

          {needsBinaryConfirmation && (
            <div className="pt-2 flex items-center justify-center gap-3">
              <button
                type="button"
                onClick={() => handleSubmitCommand('Yes')}
                className="inline-flex items-center gap-1.5 px-4 py-2 rounded-xl text-xs font-semibold text-slate-950 min-h-[40px]"
                style={{ backgroundColor: palette.accent }}
              >
                <Check className="w-3.5 h-3.5" />
                Yes, Confirm
              </button>
              <button
                type="button"
                onClick={() => handleSubmitCommand('No')}
                className="inline-flex items-center gap-1.5 px-4 py-2 rounded-xl text-xs font-medium border border-slate-700 text-slate-300 hover:text-white min-h-[40px]"
              >
                <X className="w-3.5 h-3.5" />
                Cancel
              </button>
            </div>
          )}
        </div>
      </main>

      {/* Clean Minimal Bottom Voice / Command Bar */}
      <footer className="px-4 sm:px-6 pb-6 pt-2">
        <form
          onSubmit={handleFormSubmit}
          className="max-w-xl mx-auto flex items-center gap-2 rounded-2xl border border-slate-800/90 bg-[#080d18]/90 p-2"
        >
          <button
            type="button"
            onClick={handleToggleMic}
            aria-label={isMicActive ? 'Stop listening' : 'Start listening'}
            className="inline-flex items-center justify-center w-11 h-11 rounded-xl text-slate-950 transition-opacity hover:opacity-90 shrink-0"
            style={{ backgroundColor: isMicActive ? '#f43f5e' : palette.accent }}
          >
            {isMicActive ? <MicOff className="w-5 h-5" /> : <Mic className="w-5 h-5" />}
          </button>

          <label htmlFor="yadu-voice-input" className="sr-only">
            Speak or type command for YADU
          </label>
          <input
            id="yadu-voice-input"
            type="text"
            value={commandInput}
            onChange={(e) => setCommandInput(e.target.value)}
            placeholder={`Say "${settings.wakeWord}" or speak a command...`}
            className="flex-1 min-w-0 bg-transparent px-2 py-2 text-sm text-white placeholder:text-slate-500 focus:outline-none"
          />

          <button
            type="submit"
            aria-label="Send command"
            className="inline-flex items-center justify-center w-11 h-11 rounded-xl border border-slate-800 text-slate-200 hover:text-white hover:border-slate-700 transition-colors shrink-0"
          >
            <Send className="w-4 h-4" />
          </button>
        </form>
      </footer>

      {/* Separate Settings Screen */}
      <SettingsModal
        open={settingsOpen}
        onClose={() => setSettingsOpen(false)}
        settings={settings}
        palette={palette}
        isOnline={isOnline}
        onToggleOnline={() => setIsOnline((v) => !v)}
        device={device}
        contacts={contacts}
        models={models}
        routines={routines}
        notes={notes}
        tasks={tasks}
        reminders={reminders}
        timers={timers}
        alarms={alarms}
        history={history}
        onUpdateSettings={(patch) => setSettings((prev) => ({ ...prev, ...patch }))}
        onToggleDevice={(key) => setDevice((prev) => ({ ...prev, [key]: !prev[key] }))}
        onChangeVolume={(vol) => setDevice((prev) => ({ ...prev, volume: vol }))}
        onAddContact={(name, phone) =>
          setContacts((prev) => [
            ...prev,
            { id: `c-${Date.now()}`, name, aliases: [name.split(' ')[0].toLowerCase()], phone, hasWhatsApp: true },
          ])
        }
        onDeleteContact={(id) => setContacts((prev) => prev.filter((c) => c.id !== id))}
        onRunRoutine={(routine) => {
          executeRoutineActions(routine);
          setLatestResponse(`Routine "${routine.name}" activated, Sir.`);
        }}
        onDeleteNoteRequest={(note) => setDeleteNoteTarget(note)}
        onDeleteTurn={(id) => setHistory((prev) => prev.filter((t) => t.id !== id))}
        onClearHistory={() => setHistory([])}
        onDownloadModel={(id) =>
          setModels((prev) => prev.map((m) => (m.id === id ? { ...m, downloaded: true } : m)))
        }
        onRemoveModel={(id) => {
          setModels((prev) => prev.map((m) => (m.id === id ? { ...m, downloaded: false } : m)));
          if (settings.offlineModel === id) {
            setSettings((prev) => ({ ...prev, offlineModel: 'yadu-rule-core' }));
          }
        }}
        onExportBackup={handleExportBackup}
        onImportBackup={handleImportBackup}
        onClearAllData={() => setConfirmClearAll(true)}
      />

      {/* Confirmation Dialogs */}
      {deleteNoteTarget && (
        <div
          role="dialog"
          aria-modal="true"
          className="fixed inset-0 z-[60] bg-black/70 flex items-center justify-center p-4"
        >
          <div className="max-w-sm w-full rounded-2xl border border-slate-800 bg-[#090e1a] p-5 space-y-4">
            <h3 className="text-sm font-semibold text-white">Delete Note?</h3>
            <p className="text-xs text-slate-400">Delete &ldquo;{deleteNoteTarget.title}&rdquo; permanently?</p>
            <div className="flex justify-end gap-2">
              <button
                type="button"
                onClick={() => setDeleteNoteTarget(null)}
                className="px-3 py-1.5 rounded-lg text-xs border border-slate-700 text-slate-300"
              >
                Cancel
              </button>
              <button
                type="button"
                onClick={() => {
                  setNotes((prev) => prev.filter((n) => n.id !== deleteNoteTarget.id));
                  setDeleteNoteTarget(null);
                }}
                className="px-3 py-1.5 rounded-lg text-xs bg-rose-600 text-white"
              >
                Confirm Delete
              </button>
            </div>
          </div>
        </div>
      )}

      {confirmClearAll && (
        <div
          role="dialog"
          aria-modal="true"
          className="fixed inset-0 z-[60] bg-black/70 flex items-center justify-center p-4"
        >
          <div className="max-w-sm w-full rounded-2xl border border-slate-800 bg-[#090e1a] p-5 space-y-4">
            <h3 className="text-sm font-semibold text-white">Clear All Local Data?</h3>
            <p className="text-xs text-slate-400">Clears conversation history, notes, tasks, and custom settings.</p>
            <div className="flex justify-end gap-2">
              <button
                type="button"
                onClick={() => setConfirmClearAll(false)}
                className="px-3 py-1.5 rounded-lg text-xs border border-slate-700 text-slate-300"
              >
                Cancel
              </button>
              <button
                type="button"
                onClick={() => {
                  window.localStorage.removeItem(STORAGE_KEY);
                  setSettings(DEFAULT_SETTINGS);
                  setContacts(DEFAULT_CONTACTS);
                  setNotes(DEFAULT_NOTES);
                  setTasks(DEFAULT_TASKS);
                  setReminders([]);
                  setTimers([]);
                  setAlarms(DEFAULT_ALARMS);
                  setRoutines(DEFAULT_ROUTINES);
                  setHistory([]);
                  setPendingFlow(null);
                  setConfirmClearAll(false);
                  setLatestResponse('Local memory cleared, Sir.');
                }}
                className="px-3 py-1.5 rounded-lg text-xs bg-rose-600 text-white"
              >
                Confirm Clear
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
