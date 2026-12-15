import test from 'node:test';
import assert from 'node:assert/strict';
import {
  DEFAULT_CONTACTS,
  DEFAULT_DEVICE_STATE,
  DEFAULT_ROUTINES,
  DEFAULT_SETTINGS,
} from './defaults';
import {
  DEVELOPER_KNOWLEDGE_CATEGORIES,
  DEVELOPER_VERIFIED_IDENTITY,
  YADU_DEVELOPER_KNOWLEDGE,
  queryDeveloperKnowledge,
} from './developerKnowledge';
import {
  SPOTIFY_DEFAULTS,
  createDefaultSpotifyConfigsMap,
  createInitialSpotifyConfigForUser,
  detectSpotifyVoiceAction,
  parseAndValidateSpotifyPlaylist,
  resolveSpotifyConfigForUser,
} from './spotifyMusic';
import { processYaduCommand } from './yaduBrain';
import type { BrainContext } from './types';

function createBaseContext(overrides: Partial<BrainContext> = {}): BrainContext {
  return {
    isOnline: true,
    now: new Date('2026-12-13T10:00:00'),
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
    spotifyConfigs: createDefaultSpotifyConfigsMap(),
    spotifyPlayback: {
      isPlaying: false,
      isPaused: false,
      isShuffling: false,
      activePlaylistId: null,
      trackTitle: '',
      trackArtist: '',
      lastError: '',
    },
    ...overrides,
  };
}

test('YaduDeveloperKnowledge contains at least 75 entries across all 12 verified categories', () => {
  assert.ok(YADU_DEVELOPER_KNOWLEDGE.length >= 75);
  assert.equal(DEVELOPER_KNOWLEDGE_CATEGORIES.length, 12);
  for (const cat of DEVELOPER_KNOWLEDGE_CATEGORIES) {
    const count = YADU_DEVELOPER_KNOWLEDGE.filter((e) => e.category === cat).length;
    assert.ok(count >= 5, `Category ${cat} should have at least 5 entries`);
  }
  for (const entry of YADU_DEVELOPER_KNOWLEDGE) {
    assert.equal(entry.isVerified, true);
    assert.equal(entry.isPublic, true);
    assert.equal(entry.scope, 'PUBLIC_DEVELOPER_KNOWLEDGE');
  }
});

test('all 20 explicit prompt developer questions resolve with verified Ankit Yadav identity', () => {
  const questions = [
    'Who developed you?',
    'Who created YADU AI?',
    'Who is your developer?',
    'Who is your founder?',
    'Who is your owner?',
    'Who made you?',
    'Who is Ankit Yadav?',
    'Tell me about your creator.',
    "What is your developer's name?",
    'Who is behind YADU AI?',
    'Tumhe kisne banaya?',
    'Tumhara developer kaun hai?',
    'Tumhara founder kaun hai?',
    'Tumhe kisne develop kiya?',
    'Yadu AI ka malik kaun hai?',
    'Ankit Yadav kaun hain?',
    'YADU AI kisne banaya?',
    'Tum kiske project ho?',
    'Tumhara creator kaun hai?',
    'Tumhara developer kya naam hai?',
  ];

  for (const q of questions) {
    const match = queryDeveloperKnowledge(q);
    assert.ok(match, `Missing developer knowledge match for: "${q}"`);
    assert.match(match.answer, new RegExp(DEVELOPER_VERIFIED_IDENTITY.developerName));

    const brainOut = processYaduCommand(q, createBaseContext({ isOnline: false }));
    assert.equal(brainOut.intent, 'developer_identity', `Expected developer_identity for "${q}"`);
    assert.match(brainOut.replyText, /Ankit Yadav/);
  }
});

test('YaduDeveloperKnowledge refuses unverified education or award fabrication and keeps private data separate', () => {
  const edu = processYaduCommand("What is Ankit Yadav's education?", createBaseContext({ isOnline: false }));
  assert.equal(edu.intent, 'developer_identity');
  assert.doesNotMatch(edu.replyText, /\b(IIT|NIT|Harvard|Stanford|B\.?Tech|Ph\.?D)\b/i);
  assert.match(edu.replyText, /not stored|not listed|not guess|invent/i);

  const awards = processYaduCommand("What are Ankit Yadav's achievements?", createBaseContext({ isOnline: false }));
  assert.equal(awards.intent, 'developer_identity');
  assert.match(awards.replyText, /never invent|not listed/i);

  const personalQuery = queryDeveloperKnowledge('What are my skills and profile?');
  assert.equal(personalQuery, null);
});

test('Spotify playlist validator supports valid links and rejects arbitrary URLs', () => {
  const defaultRes = parseAndValidateSpotifyPlaylist(SPOTIFY_DEFAULTS.playlistUrl);
  assert.equal(defaultRes.isValid, true);
  assert.equal(defaultRes.playlistId, '07laFTXaeXgG9ikqzI2VOs');
  assert.equal(defaultRes.playlistUri, 'spotify:playlist:07laFTXaeXgG9ikqzI2VOs');

  const uriRes = parseAndValidateSpotifyPlaylist('spotify:playlist:37i9dQZF1DXcBWIGoYBM5M');
  assert.equal(uriRes.isValid, true);
  assert.equal(uriRes.playlistId, '37i9dQZF1DXcBWIGoYBM5M');
  assert.equal(uriRes.canonicalUrl, 'https://open.spotify.com/playlist/37i9dQZF1DXcBWIGoYBM5M');

  const intlUrl = parseAndValidateSpotifyPlaylist('https://open.spotify.com/intl-en/playlist/37i9dQZF1DXcBWIGoYBM5M');
  assert.equal(intlUrl.isValid, true);

  const invalidCases = [
    '',
    'https://www.youtube.com/watch?v=dQw4w9WgXcQ',
    'https://evil.example.com/playlist/07laFTXaeXgG9ikqzI2VOs',
    'https://open.spotify.com/track/4cOdK2wGLETKBW3PvgPWqT',
    'not-a-playlist',
  ];
  for (const bad of invalidCases) {
    assert.equal(parseAndValidateSpotifyPlaylist(bad).isValid, false, `Expected invalid for "${bad}"`);
  }
});

test('Multi-user Spotify configs preconfigure default developer playlist and isolate other users', () => {
  const configs = createDefaultSpotifyConfigsMap();
  const def = resolveSpotifyConfigForUser(configs, 'default');
  assert.equal(def.playlistId, SPOTIFY_DEFAULTS.playlistId);
  assert.equal(def.playlistUri, SPOTIFY_DEFAULTS.playlistUri);
  assert.equal(def.isDefault, true);

  const user2 = createInitialSpotifyConfigForUser('user-2');
  assert.equal(user2.userId, 'user-2');
  assert.equal(user2.playlistId, '');
  assert.equal(user2.playlistUri, '');
  assert.equal(user2.connectionStatus, 'DISCONNECTED');
});

test('All 20 English and Hindi/Hinglish Spotify voice commands detect cleanly and respect YouTube', () => {
  const expected: Array<[string, ReturnType<typeof detectSpotifyVoiceAction>]> = [
    ['Play music.', 'PLAY_FAVOURITE_PLAYLIST'],
    ['Play my favourite playlist.', 'PLAY_FAVOURITE_PLAYLIST'],
    ['Play my Spotify playlist.', 'PLAY_FAVOURITE_PLAYLIST'],
    ['Start my favourite songs.', 'PLAY_FAVOURITE_PLAYLIST'],
    ['Resume music.', 'RESUME_MUSIC'],
    ['Pause music.', 'PAUSE_MUSIC'],
    ['Stop music.', 'STOP_MUSIC'],
    ['Next song.', 'NEXT_SONG'],
    ['Previous song.', 'PREVIOUS_SONG'],
    ['Shuffle my playlist.', 'SHUFFLE_PLAYLIST'],
    ['Yadu music chalao.', 'PLAY_FAVOURITE_PLAYLIST'],
    ['Mere favourite gaane chalao.', 'PLAY_FAVOURITE_PLAYLIST'],
    ['Meri Spotify playlist play karo.', 'PLAY_FAVOURITE_PLAYLIST'],
    ['Gaane baja do.', 'PLAY_FAVOURITE_PLAYLIST'],
    ['Music play karo.', 'PLAY_FAVOURITE_PLAYLIST'],
    ['Mera favourite playlist chalao.', 'PLAY_FAVOURITE_PLAYLIST'],
    ['Gaana band karo.', 'STOP_MUSIC'],
    ['Music pause karo.', 'PAUSE_MUSIC'],
    ['Agla gaana chalao.', 'NEXT_SONG'],
    ['Pichhla gaana chalao.', 'PREVIOUS_SONG'],
  ];

  for (const [cmd, action] of expected) {
    assert.equal(detectSpotifyVoiceAction(cmd), action, `Failed detection for "${cmd}"`);
  }

  // Must not hijack explicit YouTube commands
  assert.equal(detectSpotifyVoiceAction('Open youtube and search Arjit Singh song'), null);
});

test('Spotify high-priority routing handles disconnected, missing playlist, offline, connected playback, and already-playing guard', () => {
  const baseConfigs = createDefaultSpotifyConfigsMap();

  // 1. Disconnected user gets exact prompt
  const disconnected = processYaduCommand('Play music', createBaseContext({ spotifyConfigs: baseConfigs }));
  assert.equal(disconnected.intent, 'spotify_disconnected');
  assert.equal(disconnected.replyText, 'Please connect your Spotify account first.');

  // 2. Non-default user with no playlist gets missing playlist prompt
  const noPlaylist = processYaduCommand(
    'Play music',
    createBaseContext({
      settings: { ...DEFAULT_SETTINGS, activeProfileScopeId: 'user-2' },
      spotifyConfigs: {
        ...baseConfigs,
        'user-2': { ...createInitialSpotifyConfigForUser('user-2'), connectionStatus: 'CONNECTED' },
      },
    }),
  );
  assert.equal(noPlaylist.intent, 'spotify_missing_playlist');
  assert.equal(noPlaylist.replyText, 'Please add your favourite Spotify playlist in Settings.');

  // 3. Connected + online plays favourite playlist directly (NOT YouTube)
  const connectedConfigs = {
    default: { ...baseConfigs.default, connectionStatus: 'CONNECTED' as const },
  };
  const playRes = processYaduCommand('Play music', createBaseContext({ spotifyConfigs: connectedConfigs }));
  assert.equal(playRes.intent, 'spotify_play_favourite_playlist');
  assert.equal(playRes.replyText, 'Playing your favourite playlist.');
  const spEffect = playRes.sideEffects.find((s) => s.type === 'spotify_action');
  assert.ok(spEffect && spEffect.type === 'spotify_action');
  assert.equal(spEffect.playlistUri, SPOTIFY_DEFAULTS.playlistUri);

  // 4. Connected + offline explains internet unavailability honestly
  const offlineRes = processYaduCommand(
    'Play my favourite playlist',
    createBaseContext({ isOnline: false, spotifyConfigs: connectedConfigs }),
  );
  assert.equal(offlineRes.intent, 'spotify_no_internet');

  // 5. Already playing guard prevents unnecessary restart
  const alreadyRes = processYaduCommand(
    'Play music',
    createBaseContext({
      spotifyConfigs: connectedConfigs,
      spotifyPlayback: {
        isPlaying: true,
        isPaused: false,
        isShuffling: false,
        activePlaylistId: SPOTIFY_DEFAULTS.playlistId,
        trackTitle: SPOTIFY_DEFAULTS.playlistName,
        trackArtist: 'Spotify Playlist',
        lastError: '',
      },
    }),
  );
  assert.equal(alreadyRes.intent, 'spotify_already_playing');

  // 6. YouTube search still routes to YouTube cleanly
  const ytRes = processYaduCommand(
    'Open youtube and search Arjit Singh song',
    createBaseContext({ spotifyConfigs: connectedConfigs }),
  );
  assert.equal(ytRes.intent, 'online_youtube');
});

test('Devanagari speech transcriptions like प्ले माय फेवरेट सॉन्ग route cleanly to Spotify', () => {
  const devanagariCases: Array<[string, ReturnType<typeof detectSpotifyVoiceAction>]> = [
    ['प्ले माय फेवरेट सॉन्ग', 'PLAY_FAVOURITE_PLAYLIST'],
    ['प्ले माई फेवरेट सॉन्ग', 'PLAY_FAVOURITE_PLAYLIST'],
    ['प्ले माय फेवरेट प्लेलिस्ट', 'PLAY_FAVOURITE_PLAYLIST'],
    ['मेरा फेवरेट गाना चलाओ', 'PLAY_FAVOURITE_PLAYLIST'],
    ['मेरा पसंदीदा गाना चलाओ', 'PLAY_FAVOURITE_PLAYLIST'],
    ['गाना चलाओ', 'PLAY_FAVOURITE_PLAYLIST'],
    ['म्यूजिक प्ले करो', 'PLAY_FAVOURITE_PLAYLIST'],
    ['स्पॉटिफाई चलाओ', 'PLAY_FAVOURITE_PLAYLIST'],
    ['हे यदु प्ले माय फेवरेट सॉन्ग', 'PLAY_FAVOURITE_PLAYLIST'],
    ['पॉज म्यूजिक', 'PAUSE_MUSIC'],
    ['गाना बंद करो', 'STOP_MUSIC'],
    ['रिज्यूम म्यूजिक', 'RESUME_MUSIC'],
    ['नेक्स्ट सॉन्ग', 'NEXT_SONG'],
    ['अगला गाना चलाओ', 'NEXT_SONG'],
    ['पिछला गाना चलाओ', 'PREVIOUS_SONG'],
    ['शफल प्लेलिस्ट', 'SHUFFLE_PLAYLIST'],
  ];

  for (const [cmd, expected] of devanagariCases) {
    assert.equal(detectSpotifyVoiceAction(cmd), expected, `Failed Devanagari detection for "${cmd}"`);
  }

  assert.equal(detectSpotifyVoiceAction('यूट्यूब पर अरिजीत सिंह का गाना चलाओ'), null);

  const baseConfigs = createDefaultSpotifyConfigsMap();
  const connectedConfigs = {
    default: { ...baseConfigs.default, connectionStatus: 'CONNECTED' as const },
  };
  const playDevanagari = processYaduCommand(
    'प्ले माय फेवरेट सॉन्ग',
    createBaseContext({ spotifyConfigs: connectedConfigs }),
  );
  assert.equal(playDevanagari.intent, 'spotify_play_favourite_playlist');
  assert.equal(playDevanagari.replyText, 'Playing your favourite playlist.');
});

