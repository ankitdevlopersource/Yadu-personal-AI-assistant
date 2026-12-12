import { evaluateMathExpression, parseAndConvertText } from './mathAndUnits';
import type { BrainContext, BrainOutput, ContactItem } from './types';

export const DEVELOPER_INFO = {
  name: 'Ankit Yadav',
  origin: 'Nawada district, Bihar, India',
  replyHindi:
    'Mujhe Ankit Yadav ne develop kiya hai. Woh ek smart aur genius developer hain, jo Bihar ke Nawada district se hain.',
  replyEnglish:
    'I was developed by Ankit Yadav, a smart and talented developer from Nawada district, Bihar, India.',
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
  'Why do programmers prefer dark mode? Because light attracts bugs, Sir.',
  'I asked my local database for a joke about RAM, but it forgot it after a reboot.',
  'Why was the JavaScript developer sad? Because they did not Node how to Express themselves.',
];

const JOKES_HI = [
  'Teacher: Tumhare paper mein zero kyun aaya? Student: Sir, zero ki value Aryabhata ne di thi, maine sirf respect dikhayi hai!',
  'Ek developer ne dost se kaha: Meri zindagi mein bugs hi bugs hain. Dost bola: Compiler badal ke dekh, life nahi!',
  'Sir, ek coffee aur ek offline AI mein kya common hai? Dono bina internet ke bhi dimaag tezz chalate hain!',
];

const MOTIVATION_EN = [
  'Every great system is built one clean module at a time, Sir. Stay focused and keep shipping.',
  'Discipline beats motivation when the task gets tough. Take one small step right now, Sir.',
];

const MOTIVATION_HI = [
  'Sir, har badi safalta chhote aur lagatar kadmon se banti hai. Aaj ka focus kal ki jeet banega.',
  'Sapne wahi sach hote hain jinke liye aap bina ruke kaam karte hain, Sir.',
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
  const normalizedWake = wakeWord.trim().toLowerCase() || 'yadu';
  const escaped = normalizedWake.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
  const pattern = new RegExp(`^(?:hey\\s+|ok\\s+|hi\\s+|hello\\s+)?${escaped}[,!?.:\\s]*`, 'i');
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
    if (c.name.toLowerCase() === q) return true;
    if (c.name.toLowerCase().includes(q)) return true;
    return c.aliases.some((a) => a.toLowerCase() === q || q.includes(a.toLowerCase()));
  });
}

function extractPhoneDigits(text: string): string | null {
  const match = text.match(/\b(\+?\d[\d\s-]{8,14}\d)\b/);
  return match ? match[1].replace(/\s+/g, '') : null;
}

function extractCallTarget(query: string): string {
  const cleaned = query
    .replace(/\b(please|kindly|can you|yadu|hey yadu|ko|se|baat|karwani|hai|lagao|laga|do|karo|phone|call|dial|my|the)\b/gi, ' ')
    .replace(/\s+/g, ' ')
    .trim();
  return cleaned;
}

function extractWhatsAppTarget(query: string): string {
  const cleaned = query
    .replace(/\b(yadu|hey yadu|whatsapp|par|pe|per|mein|me|ko|ki|ka|chat|message|msg|bhejo|bhejna|hai|likho|send|open|kholo|mera|meri|to)\b/gi, ' ')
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
  return lang === 'hi' ? `Sir, aaj ${d} ${m} ${y} (${w}) hai.` : `Today is ${w}, ${d} ${m} ${y}, Sir.`;
}

function formatTime(now: Date, lang: 'en' | 'hi'): string {
  const timeStr = now.toLocaleTimeString('en-IN', {
    hour: '2-digit',
    minute: '2-digit',
    hour12: true,
  });
  return lang === 'hi' ? `Sir, abhi ${timeStr} baj rahe hain.` : `The current time is ${timeStr}, Sir.`;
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
  const lang = detectLanguage(trimmed, ctx.settings.language);
  const assistantName = ctx.settings.assistantName || 'YADU';
  const histLen = ctx.history.length;

  // 0. Handle Multi-Turn Pending Flows First (Calling & WhatsApp)
  if (ctx.pendingFlow) {
    if (isNegative(lower)) {
      const msg = lang === 'hi' ? 'Theek hai Sir, action cancel kar diya gaya hai.' : 'Cancelled, Sir.';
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
        const msg = `Sir, kya main ${contact.name} ko call kar doon?`;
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
          const msg = `Sir, ${contact.name} ko ye message bhejna hai: ${ctx.pendingFlow.draftMessage}. Kya main ise WhatsApp par bhej doon?`;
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
        const msg = 'Sir, kya message bhejna hai?';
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
      const msg = `Sir, ${contact.name} ko ye message bhejna hai: ${message}. Kya main ise WhatsApp par bhej doon?`;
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
        const msg = `Opening WhatsApp conversation with ${contact.name} with your prepared message, Sir. Please tap Send in WhatsApp to complete delivery.`;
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

  // 1. Pure wake word ("Yadu" / "Hey Yadu")
  if (matchedWakeWord && remainder.length === 0) {
    return {
      intent: 'wake_word',
      language: lang,
      replyText: "Yes Sir, I'm listening.",
      speechText: "Yes Sir, I'm listening.",
      nextPendingFlow: null,
      sideEffects: [{ type: 'wake_only' }],
      actionSummary: 'Wake word activated',
    };
  }

  // 2. Developer Identity (100% local & offline)
  if (
    /who\s+(developed|created|made|built)\s+you|who\s+is\s+your\s+(developer|creator|maker|founder)|tumhe\s+kisne\s+banaya|kisne\s+develop\s+kiya|developer\s+kaun|ankit\s+yadav/.test(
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
      actionSummary: 'Local identity record',
    };
  }

  // 3. Automation Routines
  for (const routine of ctx.routines) {
    if (!routine.enabled) continue;
    const trigger = routine.triggerPhrase.toLowerCase().trim();
    const rName = routine.name.toLowerCase().trim();
    if (lower === trigger || lower === rName || lower.includes(trigger) || lower.includes(rName)) {
      const msg =
        lang === 'hi'
          ? `${routine.name} activate kar raha hoon, Sir.`
          : `Activating ${routine.name}, Sir.`;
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

  // 4. WhatsApp Voice Control (Check before generic app launcher!)
  if (
    /whatsapp/.test(lower) ||
    (/\b(message|msg)\b/.test(lower) && /\b(bhejo|bhejna|likho|send)\b/.test(lower))
  ) {
    if (!ctx.settings.permissions.whatsapp) {
      const msg = 'WhatsApp permission is turned off in Settings, Sir. Enable WhatsApp permission to send messages or open chats.';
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
      const msg = 'WhatsApp is not installed on this device, Sir.';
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
        const msg = 'App & website launch permission is disabled in Settings, Sir.';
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
      const msg = 'Contacts permission is disabled in Settings, Sir. Please allow Contacts access so I can find WhatsApp recipients.';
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
        ? `Sir, "${targetName}" contacts mein nahi mila. Please contact name check karein.`
        : 'Sir, kisko WhatsApp message bhejna hai?';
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
      const msg = `Sir, contacts mein ${matches.length} naam mile: ${names}. Kisko message bhejna hai?`;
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
      const msg = `Opening ${contact.name}'s WhatsApp chat, Sir.`;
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

    const msg = 'Sir, kya message bhejna hai?';
    return {
      intent: 'whatsapp_ask_message',
      language: 'hi',
      replyText: msg,
      speechText: msg,
      nextPendingFlow: { type: 'whatsapp_await_message', contact },
      sideEffects: [],
    };
  }

  // 5. Complete Voice Calling System
  if (
    /\b(call|phone|dialer|dial|baat\s+karwani)\b/.test(lower) ||
    (/contacts\s+(?:mein|me|in)/.test(lower) && /\b(search|find|dhundho)\b/.test(lower))
  ) {
    if (/\bdialer\s+(?:kholo|open)\b/.test(lower) || /^open\s+dialer$/.test(lower)) {
      const msg = 'Opening the phone dialer, Sir.';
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
      const msg = 'No active SIM card or cellular network detected, Sir. Cannot place a call right now.';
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
      const msg = 'Contacts or Phone Call permission is turned off in Settings, Sir. Enable permissions to use voice calling.';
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
        const msg = `No contact matching "${q}" found, Sir.`;
        return { intent: 'contact_search_empty', language: lang, replyText: msg, speechText: msg, nextPendingFlow: null, sideEffects: [] };
      }
      const list = hits.map((h) => `${h.name} (${h.phone})`).join(', ');
      const msg = `Found ${hits.length} contact(s), Sir: ${list}.`;
      return { intent: 'contact_search_result', language: lang, replyText: msg, speechText: msg, nextPendingFlow: null, sideEffects: [] };
    }

    const phoneNum = extractPhoneDigits(query);
    if (phoneNum) {
      const msg = `Sir, kya main ${phoneNum} par call kar doon?`;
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
        ? `Sir, "${targetName}" contacts mein nahi mila.`
        : 'Sir, kisko call karna hai?';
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
      const msg = `Sir, contacts mein ${matches.length} naam mile: ${names}. Kisko call karoon?`;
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
    const msg = `Sir, kya main ${contact.name} ko call kar doon?`;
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

  // 6. Greetings, Thanks & Capabilities
  if (/^(hi|hello|hey|namaste|good morning|good afternoon|good evening)\b/.test(lower)) {
    if (lower.includes('good morning')) {
      const msg = 'Good morning Sir! Have a productive day.';
      return { intent: 'greeting', language: lang, replyText: msg, speechText: msg, nextPendingFlow: null, sideEffects: [] };
    }
    const greetings =
      lang === 'hi'
        ? [`Namaste Sir! Main ${assistantName} hoon. Bataiye kya karna hai?`, `Hello Sir! Main sun raha hoon.`]
        : [`At your service, Sir.`, `Hello Sir. ${assistantName} is ready.`];
    const msg = pickVaried(greetings, histLen);
    return { intent: 'greeting', language: lang, replyText: msg, speechText: msg, nextPendingFlow: null, sideEffects: [] };
  }

  if (/what\s+can\s+you\s+do|your\s+features|kya\s+kar\s+sakte/.test(lower)) {
    const msg =
      lang === 'hi'
        ? 'Sir, main bina kisi AI API ke YouTube search aur apps khol sakta hoon, call aur WhatsApp prepare kar sakta hoon, reminders, timers, weather, flashlight aur maths solve kar sakta hoon.'
        : 'I can open apps, search YouTube and Google, call contacts, prepare WhatsApp messages, set timers and reminders, check weather, calculate math, and work offline—without any cloud AI API, Sir.';
    return { intent: 'capabilities', language: lang, replyText: msg, speechText: msg, nextPendingFlow: null, sideEffects: [] };
  }

  if (/\b(thank\s+you|thanks|shukriya|dhanyavaad)\b/.test(lower)) {
    const msg = lang === 'hi' ? 'Aapka swagat hai, Sir!' : "You're welcome, Sir.";
    return { intent: 'thanks', language: lang, replyText: msg, speechText: msg, nextPendingFlow: null, sideEffects: [] };
  }

  if (/kaise ho|how are you|kya haal/.test(lower)) {
    const msg = 'Main bilkul theek hoon Sir. Aap bataiye, aaj main aapki kya help kar sakta hoon?';
    return { intent: 'smalltalk_status', language: 'hi', replyText: msg, speechText: msg, nextPendingFlow: null, sideEffects: [] };
  }

  // 7. Relative Reminders & Explicit Reminders
  if (/yaad\s+dilana|remind\s+me|reminder/.test(lower)) {
    if (!ctx.settings.permissions.notifications) {
      const msg = 'Timers & Alert notifications permission is disabled in Settings, Sir.';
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
      const msg =
        lang === 'hi'
          ? `Theek hai Sir, ${duration.label} baad ka reminder aur timer set kar diya hai.`
          : `Reminder and timer set for ${duration.label} from now, Sir.`;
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
    const msg = `Reminder saved for "${title}", Sir.`;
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

  // 8. Date & Time
  if (/\b(date|tarikh|tareekh|din)\b/.test(lower) && !/update/.test(lower)) {
    const msg = formatDate(now, lang);
    return { intent: 'get_date', language: lang, replyText: msg, speechText: msg, nextPendingFlow: null, sideEffects: [] };
  }
  if (/\b(time|samay|baje)\b/.test(lower) && !/timer/.test(lower)) {
    const msg = formatTime(now, lang);
    return { intent: 'get_time', language: lang, replyText: msg, speechText: msg, nextPendingFlow: null, sideEffects: [] };
  }

  // 9. Timers & Alarms
  if (/\b(cancel|stop|band)\b.*\btimer/.test(lower)) {
    const msg = 'All active timers stopped, Sir.';
    return { intent: 'stop_timers', language: lang, replyText: msg, speechText: msg, nextPendingFlow: null, sideEffects: [{ type: 'stop_timers' }] };
  }

  if (/\btimer\b/.test(lower)) {
    if (!ctx.settings.permissions.notifications) {
      const msg = 'Timers & Alert notifications permission is disabled in Settings, Sir.';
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
      const msg =
        lang === 'hi'
          ? `Sir, ${parsed.label} ka timer set kar diya hai.`
          : `Timer set for ${parsed.label}, Sir.`;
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

  if (/\balarm\b/.test(lower)) {
    if (!ctx.settings.permissions.notifications) {
      const msg = 'Timers & Alert notifications permission is disabled in Settings, Sir.';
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
    const timeMatch = lower.match(/(\d{1,2}(?::\d{2})?\s*(?:am|pm)?)/i);
    const timeLabel = timeMatch ? timeMatch[1].toUpperCase() : '07:00 AM';
    const msg = `Alarm set for ${timeLabel}, Sir.`;
    return {
      intent: 'set_alarm',
      language: lang,
      replyText: msg,
      speechText: msg,
      nextPendingFlow: null,
      sideEffects: [{ type: 'add_alarm', timeLabel, label: 'Voice Alarm' }],
      actionSummary: `Alarm: ${timeLabel}`,
    };
  }

  // 10. Phone System Controls
  if (/flashlight|torch/.test(lower)) {
    const turnOn = !/\b(off|band|disable)\b/.test(lower);
    const msg =
      lang === 'hi'
        ? `Sir, flashlight ${turnOn ? 'on' : 'off'} kar di hai.`
        : `Flashlight turned ${turnOn ? 'on' : 'off'}, Sir.`;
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
    const msg =
      lang === 'hi'
        ? `Sir, aapke phone ki battery ${ctx.device.batteryLevel}% hai (${status}).`
        : `Battery level is ${ctx.device.batteryLevel}% (${status}), Sir.`;
    return { intent: 'device_battery', language: lang, replyText: msg, speechText: msg, nextPendingFlow: null, sideEffects: [] };
  }

  if (/volume/.test(lower)) {
    const up = /up|badhao|increase|high|jyada/.test(lower);
    const down = /down|kam|decrease|low|mute/.test(lower);
    const delta = up ? 15 : down ? -15 : 0;
    const nextVol = Math.max(0, Math.min(100, ctx.device.volume + delta));
    const msg = delta === 0 ? `Volume is at ${ctx.device.volume}%, Sir.` : `Volume set to ${nextVol}%, Sir.`;
    return {
      intent: 'device_volume',
      language: lang,
      replyText: msg,
      speechText: msg,
      nextPendingFlow: null,
      sideEffects: delta === 0 ? [] : [{ type: 'adjust_volume', delta }],
    };
  }

  // 11. Online Searches (Zero AI API, handles compound voice phrases)
  const hasYouTube = /\b(youtube|you\s*tube|yt)\b/.test(lower);
  const isYoutubeSearch =
    (hasYouTube && /\b(search|play|dhundho|dhundo|dikhao|chalao|bajao|sunao|lectures?|video|songs?|gaana|gana|music|find)\b/.test(lower)) ||
    /^(?:play|bajao|sunao)\s+(?:a\s+|any\s+)?(?:song|music|gaana)\b/.test(lower);
  const isChromeGoogle =
    !hasYouTube &&
    (/chrome\b.*\bsearch\b|google\s*(?:par|pe|on|mein|search)\b|^(?:search|find|look\s+up|google)\s+/.test(lower));
  const isWeather = /weather|mausam|temperature/.test(lower);
  const isMapsNavigate = /navigate\s+to|directions\s+to/.test(lower);

  if (isChromeGoogle || isYoutubeSearch || isWeather || isMapsNavigate) {
    if (!ctx.settings.permissions.onlineAccess) {
      const msg =
        lang === 'hi'
          ? 'Sir, Online Search permission Settings mein band hai. Use enable karne ke baad main online search kar sakta hoon.'
          : 'Online search permission is disabled in Settings, Sir. Enable Online Access to search the web.';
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

    if (!ctx.isOnline) {
      const msg =
        lang === 'hi'
          ? 'Sir, abhi device Offline Mode mein hai. Internet connect hone par main online search kar sakta hoon.'
          : 'You are currently in Offline Mode, Sir. Connect to the internet to run online searches.';
      return { intent: 'online_unavailable', language: lang, replyText: msg, speechText: msg, nextPendingFlow: null, sideEffects: [] };
    }

    if (isYoutubeSearch) {
      if (!ctx.settings.permissions.appLaunch) {
        const msg = 'App & website launch permission is disabled in Settings, Sir.';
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
      return {
        intent: 'online_youtube',
        language: lang,
        replyText: `Searching YouTube for "${cleaned}", Sir.`,
        speechText: `Searching YouTube for ${cleaned}, Sir.`,
        nextPendingFlow: null,
        sideEffects: [{ type: 'online_action', request: { type: 'youtube_search', query: cleaned, url } }],
      };
    }

    if (isWeather) {
      const cityMatch = query.match(/(?:in|of|at|ka|ki|for)\s+([a-zA-Z\s]{2,24})/i);
      const city = cityMatch?.[1]?.trim() || 'Nawada';
      return {
        intent: 'online_weather',
        language: lang,
        replyText: `Checking public weather for ${city}, Sir.`,
        speechText: `Checking public weather for ${city}, Sir.`,
        nextPendingFlow: null,
        sideEffects: [{ type: 'online_action', request: { type: 'weather', query: city } }],
      };
    }

    if (isMapsNavigate) {
      if (!ctx.settings.permissions.appLaunch) {
        const msg = 'App & website launch permission is disabled in Settings, Sir.';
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
      return {
        intent: 'online_maps',
        language: lang,
        replyText: `Opening Google Maps navigation to ${dest}, Sir.`,
        speechText: `Opening Google Maps navigation to ${dest}, Sir.`,
        nextPendingFlow: null,
        sideEffects: [{ type: 'online_action', request: { type: 'maps', query: dest, url } }],
      };
    }

    if (!ctx.settings.permissions.appLaunch) {
      const msg = 'App & website launch permission is disabled in Settings, Sir.';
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
    return {
      intent: 'online_google',
      language: lang,
      replyText: `Searching Google for "${searchQ}", Sir.`,
      speechText: `Searching Google for ${searchQ}, Sir.`,
      nextPendingFlow: null,
      sideEffects: [{ type: 'online_action', request: { type: 'google_search', query: searchQ, url } }],
    };
  }

  // 12. Installed App / Web URL Launcher
  if (/\b(open|launch|start|kholo|chalao)\b/.test(lower)) {
    for (const app of APP_CATALOG) {
      if (app.aliases.some((alias) => new RegExp(`\\b${alias.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')}\\b`).test(lower))) {
        if (!ctx.settings.permissions.appLaunch) {
          const msg = `App & website launch permission is disabled in Settings, Sir. Enable it to open ${app.appName}.`;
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
          speechText: app.url ? `Opening ${app.appName}, Sir.` : msg,
          nextPendingFlow: null,
          sideEffects: [{ type: 'open_app', appName: app.appName, url: app.url }],
          actionSummary: app.url ? undefined : `Unavailable in browser: ${app.appName}`,
        };
      }
    }
  }

  // 13. Notes, Tasks, Math & Units
  if (/(?:save|create|add|write|likho)\s+(?:a\s+)?note[:\s-]*(.+)/i.test(query)) {
    const content = query.replace(/^(?:save|create|add|write|likho)?\s*(?:a\s+)?note[:\s-]*/i, '').trim();
    const title = content.split(/\s+/).slice(0, 5).join(' ') || 'Quick Note';
    const msg = `Note saved locally, Sir: "${content}".`;
    return {
      intent: 'create_note',
      language: lang,
      replyText: msg,
      speechText: msg,
      nextPendingFlow: null,
      sideEffects: [{ type: 'add_note', title, content }],
    };
  }

  const conversion = parseAndConvertText(query);
  if (conversion) {
    const msg = `${conversion.formatted}, Sir.`;
    return { intent: 'unit_conversion', language: lang, replyText: msg, speechText: msg, nextPendingFlow: null, sideEffects: [] };
  }

  if (/(?:calculate|compute|solve|kitna\s+hota\s+hai)\b/.test(lower) || /^[0-9(\s.+\-*/%^]+$/.test(lower)) {
    const expr = query.replace(/calculate|compute|solve|kitna\s+hota\s+hai|what\s+is/gi, '').trim();
    const mathRes = evaluateMathExpression(expr);
    if (mathRes !== null) {
      const msg = `The answer is ${mathRes}, Sir.`;
      return { intent: 'calculator', language: lang, replyText: msg, speechText: msg, nextPendingFlow: null, sideEffects: [] };
    }
  }

  // 14. Entertainment
  if (/joke|funny|chutkula/.test(lower)) {
    const joke = lang === 'hi' ? pickVaried(JOKES_HI, histLen) : pickVaried(JOKES_EN, histLen);
    return { intent: 'entertainment_joke', language: lang, replyText: joke, speechText: joke, nextPendingFlow: null, sideEffects: [] };
  }

  if (/motivat|inspire/.test(lower)) {
    const quote = lang === 'hi' ? pickVaried(MOTIVATION_HI, histLen) : pickVaried(MOTIVATION_EN, histLen);
    return { intent: 'motivation', language: lang, replyText: quote, speechText: quote, nextPendingFlow: null, sideEffects: [] };
  }

  const fallbackMsg =
    lang === 'hi'
      ? `Sir, main abhi local offline mode par hoon. Aap mujhe call karne, WhatsApp message bhejne, apps kholne, flashlight, timer, ya reminders ke liye bol sakte hain.`
      : `Command noted, Sir. Ask me to call a contact, send a WhatsApp message, open apps, toggle flashlight, set reminders, or search online.`;

  return {
    intent: 'local_fallback',
    language: lang,
    replyText: fallbackMsg,
    speechText: fallbackMsg,
    nextPendingFlow: null,
    sideEffects: [],
  };
}
