import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { Bell, Check, ExternalLink, Mic, MicOff, Settings, Shield, X } from 'lucide-react';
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
  cancelSpeechSynthesis,
  createSpeechListener,
  playActivationChime,
  playTimerAlert,
  speakLocally,
  type SpeechRecognitionHandle,
} from './engine/audioAndVoice';
import { detectBrowserNavEnvironment, executeBrowserNavigation } from './engine/browserNav';
import {
  FRESH_USER_PROFILE,
  analyzeTurnForMemory,
  createAnkitOwnerMemories,
  createAnkitOwnerProfile,
} from './engine/memoryEngine';
import { rebuildKnowledgeIndexForRecords } from './engine/personalRagEngine';
import {
  SPOTIFY_DEFAULTS,
  createDefaultSpotifyConfigsMap,
  createInitialSpotifyConfigForUser,
  resolveSpotifyConfigForUser,
} from './engine/spotifyMusic';
import { processYaduCommand, stripWakeWord } from './engine/yaduBrain';
import type {
  AlarmItem,
  AssistantCoreState,
  AutomationRoutine,
  BrainSideEffect,
  ContactItem,
  ConversationTurn,
  DeviceState,
  KnowledgeDocument,
  KnowledgeRecord,
  MemoryItem,
  NoteItem,
  OfflineModelId,
  OfflineModelOption,
  PendingConversationFlow,
  PendingMemorySuggestion,
  PermissionSettings,
  ReminderItem,
  SpotifyPlaybackState,
  SpotifyUserMusicConfig,
  TaskItem,
  TimerItem,
  UserProfile,
  YaduSettings,
} from './engine/types';
import { YaduCoreCanvas } from './components/YaduCoreCanvas';
import { SettingsModal, type SettingsSection } from './components/SettingsModal';

interface PersistedSnapshot {
  settings: YaduSettings;
  contacts: ContactItem[];
  notes: NoteItem[];
  tasks: TaskItem[];
  reminders: ReminderItem[];
  alarms: AlarmItem[];
  routines: AutomationRoutine[];
  history: ConversationTurn[];
  userProfile: UserProfile;
  memories: MemoryItem[];
  pendingMemories: PendingMemorySuggestion[];
  knowledgeDocuments: KnowledgeDocument[];
  knowledgeRecords: KnowledgeRecord[];
  spotifyConfigs: Record<string, SpotifyUserMusicConfig>;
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
  const [settingsInitialSection, setSettingsInitialSection] = useState<SettingsSection>('permissions');
  const [coreState, setCoreState] = useState<AssistantCoreState>('sleeping');
  const [isOnline, setIsOnline] = useState<boolean>(() =>
    typeof navigator !== 'undefined' ? navigator.onLine : false,
  );
  const [settings, setSettings] = useState<YaduSettings>(() => {
    const merged: YaduSettings = {
      ...DEFAULT_SETTINGS,
      ...(saved.settings || {}),
      permissions: {
        ...DEFAULT_SETTINGS.permissions,
        ...(saved.settings?.permissions || {}),
      },
    };
    if ((saved.settings?.uiStyleVersion ?? 1) < 2) {
      merged.uiStyleVersion = 2;
      if (!saved.settings?.themeId || saved.settings.themeId === 'classic-jarvis') {
        merged.themeId = 'siri-prism';
      }
    }
    if (merged.assistantName === 'YADU') merged.assistantName = 'Yadu';
    return merged;
  });
  const [device, setDevice] = useState<DeviceState>(DEFAULT_DEVICE_STATE);
  const [contacts, setContacts] = useState<ContactItem[]>(() => saved.contacts || DEFAULT_CONTACTS);
  const [notes, setNotes] = useState<NoteItem[]>(() => saved.notes || DEFAULT_NOTES);
  const [tasks, setTasks] = useState<TaskItem[]>(() => saved.tasks || DEFAULT_TASKS);
  const [reminders, setReminders] = useState<ReminderItem[]>(() => saved.reminders || []);
  const [timers, setTimers] = useState<TimerItem[]>([]);
  const [alarms, setAlarms] = useState<AlarmItem[]>(() => saved.alarms || DEFAULT_ALARMS);
  const [routines, setRoutines] = useState<AutomationRoutine[]>(() => saved.routines || DEFAULT_ROUTINES);
  const [history, setHistory] = useState<ConversationTurn[]>(() => saved.history || []);
  const [userProfile, setUserProfile] = useState<UserProfile>(() => saved.userProfile || FRESH_USER_PROFILE);
  const [memories, setMemories] = useState<MemoryItem[]>(() => saved.memories || []);
  const [pendingMemories, setPendingMemories] = useState<PendingMemorySuggestion[]>(
    () => saved.pendingMemories || [],
  );
  const [knowledgeDocuments, setKnowledgeDocuments] = useState<KnowledgeDocument[]>(
    () => saved.knowledgeDocuments || [],
  );
  const [knowledgeRecords, setKnowledgeRecords] = useState<KnowledgeRecord[]>(
    () => saved.knowledgeRecords || [],
  );
  const [spotifyConfigs, setSpotifyConfigs] = useState<Record<string, SpotifyUserMusicConfig>>(
    () => saved.spotifyConfigs || createDefaultSpotifyConfigsMap(),
  );
  const [spotifyPlayback, setSpotifyPlayback] = useState<SpotifyPlaybackState>({
    isPlaying: false,
    isPaused: false,
    isShuffling: false,
    activePlaylistId: null,
    trackTitle: '',
    trackArtist: '',
    lastError: '',
  });
  const [models, setModels] = useState<OfflineModelOption[]>(() => {
    const ids = new Set<OfflineModelId>(saved.downloadedModelIds || ['yadu-rule-core']);
    return OFFLINE_MODELS.map((m) => ({ ...m, downloaded: ids.has(m.id) }));
  });

  const [pendingFlow, setPendingFlow] = useState<PendingConversationFlow | null>(null);
  const [activeRingingAlarm, setActiveRingingAlarm] = useState<AlarmItem | null>(null);
  const [liveTranscript, setLiveTranscript] = useState('');
  const [latestResponse, setLatestResponse] = useState('How can I help you?');
  const [actionBadge, setActionBadge] = useState('');
  const [pendingWebAction, setPendingWebAction] = useState<{ label: string; url: string } | null>(null);
  const [blockedPermission, setBlockedPermission] = useState<keyof PermissionSettings | null>(null);
  const [spotifySetupPrompt, setSpotifySetupPrompt] = useState<'disconnected' | 'missing_playlist' | null>(null);
  const [isMicActive, setIsMicActive] = useState(false);
  const [audioLevel, setAudioLevel] = useState(0.2);
  const [deleteNoteTarget, setDeleteNoteTarget] = useState<NoteItem | null>(null);
  const [confirmClearAll, setConfirmClearAll] = useState(false);

  const speechHandleRef = useRef<SpeechRecognitionHandle | null>(null);
  const isMicActiveRef = useRef(false);
  const keepConversationListeningRef = useRef(false);
  const activeMicSessionIdRef = useRef(0);
  const resumeTimerRef = useRef<number | null>(null);
  const startVoiceSessionRef = useRef<() => void>(() => {});
  const handleSubmitCommandRef = useRef<(rawText: string) => void>(() => {});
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
        userProfile,
        memories: settings.memoryEnabled ? memories : [],
        pendingMemories: settings.memoryEnabled ? pendingMemories : [],
        knowledgeDocuments,
        knowledgeRecords,
        spotifyConfigs,
        downloadedModelIds: models.filter((m) => m.downloaded).map((m) => m.id),
      };
      window.localStorage.setItem(STORAGE_KEY, JSON.stringify(payload));
    } catch {}
  }, [settings, contacts, notes, tasks, reminders, alarms, routines, history, userProfile, memories, pendingMemories, knowledgeDocuments, knowledgeRecords, spotifyConfigs, models]);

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
            if (settings.soundEffects && settings.permissions.notifications) playTimerAlert();
            setLatestResponse(`Timer "${t.label}" completed.`);
            return { ...t, remainingSeconds: 0, running: false };
          }
          return { ...t, remainingSeconds: next };
        }),
      );
    }, 1000);
    return () => window.clearInterval(id);
  }, [settings.soundEffects, settings.permissions.notifications]);

  // Personal Alarm & Sleep/Study Routine minute scheduler
  useEffect(() => {
    if (!settings.permissions.notifications) return;
    const id = window.setInterval(() => {
      const now = new Date();
      const hh = now.getHours();
      const mm = now.getMinutes();
      const dow = now.getDay();
      const triggerKey = `${now.toDateString()}-${hh}:${mm}`;

      setAlarms((prev) =>
        prev.map((al) => {
          if (!al.enabled || al.hour === undefined || al.minute === undefined) return al;
          if (al.hour !== hh || al.minute !== mm) return al;
          const allowedDays = al.repeatDaily || !al.days?.length ? [0, 1, 2, 3, 4, 5, 6] : al.days;
          if (!allowedDays.includes(dow) || al.lastTriggeredKey === triggerKey) return al;

          const spoken = al.customVoiceMessage?.trim() || `${al.label} scheduled for ${al.timeLabel}.`;
          setActiveRingingAlarm(al);
          setLatestResponse(spoken);
          if (settings.soundEffects) playTimerAlert();
          speakLocally(spoken, {
            voiceName: settings.voiceName,
            rate: al.speechRate ?? settings.speechRate,
            pitch: settings.speechPitch,
            lang: settings.language === 'en' ? 'en' : 'hi',
          });
          return { ...al, lastTriggeredKey: triggerKey };
        }),
      );
    }, 5000);
    return () => window.clearInterval(id);
  }, [settings.permissions.notifications, settings.soundEffects, settings.voiceName, settings.speechRate, settings.speechPitch, settings.language]);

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

  const openSettingsAt = useCallback((sec: SettingsSection) => {
    setSettingsInitialSection(sec);
    setSettingsOpen(true);
  }, []);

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
    (
      text: string,
      lang: 'en' | 'hi',
      afterEndState: AssistantCoreState = 'sleeping',
      resumeListeningAfter = false,
    ) => {
      speakLocally(text, {
        voiceName: settings.voiceName,
        rate: settings.speechRate,
        pitch: settings.speechPitch,
        lang,
        onStart: () => setCoreState('speaking'),
        onEnd: () => {
          if (isMicActiveRef.current) {
            setCoreState('listening');
            return;
          }
          if (
            resumeListeningAfter &&
            settings.permissions.autoFollowUp &&
            keepConversationListeningRef.current &&
            typeof document !== 'undefined' &&
            document.visibilityState === 'visible'
          ) {
            if (resumeTimerRef.current !== null) {
              window.clearTimeout(resumeTimerRef.current);
            }
            resumeTimerRef.current = window.setTimeout(() => {
              resumeTimerRef.current = null;
              if (keepConversationListeningRef.current && !isMicActiveRef.current) {
                startVoiceSessionRef.current();
              }
            }, 220);
            return;
          }
          setCoreState(afterEndState);
        },
      });
    },
    [settings.voiceName, settings.speechRate, settings.speechPitch, settings.permissions.autoFollowUp],
  );

  const handleSideEffects = useCallback(
    async (
      effects: BrainSideEffect[],
      lang: 'en' | 'hi',
      userInitiated: boolean,
    ): Promise<{ overrideReply?: string; overrideBadge?: string }> => {
      let overrideReply: string | undefined;
      let overrideBadge: string | undefined;

      for (const effect of effects) {
        switch (effect.type) {
          case 'wake_only':
            if (settings.activationSound) playActivationChime();
            break;
          case 'open_app': {
            setDevice((prev) => ({ ...prev, lastOpenedApp: effect.appName }));
            if (effect.url) {
              const nav = executeBrowserNavigation(
                effect.url,
                effect.appName,
                detectBrowserNavEnvironment(userInitiated),
              );
              setPendingWebAction({ label: effect.appName, url: effect.url });
              overrideReply = nav.statusMessage;
              overrideBadge = nav.badgeText;
            } else {
              setPendingWebAction(null);
              overrideBadge = `Unavailable in browser: ${effect.appName}`;
            }
            break;
          }
          case 'place_call': {
            const telUrl = `tel:${encodeURIComponent(effect.phone.replace(/\s+/g, ''))}`;
            const nav = executeBrowserNavigation(
              telUrl,
              `Call ${effect.contactName}`,
              detectBrowserNavEnvironment(userInitiated),
            );
            setPendingWebAction({ label: `Call ${effect.contactName}`, url: telUrl });
            overrideReply = nav.statusMessage;
            overrideBadge = nav.badgeText;
            break;
          }
          case 'open_whatsapp_chat': {
            const digits = effect.contact.phone.replace(/\D/g, '');
            const normalized = digits.length === 10 ? `91${digits}` : digits;
            const waUrl = `https://api.whatsapp.com/send?phone=${normalized}${
              effect.message ? `&text=${encodeURIComponent(effect.message)}` : ''
            }`;
            const nav = executeBrowserNavigation(
              waUrl,
              `WhatsApp (${effect.contact.name})`,
              detectBrowserNavEnvironment(userInitiated),
            );
            setPendingWebAction({ label: `WhatsApp (${effect.contact.name})`, url: waUrl });
            overrideReply = nav.statusMessage;
            overrideBadge = nav.badgeText;
            break;
          }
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
              {
                id: `alarm-${Date.now()}`,
                timeLabel: effect.timeLabel,
                hour: effect.hour,
                minute: effect.minute,
                label: effect.label,
                category: effect.category || 'wakeup',
                days: [0, 1, 2, 3, 4, 5, 6],
                repeatDaily: true,
                customVoiceMessage: effect.customVoiceMessage,
                snoozeMinutes: 5,
                enabled: true,
              },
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
          case 'spotify_action': {
            if (effect.action === 'PLAY_FAVOURITE_PLAYLIST' || effect.action === 'SHUFFLE_PLAYLIST') {
              setSpotifyPlayback({
                isPlaying: true,
                isPaused: false,
                isShuffling: effect.action === 'SHUFFLE_PLAYLIST',
                activePlaylistId: effect.playlistId,
                trackTitle: effect.playlistName || SPOTIFY_DEFAULTS.playlistName,
                trackArtist: 'Spotify Playlist',
                lastError: '',
              });
              executeBrowserNavigation(
                effect.playlistUrl,
                'Spotify Playlist',
                detectBrowserNavEnvironment(userInitiated),
              );
              setPendingWebAction({ label: 'Spotify Playlist', url: effect.playlistUrl });
            } else if (effect.action === 'PAUSE_MUSIC') {
              setSpotifyPlayback((prev) => ({ ...prev, isPaused: true, lastError: '' }));
            } else if (effect.action === 'STOP_MUSIC') {
              setSpotifyPlayback((prev) => ({
                ...prev,
                isPlaying: false,
                isPaused: false,
                lastError: '',
              }));
            } else if (effect.action === 'RESUME_MUSIC') {
              setSpotifyPlayback((prev) => ({
                ...prev,
                isPlaying: true,
                isPaused: false,
                activePlaylistId: prev.activePlaylistId || effect.playlistId,
                trackTitle: prev.trackTitle || effect.playlistName || SPOTIFY_DEFAULTS.playlistName,
                trackArtist: prev.trackArtist || 'Spotify Playlist',
                lastError: '',
              }));
            } else if (effect.action === 'NEXT_SONG' || effect.action === 'PREVIOUS_SONG') {
              setSpotifyPlayback((prev) => ({
                ...prev,
                isPlaying: true,
                isPaused: false,
                activePlaylistId: prev.activePlaylistId || effect.playlistId,
                trackTitle:
                  effect.action === 'NEXT_SONG'
                    ? `${effect.playlistName || 'Favourite Playlist'} · Next Track`
                    : `${effect.playlistName || 'Favourite Playlist'} · Previous Track`,
                trackArtist: 'Spotify Playlist',
                lastError: '',
              }));
            }
            break;
          }
          case 'online_action': {
            if (effect.request.url) {
              const labelMap: Record<string, string> = {
                youtube_search: 'YouTube Search',
                google_search: 'Google Search',
                maps: 'Google Maps',
                open_url: 'Website',
              };
              const label = labelMap[effect.request.type] || 'Web Link';
              const nav = executeBrowserNavigation(
                effect.request.url,
                label,
                detectBrowserNavEnvironment(userInitiated),
              );
              setPendingWebAction({ label, url: effect.request.url });
              overrideReply = nav.statusMessage;
              overrideBadge = nav.badgeText;
            } else if (effect.request.type === 'weather') {
              try {
                const resp = await fetch(`/api/online/weather?city=${encodeURIComponent(effect.request.query)}`);
                if (resp.ok) {
                  const wx = (await resp.json()) as {
                    city: string;
                    country: string;
                    temperatureC: number;
                    humidity: number;
                  };
                  const msg = `Weather in ${wx.city}: ${wx.temperatureC}°C, humidity ${wx.humidity}%.`;
                  setLatestResponse(msg);
                  speakResponse(msg, lang);
                }
              } catch {}
            }
            break;
          }
        }
      }

      return { overrideReply, overrideBadge };
    },
    [settings.activationSound, routines, executeRoutineActions, speakResponse],
  );

  const handleSubmitCommand = useCallback(
    (rawText: string, options?: { userInitiated?: boolean }) => {
      const cleaned = rawText.trim();
      if (!cleaned) return;
      const userInitiated = options?.userInitiated ?? false;

      setLiveTranscript(cleaned);
      setCoreState('processing');
      setActionBadge('');
      setPendingWebAction(null);
      setBlockedPermission(null);
      setSpotifySetupPrompt(null);

      const { matchedWakeWord } = stripWakeWord(cleaned, settings.wakeWord);
      if (matchedWakeWord && settings.activationSound) {
        playActivationChime();
      }

      // Extract & classify local memory candidate without blocking command execution
      if (settings.memoryEnabled && !pendingFlow) {
        const analysis = analyzeTurnForMemory(cleaned, memories, {
          requireApproval: settings.memoryApprovalRequired,
        });
        if (analysis.autoSaved.length > 0) {
          setMemories((prev) => [...analysis.autoSaved, ...prev]);
        }
        if (analysis.pendingSuggestions.length > 0) {
          setPendingMemories((prev) => [...analysis.pendingSuggestions, ...prev]);
        }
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
        userProfile,
        memories,
        knowledgeDocuments,
        knowledgeRecords,
        spotifyConfigs,
        spotifyPlayback,
        pendingFlow,
      });

      setPendingFlow(result.nextPendingFlow);
      if (result.missingPermission) {
        setBlockedPermission(result.missingPermission);
      }
      if (result.intent === 'spotify_disconnected') {
        setSpotifySetupPrompt('disconnected');
      } else if (result.intent === 'spotify_missing_playlist') {
        setSpotifySetupPrompt('missing_playlist');
      }

      void handleSideEffects(result.sideEffects, result.language, userInitiated).then((overrides) => {
        const finalReply = overrides.overrideReply ?? result.replyText;
        const finalBadge = overrides.overrideBadge ?? result.actionSummary ?? '';
        setLatestResponse(finalReply);
        if (finalBadge) setActionBadge(finalBadge);

        if (settings.memoryEnabled) {
          const nowTs = Date.now();
          const modeLabel = isOnline && !settings.offlineOnlyMode ? 'online' : 'offline';
          setHistory((prev) => [
            ...prev,
            { id: `u-${nowTs}`, role: 'user', text: cleaned, timestamp: nowTs, mode: modeLabel },
            {
              id: `a-${nowTs + 1}`,
              role: 'assistant',
              text: finalReply,
              timestamp: nowTs + 1,
              intent: result.intent,
              mode: modeLabel,
              actionSummary: finalBadge || undefined,
            },
          ]);
        }

        const shouldAutoResume =
          settings.permissions.autoFollowUp &&
          keepConversationListeningRef.current &&
          !result.intent.startsWith('spotify_') &&
          (result.intent === 'wake_word' || result.nextPendingFlow !== null || !overrides.overrideReply);

        speakResponse(
          overrides.overrideReply ? finalReply : result.speechText,
          result.language,
          result.intent === 'wake_word' || result.nextPendingFlow ? 'listening' : 'sleeping',
          shouldAutoResume,
        );
      });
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
      userProfile,
      memories,
      knowledgeDocuments,
      knowledgeRecords,
      spotifyConfigs,
      spotifyPlayback,
      pendingFlow,
      handleSideEffects,
      speakResponse,
    ],
  );

  useEffect(() => {
    handleSubmitCommandRef.current = (raw) => handleSubmitCommand(raw, { userInitiated: false });
  }, [handleSubmitCommand]);

  const startVoiceSession = useCallback(() => {
    if (!settings.permissions.microphone) {
      keepConversationListeningRef.current = false;
      setBlockedPermission('microphone');
      setLatestResponse('Microphone permission is turned off in Settings.');
      setActionBadge('Customize Permissions in Settings');
      return;
    }

    setBlockedPermission(null);
    if (resumeTimerRef.current !== null) {
      window.clearTimeout(resumeTimerRef.current);
      resumeTimerRef.current = null;
    }

    cancelSpeechSynthesis();
    if (speechHandleRef.current) {
      speechHandleRef.current.abort();
      speechHandleRef.current = null;
    }

    const sessionId = ++activeMicSessionIdRef.current;
    isMicActiveRef.current = true;
    setIsMicActive(true);
    setCoreState('listening');
    setActionBadge('');

    const listener = createSpeechListener({
      continuous: false,
      language: settings.language,
      onStart: () => {
        if (sessionId !== activeMicSessionIdRef.current) return;
        isMicActiveRef.current = true;
        setIsMicActive(true);
        setCoreState('listening');
      },
      onInterim: (interim) => {
        if (sessionId !== activeMicSessionIdRef.current) return;
        setLiveTranscript(interim);
      },
      onFinal: (finalPhrase) => {
        if (sessionId !== activeMicSessionIdRef.current) return;
        activeMicSessionIdRef.current++;
        isMicActiveRef.current = false;
        setIsMicActive(false);
        speechHandleRef.current = null;
        listener.stop();
        setLiveTranscript(finalPhrase);
        handleSubmitCommandRef.current(finalPhrase);
      },
      onError: (err, errorCode) => {
        if (sessionId !== activeMicSessionIdRef.current) return;
        activeMicSessionIdRef.current++;
        isMicActiveRef.current = false;
        setIsMicActive(false);
        speechHandleRef.current = null;
        if (errorCode === 'not-allowed' || errorCode === 'service-not-allowed' || errorCode === 'audio-capture' || errorCode === 'no-speech') {
          keepConversationListeningRef.current = false;
        }
        if (errorCode === 'not-allowed' || errorCode === 'service-not-allowed') {
          setBlockedPermission('microphone');
        }
        setCoreState('sleeping');
        setActionBadge(err);
      },
      onEnd: () => {
        if (sessionId !== activeMicSessionIdRef.current) return;
        isMicActiveRef.current = false;
        setIsMicActive(false);
        speechHandleRef.current = null;
        setCoreState((prev) => (prev === 'listening' ? 'sleeping' : prev));
      },
    });

    speechHandleRef.current = listener;
    if (listener.supported) {
      if (settings.activationSound) playActivationChime();
      listener.start();
    } else {
      activeMicSessionIdRef.current++;
      keepConversationListeningRef.current = false;
      isMicActiveRef.current = false;
      setIsMicActive(false);
      speechHandleRef.current = null;
      setCoreState('sleeping');
      setLatestResponse('Voice recognition is unavailable in this browser.');
      setActionBadge('Open Settings → Permissions to test microphone support');
    }
  }, [settings.permissions.microphone, settings.activationSound, settings.language]);

  useEffect(() => {
    startVoiceSessionRef.current = startVoiceSession;
  }, [startVoiceSession]);

  const handleToggleMic = useCallback(() => {
    if (!settings.permissions.microphone) {
      setBlockedPermission('microphone');
      setLatestResponse('Microphone permission is disabled in Settings.');
      setActionBadge('Enable Microphone inside Settings → Permissions');
      return;
    }

    if (isMicActiveRef.current) {
      keepConversationListeningRef.current = false;
      if (resumeTimerRef.current !== null) {
        window.clearTimeout(resumeTimerRef.current);
        resumeTimerRef.current = null;
      }
      activeMicSessionIdRef.current++;
      speechHandleRef.current?.abort();
      speechHandleRef.current = null;
      isMicActiveRef.current = false;
      setIsMicActive(false);
      setCoreState('sleeping');
      setActionBadge('Listening stopped');
      return;
    }

    keepConversationListeningRef.current = true;
    startVoiceSession();
  }, [settings.permissions.microphone, startVoiceSession]);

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
      userProfile,
      memories,
      pendingMemories,
      knowledgeDocuments,
      knowledgeRecords,
      spotifyConfigs,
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
      if (parsed.settings) {
        setSettings({
          ...DEFAULT_SETTINGS,
          ...parsed.settings,
          permissions: {
            ...DEFAULT_SETTINGS.permissions,
            ...(parsed.settings.permissions || {}),
          },
        });
      }
      if (parsed.contacts) setContacts(parsed.contacts);
      if (parsed.notes) setNotes(parsed.notes);
      if (parsed.tasks) setTasks(parsed.tasks);
      if (parsed.reminders) setReminders(parsed.reminders);
      if (parsed.alarms) setAlarms(parsed.alarms);
      if (parsed.routines) setRoutines(parsed.routines);
      if (parsed.history) setHistory(parsed.history);
      if (parsed.userProfile) setUserProfile(parsed.userProfile);
      if (parsed.memories) setMemories(parsed.memories);
      if (parsed.knowledgeDocuments) setKnowledgeDocuments(parsed.knowledgeDocuments);
      if (parsed.knowledgeRecords) setKnowledgeRecords(parsed.knowledgeRecords);
      if (parsed.spotifyConfigs) setSpotifyConfigs(parsed.spotifyConfigs);
      setLatestResponse('Backup restored locally.');
    } catch {
      setLatestResponse('Invalid backup JSON file.');
    }
  };

  const needsBinaryConfirmation =
    pendingFlow?.type === 'call_confirm' || pendingFlow?.type === 'whatsapp_confirm_send';

  const displayStatusText =
    coreState === 'sleeping' && (!isOnline || settings.offlineOnlyMode)
      ? 'Offline'
      : coreState === 'sleeping'
        ? 'Ready'
        : coreState.charAt(0).toUpperCase() + coreState.slice(1);

  const showEdgeAura = coreState === 'listening' || coreState === 'speaking';

  return (
    <div className="relative min-h-screen bg-[#040509] text-slate-100 flex flex-col justify-between overflow-hidden">
      {showEdgeAura && (
        <div
          aria-hidden="true"
          className="pointer-events-none fixed inset-0 z-10 transition-opacity duration-300"
          style={{
            boxShadow: `inset 0 0 64px 4px ${palette.glow}`,
          }}
        />
      )}

      {/* Minimal Siri Top Bar */}
      <header className="relative z-20 px-5 sm:px-8 h-16 flex items-center justify-between gap-4">
        <div className="flex items-center gap-3">
          <span className="font-display text-lg font-semibold tracking-tight text-white whitespace-nowrap shrink-0">
            {settings.assistantName}
          </span>
          <span className="text-xs text-slate-400 whitespace-nowrap shrink-0">
            {displayStatusText} · {isOnline && settings.permissions.onlineAccess && !settings.offlineOnlyMode ? 'Online' : 'Local'}
          </span>
        </div>

        <button
          type="button"
          onClick={() => openSettingsAt('permissions')}
          aria-label="Open Settings"
          className="inline-flex items-center gap-2 px-3.5 py-2 rounded-full border border-white/10 bg-white/5 text-xs font-medium text-slate-200 hover:text-white hover:bg-white/10 transition-colors min-h-[44px] whitespace-nowrap shrink-0"
        >
          <Settings className="w-4 h-4" />
          <span>Settings</span>
        </button>
      </header>

      {/* Center Stage: Apple Siri Fluid Orb + Clean Spoken Transcript & Reply */}
      <main className="relative z-20 flex-1 flex flex-col items-center justify-center px-5 py-4">
        <YaduCoreCanvas
          coreState={coreState}
          isOnline={isOnline && settings.permissions.onlineAccess && !settings.offlineOnlyMode}
          palette={palette}
          assistantName={settings.assistantName}
          animationSpeed={settings.animationSpeed}
          audioLevel={audioLevel}
          paused={settingsOpen}
          onCoreClick={handleToggleMic}
        />

        <div className="mt-6 max-w-lg w-full text-center space-y-2.5 min-h-[96px]">
          {liveTranscript && (
            <p className="text-sm text-slate-400" data-testid="live-transcript">
              &ldquo;{liveTranscript}&rdquo;
            </p>
          )}

          <p
            className="text-base sm:text-lg font-medium text-white leading-relaxed"
            style={{ textWrap: 'balance' }}
            data-testid="assistant-response"
          >
            {latestResponse}
          </p>

          {actionBadge && !pendingWebAction && (
            <p className="text-xs font-medium" style={{ color: palette.accent }}>
              {actionBadge}
            </p>
          )}

          {activeRingingAlarm && (
            <div className="pt-2 flex flex-wrap items-center justify-center gap-2">
              <span className="inline-flex items-center gap-1.5 text-xs text-amber-300">
                <Bell className="w-3.5 h-3.5" />
                {activeRingingAlarm.label}
              </span>
              <button
                type="button"
                onClick={() => {
                  const snoozeMin = activeRingingAlarm.snoozeMinutes ?? 5;
                  const targetDate = new Date(Date.now() + snoozeMin * 60_000);
                  const hh = targetDate.getHours();
                  const mm = targetDate.getMinutes();
                  const h12 = hh % 12 === 0 ? 12 : hh % 12;
                  const ampm = hh >= 12 ? 'PM' : 'AM';
                  setAlarms((prev) => [
                    ...prev,
                    {
                      ...activeRingingAlarm,
                      id: `snooze-${Date.now()}`,
                      hour: hh,
                      minute: mm,
                      timeLabel: `${String(h12).padStart(2, '0')}:${String(mm).padStart(2, '0')} ${ampm}`,
                      label: `${activeRingingAlarm.label} (Snoozed)`,
                      enabled: true,
                    },
                  ]);
                  cancelSpeechSynthesis();
                  setActiveRingingAlarm(null);
                  setLatestResponse(`Snoozed for ${snoozeMin} minutes.`);
                }}
                className="px-3.5 py-1.5 rounded-full text-xs font-semibold text-slate-950"
                style={{ backgroundColor: palette.accent }}
              >
                Snooze {activeRingingAlarm.snoozeMinutes ?? 5}m
              </button>
              <button
                type="button"
                onClick={() => {
                  cancelSpeechSynthesis();
                  setActiveRingingAlarm(null);
                }}
                className="px-3.5 py-1.5 rounded-full text-xs border border-white/15 bg-white/5 text-slate-200"
              >
                Stop
              </button>
            </div>
          )}

          {blockedPermission && (
            <div className="pt-2 flex items-center justify-center">
              <button
                type="button"
                data-testid="open-permissions-button"
                onClick={() => openSettingsAt('permissions')}
                className="inline-flex items-center gap-2 px-4 py-2.5 rounded-full text-xs font-semibold text-slate-950 transition-opacity hover:opacity-90 min-h-[44px]"
                style={{ backgroundColor: palette.accent }}
              >
                <Shield className="w-4 h-4" />
                <span>Customize Permissions</span>
              </button>
            </div>
          )}

          {spotifySetupPrompt && (
            <div className="pt-2 flex items-center justify-center">
              <button
                type="button"
                data-testid="open-spotify-settings-button"
                onClick={() => openSettingsAt('phone')}
                className="inline-flex items-center gap-2 px-4 py-2.5 rounded-full text-xs font-semibold text-slate-950 transition-opacity hover:opacity-90 min-h-[44px]"
                style={{ backgroundColor: palette.accent }}
              >
                <Settings className="w-4 h-4" />
                <span>
                  {spotifySetupPrompt === 'missing_playlist'
                    ? 'Add Spotify Playlist'
                    : 'Open Spotify Settings'}
                </span>
              </button>
            </div>
          )}

          {pendingWebAction && (
            <div className="pt-2 flex items-center justify-center">
              <a
                href={pendingWebAction.url}
                target="_blank"
                rel="noopener noreferrer"
                data-testid="fallback-nav-link"
                onClick={() => {
                  setLatestResponse(`Opened ${pendingWebAction.label} (${pendingWebAction.url}).`);
                  setActionBadge(`Opened ${pendingWebAction.label}`);
                }}
                className="inline-flex items-center gap-2 px-5 py-2.5 rounded-full text-xs font-semibold text-slate-950 transition-opacity hover:opacity-90 min-h-[44px]"
                style={{ backgroundColor: palette.accent }}
              >
                <ExternalLink className="w-3.5 h-3.5" />
                <span>Open {pendingWebAction.label}</span>
              </a>
            </div>
          )}

          {needsBinaryConfirmation && (
            <div className="pt-2 flex items-center justify-center gap-3">
              <button
                type="button"
                onClick={() => handleSubmitCommand('Yes', { userInitiated: true })}
                className="inline-flex items-center gap-1.5 px-5 py-2.5 rounded-full text-xs font-semibold text-slate-950 min-h-[44px]"
                style={{ backgroundColor: palette.accent }}
              >
                <Check className="w-3.5 h-3.5" />
                Yes, Confirm
              </button>
              <button
                type="button"
                onClick={() => handleSubmitCommand('No', { userInitiated: true })}
                className="inline-flex items-center gap-1.5 px-5 py-2.5 rounded-full text-xs font-medium border border-white/15 bg-white/5 text-slate-200 hover:text-white min-h-[44px]"
              >
                <X className="w-3.5 h-3.5" />
                Cancel
              </button>
            </div>
          )}
        </div>
      </main>

      {/* Pure Voice-First Bottom Control (No Chat Box) */}
      <footer className="relative z-20 px-5 pb-7 pt-2 flex flex-col items-center gap-2">
        <button
          type="button"
          onClick={handleToggleMic}
          aria-label={isMicActive ? 'Stop listening' : 'Start listening'}
          data-testid="siri-mic-button"
          className="inline-flex items-center justify-center w-16 h-16 rounded-full text-white transition-transform duration-200 hover:scale-105 active:scale-95 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-sky-400"
          style={{
            background: isMicActive
              ? 'linear-gradient(135deg, #f43f5e, #ec4899)'
              : `linear-gradient(135deg, ${palette.accent}, ${palette.accentSecondary})`,
            boxShadow: isMicActive
              ? '0 0 28px rgba(244, 63, 94, 0.45)'
              : `0 0 24px ${palette.glow}`,
          }}
        >
          {isMicActive ? <MicOff className="w-6 h-6" /> : <Mic className="w-6 h-6" />}
        </button>
        <span className="text-xs text-slate-400">
          {isMicActive ? 'Listening… tap to stop' : 'Tap to speak'}
        </span>
      </footer>

      {/* Separate Settings & Permissions Screen */}
      <SettingsModal
        open={settingsOpen}
        initialSection={settingsInitialSection}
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
        userProfile={userProfile}
        memories={memories}
        pendingMemories={pendingMemories}
        knowledgeDocuments={knowledgeDocuments}
        knowledgeRecords={knowledgeRecords}
        spotifyConfigs={spotifyConfigs}
        spotifyPlayback={spotifyPlayback}
        onSaveSpotifyPlaylist={(parsed) => {
          const scopeId = settings.activeProfileScopeId || 'default';
          const nowTs = Date.now();
          setSpotifyConfigs((prev) => {
            const current = resolveSpotifyConfigForUser(prev, scopeId);
            return {
              ...prev,
              [scopeId]: {
                ...current,
                playlistUrl: parsed.playlistUrl,
                playlistUri: parsed.playlistUri,
                playlistId: parsed.playlistId,
                playlistName: parsed.playlistName,
                isDefault: true,
                isEnabled: true,
                updatedAt: nowTs,
              },
            };
          });
        }}
        onToggleSpotifyDefault={(isDefault) => {
          const scopeId = settings.activeProfileScopeId || 'default';
          setSpotifyConfigs((prev) => {
            const current = resolveSpotifyConfigForUser(prev, scopeId);
            return { ...prev, [scopeId]: { ...current, isDefault, updatedAt: Date.now() } };
          });
        }}
        onConnectSpotify={() => {
          const scopeId = settings.activeProfileScopeId || 'default';
          const onlineReady = isOnline && !settings.offlineOnlyMode;
          setSpotifyConfigs((prev) => {
            const current = resolveSpotifyConfigForUser(prev, scopeId);
            return {
              ...prev,
              [scopeId]: {
                ...current,
                connectionStatus: onlineReady ? 'CONNECTED' : 'ERROR',
                updatedAt: Date.now(),
              },
            };
          });
          setSpotifyPlayback((prev) => ({
            ...prev,
            lastError: onlineReady ? '' : 'Internet unavailable. Connect to authorize Spotify.',
          }));
        }}
        onDisconnectSpotify={() => {
          const scopeId = settings.activeProfileScopeId || 'default';
          setSpotifyConfigs((prev) => {
            const current = resolveSpotifyConfigForUser(prev, scopeId);
            return {
              ...prev,
              [scopeId]: { ...current, connectionStatus: 'DISCONNECTED', updatedAt: Date.now() },
            };
          });
          setSpotifyPlayback({
            isPlaying: false,
            isPaused: false,
            isShuffling: false,
            activePlaylistId: null,
            trackTitle: '',
            trackArtist: '',
            lastError: '',
          });
        }}
        onRemoveSpotifyPlaylist={() => {
          const scopeId = settings.activeProfileScopeId || 'default';
          setSpotifyConfigs((prev) => {
            const current = resolveSpotifyConfigForUser(prev, scopeId);
            return {
              ...prev,
              [scopeId]: {
                ...current,
                playlistUrl: '',
                playlistUri: '',
                playlistId: '',
                playlistName: '',
                isDefault: false,
                updatedAt: Date.now(),
              },
            };
          });
          setSpotifyPlayback({
            isPlaying: false,
            isPaused: false,
            isShuffling: false,
            activePlaylistId: null,
            trackTitle: '',
            trackArtist: '',
            lastError: '',
          });
        }}
        onPlayFavouritePlaylist={() => {
          const scopeId = settings.activeProfileScopeId || 'default';
          const cfg = resolveSpotifyConfigForUser(spotifyConfigs, scopeId);
          if (!cfg.playlistId) {
            setSpotifyPlayback((prev) => ({
              ...prev,
              lastError: 'Please add your favourite Spotify playlist in Settings.',
            }));
            return;
          }
          if (cfg.connectionStatus !== 'CONNECTED') {
            setSpotifyPlayback((prev) => ({
              ...prev,
              lastError: 'Please connect your Spotify account first.',
            }));
            return;
          }
          if (!isOnline || settings.offlineOnlyMode) {
            setSpotifyPlayback((prev) => ({
              ...prev,
              lastError: 'Internet unavailable. Connect to stream Spotify.',
            }));
            return;
          }
          setSpotifyPlayback({
            isPlaying: true,
            isPaused: false,
            isShuffling: false,
            activePlaylistId: cfg.playlistId,
            trackTitle: cfg.playlistName || SPOTIFY_DEFAULTS.playlistName,
            trackArtist: 'Spotify Playlist',
            lastError: '',
          });
          executeBrowserNavigation(cfg.playlistUrl, 'Spotify Playlist', detectBrowserNavEnvironment(true));
          setPendingWebAction({ label: 'Spotify Playlist', url: cfg.playlistUrl });
          setLatestResponse('Playing your favourite playlist.');
        }}
        onPauseOrResumeSpotify={() => {
          const scopeId = settings.activeProfileScopeId || 'default';
          const cfg = resolveSpotifyConfigForUser(spotifyConfigs, scopeId);
          if (cfg.connectionStatus !== 'CONNECTED') {
            setSpotifyPlayback((prev) => ({
              ...prev,
              lastError: 'Please connect your Spotify account first.',
            }));
            return;
          }
          setSpotifyPlayback((prev) => ({
            ...prev,
            isPlaying: true,
            isPaused: prev.isPlaying ? !prev.isPaused : false,
            activePlaylistId: prev.activePlaylistId || cfg.playlistId,
            trackTitle: prev.trackTitle || cfg.playlistName || SPOTIFY_DEFAULTS.playlistName,
            trackArtist: prev.trackArtist || 'Spotify Playlist',
            lastError: '',
          }));
        }}
        onNextSpotifyTrack={() => {
          const scopeId = settings.activeProfileScopeId || 'default';
          const cfg = resolveSpotifyConfigForUser(spotifyConfigs, scopeId);
          if (cfg.connectionStatus !== 'CONNECTED') {
            setSpotifyPlayback((prev) => ({
              ...prev,
              lastError: 'Please connect your Spotify account first.',
            }));
            return;
          }
          setSpotifyPlayback((prev) => ({
            ...prev,
            isPlaying: true,
            isPaused: false,
            activePlaylistId: prev.activePlaylistId || cfg.playlistId,
            trackTitle: `${cfg.playlistName || 'Favourite Playlist'} · Next Track`,
            trackArtist: 'Spotify Playlist',
            lastError: '',
          }));
        }}
        onPreviousSpotifyTrack={() => {
          const scopeId = settings.activeProfileScopeId || 'default';
          const cfg = resolveSpotifyConfigForUser(spotifyConfigs, scopeId);
          if (cfg.connectionStatus !== 'CONNECTED') {
            setSpotifyPlayback((prev) => ({
              ...prev,
              lastError: 'Please connect your Spotify account first.',
            }));
            return;
          }
          setSpotifyPlayback((prev) => ({
            ...prev,
            isPlaying: true,
            isPaused: false,
            activePlaylistId: prev.activePlaylistId || cfg.playlistId,
            trackTitle: `${cfg.playlistName || 'Favourite Playlist'} · Previous Track`,
            trackArtist: 'Spotify Playlist',
            lastError: '',
          }));
        }}
        onShuffleSpotifyPlaylist={() => {
          const scopeId = settings.activeProfileScopeId || 'default';
          const cfg = resolveSpotifyConfigForUser(spotifyConfigs, scopeId);
          if (!cfg.playlistId || cfg.connectionStatus !== 'CONNECTED') {
            setSpotifyPlayback((prev) => ({
              ...prev,
              lastError: !cfg.playlistId
                ? 'Please add your favourite Spotify playlist in Settings.'
                : 'Please connect your Spotify account first.',
            }));
            return;
          }
          setSpotifyPlayback((prev) => ({
            ...prev,
            isPlaying: true,
            isPaused: false,
            isShuffling: !prev.isShuffling,
            activePlaylistId: cfg.playlistId,
            trackTitle: cfg.playlistName || SPOTIFY_DEFAULTS.playlistName,
            trackArtist: 'Spotify Playlist',
            lastError: '',
          }));
        }}
        onUpdateSettings={(patch) => {
          if (
            patch.activeProfileScopeId &&
            patch.activeProfileScopeId !== (settings.activeProfileScopeId || 'default')
          ) {
            setSpotifyPlayback({
              isPlaying: false,
              isPaused: false,
              isShuffling: false,
              activePlaylistId: null,
              trackTitle: '',
              trackArtist: '',
              lastError: '',
            });
          }
          setSettings((prev) => {
            const next = { ...prev, ...patch };
            if (patch.activeProfileScopeId && !spotifyConfigs[patch.activeProfileScopeId]) {
              setSpotifyConfigs((prevCfg) => ({
                ...prevCfg,
                [patch.activeProfileScopeId!]: createInitialSpotifyConfigForUser(patch.activeProfileScopeId!),
              }));
            }
            return next;
          });
          if (patch.permissions && blockedPermission && patch.permissions[blockedPermission]) {
            setBlockedPermission(null);
          }
        }}
        onToggleDevice={(key) => setDevice((prev) => ({ ...prev, [key]: !prev[key] }))}
        onChangeVolume={(vol) => setDevice((prev) => ({ ...prev, volume: vol }))}
        onAddContact={(name, phone, nickname) =>
          setContacts((prev) => [
            ...prev,
            {
              id: `c-${Date.now()}`,
              name,
              nickname: nickname || undefined,
              aliases: [name.split(' ')[0].toLowerCase()],
              phone,
              hasWhatsApp: true,
              enabled: true,
              trusted: true,
            },
          ])
        }
        onToggleContact={(id, enabled) =>
          setContacts((prev) => prev.map((c) => (c.id === id ? { ...c, enabled } : c)))
        }
        onDeleteContact={(id) => setContacts((prev) => prev.filter((c) => c.id !== id))}
        onAddAlarm={(alarm) => setAlarms((prev) => [{ ...alarm, id: `alarm-${Date.now()}` }, ...prev])}
        onToggleAlarm={(id, enabled) =>
          setAlarms((prev) => prev.map((a) => (a.id === id ? { ...a, enabled } : a)))
        }
        onDeleteAlarm={(id) => setAlarms((prev) => prev.filter((a) => a.id !== id))}
        onPreviewVoice={() => {
          const preview = `Hello! I am ${settings.assistantName}. ${settings.preferredGreeting || 'Ready to help.'}`;
          speakResponse(preview, settings.language === 'hi' ? 'hi' : 'en');
        }}
        onUpdateProfile={(profile) => setUserProfile(profile)}
        onInstallOwnerPreset={() => {
          const now = Date.now();
          setUserProfile(createAnkitOwnerProfile(now));
          setMemories(createAnkitOwnerMemories(now));
        }}
        onResetFreshProfile={() => setUserProfile(FRESH_USER_PROFILE)}
        onApprovePendingMemory={(id) => {
          const sug = pendingMemories.find((p) => p.id === id);
          if (!sug) return;
          setMemories((prev) => [
            {
              id: `mem-${Date.now()}`,
              category: sug.category,
              key: sug.key,
              content: sug.content,
              confidence: sug.confidence,
              relevanceScore: 0.85,
              sensitive: sug.sensitive,
              createdAt: sug.createdAt,
              updatedAt: Date.now(),
            },
            ...prev.filter((m) => m.id !== sug.conflictWithId),
          ]);
          setPendingMemories((prev) => prev.filter((p) => p.id !== id));
        }}
        onRejectPendingMemory={(id) =>
          setPendingMemories((prev) => prev.filter((p) => p.id !== id))
        }
        onDeleteMemory={(id) => setMemories((prev) => prev.filter((m) => m.id !== id))}
        onApproveKnowledgeBatch={(doc, recs, replacingDocId) => {
          setKnowledgeDocuments((prev) => {
            const withoutReplaced = replacingDocId ? prev.filter((d) => d.id !== replacingDocId) : prev;
            return [doc, ...withoutReplaced.filter((d) => d.id !== doc.id)];
          });
          setKnowledgeRecords((prev) => {
            const cleaned = replacingDocId
              ? prev.filter((r) => r.documentId !== replacingDocId && r.documentId !== doc.id)
              : prev.filter((r) => r.documentId !== doc.id);
            return [...recs, ...cleaned];
          });
        }}
        onToggleKnowledgeDoc={(docId, enabled) => {
          setKnowledgeDocuments((prev) =>
            prev.map((d) =>
              d.id === docId ? { ...d, enabled, status: enabled ? 'indexed' : 'disabled', updatedAt: Date.now() } : d,
            ),
          );
          setKnowledgeRecords((prev) =>
            prev.map((r) => (r.documentId === docId ? { ...r, enabled, updatedAt: Date.now() } : r)),
          );
        }}
        onReprocessKnowledgeDoc={(docId) => {
          setKnowledgeRecords((prev) => {
            const target = prev.filter((r) => r.documentId === docId);
            const rest = prev.filter((r) => r.documentId !== docId);
            return [...rebuildKnowledgeIndexForRecords(target), ...rest];
          });
          setKnowledgeDocuments((prev) =>
            prev.map((d) => (d.id === docId ? { ...d, indexStatus: 'indexed', updatedAt: Date.now() } : d)),
          );
        }}
        onDeleteKnowledgeDoc={(docId, deleteRecords) => {
          setKnowledgeDocuments((prev) => prev.filter((d) => d.id !== docId));
          if (deleteRecords) {
            setKnowledgeRecords((prev) => prev.filter((r) => r.documentId !== docId));
          }
        }}
        onDeleteKnowledgeRecord={(recId) => {
          setKnowledgeRecords((prev) => {
            const target = prev.find((r) => r.id === recId);
            const next = prev.filter((r) => r.id !== recId);
            if (target) {
              const remainingCount = next.filter((r) => r.documentId === target.documentId).length;
              setKnowledgeDocuments((docs) =>
                docs.map((d) => (d.id === target.documentId ? { ...d, recordCount: remainingCount } : d)),
              );
            }
            return next;
          });
        }}
        onRebuildKnowledgeIndex={() => {
          setKnowledgeRecords((prev) => rebuildKnowledgeIndexForRecords(prev));
          setKnowledgeDocuments((prev) =>
            prev.map((d) => ({ ...d, indexStatus: 'indexed', updatedAt: Date.now() })),
          );
        }}
        onClearKnowledgeBase={() => {
          const scopeId = settings.activeProfileScopeId || 'default';
          setKnowledgeDocuments((prev) => prev.filter((d) => d.profileScopeId !== scopeId));
          setKnowledgeRecords((prev) => prev.filter((r) => r.profileScopeId !== scopeId));
        }}
        onRunRoutine={(routine) => {
          executeRoutineActions(routine);
          setLatestResponse(`Routine "${routine.name}" activated.`);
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
                className="px-3 py-1.5 rounded-lg text-xs border border-slate-700 text-slate-300 min-h-[40px]"
              >
                Cancel
              </button>
              <button
                type="button"
                onClick={() => {
                  setNotes((prev) => prev.filter((n) => n.id !== deleteNoteTarget.id));
                  setDeleteNoteTarget(null);
                }}
                className="px-3 py-1.5 rounded-lg text-xs bg-rose-600 text-white min-h-[40px]"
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
            <p className="text-xs text-slate-400">
              Clears conversation history, personal memories, profile, notes, tasks, and custom settings.
            </p>
            <div className="flex justify-end gap-2">
              <button
                type="button"
                onClick={() => setConfirmClearAll(false)}
                className="px-3 py-1.5 rounded-lg text-xs border border-slate-700 text-slate-300 min-h-[40px]"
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
                  setUserProfile(FRESH_USER_PROFILE);
                  setMemories([]);
                  setPendingMemories([]);
                  setKnowledgeDocuments([]);
                  setKnowledgeRecords([]);
                  setSpotifyConfigs(createDefaultSpotifyConfigsMap());
                  setSpotifyPlayback({
                    isPlaying: false,
                    isPaused: false,
                    isShuffling: false,
                    activePlaylistId: null,
                    trackTitle: '',
                    trackArtist: '',
                    lastError: '',
                  });
                  setPendingFlow(null);
                  setBlockedPermission(null);
                  setConfirmClearAll(false);
                  setLatestResponse('Local memory cleared.');
                }}
                className="px-3 py-1.5 rounded-lg text-xs bg-rose-600 text-white min-h-[40px]"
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
