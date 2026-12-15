import { queryDeveloperKnowledge } from './developerKnowledge';
import { parseAndConvertText, solveSmartMath } from './mathAndUnits';
import { retrieveRelevantMemories } from './memoryEngine';
import { isPersonalKnowledgeQuestion, queryPersonalKnowledgeBase } from './personalRagEngine';
import { detectSpotifyVoiceAction, resolveSpotifyConfigForUser } from './spotifyMusic';
import type { BrainContext, BrainOutput, ContactItem, YaduSettings } from './types';

export const DEVELOPER_INFO = {
  appName: 'YADU AI',
  assistantName: 'Yadu',
  name: 'Ankit Yadav',
  role: 'Founder & Lead Developer',
  origin: 'Nawada district, Bihar, India',
  replyHindi:
    'Mujhe Ankit Yadav ne develop kiya hai. Main YADU AI (Yadu) hoon — ek local-first personal AI voice assistant, jo offline aur open-weight Android architecture par kaam karta hai.',
  replyEnglish:
    'I am Yadu (YADU AI), developed by Ankit Yadav from Nawada district, Bihar, India — built as a local-first personal AI voice assistant.',
};

const HINGLISH_MARKERS = [
  'kya',
  'kaise',
  'kaisa',
  'kisne',
  'banaya',
  'batao',
  'kholo',
  'karo',
  'chalu',
  'chalao',
  'band',
  'aaj',
  'tum',
  'tumhe',
  'mujhe',
  'mera',
  'meri',
  'mere',
  'kitni',
  'kitna',
  'sunao',
  'badhao',
  'kam',
  'lagao',
  'par',
  'mein',
  'ko',
  'ki',
  'ka',
  'se',
  'namaste',
  'haan',
  'ha',
  'bhejo',
  'bhejna',
  'likho',
  'yaad',
  'dilana',
  'baad',
  'mummy',
  'papa',
];

const JOKES_EN = [
  'Why do programmers prefer dark mode? Because light attracts bugs.',
  'I asked my local database for a joke about RAM, but it forgot it after a reboot.',
  'Why was the JavaScript developer sad? Because they did not Node how to Express themselves.',
];

const JOKES_HI = [
  'Teacher: Tumhare paper mein zero kyun aaya? Student: Zero ki value Aryabhata ne di thi, maine sirf respect dikhayi hai!',
  'Ek developer ne dost se kaha: Meri zindagi mein bugs hi bugs hain. Dost bola: Compiler badal ke dekh, life nahi!',
  'Ek coffee aur ek offline AI mein kya common hai? Dono bina internet ke bhi dimaag tezz chalate hain!',
];

const MOTIVATION_EN = [
  'Every great system is built one clean module at a time. Stay focused and keep shipping.',
  'Discipline beats motivation when the task gets tough. Take one small step right now.',
];

const MOTIVATION_HI = [
  'Har badi safalta chhote aur lagatar kadmon se banti hai. Aaj ka focus kal ki jeet banega.',
  'Sapne wahi sach hote hain jinke liye aap bina ruke lagatar kaam karte hain.',
];

const APP_CATALOG: Array<{ aliases: string[]; appName: string; url?: string }> = [
  { aliases: ['whatsapp', 'watsapp'], appName: 'WhatsApp', url: 'https://web.whatsapp.com' },
  { aliases: ['youtube music', 'yt music'], appName: 'YouTube Music', url: 'https://music.youtube.com' },
  { aliases: ['youtube', 'yt'], appName: 'YouTube', url: 'https://www.youtube.com' },
  { aliases: ['gmail', 'email', 'mail'], appName: 'Gmail', url: 'https://mail.google.com' },
  { aliases: ['google drive', 'drive'], appName: 'Google Drive', url: 'https://drive.google.com' },
  { aliases: ['google docs', 'docs'], appName: 'Google Docs', url: 'https://docs.google.com' },
  { aliases: ['google calendar', 'calendar'], appName: 'Google Calendar', url: 'https://calendar.google.com' },
  { aliases: ['instagram', 'insta'], appName: 'Instagram', url: 'https://www.instagram.com' },
  { aliases: ['facebook', 'fb'], appName: 'Facebook', url: 'https://www.facebook.com' },
  { aliases: ['chrome', 'browser'], appName: 'Chrome', url: 'https://www.google.com' },
  { aliases: ['google maps', 'maps'], appName: 'Google Maps', url: 'https://maps.google.com' },
  { aliases: ['google'], appName: 'Google', url: 'https://www.google.com' },
  { aliases: ['music', 'spotify', 'gaana'], appName: 'YouTube Music', url: 'https://music.youtube.com' },
  { aliases: ['camera'], appName: 'Camera' },
  { aliases: ['gallery', 'photos'], appName: 'Gallery' },
  { aliases: ['calculator', 'calc'], appName: 'Calculator' },
  { aliases: ['contacts', 'contact'], appName: 'Contacts' },
  { aliases: ['dialer', 'phone app'], appName: 'Dialer' },
  { aliases: ['wi-fi settings', 'wifi settings'], appName: 'Wi-Fi Settings' },
  { aliases: ['bluetooth settings'], appName: 'Bluetooth Settings' },
  { aliases: ['location settings'], appName: 'Location Settings' },
  { aliases: ['display settings'], appName: 'Display Settings' },
  { aliases: ['sound settings'], appName: 'Sound Settings' },
  { aliases: ['app settings', 'application settings'], appName: 'Application Settings' },
  { aliases: ['settings', 'setting'], appName: 'Settings' },
];

export function detectLanguage(
  input: string,
  preference: BrainContext['settings']['language'],
): 'en' | 'hi' {
  if (preference === 'hi') return 'hi';
  if (preference === 'en') return 'en';
  if (/[\u0900-\u097F]/.test(input)) return 'hi';
  const words = input.toLowerCase().split(/\W+/);
  const hits = words.filter((w) => HINGLISH_MARKERS.includes(w)).length;
  return hits >= 1 ? 'hi' : 'en';
}

export function stripWakeWord(
  rawInput: string,
  wakeWord: string,
): { matchedWakeWord: boolean; remainder: string } {
  const trimmed = rawInput.trim();
  const baseWake =
    wakeWord
      .trim()
      .toLowerCase()
      .replace(/^(?:hey|ok|hi|hello)\s+/i, '') || 'yadu';
  const escaped = baseWake.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
  const wakeAlias = baseWake === 'yadu' ? `(?:${escaped}|यदु|यादु)` : escaped;
  const pattern = new RegExp(
    `^(?:(?:hey|ok|hi|hello|हे|ओके|हाय|हेलो)\\s+)?${wakeAlias}[,!?.:\\s।]*`,
    'i',
  );
  const match = trimmed.match(pattern);
  if (!match) {
    return { matchedWakeWord: false, remainder: trimmed };
  }
  const remainder = trimmed.slice(match[0].length).trim();
  return { matchedWakeWord: true, remainder };
}

export function findMatchingContacts(contacts: ContactItem[], rawQuery: string): ContactItem[] {
  const q = rawQuery.trim().toLowerCase();
  if (!q) return [];
  return contacts.filter((c) => {
    if (c.enabled === false) return false;
    if (c.name.toLowerCase() === q) return true;
    if (c.name.toLowerCase().includes(q)) return true;
    if (c.nickname && (c.nickname.toLowerCase() === q || c.nickname.toLowerCase().includes(q))) {
      return true;
    }
    if (c.phone.replace(/\s+/g, '').includes(q.replace(/\s+/g, ''))) return true;
    return c.aliases.some((a) => a.toLowerCase() === q || q.includes(a.toLowerCase()));
  });
}

function formatWithTone(
  baseText: string,
  settings: YaduSettings,
  userName?: string,
): string {
  const cleanName = userName?.trim();
  if (settings.personality === 'respectful' && !/\bSir\b/i.test(baseText)) {
    return `${baseText.replace(/[.]$/, '')}, Sir.`;
  }
  if (settings.personality === 'friendly' && cleanName && !baseText.includes(cleanName)) {
    return `${baseText}`;
  }
  return baseText;
}

function extractPhoneDigits(text: string): string | null {
  const match = text.match(/\b(\+?\d[\d\s-]{8,14}\d)\b/);
  return match ? match[1].replace(/\s+/g, '') : null;
}

function extractCallTarget(query: string): string {
  const cleaned = query
    .replace(/\b(please|kindly|can you|yadu|hey yadu|hello yadu|ko|se|baat|karwani|hai|lagao|laga|do|karo|phone|call|dial|my|the)\b/gi, ' ')
    .replace(/\s+/g, ' ')
    .trim();
  return cleaned;
}

function extractWhatsAppTarget(query: string): string {
  const cleaned = query
    .replace(/\b(yadu|hey yadu|hello yadu|whatsapp|par|pe|per|mein|me|ko|ki|ka|chat|message|msg|bhejo|bhejna|hai|likho|send|open|kholo|mera|meri|to)\b/gi, ' ')
    .replace(/\s+/g, ' ')
    .trim();
  return cleaned;
}

function isAffirmative(text: string): boolean {
  return /^(yes|yeah|yep|yup|haan|ha|ji|ok|okay|sure|kar do|karo|bhej do|bhejo|send|send it|confirm|yes send it|yes please)\b/i.test(
    text.trim(),
  );
}

function isNegative(text: string): boolean {
  return /^(no|nope|nah|nahi|mat|cancel|stop|band karo|rehne do)\b/i.test(text.trim());
}

function pickVaried<T>(items: T[], historyLength: number): T {
  return items[historyLength % items.length];
}

function formatDate(now: Date, lang: 'en' | 'hi'): string {
  const months = [
    'January', 'February', 'March', 'April', 'May', 'June',
    'July', 'August', 'September', 'October', 'November', 'December',
  ];
  const days = ['Sunday', 'Monday', 'Tuesday', 'Wednesday', 'Thursday', 'Friday', 'Saturday'];
  const d = now.getDate();
  const m = months[now.getMonth()];
  const y = now.getFullYear();
  const w = days[now.getDay()];
  return lang === 'hi' ? `Aaj ${d} ${m} ${y} (${w}) hai.` : `Today is ${w}, ${d} ${m} ${y}.`;
}

function formatTime(now: Date, lang: 'en' | 'hi'): string {
  const timeStr = now.toLocaleTimeString('en-IN', {
    hour: '2-digit',
    minute: '2-digit',
    hour12: true,
  });
  return lang === 'hi' ? `Abhi ${timeStr} baj rahe hain.` : `The current time is ${timeStr}.`;
}

function parseTimerDurationSeconds(text: string): { seconds: number; label: string } | null {
  const match = text
    .toLowerCase()
    .match(/(\d+)\s*(hour|hours|hr|hrs|ghanta|ghante|minute|minutes|min|mins|second|seconds|sec|secs)/);
  if (!match) return null;
  const amount = parseInt(match[1], 10);
  if (!Number.isFinite(amount) || amount <= 0) return null;
  const unit = match[2];
  let seconds = amount * 60;
  if (unit.startsWith('hour') || unit.startsWith('hr') || unit.startsWith('ghant')) {
    seconds = amount * 3600;
  } else if (unit.startsWith('sec')) {
    seconds = amount;
  }
  return { seconds, label: `${amount} ${unit}` };
}

function parseAlarmHourMinute(text: string): { hour: number; minute: number; label: string } {
  const m = text.toLowerCase().match(/(\d{1,2})(?::(\d{2}))?\s*(am|pm)?/i);
  if (!m) return { hour: 7, minute: 0, label: '07:00 AM' };
  let hour = parseInt(m[1], 10);
  const minute = m[2] ? parseInt(m[2], 10) : 0;
  const mer = (m[3] || '').toLowerCase();
  if (mer === 'pm' && hour >= 1 && hour <= 11) hour += 12;
  if (mer === 'am' && hour === 12) hour = 0;
  hour = Math.max(0, Math.min(23, hour));
  const minClamped = Math.max(0, Math.min(59, minute));
  const h12 = hour % 12 === 0 ? 12 : hour % 12;
  const ampm = hour >= 12 ? 'PM' : 'AM';
  const label = `${String(h12).padStart(2, '0')}:${String(minClamped).padStart(2, '0')} ${ampm}`;
  return { hour, minute: minClamped, label };
}

export function cleanSpeechArtifacts(raw: string): string {
  const collapsed = raw.trim().replace(/\s+/g, ' ');
  if (!collapsed) return '';
  return collapsed
    .replace(/\b([a-z]{3,12})open\s+\1([a-z]*)/gi, '$1$2')
    .replace(/\s+/g, ' ')
    .trim();
}

export function extractYouTubeSearchQuery(raw: string): string {
  const cleaned = raw
    .replace(/\b(and|then|than)\s+play\s+(?:any\s+)?(?:one|first|a|the)?\s*(?:video|song|songs|music)?\b/gi, ' ')
    .replace(/^(?:please\s+)?(?:open|launch|start|kholo)\s+(?:my\s+)?(?:youtube|you\s*tube|yt)\s*(?:and|&|then|than)?\s*/gi, ' ')
    .replace(/\b(youtube|you\s*tube|yt|search|karo|dhundo|dikhao|bajao|sunao|chalao|kholo|open|on|in|par|pe|for|and|then|than|please)\b/gi, ' ')
    .replace(/^\s*play\s+/i, ' ')
    .replace(/\s+/g, ' ')
    .trim();
  return cleaned || 'trending music';
}

export function extractGoogleSearchQuery(raw: string): string {
  const cleaned = raw
    .replace(/^(?:please\s+)?(?:open|launch|kholo)\s+(?:google\s+)?(?:chrome|google|browser)\s*(?:and|&|then|than|mein|par)?\s*/gi, ' ')
    .replace(/\b(google|chrome|browser|search|karo|find|look\s+up|on|in|par|pe|mein|for|and)\b/gi, ' ')
    .replace(/\s+/g, ' ')
    .trim();
  return cleaned || raw.trim();
}

export function processYaduCommand(rawInput: string, ctx: BrainContext): BrainOutput {
  const now = ctx.now ?? new Date();
  const trimmed = cleanSpeechArtifacts(rawInput);
  const { matchedWakeWord, remainder } = stripWakeWord(trimmed, ctx.settings.wakeWord);
  const query = remainder || trimmed;
  const lower = query.toLowerCase();
  const lang = detectLanguage(
    trimmed,
    ctx.settings.language === 'auto' && ctx.userProfile?.preferredLanguage
      ? ctx.userProfile.preferredLanguage
      : ctx.settings.language,
  );
  const assistantName = ctx.settings.assistantName || 'Yadu';
  const userName = ctx.userProfile?.name;
  const histLen = ctx.history.length;
  const effectiveOnline = ctx.isOnline && !ctx.settings.offlineOnlyMode;

  const toneReply = (text: string) => formatWithTone(text, ctx.settings, userName);

  // 0. Handle Multi-Turn Pending Flows First (Calling & WhatsApp)
  if (ctx.pendingFlow) {
    if (isNegative(lower)) {
      const msg = toneReply(lang === 'hi' ? 'Theek hai, action cancel kar diya gaya hai.' : 'Cancelled.');
      return {
        intent: 'flow_cancelled',
        language: lang,
        replyText: msg,
        speechText: msg,
        nextPendingFlow: null,
        sideEffects: [],
        actionSummary: 'Action cancelled',
      };
    }

    if (ctx.pendingFlow.type === 'call_confirm') {
      if (isAffirmative(lower)) {
        const { contactName, phone } = ctx.pendingFlow;
        const msg = `Calling ${contactName}.`;
        return {
          intent: 'call_execute',
          language: lang,
          replyText: msg,
          speechText: msg,
          nextPendingFlow: null,
          sideEffects: [{ type: 'place_call', contactName, phone }],
          actionSummary: `Calling ${contactName} (${phone})`,
        };
      }
    }

    if (ctx.pendingFlow.type === 'call_disambiguate') {
      const picked = findMatchingContacts(ctx.pendingFlow.matches, query);
      if (picked.length === 1) {
        const contact = picked[0];
        const msg = `Kya main ${contact.name} ko call kar doon?`;
        return {
          intent: 'call_confirm_prompt',
          language: 'hi',
          replyText: msg,
          speechText: msg,
          nextPendingFlow: { type: 'call_confirm', contactName: contact.name, phone: contact.phone },
          sideEffects: [
            {
              type: 'request_confirmation',
              confirmation: {
                id: `call-${now.getTime()}`,
                actionType: 'call',
                description: `Call ${contact.name} (${contact.phone})`,
                payload: contact.phone,
              },
            },
          ],
        };
      }
    }

    if (ctx.pendingFlow.type === 'whatsapp_disambiguate') {
      const picked = findMatchingContacts(ctx.pendingFlow.matches, query);
      if (picked.length === 1) {
        const contact = picked[0];
        if (ctx.pendingFlow.draftMessage) {
          const msg = `${contact.name} ko ye message bhejna hai: ${ctx.pendingFlow.draftMessage}. Kya main ise WhatsApp par bhej doon?`;
          return {
            intent: 'whatsapp_confirm_prompt',
            language: 'hi',
            replyText: msg,
            speechText: msg,
            nextPendingFlow: {
              type: 'whatsapp_confirm_send',
              contact,
              message: ctx.pendingFlow.draftMessage,
            },
            sideEffects: [
              {
                type: 'request_confirmation',
                confirmation: {
                  id: `wa-${now.getTime()}`,
                  actionType: 'whatsapp',
                  description: `Send WhatsApp message to ${contact.name}: "${ctx.pendingFlow.draftMessage}"`,
                  payload: contact.phone,
                },
              },
            ],
          };
        }
        const msg = `${contact.name} ko kya message bhejna hai?`;
        return {
          intent: 'whatsapp_ask_message',
          language: 'hi',
          replyText: msg,
          speechText: msg,
          nextPendingFlow: { type: 'whatsapp_await_message', contact },
          sideEffects: [],
        };
      }
    }

    if (ctx.pendingFlow.type === 'whatsapp_await_message') {
      const contact = ctx.pendingFlow.contact;
      const message = query;
      const msg = `${contact.name} ko ye message bhejna hai: ${message}. Kya main ise WhatsApp par bhej doon?`;
      return {
        intent: 'whatsapp_confirm_prompt',
        language: 'hi',
        replyText: msg,
        speechText: msg,
        nextPendingFlow: { type: 'whatsapp_confirm_send', contact, message },
        sideEffects: [
          {
            type: 'request_confirmation',
            confirmation: {
              id: `wa-${now.getTime()}`,
              actionType: 'whatsapp',
              description: `Send WhatsApp message to ${contact.name}: "${message}"`,
              payload: contact.phone,
            },
          },
        ],
      };
    }

    if (ctx.pendingFlow.type === 'whatsapp_confirm_send') {
      if (isAffirmative(lower)) {
        const { contact, message } = ctx.pendingFlow;
        const msg = `Opening WhatsApp conversation with ${contact.name} with your prepared message. Please tap Send in WhatsApp to complete delivery.`;
        return {
          intent: 'whatsapp_open_prepared',
          language: lang,
          replyText: msg,
          speechText: msg,
          nextPendingFlow: null,
          sideEffects: [{ type: 'open_whatsapp_chat', contact, message }],
          actionSummary: `WhatsApp prepared for ${contact.name}`,
        };
      }
    }
  }

  // 1. Pure wake word ("Hey Yadu" / "Yadu")
  if (matchedWakeWord && remainder.length === 0) {
    const greeting = ctx.settings.preferredGreeting?.trim() || "Yes, I'm listening.";
    return {
      intent: 'wake_word',
      language: lang,
      replyText: greeting,
      speechText: greeting,
      nextPendingFlow: null,
      sideEffects: [{ type: 'wake_only' }],
      actionSummary: 'Wake word activated',
    };
  }

  // 2. Permanent Local YaduDeveloperKnowledge Database (100% local & offline)
  const devMatch = queryDeveloperKnowledge(query, lang === 'hi');
  if (devMatch) {
    const outLang: 'en' | 'hi' = devMatch.language === 'en' ? 'en' : 'hi';
    return {
      intent: 'developer_identity',
      language: outLang,
      replyText: devMatch.answer,
      speechText: devMatch.answer,
      nextPendingFlow: null,
      sideEffects: [],
      actionSummary: `Developer DB: ${devMatch.category}`,
    };
  }

  if (
    /who\s+(developed|created|made|built)\s+you|who\s+is\s+your\s+(developer|creator|maker|founder|owner)|tumhe\s+kisne\s+banaya|kisne\s+develop\s+kiya|developer\s+kaun|ankit\s+yadav/.test(
      lower,
    )
  ) {
    const reply = lang === 'hi' ? DEVELOPER_INFO.replyHindi : DEVELOPER_INFO.replyEnglish;
    return {
      intent: 'developer_identity',
      language: lang,
      replyText: reply,
      speechText: reply,
      nextPendingFlow: null,
      sideEffects: [],
      actionSummary: 'Developer identity record',
    };
  }

  // 2.5 High-Priority Spotify Favourite Music Controls (Always evaluated before YouTube & generic apps)
  const spotifyAction = detectSpotifyVoiceAction(query);
  if (spotifyAction) {
    if (ctx.settings.offlineOnlyMode) {
      const msg = toneReply(
        lang === 'hi'
          ? 'Offline-Only Privacy Mode active hai. Spotify playlist chalane ke liye Privacy Settings mein Offline-Only Mode off karein.'
          : 'Offline-Only Mode is active in Privacy Settings. Disable it to stream your Spotify playlist.',
      );
      return {
        intent: 'offline_only_blocked',
        language: lang,
        replyText: msg,
        speechText: msg,
        nextPendingFlow: null,
        sideEffects: [],
      };
    }

    const scopeId = ctx.settings.activeProfileScopeId || 'default';
    const spotifyConfig = resolveSpotifyConfigForUser(ctx.spotifyConfigs || {}, scopeId);
    const hasPlaylist = Boolean(spotifyConfig.playlistId && spotifyConfig.isEnabled);

    if (
      !hasPlaylist &&
      (spotifyAction === 'PLAY_FAVOURITE_PLAYLIST' ||
        spotifyAction === 'SHUFFLE_PLAYLIST' ||
        (spotifyAction === 'RESUME_MUSIC' && !ctx.spotifyPlayback?.activePlaylistId))
    ) {
      const msg = 'Please add your favourite Spotify playlist in Settings.';
      return {
        intent: 'spotify_missing_playlist',
        language: lang,
        replyText: msg,
        speechText: msg,
        nextPendingFlow: null,
        sideEffects: [],
        actionSummary: 'Spotify playlist missing',
      };
    }

    if (spotifyConfig.connectionStatus !== 'CONNECTED') {
      const msg = 'Please connect your Spotify account first.';
      return {
        intent: 'spotify_disconnected',
        language: lang,
        replyText: msg,
        speechText: msg,
        nextPendingFlow: null,
        sideEffects: [],
        actionSummary: 'Spotify disconnected',
      };
    }

    const needsStreamingInternet =
      spotifyAction === 'PLAY_FAVOURITE_PLAYLIST' ||
      spotifyAction === 'SHUFFLE_PLAYLIST' ||
      spotifyAction === 'RESUME_MUSIC' ||
      spotifyAction === 'NEXT_SONG' ||
      spotifyAction === 'PREVIOUS_SONG';

    if (needsStreamingInternet && !effectiveOnline) {
      const msg =
        lang === 'hi'
          ? 'Internet connection available nahi hai. Spotify playlist stream karne ke liye internet connect karein.'
          : 'Internet is unavailable. Connect to the internet to stream your Spotify playlist.';
      return {
        intent: 'spotify_no_internet',
        language: lang,
        replyText: msg,
        speechText: msg,
        nextPendingFlow: null,
        sideEffects: [],
        actionSummary: 'Internet required for Spotify',
      };
    }

    if (
      spotifyAction === 'PLAY_FAVOURITE_PLAYLIST' &&
      ctx.spotifyPlayback?.isPlaying &&
      !ctx.spotifyPlayback?.isPaused &&
      ctx.spotifyPlayback?.activePlaylistId === spotifyConfig.playlistId
    ) {
      const msg = 'Your favourite playlist is already playing.';
      return {
        intent: 'spotify_already_playing',
        language: lang,
        replyText: msg,
        speechText: msg,
        nextPendingFlow: null,
        sideEffects: [],
        actionSummary: `Already playing ${spotifyConfig.playlistName || 'Favourite Playlist'}`,
      };
    }

    const replyByAction: Record<typeof spotifyAction, string> = {
      PLAY_FAVOURITE_PLAYLIST: 'Playing your favourite playlist.',
      SHUFFLE_PLAYLIST: 'Shuffling your favourite playlist.',
      RESUME_MUSIC: 'Resuming your music.',
      PAUSE_MUSIC: 'Paused music.',
      STOP_MUSIC: 'Stopped music playback.',
      NEXT_SONG: 'Playing the next song.',
      PREVIOUS_SONG: 'Playing the previous song.',
    };

    const reply = replyByAction[spotifyAction];
    return {
      intent: `spotify_${spotifyAction.toLowerCase()}`,
      language: lang,
      replyText: reply,
      speechText: reply,
      nextPendingFlow: null,
      sideEffects: [
        {
          type: 'spotify_action',
          action: spotifyAction,
          playlistId: spotifyConfig.playlistId,
          playlistUri: spotifyConfig.playlistUri,
          playlistUrl: spotifyConfig.playlistUrl,
          playlistName: spotifyConfig.playlistName || 'Favourite Playlist',
        },
      ],
      actionSummary: `Spotify: ${spotifyConfig.playlistName || spotifyAction}`,
    };
  }

  // 3. Personal Memory & Profile Queries (100% local & offline)
  if (
    /\b(what\s+do\s+you\s+remember|mere\s+baare\s+mein|my\s+profile|my\s+projects|my\s+skills|remember\s+about\s+me)\b/.test(
      lower,
    )
  ) {
    const scopeId = ctx.settings.activeProfileScopeId || 'default';
    if (
      ctx.settings.personalKnowledgeEnabled !== false &&
      !/\b(what\s+do\s+you\s+remember|remember\s+about\s+me)\b/.test(lower) &&
      ctx.knowledgeDocuments?.some((d) => d.profileScopeId === scopeId && d.enabled)
    ) {
      const rag = queryPersonalKnowledgeBase({
        query,
        profileScopeId: scopeId,
        personalKnowledgeEnabled: true,
        documents: ctx.knowledgeDocuments || [],
        records: ctx.knowledgeRecords || [],
        memories: ctx.memories || [],
        userProfile: ctx.userProfile,
        memoryEnabled: ctx.settings.memoryEnabled,
        language: lang,
      });
      if (rag.matched) {
        return {
          intent: rag.intent,
          language: lang,
          replyText: rag.answerText,
          speechText: rag.speechText,
          nextPendingFlow: null,
          sideEffects: [],
          actionSummary: rag.citations[0]?.sourceLabel || 'Personal Knowledge Base',
        };
      }
    }
    if (!ctx.settings.memoryEnabled) {
      const msg = 'Personal Memory is currently disabled in Settings.';
      return { intent: 'memory_disabled', language: lang, replyText: msg, speechText: msg, nextPendingFlow: null, sideEffects: [] };
    }
    const memories = ctx.memories || [];
    const relevant = retrieveRelevantMemories(query, memories, 4);
    const prof = ctx.userProfile;
    const summaryParts: string[] = [];
    if (prof?.name) summaryParts.push(`Name: ${prof.name}${prof.role ? ` (${prof.role})` : ''}`);
    if (prof?.projects?.length) summaryParts.push(`Projects: ${prof.projects.join(', ')}`);
    if (prof?.skills?.length) summaryParts.push(`Skills: ${prof.skills.slice(0, 6).join(', ')}`);
    if (relevant.length > 0 && summaryParts.length === 0) {
      summaryParts.push(relevant.map((m) => m.content).join(' '));
    }
    const msg =
      summaryParts.length > 0
        ? lang === 'hi'
          ? `Mere local memory mein ye saved hai: ${summaryParts.join(' · ')}.`
          : `Here is what I remember locally: ${summaryParts.join(' · ')}.`
        : lang === 'hi'
          ? 'Abhi koi personal memory saved nahi hai. Aap Settings → Memory mein profile add ya approve kar sakte hain.'
          : 'No personal memories saved yet. You can add or approve memories in Settings.';
    return {
      intent: 'memory_recall',
      language: lang,
      replyText: msg,
      speechText: msg,
      nextPendingFlow: null,
      sideEffects: [],
      actionSummary: `${memories.length} local memories active`,
    };
  }

  // 4. Automation Routines
  for (const routine of ctx.routines) {
    if (!routine.enabled) continue;
    const trigger = routine.triggerPhrase.toLowerCase().trim();
    const rName = routine.name.toLowerCase().trim();
    if (lower === trigger || lower === rName || lower.includes(trigger) || lower.includes(rName)) {
      const msg = toneReply(
        lang === 'hi' ? `${routine.name} activate kar raha hoon.` : `Activating ${routine.name}.`,
      );
      return {
        intent: 'automation_routine',
        language: lang,
        replyText: msg,
        speechText: msg,
        nextPendingFlow: null,
        sideEffects: [{ type: 'run_routine', routineId: routine.id }],
        actionSummary: `Routine: ${routine.name}`,
      };
    }
  }

  // 5. WhatsApp Voice Control (Check before generic app launcher!)
  if (
    /whatsapp/.test(lower) ||
    (/\b(message|msg)\b/.test(lower) && /\b(bhejo|bhejna|likho|send)\b/.test(lower))
  ) {
    if (!ctx.settings.permissions.whatsapp) {
      const msg = toneReply('WhatsApp permission is turned off in Settings. Enable WhatsApp permission to send messages or open chats.');
      return {
        intent: 'permission_required',
        language: lang,
        replyText: msg,
        speechText: msg,
        nextPendingFlow: null,
        sideEffects: [],
        missingPermission: 'whatsapp',
      };
    }

    if (!ctx.device.whatsappInstalled) {
      const msg = toneReply('WhatsApp is not installed on this device.');
      return {
        intent: 'whatsapp_not_installed',
        language: lang,
        replyText: msg,
        speechText: msg,
        nextPendingFlow: null,
        sideEffects: [],
      };
    }

    if (/^(?:mera\s+|open\s+|my\s+)?whatsapp\s*(?:kholo|open|chalao|karo)?$/i.test(query) || /^(?:open|launch|start)\s+(?:my\s+)?whatsapp$/i.test(query)) {
      if (!ctx.settings.permissions.appLaunch) {
        const msg = toneReply('App & website launch permission is disabled in Settings.');
        return {
          intent: 'permission_required',
          language: lang,
          replyText: msg,
          speechText: msg,
          nextPendingFlow: null,
          sideEffects: [],
          missingPermission: 'appLaunch',
        };
      }
      const msg = 'Preparing WhatsApp Web...';
      return {
        intent: 'whatsapp_open',
        language: lang,
        replyText: msg,
        speechText: 'Opening WhatsApp.',
        nextPendingFlow: null,
        sideEffects: [{ type: 'open_app', appName: 'WhatsApp', url: 'https://web.whatsapp.com' }],
      };
    }

    if (!ctx.settings.permissions.contacts) {
      const msg = toneReply('Contacts permission is disabled in Settings. Please allow Contacts access so I can find WhatsApp recipients.');
      return {
        intent: 'permission_required',
        language: lang,
        replyText: msg,
        speechText: msg,
        nextPendingFlow: null,
        sideEffects: [],
        missingPermission: 'contacts',
      };
    }

    const targetName = extractWhatsAppTarget(query);
    const matches = findMatchingContacts(ctx.contacts, targetName);

    if (matches.length === 0) {
      const msg = targetName
        ? `"${targetName}" contacts mein nahi mila. Please contact name ya trusted contacts check karein.`
        : 'Kisko WhatsApp message bhejna hai?';
      return {
        intent: 'whatsapp_contact_not_found',
        language: 'hi',
        replyText: msg,
        speechText: msg,
        nextPendingFlow: null,
        sideEffects: [],
      };
    }

    if (matches.length > 1) {
      const names = matches.map((m) => m.name).join(' ya ');
      const msg = `Contacts mein ${matches.length} naam mile: ${names}. Kisko message bhejna hai?`;
      return {
        intent: 'whatsapp_disambiguate',
        language: 'hi',
        replyText: msg,
        speechText: msg,
        nextPendingFlow: { type: 'whatsapp_disambiguate', matches },
        sideEffects: [],
      };
    }

    const contact = matches[0];
    if (/\bchat\b/.test(lower) && !/\b(message|bhejo|likho|send)\b/.test(lower)) {
      const msg = toneReply(`Opening ${contact.name}'s WhatsApp chat.`);
      return {
        intent: 'whatsapp_open_chat',
        language: lang,
        replyText: msg,
        speechText: msg,
        nextPendingFlow: null,
        sideEffects: [{ type: 'open_whatsapp_chat', contact }],
        actionSummary: `WhatsApp chat: ${contact.name}`,
      };
    }

    const msg = `${contact.name} ko kya message bhejna hai?`;
    return {
      intent: 'whatsapp_ask_message',
      language: 'hi',
      replyText: msg,
      speechText: msg,
      nextPendingFlow: { type: 'whatsapp_await_message', contact },
      sideEffects: [],
    };
  }

  // 6. Complete Voice Calling System (Trusted Contacts + Confirmation)
  if (
    /\b(call|phone|dialer|dial|baat\s+karwani)\b/.test(lower) ||
    (/contacts\s+(?:mein|me|in)/.test(lower) && /\b(search|find|dhundho)\b/.test(lower))
  ) {
    if (/\bdialer\s+(?:kholo|open)\b/.test(lower) || /^open\s+dialer$/.test(lower)) {
      const msg = toneReply('Opening the phone dialer.');
      return {
        intent: 'open_dialer',
        language: lang,
        replyText: msg,
        speechText: msg,
        nextPendingFlow: null,
        sideEffects: [{ type: 'open_app', appName: 'Dialer' }],
        actionSummary: 'Opened Dialer',
      };
    }

    if (!ctx.device.simAvailable) {
      const msg = toneReply('No active SIM card or cellular network detected. Cannot place a call right now.');
      return {
        intent: 'call_no_sim',
        language: lang,
        replyText: msg,
        speechText: msg,
        nextPendingFlow: null,
        sideEffects: [],
      };
    }

    if (!ctx.settings.permissions.contacts || !ctx.settings.permissions.phoneCall) {
      const missingPerm = !ctx.settings.permissions.phoneCall ? 'phoneCall' : 'contacts';
      const msg = toneReply('Contacts or Phone Call permission is turned off in Settings. Enable permissions to use voice calling.');
      return {
        intent: 'permission_required',
        language: lang,
        replyText: msg,
        speechText: msg,
        nextPendingFlow: null,
        sideEffects: [],
        missingPermission: missingPerm,
      };
    }

    if (/contacts\s+(?:mein|me|in)/.test(lower) && /\b(search|find|dhundho)\b/.test(lower)) {
      const q = query
        .replace(/contacts\s+(?:mein|me|in)/gi, '')
        .replace(/\b(ko|search|find|dhundho|karo)\b/gi, '')
        .trim();
      const hits = findMatchingContacts(ctx.contacts, q);
      if (hits.length === 0) {
        const msg = toneReply(`No trusted contact matching "${q}" found.`);
        return { intent: 'contact_search_empty', language: lang, replyText: msg, speechText: msg, nextPendingFlow: null, sideEffects: [] };
      }
      const list = hits.map((h) => `${h.name} (${h.phone})`).join(', ');
      const msg = toneReply(`Found ${hits.length} contact(s): ${list}.`);
      return { intent: 'contact_search_result', language: lang, replyText: msg, speechText: msg, nextPendingFlow: null, sideEffects: [] };
    }

    const phoneNum = extractPhoneDigits(query);
    if (phoneNum) {
      const msg = `Kya main ${phoneNum} par call kar doon?`;
      return {
        intent: 'call_confirm_prompt',
        language: 'hi',
        replyText: msg,
        speechText: msg,
        nextPendingFlow: { type: 'call_confirm', contactName: phoneNum, phone: phoneNum },
        sideEffects: [
          {
            type: 'request_confirmation',
            confirmation: {
              id: `call-${now.getTime()}`,
              actionType: 'call',
              description: `Call ${phoneNum}`,
              payload: phoneNum,
            },
          },
        ],
      };
    }

    const targetName = extractCallTarget(query);
    const matches = findMatchingContacts(ctx.contacts, targetName);
    if (matches.length === 0) {
      const msg = targetName
        ? `"${targetName}" trusted contacts mein nahi mila. Settings → Trusted Contacts mein check karein.`
        : 'Kisko call karna hai?';
      return {
        intent: 'call_contact_not_found',
        language: 'hi',
        replyText: msg,
        speechText: msg,
        nextPendingFlow: null,
        sideEffects: [],
      };
    }

    if (matches.length > 1) {
      const names = matches.map((m) => m.name).join(' ya ');
      const msg = `Contacts mein ${matches.length} naam mile: ${names}. Kisko call karoon?`;
      return {
        intent: 'call_disambiguate',
        language: 'hi',
        replyText: msg,
        speechText: msg,
        nextPendingFlow: { type: 'call_disambiguate', matches },
        sideEffects: [],
      };
    }

    const contact = matches[0];
    const msg = `Kya main ${contact.name} (${contact.phone}) ko call kar doon?`;
    return {
      intent: 'call_confirm_prompt',
      language: 'hi',
      replyText: msg,
      speechText: msg,
      nextPendingFlow: { type: 'call_confirm', contactName: contact.name, phone: contact.phone },
      sideEffects: [
        {
          type: 'request_confirmation',
          confirmation: {
            id: `call-${now.getTime()}`,
            actionType: 'call',
            description: `Call ${contact.name} (${contact.phone})`,
            payload: contact.phone,
          },
        },
      ],
    };
  }

  // 7. Greetings, Thanks & Capabilities
  if (/^(hi|hello|hey|namaste|good morning|good afternoon|good evening)\b/.test(lower)) {
    if (lower.includes('good morning')) {
      const msg = toneReply(
        userName ? `Good morning ${userName}! Have a productive day.` : 'Good morning! Have a productive day.',
      );
      return { intent: 'greeting', language: lang, replyText: msg, speechText: msg, nextPendingFlow: null, sideEffects: [] };
    }
    const greetings =
      lang === 'hi'
        ? [
            `Namaste${userName ? ` ${userName}` : ''}! Main ${assistantName} hoon. Bataiye kya karna hai?`,
            `Hello${userName ? ` ${userName}` : ''}! Main sun raha hoon.`,
          ]
        : [
            ctx.settings.preferredGreeting || `Hello${userName ? ` ${userName}` : ''}. ${assistantName} is ready.`,
            `${assistantName} is ready. How can I help?`,
          ];
    const msg = pickVaried(greetings, histLen);
    return { intent: 'greeting', language: lang, replyText: msg, speechText: msg, nextPendingFlow: null, sideEffects: [] };
  }

  if (/what\s+can\s+you\s+do|your\s+features|kya\s+kar\s+sakte/.test(lower)) {
    const msg = toneReply(
      lang === 'hi'
        ? `Main ${assistantName} hoon — bina kisi cloud AI API ke apps khol sakta hoon, trusted contacts ko call aur WhatsApp prepare kar sakta hoon, personal memory yaad rakh sakta hoon, smart alarms/sleep reminders set kar sakta hoon, aur calculus/algebra maths solve kar sakta hoon.`
        : `I am ${assistantName}. Without any cloud AI API, I can launch apps, call trusted contacts, prepare WhatsApp messages, manage personal memory, schedule voice alarms & sleep reminders, and solve arithmetic, algebra, and calculus.`,
    );
    return { intent: 'capabilities', language: lang, replyText: msg, speechText: msg, nextPendingFlow: null, sideEffects: [] };
  }

  if (/\b(thank\s+you|thanks|shukriya|dhanyavaad)\b/.test(lower)) {
    const msg = toneReply(lang === 'hi' ? 'Aapka swagat hai!' : "You're welcome.");
    return { intent: 'thanks', language: lang, replyText: msg, speechText: msg, nextPendingFlow: null, sideEffects: [] };
  }

  if (/kaise ho|how are you|kya haal/.test(lower)) {
    const msg = toneReply('Main bilkul theek hoon! Aap bataiye, aaj main aapki kya help kar sakta hoon?');
    return { intent: 'smalltalk_status', language: 'hi', replyText: msg, speechText: msg, nextPendingFlow: null, sideEffects: [] };
  }

  // 8. Sleep Reminder, Study Reminder & Custom Alarms
  if (/(?:sleep\s+reminder|study\s+reminder|work\s+reminder|wake\s*up\s+alarm|\balarm\b)/.test(lower)) {
    if (!ctx.settings.permissions.notifications) {
      const msg = toneReply('Timers & Alert notifications permission is disabled in Settings.');
      return {
        intent: 'permission_required',
        language: lang,
        replyText: msg,
        speechText: msg,
        nextPendingFlow: null,
        sideEffects: [],
        missingPermission: 'notifications',
      };
    }
    const parsedTime = parseAlarmHourMinute(lower);
    const isSleep = /sleep/.test(lower);
    const isStudy = /study/.test(lower);
    const isWork = /work/.test(lower);
    const category = isSleep ? 'sleep' : isStudy ? 'study' : isWork ? 'work' : 'wakeup';
    const label = isSleep
      ? 'Sleep Reminder'
      : isStudy
        ? 'Study Reminder'
        : isWork
          ? 'Work Reminder'
          : 'Voice Alarm';
    const customVoiceMessage = isSleep
      ? ctx.settings.customSleepMessage
      : isStudy || isWork
        ? ctx.settings.customReminderMessage
        : ctx.settings.customWakeupMessage;
    const msg = toneReply(
      lang === 'hi'
        ? `${label} ${parsedTime.label} ke liye set kar diya hai.`
        : `${label} set for ${parsedTime.label}.`,
    );
    return {
      intent: 'set_alarm',
      language: lang,
      replyText: msg,
      speechText: msg,
      nextPendingFlow: null,
      sideEffects: [
        {
          type: 'add_alarm',
          timeLabel: parsedTime.label,
          hour: parsedTime.hour,
          minute: parsedTime.minute,
          label,
          category,
          customVoiceMessage,
        },
      ],
      actionSummary: `${label}: ${parsedTime.label}`,
    };
  }

  // 9. Relative Reminders
  if (/yaad\s+dilana|remind\s+me|reminder/.test(lower)) {
    if (!ctx.settings.permissions.notifications) {
      const msg = toneReply('Timers & Alert notifications permission is disabled in Settings.');
      return {
        intent: 'permission_required',
        language: lang,
        replyText: msg,
        speechText: msg,
        nextPendingFlow: null,
        sideEffects: [],
        missingPermission: 'notifications',
      };
    }
    const duration = parseTimerDurationSeconds(lower);
    if (duration) {
      const msg = toneReply(
        lang === 'hi'
          ? `Theek hai, ${duration.label} baad ka reminder aur timer set kar diya hai.`
          : `Reminder and timer set for ${duration.label} from now.`,
      );
      return {
        intent: 'set_reminder_timer',
        language: lang,
        replyText: msg,
        speechText: msg,
        nextPendingFlow: null,
        sideEffects: [
          { type: 'add_reminder', title: query, dueLabel: `In ${duration.label}` },
          { type: 'start_timer', label: `Reminder (${duration.label})`, seconds: duration.seconds },
        ],
        actionSummary: `Reminder in ${duration.label}`,
      };
    }
    const title = query.replace(/^(?:remind\s+me\s+(?:to\s+)?|mujhe\s+|yaad\s+dilana)/gi, '').trim() || query;
    const msg = toneReply(`Reminder saved for "${title}".`);
    return {
      intent: 'create_reminder',
      language: lang,
      replyText: msg,
      speechText: msg,
      nextPendingFlow: null,
      sideEffects: [{ type: 'add_reminder', title, dueLabel: 'Today' }],
      actionSummary: `Reminder: ${title}`,
    };
  }

  // 10. Date & Time
  if (/\b(date|tarikh|tareekh|din)\b/.test(lower) && !/update/.test(lower)) {
    const msg = toneReply(formatDate(now, lang));
    return { intent: 'get_date', language: lang, replyText: msg, speechText: msg, nextPendingFlow: null, sideEffects: [] };
  }
  if (/\b(time|samay|baje)\b/.test(lower) && !/timer/.test(lower)) {
    const msg = toneReply(formatTime(now, lang));
    return { intent: 'get_time', language: lang, replyText: msg, speechText: msg, nextPendingFlow: null, sideEffects: [] };
  }

  // 11. Timers
  if (/\b(cancel|stop|band)\b.*\btimer/.test(lower)) {
    const msg = toneReply('All active timers stopped.');
    return { intent: 'stop_timers', language: lang, replyText: msg, speechText: msg, nextPendingFlow: null, sideEffects: [{ type: 'stop_timers' }] };
  }

  if (/\btimer\b/.test(lower)) {
    if (!ctx.settings.permissions.notifications) {
      const msg = toneReply('Timers & Alert notifications permission is disabled in Settings.');
      return {
        intent: 'permission_required',
        language: lang,
        replyText: msg,
        speechText: msg,
        nextPendingFlow: null,
        sideEffects: [],
        missingPermission: 'notifications',
      };
    }
    const parsed = parseTimerDurationSeconds(lower);
    if (parsed) {
      const msg = toneReply(
        lang === 'hi' ? `${parsed.label} ka timer set kar diya hai.` : `Timer set for ${parsed.label}.`,
      );
      return {
        intent: 'set_timer',
        language: lang,
        replyText: msg,
        speechText: msg,
        nextPendingFlow: null,
        sideEffects: [{ type: 'start_timer', label: `${parsed.label} timer`, seconds: parsed.seconds }],
        actionSummary: `Timer: ${parsed.label}`,
      };
    }
  }

  // 12. Phone System Controls
  if (/flashlight|torch/.test(lower)) {
    const turnOn = !/\b(off|band|disable)\b/.test(lower);
    const msg = toneReply(
      lang === 'hi' ? `Flashlight ${turnOn ? 'on' : 'off'} kar di hai.` : `Flashlight turned ${turnOn ? 'on' : 'off'}.`,
    );
    return {
      intent: 'device_flashlight',
      language: lang,
      replyText: msg,
      speechText: msg,
      nextPendingFlow: null,
      sideEffects: [{ type: 'toggle_flashlight', value: turnOn }],
      actionSummary: `Flashlight ${turnOn ? 'ON' : 'OFF'}`,
    };
  }

  if (/battery|charge|charging/.test(lower)) {
    const status = ctx.device.batteryCharging ? 'charging' : 'on battery';
    const msg = toneReply(
      lang === 'hi'
        ? `Aapke phone ki battery ${ctx.device.batteryLevel}% hai (${status}).`
        : `Battery level is ${ctx.device.batteryLevel}% (${status}).`,
    );
    return { intent: 'device_battery', language: lang, replyText: msg, speechText: msg, nextPendingFlow: null, sideEffects: [] };
  }

  if (/volume/.test(lower)) {
    const up = /up|badhao|increase|high|jyada/.test(lower);
    const down = /down|kam|decrease|low|mute/.test(lower);
    const delta = up ? 15 : down ? -15 : 0;
    const nextVol = Math.max(0, Math.min(100, ctx.device.volume + delta));
    const msg = toneReply(delta === 0 ? `Volume is at ${ctx.device.volume}%.` : `Volume set to ${nextVol}%.`);
    return {
      intent: 'device_volume',
      language: lang,
      replyText: msg,
      speechText: msg,
      nextPendingFlow: null,
      sideEffects: delta === 0 ? [] : [{ type: 'adjust_volume', delta }],
    };
  }

  // 13. Deterministic Smart Math & Unit Conversions (Always offline, zero LLM tokens)
  const conversion = parseAndConvertText(query);
  if (conversion) {
    const msg = toneReply(`${conversion.formatted}.`);
    return { intent: 'unit_conversion', language: lang, replyText: msg, speechText: msg, nextPendingFlow: null, sideEffects: [], actionSummary: 'Offline unit conversion' };
  }

  const mathSol = solveSmartMath(query);
  if (mathSol) {
    const useShort = ctx.settings.responseLength === 'brief';
    const base = useShort
      ? `Answer: ${mathSol.shortAnswer}`
      : lang === 'hi'
        ? mathSol.explanationHi
        : mathSol.explanationEn;
    const msg = toneReply(base);
    return {
      intent: `math_${mathSol.category}`,
      language: lang,
      replyText: msg,
      speechText: msg,
      nextPendingFlow: null,
      sideEffects: [],
      actionSummary: `Smart Math (${mathSol.category})`,
    };
  }

  // 14. Online Searches (Respects offlineOnlyMode & onlineAccess)
  const hasYouTube = /\b(youtube|you\s*tube|yt)\b/.test(lower);
  const isYoutubeSearch =
    (hasYouTube && /\b(search|play|dhundho|dhundo|dikhao|chalao|bajao|sunao|lectures?|video|songs?|gaana|gana|music|find)\b/.test(lower)) ||
    (/^(?:play|bajao|sunao)\s+(?:a\s+|any\s+)?(?:song|gaana)\b/.test(lower) && /\b(by|from|ka|ki|ke)\b/.test(lower));
  const isChromeGoogle =
    !hasYouTube &&
    (/chrome\b.*\bsearch\b|google\s*(?:par|pe|on|mein|search)\b|^(?:search|find|look\s+up|google)\s+/.test(lower));
  const isWeather = /weather|mausam|temperature/.test(lower);
  const isMapsNavigate = /navigate\s+to|directions\s+to/.test(lower);

  if (isChromeGoogle || isYoutubeSearch || isWeather || isMapsNavigate) {
    if (ctx.settings.offlineOnlyMode) {
      const msg = toneReply(
        lang === 'hi'
          ? 'Offline-Only Privacy Mode active hai. Online search ke liye Privacy & Security mein Offline-Only Mode off karein.'
          : 'Offline-Only Mode is active in Privacy Settings. Disable it to run online searches.',
      );
      return { intent: 'offline_only_blocked', language: lang, replyText: msg, speechText: msg, nextPendingFlow: null, sideEffects: [] };
    }
    if (!ctx.settings.permissions.onlineAccess) {
      const msg = toneReply(
        lang === 'hi'
          ? 'Online Search permission Settings mein band hai. Use enable karne ke baad main online search kar sakta hoon.'
          : 'Online search permission is disabled in Settings. Enable Online Access to search the web.',
      );
      return {
        intent: 'permission_required',
        language: lang,
        replyText: msg,
        speechText: msg,
        nextPendingFlow: null,
        sideEffects: [],
        missingPermission: 'onlineAccess',
      };
    }

    if (!effectiveOnline) {
      const msg = toneReply(
        lang === 'hi'
          ? 'Abhi device Offline Mode mein hai. Internet connect hone par main online search kar sakta hoon.'
          : 'You are currently in Offline Mode. Connect to the internet to run online searches.',
      );
      return { intent: 'online_unavailable', language: lang, replyText: msg, speechText: msg, nextPendingFlow: null, sideEffects: [] };
    }

    if (isYoutubeSearch) {
      if (!ctx.settings.permissions.appLaunch) {
        const msg = toneReply('App & website launch permission is disabled in Settings.');
        return {
          intent: 'permission_required',
          language: lang,
          replyText: msg,
          speechText: msg,
          nextPendingFlow: null,
          sideEffects: [],
          missingPermission: 'appLaunch',
        };
      }
      const cleaned = extractYouTubeSearchQuery(query);
      const url = `https://www.youtube.com/results?search_query=${encodeURIComponent(cleaned)}`;
      const msg = toneReply(`Searching YouTube for "${cleaned}".`);
      return {
        intent: 'online_youtube',
        language: lang,
        replyText: msg,
        speechText: msg,
        nextPendingFlow: null,
        sideEffects: [{ type: 'online_action', request: { type: 'youtube_search', query: cleaned, url } }],
      };
    }

    if (isWeather) {
      const cityMatch = query.match(/(?:in|of|at|ka|ki|for)\s+([a-zA-Z\s]{2,24})/i);
      const city = cityMatch?.[1]?.trim() || 'Nawada';
      const msg = toneReply(`Checking public weather for ${city}.`);
      return {
        intent: 'online_weather',
        language: lang,
        replyText: msg,
        speechText: msg,
        nextPendingFlow: null,
        sideEffects: [{ type: 'online_action', request: { type: 'weather', query: city } }],
      };
    }

    if (isMapsNavigate) {
      if (!ctx.settings.permissions.appLaunch) {
        const msg = toneReply('App & website launch permission is disabled in Settings.');
        return {
          intent: 'permission_required',
          language: lang,
          replyText: msg,
          speechText: msg,
          nextPendingFlow: null,
          sideEffects: [],
          missingPermission: 'appLaunch',
        };
      }
      const dest = query.replace(/.*(?:navigate\s+to|directions\s+to)/i, '').trim() || 'Nawada';
      const url = `https://www.google.com/maps/search/?api=1&query=${encodeURIComponent(dest)}`;
      const msg = toneReply(`Opening Google Maps navigation to ${dest}.`);
      return {
        intent: 'online_maps',
        language: lang,
        replyText: msg,
        speechText: msg,
        nextPendingFlow: null,
        sideEffects: [{ type: 'online_action', request: { type: 'maps', query: dest, url } }],
      };
    }

    if (!ctx.settings.permissions.appLaunch) {
      const msg = toneReply('App & website launch permission is disabled in Settings.');
      return {
        intent: 'permission_required',
        language: lang,
        replyText: msg,
        speechText: msg,
        nextPendingFlow: null,
        sideEffects: [],
        missingPermission: 'appLaunch',
      };
    }
    const searchQ = extractGoogleSearchQuery(query);
    const url = `https://www.google.com/search?q=${encodeURIComponent(searchQ)}`;
    const msg = toneReply(`Searching Google for "${searchQ}".`);
    return {
      intent: 'online_google',
      language: lang,
      replyText: msg,
      speechText: msg,
      nextPendingFlow: null,
      sideEffects: [{ type: 'online_action', request: { type: 'google_search', query: searchQ, url } }],
    };
  }

  // 15. Installed App / Web URL Launcher
  if (/\b(open|launch|start|kholo|chalao)\b/.test(lower)) {
    for (const app of APP_CATALOG) {
      if (app.aliases.some((alias) => new RegExp(`\\b${alias.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')}\\b`).test(lower))) {
        if (!ctx.settings.permissions.appLaunch) {
          const msg = toneReply(`App & website launch permission is disabled in Settings. Enable it to open ${app.appName}.`);
          return {
            intent: 'permission_required',
            language: lang,
            replyText: msg,
            speechText: msg,
            nextPendingFlow: null,
            sideEffects: [],
            missingPermission: 'appLaunch',
          };
        }
        const msg = app.url
          ? `Preparing ${app.appName}...`
          : `${app.appName} is a native Android system app and cannot be launched directly from Chrome Preview.`;
        return {
          intent: 'open_app',
          language: lang,
          replyText: msg,
          speechText: app.url ? `Opening ${app.appName}.` : msg,
          nextPendingFlow: null,
          sideEffects: [{ type: 'open_app', appName: app.appName, url: app.url }],
          actionSummary: app.url ? undefined : `Unavailable in browser: ${app.appName}`,
        };
      }
    }
  }

  // 16. Notes
  if (/(?:save|create|add|write|likho)\s+(?:a\s+)?note[:\s-]*(.+)/i.test(query)) {
    const content = query.replace(/^(?:save|create|add|write|likho)?\s*(?:a\s+)?note[:\s-]*/i, '').trim();
    const title = content.split(/\s+/).slice(0, 5).join(' ') || 'Quick Note';
    const msg = toneReply(`Note saved locally: "${content}".`);
    return {
      intent: 'create_note',
      language: lang,
      replyText: msg,
      speechText: msg,
      nextPendingFlow: null,
      sideEffects: [{ type: 'add_note', title, content }],
    };
  }

  // 17. Entertainment
  if (/joke|funny|chutkula/.test(lower)) {
    const joke = lang === 'hi' ? pickVaried(JOKES_HI, histLen) : pickVaried(JOKES_EN, histLen);
    return { intent: 'entertainment_joke', language: lang, replyText: joke, speechText: joke, nextPendingFlow: null, sideEffects: [] };
  }

  if (/motivat|inspire/.test(lower)) {
    const quote = lang === 'hi' ? pickVaried(MOTIVATION_HI, histLen) : pickVaried(MOTIVATION_EN, histLen);
    return { intent: 'motivation', language: lang, replyText: quote, speechText: quote, nextPendingFlow: null, sideEffects: [] };
  }

  // 18. Personal Knowledge Base RAG (Document-driven personal Q&A, 100% local)
  if (isPersonalKnowledgeQuestion(query)) {
    const scopeId = ctx.settings.activeProfileScopeId || 'default';
    const rag = queryPersonalKnowledgeBase({
      query,
      profileScopeId: scopeId,
      personalKnowledgeEnabled: ctx.settings.personalKnowledgeEnabled !== false,
      documents: ctx.knowledgeDocuments || [],
      records: ctx.knowledgeRecords || [],
      memories: ctx.memories || [],
      userProfile: ctx.userProfile,
      memoryEnabled: ctx.settings.memoryEnabled,
      language: lang,
    });
    if (rag.matched || (ctx.knowledgeDocuments && ctx.knowledgeDocuments.some((d) => d.profileScopeId === scopeId))) {
      return {
        intent: rag.intent,
        language: lang,
        replyText: rag.answerText,
        speechText: rag.speechText,
        nextPendingFlow: null,
        sideEffects: [],
        actionSummary:
          rag.citations.length > 0
            ? rag.citations[0].sourceLabel
            : rag.usedMemoryFallback
              ? 'Personal Memory fallback'
              : 'No matching KB record',
      };
    }
  }

  const fallbackMsg = toneReply(
    lang === 'hi'
      ? `Main ${assistantName} hoon (local offline mode). Aap mujhe trusted contact call karne, WhatsApp prepare karne, apps kholne, smart maths solve karne, ya sleep/wake alarm set karne bol sakte hain.`
      : `I am ${assistantName}, running locally. Ask me to call a trusted contact, prepare WhatsApp, open apps, solve algebra/calculus math, or schedule alarms.`,
  );

  return {
    intent: 'local_fallback',
    language: lang,
    replyText: fallbackMsg,
    speechText: fallbackMsg,
    nextPendingFlow: null,
    sideEffects: [],
  };
}
