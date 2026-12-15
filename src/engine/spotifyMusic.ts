import type { SpotifyConnectionStatus, SpotifyUserMusicConfig } from './types';

export const SPOTIFY_DEFAULTS = {
  playlistId: '07laFTXaeXgG9ikqzI2VOs',
  playlistUrl:
    'https://open.spotify.com/playlist/07laFTXaeXgG9ikqzI2VOs?si=YDcr69zVRDC5F3T_pCQZxg&utm_source=copy-link',
  playlistUri: 'spotify:playlist:07laFTXaeXgG9ikqzI2VOs',
  playlistName: 'Yadu Favourite Mix',
  embedBaseUrl: 'https://open.spotify.com/embed/playlist',
} as const;

export interface SpotifyPlaylistParseResult {
  isValid: boolean;
  playlistId: string;
  playlistUri: string;
  canonicalUrl: string;
  errorMessage: string;
}

const HTTPS_PLAYLIST_REGEX =
  /^https:\/\/open\.spotify\.com\/(?:intl-[a-z]{2}(?:-[a-z]{2})?\/)?playlist\/([A-Za-z0-9]{15,32})(?:\?[^#\s]*)?\/?$/;
const URI_PLAYLIST_REGEX = /^spotify:playlist:([A-Za-z0-9]{15,32})$/;

export function parseAndValidateSpotifyPlaylist(rawInput: string): SpotifyPlaylistParseResult {
  const trimmed = rawInput.trim();
  if (!trimmed) {
    return {
      isValid: false,
      playlistId: '',
      playlistUri: '',
      canonicalUrl: '',
      errorMessage: 'Please enter a valid Spotify playlist URL or URI.',
    };
  }
  const httpsMatch = trimmed.match(HTTPS_PLAYLIST_REGEX);
  if (httpsMatch) {
    const id = httpsMatch[1];
    return {
      isValid: true,
      playlistId: id,
      playlistUri: `spotify:playlist:${id}`,
      canonicalUrl: trimmed,
      errorMessage: '',
    };
  }
  const uriMatch = trimmed.match(URI_PLAYLIST_REGEX);
  if (uriMatch) {
    const id = uriMatch[1];
    return {
      isValid: true,
      playlistId: id,
      playlistUri: `spotify:playlist:${id}`,
      canonicalUrl: `https://open.spotify.com/playlist/${id}`,
      errorMessage: '',
    };
  }
  return {
    isValid: false,
    playlistId: '',
    playlistUri: '',
    canonicalUrl: '',
    errorMessage: 'Invalid Spotify playlist link. Use https://open.spotify.com/playlist/{id} or spotify:playlist:{id}.',
  };
}

export type SpotifyVoiceAction =
  | 'PLAY_FAVOURITE_PLAYLIST'
  | 'RESUME_MUSIC'
  | 'PAUSE_MUSIC'
  | 'STOP_MUSIC'
  | 'NEXT_SONG'
  | 'PREVIOUS_SONG'
  | 'SHUFFLE_PLAYLIST';

export function normalizeSpotifyTranscript(rawInput: string): string {
  const devanagariWordMap: Array<[RegExp, string]> = [
    [/प्ले\s*लिस्ट|प्लेलिस्ट/g, ' playlist '],
    [/यू\s*ट्यूब|यूट्यूब|वाईटी/g, ' youtube '],
    [/स्पॉटिफाई|स्पॉटीफाई|स्पॉटिफ़ाई|स्पॉटीफ़ाई/g, ' spotify '],
    [/फ़ेवरेट|फ़ेवरिट|फेवरेट|फेवरिट|फेबरेट|पसंदीदा|मनपसंद/g, ' favourite '],
    [/सॉन्ग्स|सॉन्ग|सांग्स|सांग|गाने|गानों|गाना/g, ' song '],
    [/म्यूज़िक|म्यूजिक|संगीत/g, ' music '],
    [/प्ले/g, ' play '],
    [/स्टार्ट/g, ' start '],
    [/चालू\s*करो|चला\s*दो|चलाओ|चलाना|बजा\s*दो|बजाओ|सुनाओ|लगाओ/g, ' chalao '],
    [/माय|माई|मेरा|मेरी|मेरे|अपना|अपनी|अपने/g, ' my '],
    [/पॉज़|पॉज|रोको|रुक\s*जाओ|रुको/g, ' pause '],
    [/स्टॉप|बंद\s*कर\s*दो|बंद\s*करो|बंद/g, ' band '],
    [/रिज्यूम|रीज़्यूम|दोबारा\s*चलाओ|फिर\s*से\s*चलाओ|कंटिन्यू/g, ' resume '],
    [/नेक्स्ट|अगला/g, ' next '],
    [/प्रीवियस|पिछला|लास्ट/g, ' previous '],
    [/शफ़ल|शफल/g, ' shuffle '],
    [/कर\s*दो|करो/g, ' karo '],
    [/यदु|यादु/g, ' yadu '],
  ];

  let normalized = rawInput.trim().toLowerCase();
  for (const [pattern, replacement] of devanagariWordMap) {
    normalized = normalized.replace(pattern, replacement);
  }

  return normalized
    .replace(/\s+/g, ' ')
    .replace(/[.?!।,]+$/g, '')
    .trim();
}

export function detectSpotifyVoiceAction(rawInput: string): SpotifyVoiceAction | null {
  const lower = normalizeSpotifyTranscript(rawInput);
  if (!lower) return null;

  // Preserve YouTube priority when user explicitly names YouTube
  if (/\b(youtube|you\s*tube|yt)\b/.test(lower)) {
    return null;
  }

  if (
    /^(?:play\s+)?(?:the\s+)?next\s+(?:song|track|music|gaana)$/.test(lower) ||
    /\b(?:agla\s+(?:gaana|gana|song)|next\s+(?:song|track|music|gaana))\b/.test(lower)
  ) {
    return 'NEXT_SONG';
  }

  if (
    /^(?:play\s+)?(?:the\s+)?(?:previous|prev|last)\s+(?:song|track|music|gaana)$/.test(lower) ||
    /\b(?:pichhla\s+(?:gaana|gana|song)|pichla\s+(?:gaana|gana)|previous\s+(?:song|track|music|gaana))\b/.test(lower)
  ) {
    return 'PREVIOUS_SONG';
  }

  if (
    /\bshuffle\s+(?:my\s+)?(?:favourite\s+|favorite\s+|spotify\s+)?(?:playlist|music|songs?|gaane)\b/.test(lower) ||
    /\b(?:my\s+)?(?:favourite\s+|favorite\s+|spotify\s+)?(?:playlist|music|songs?|gaane)\s+shuffle\b/.test(lower)
  ) {
    return 'SHUFFLE_PLAYLIST';
  }

  if (
    /^(?:pause|ruk|roko)\s+(?:the\s+)?(?:music|song|songs|gaana|gana|spotify|playback)$/.test(lower) ||
    /\b(?:music|song|songs|gaana|gana|spotify)\s+(?:pause|band)\s*(?:karo|kardo|kar\s+do)?$/.test(lower)
  ) {
    return lower.includes('band') ? 'STOP_MUSIC' : 'PAUSE_MUSIC';
  }

  if (
    /^(?:stop|band\s*(?:karo)?)\s+(?:the\s+)?(?:music|song|songs|gaana|gana|spotify|playlist)$/.test(lower) ||
    /^(?:music|song|songs|gaana|gana|spotify)\s+band\s*(?:karo)?$/.test(lower)
  ) {
    return 'STOP_MUSIC';
  }

  if (
    /^(?:resume|continue|unpause)\s+(?:the\s+)?(?:music|song|songs|gaana|spotify|playlist)$/.test(lower) ||
    /^(?:music|song|gaana)\s+(?:resume|dobara\s+chalao)(?:\s+karo)?$/.test(lower)
  ) {
    return 'RESUME_MUSIC';
  }

  const explicitPlay =
    /\b(?:play|start|chalao|chalu\s+karo|baja\s+do|bajao|sunao)\b.*\b(?:favourite|favorite|spotify|playlist|gaane|gane|gaana|music|songs?)\b/.test(
      lower,
    ) ||
    /\b(?:favourite|favorite|spotify|playlist|gaane|gane|gaana|music|songs?)\s*(?:play|start|chalao|chalu\s+karo|baja\s+do|bajao|sunao|karo)\b/.test(
      lower,
    ) ||
    /\b(?:mere|meri|mera|my)\s+(?:favourite|favorite|spotify)\s+(?:gaane|gane|gaana|playlist|music|songs?)\s*(?:chalao|play\s+karo|baja\s+do|bajao|play|karo)?\b/.test(
      lower,
    ) ||
    /^(?:gaane\s+baja\s+do|music\s+play\s+karo|music\s+chalao|play\s+music|yadu\s+music\s+chalao|start\s+my\s+favourite\s+songs|play\s+my\s+favourite\s+playlist|play\s+my\s+spotify\s+playlist|mere\s+favourite\s+gaane\s+chalao|meri\s+spotify\s+playlist\s+play\s+karo|mera\s+favourite\s+playlist\s+chalao)$/.test(
      lower,
    );

  if (explicitPlay) {
    const asksSpecificArtist =
      /^play\s+(?!my\b|favourite\b|favorite\b|spotify\b|music\b|the\s+music\b|songs?\b|gaane\b)[a-z]+\s+.*\b(song|gaana)\b/.test(
        lower,
      );
    if (!asksSpecificArtist) {
      return 'PLAY_FAVOURITE_PLAYLIST';
    }
  }

  return null;
}

export function isDeveloperDefaultUserScope(userId: string): boolean {
  const clean = (userId || 'default').trim().toLowerCase();
  return clean === 'default' || clean === 'ankit' || clean === 'developer';
}

export function createInitialSpotifyConfigForUser(userId: string): SpotifyUserMusicConfig {
  const scope = (userId || 'default').trim() || 'default';
  const now = Date.now();
  if (isDeveloperDefaultUserScope(scope)) {
    return {
      id: `spotify_${scope}`,
      userId: scope,
      playlistUrl: SPOTIFY_DEFAULTS.playlistUrl,
      playlistUri: SPOTIFY_DEFAULTS.playlistUri,
      playlistId: SPOTIFY_DEFAULTS.playlistId,
      playlistName: SPOTIFY_DEFAULTS.playlistName,
      isDefault: true,
      isEnabled: true,
      connectionStatus: 'DISCONNECTED',
      createdAt: now,
      updatedAt: now,
    };
  }
  return {
    id: `spotify_${scope}`,
    userId: scope,
    playlistUrl: '',
    playlistUri: '',
    playlistId: '',
    playlistName: '',
    isDefault: false,
    isEnabled: true,
    connectionStatus: 'DISCONNECTED',
    createdAt: now,
    updatedAt: now,
  };
}

export function resolveSpotifyConfigForUser(
  configs: Record<string, SpotifyUserMusicConfig>,
  userId: string,
): SpotifyUserMusicConfig {
  const scope = (userId || 'default').trim() || 'default';
  return configs[scope] || createInitialSpotifyConfigForUser(scope);
}

export function createDefaultSpotifyConfigsMap(): Record<string, SpotifyUserMusicConfig> {
  return {
    default: createInitialSpotifyConfigForUser('default'),
  };
}

export function validateConnectionStatusTransition(
  current: SpotifyConnectionStatus,
  next: SpotifyConnectionStatus,
): SpotifyConnectionStatus {
  if (next === 'CONNECTED' || next === 'DISCONNECTED' || next === 'CONNECTING' || next === 'ERROR') {
    return next;
  }
  return current;
}
