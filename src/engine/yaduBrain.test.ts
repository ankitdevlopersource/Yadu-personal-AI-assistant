import test from 'node:test';
import assert from 'node:assert/strict';
import { DEFAULT_CONTACTS, DEFAULT_DEVICE_STATE, DEFAULT_ROUTINES, DEFAULT_SETTINGS } from './defaults';
import { evaluateMathExpression, parseAndConvertText } from './mathAndUnits';
import { DEVELOPER_INFO, processYaduCommand, stripWakeWord } from './yaduBrain';
import type { BrainContext } from './types';

function createBaseContext(overrides: Partial<BrainContext> = {}): BrainContext {
  return {
    isOnline: false,
    now: new Date('2026-12-12T09:30:00'),
    settings: DEFAULT_SETTINGS,
    device: DEFAULT_DEVICE_STATE,
    contacts: DEFAULT_CONTACTS,
    notes: [],
    tasks: [],
    reminders: [],
    timers: [],
    routines: DEFAULT_ROUTINES,
    history: [],
    pendingFlow: null,
    ...overrides,
  };
}

test('wake word activation responds cleanly', () => {
  const res = processYaduCommand('Yadu', createBaseContext());
  assert.equal(res.intent, 'wake_word');
  assert.equal(res.speechText, "Yes Sir, I'm listening.");
});

test('stripWakeWord extracts inline command after Hey Yadu', () => {
  const parsed = stripWakeWord('Hey Yadu, YouTube open karo', 'Yadu');
  assert.equal(parsed.matchedWakeWord, true);
  assert.equal(parsed.remainder, 'YouTube open karo');
});

test('developer identity works offline in Hindi and English', () => {
  const hi = processYaduCommand('Tumhe kisne banaya?', createBaseContext());
  assert.equal(hi.intent, 'developer_identity');
  assert.equal(hi.replyText, DEVELOPER_INFO.replyHindi);

  const en = processYaduCommand('Who developed you?', createBaseContext());
  assert.equal(en.intent, 'developer_identity');
  assert.equal(en.replyText, DEVELOPER_INFO.replyEnglish);
});

test('calling workflow asks confirmation, handles duplicates, and confirms before placing call', () => {
  const step1 = processYaduCommand('Yadu, mummy ko call karo', createBaseContext());
  assert.equal(step1.intent, 'call_confirm_prompt');
  assert.equal(step1.replyText, 'Sir, kya main Mummy ko call kar doon?');
  assert.equal(step1.nextPendingFlow?.type, 'call_confirm');

  const step2 = processYaduCommand('Yes', createBaseContext({ pendingFlow: step1.nextPendingFlow }));
  assert.equal(step2.intent, 'call_execute');
  assert.equal(step2.replyText, 'Calling Mummy.');
  assert.equal(step2.sideEffects[0]?.type, 'place_call');

  const dup = processYaduCommand('Yadu, Rahul ko call karo', createBaseContext());
  assert.equal(dup.intent, 'call_disambiguate');
  assert.equal(dup.nextPendingFlow?.type, 'call_disambiguate');

  const nat = processYaduCommand('Please call my mother', createBaseContext());
  assert.equal(nat.intent, 'call_confirm_prompt');
  assert.equal(nat.replyText, 'Sir, kya main Mummy ko call kar doon?');
});

test('WhatsApp multi-turn message flow drafts, asks confirmation, and never falsely claims sent', () => {
  const openWa = processYaduCommand('Yadu, WhatsApp chalao', createBaseContext());
  assert.equal(openWa.intent, 'whatsapp_open');

  const step1 = processYaduCommand('Yadu, Mummy ko WhatsApp message bhejo', createBaseContext());
  assert.equal(step1.intent, 'whatsapp_ask_message');
  assert.equal(step1.replyText, 'Sir, kya message bhejna hai?');

  const step2 = processYaduCommand(
    'Kal main tumse milne aaunga',
    createBaseContext({ pendingFlow: step1.nextPendingFlow }),
  );
  assert.equal(step2.intent, 'whatsapp_confirm_prompt');
  assert.match(step2.replyText, /Kal main tumse milne aaunga/);

  const step3 = processYaduCommand('Yes, send it.', createBaseContext({ pendingFlow: step2.nextPendingFlow }));
  assert.equal(step3.intent, 'whatsapp_open_prepared');
  assert.equal(step3.sideEffects[0]?.type, 'open_whatsapp_chat');
  assert.match(step3.replyText, /tap Send in WhatsApp/i);
});

test('relative Hinglish reminder schedules reminder and timer', () => {
  const res = processYaduCommand('Yadu, mujhe 10 minute baad yaad dilana', createBaseContext());
  assert.equal(res.intent, 'set_reminder_timer');
  assert.ok(res.sideEffects.some((s) => s.type === 'add_reminder'));
  assert.ok(res.sideEffects.some((s) => s.type === 'start_timer'));
});

test('safe offline math and unit converter work accurately', () => {
  assert.equal(evaluateMathExpression('125 * 8 + 42'), 1042);
  const conv = parseAndConvertText('convert 5 km to miles');
  assert.ok(conv);
  assert.equal(conv.toUnit, 'mi');
});

test('all core app launch commands parse with Chrome-compatible URLs and never fake Opened status', () => {
  const cases: Array<[string, string, string, string | undefined]> = [
    ['Yadu, open YouTube', 'open_app', 'YouTube', 'https://www.youtube.com'],
    ['Open Chrome', 'open_app', 'Chrome', 'https://www.google.com'],
    ['Open Google', 'open_app', 'Google', 'https://www.google.com'],
    ['Open Gmail', 'open_app', 'Gmail', 'https://mail.google.com'],
    ['Open WhatsApp', 'whatsapp_open', 'WhatsApp', 'https://web.whatsapp.com'],
    ['Open Camera', 'open_app', 'Camera', undefined],
    ['Open Settings', 'open_app', 'Settings', undefined],
    ['Open Calculator', 'open_app', 'Calculator', undefined],
  ];

  for (const [cmd, expectedIntent, expectedApp, expectedUrl] of cases) {
    const res = processYaduCommand(cmd, createBaseContext());
    assert.equal(res.intent, expectedIntent, `Unexpected intent for "${cmd}"`);
    assert.doesNotMatch(res.replyText, /\bOpened\b/, `Must not claim Opened prematurely for "${cmd}"`);
    const effect = res.sideEffects.find((e) => e.type === 'open_app');
    assert.ok(effect && effect.type === 'open_app', `Missing open_app sideEffect for "${cmd}"`);
    assert.equal(effect.appName, expectedApp);
    assert.equal(effect.url, expectedUrl);
  }
});

test('customizable permissions in Settings strictly block disabled capabilities', () => {
  const noAppLaunch = processYaduCommand(
    'Open YouTube',
    createBaseContext({
      settings: {
        ...DEFAULT_SETTINGS,
        permissions: { ...DEFAULT_SETTINGS.permissions, appLaunch: false },
      },
    }),
  );
  assert.equal(noAppLaunch.intent, 'permission_required');
  assert.equal(noAppLaunch.missingPermission, 'appLaunch');
  assert.equal(noAppLaunch.sideEffects.length, 0);

  const noOnline = processYaduCommand(
    'Search AI news on Google',
    createBaseContext({
      isOnline: true,
      settings: {
        ...DEFAULT_SETTINGS,
        permissions: { ...DEFAULT_SETTINGS.permissions, onlineAccess: false },
      },
    }),
  );
  assert.equal(noOnline.intent, 'permission_required');
  assert.equal(noOnline.missingPermission, 'onlineAccess');

  const noWhatsapp = processYaduCommand(
    'Yadu, Mummy ko WhatsApp message bhejo',
    createBaseContext({
      settings: {
        ...DEFAULT_SETTINGS,
        permissions: { ...DEFAULT_SETTINGS.permissions, whatsapp: false },
      },
    }),
  );
  assert.equal(noWhatsapp.intent, 'permission_required');
  assert.equal(noWhatsapp.missingPermission, 'whatsapp');

  const noPhoneCall = processYaduCommand(
    'Yadu, Mummy ko call karo',
    createBaseContext({
      settings: {
        ...DEFAULT_SETTINGS,
        permissions: { ...DEFAULT_SETTINGS.permissions, phoneCall: false },
      },
    }),
  );
  assert.equal(noPhoneCall.intent, 'permission_required');
  assert.equal(noPhoneCall.missingPermission, 'phoneCall');

  const noAlerts = processYaduCommand(
    'Set timer for 5 minutes',
    createBaseContext({
      settings: {
        ...DEFAULT_SETTINGS,
        permissions: { ...DEFAULT_SETTINGS.permissions, notifications: false },
      },
    }),
  );
  assert.equal(noAlerts.intent, 'permission_required');
  assert.equal(noAlerts.missingPermission, 'notifications');
});

test('compound and stuttered YouTube and Chrome search commands extract clean queries', () => {
  const yt = processYaduCommand(
    'Open youtuopen youtube and search Arjit Singh song than play any one song',
    createBaseContext({ isOnline: true }),
  );
  assert.equal(yt.intent, 'online_youtube');
  assert.equal(yt.replyText, 'Searching YouTube for "Arjit Singh song", Sir.');
  const ytEffect = yt.sideEffects.find((e) => e.type === 'online_action');
  assert.ok(ytEffect && ytEffect.type === 'online_action');
  assert.equal(ytEffect.request.query, 'Arjit Singh song');
  assert.equal(ytEffect.request.url, 'https://www.youtube.com/results?search_query=Arjit%20Singh%20song');

  const chromeSearch = processYaduCommand(
    'Open Chrome and search ISRO Chandrayaan updates',
    createBaseContext({ isOnline: true }),
  );
  assert.equal(chromeSearch.intent, 'online_google');
  const gEffect = chromeSearch.sideEffects.find((e) => e.type === 'online_action');
  assert.ok(gEffect && gEffect.type === 'online_action');
  assert.equal(gEffect.request.query, 'ISRO Chandrayaan updates');

  const caps = processYaduCommand('What can you do?', createBaseContext());
  assert.equal(caps.intent, 'capabilities');
});

