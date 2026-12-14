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

export function detectSpotifyVoiceAction(rawInput: string): SpotifyVoiceAction | null {
  const lower = rawInput
    .trim()
    .toLowerCase()
    .replace(/\s+/g, ' ')
    .replace(/[.?!।,]+$/g, '')
    .trim();
  if (!lower) return null;

  // Preserve YouTube priority when user explicitly names YouTube
  if (/\b(youtube|you\s*tube|yt)\b/.test(lower)) {
    return null;
  }

  if (
    /^(?:play\s+)?(?:the\s+)?next\s+(?:song|track|music|gaana)$/.test(lower) ||
    /\b(?:agla\s+(?:gaana|gana|song)|next\s+(?:song|track))\b/.test(lower)
  ) {
    return 'NEXT_SONG';
  }

  if (
    /^(?:play\s+)?(?:the\s+)?(?:previous|prev|last)\s+(?:song|track|music|gaana)$/.test(lower) ||
    /\b(?:pichhla\s+(?:gaana|gana|song)|pichla\s+(?:gaana|gana)|previous\s+(?:song|track))\b/.test(lower)
  ) {
    return 'PREVIOUS_SONG';
  }

  if (/\bshuffle\s+(?:my\s+)?(?:favourite\s+|favorite\s+|spotify\s+)?(?:playlist|music|songs?|gaane)\b/.test(lower)) {
    return 'SHUFFLE_PLAYLIST';
  }

  if (
    /^(?:pause|ruk|roko)\s+(?:the\s+)?(?:music|song|songs|gaana|gana|spotify|playback)$/.test(lower) ||
    /\b(?:music|gaana|gana|spotify)\s+(?:pause|band)\s*(?:karo|kardo|kar\s+do)?$/.test(lower)
  ) {
    return lower.includes('band') ? 'STOP_MUSIC' : 'PAUSE_MUSIC';
  }

  if (
    /^(?:stop|band\s+karo)\s+(?:the\s+)?(?:music|song|songs|gaana|gana|spotify|playlist)$/.test(lower) ||
    /^(?:gaana|gana|music)\s+band\s+karo$/.test(lower)
  ) {
    return 'STOP_MUSIC';
  }

  if (
    /^(?:resume|continue|unpause)\s+(?:the\s+)?(?:music|song|songs|gaana|spotify|playlist)$/.test(lower) ||
    /^(?:music|gaana)\s+(?:resume|dobara\s+chalao)$/.test(lower)
  ) {
    return 'RESUME_MUSIC';
  }

  const explicitPlay =
    /\b(?:play|start|chalao|chalu\s+karo|baja\s+do|bajao|sunao)\b.*\b(?:favourite|favorite|spotify|playlist|gaane|gane|gaana|music|songs?)\b/.test(
      lower,
    ) ||
    /\b(?:mere|meri|mera|my)\s+(?:favourite|favorite|spotify)\s+(?:gaane|gane|playlist|songs?)\s*(?:chalao|play\s+karo|baja\s+do|bajao|play)?\b/.test(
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
