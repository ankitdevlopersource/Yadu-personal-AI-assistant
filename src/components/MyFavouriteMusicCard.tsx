import React, { useEffect, useState } from 'react';
import {
  CheckCircle2,
  ExternalLink,
  Link2,
  Music2,
  Pause,
  Play,
  Shuffle,
  SkipBack,
  SkipForward,
  Trash2,
  Unplug,
} from 'lucide-react';
import {
  SPOTIFY_DEFAULTS,
  isDeveloperDefaultUserScope,
  parseAndValidateSpotifyPlaylist,
} from '../engine/spotifyMusic';
import type {
  SpotifyPlaybackState,
  SpotifyUserMusicConfig,
  ThemePalette,
} from '../engine/types';

interface MyFavouriteMusicCardProps {
  palette: ThemePalette;
  activeUserId: string;
  config: SpotifyUserMusicConfig;
  playback: SpotifyPlaybackState;
  isOnline: boolean;
  onSavePlaylist: (parsed: {
    playlistUrl: string;
    playlistUri: string;
    playlistId: string;
    playlistName: string;
  }) => void;
  onToggleDefault: (isDefault: boolean) => void;
  onConnectSpotify: () => void;
  onDisconnectSpotify: () => void;
  onRemovePlaylist: () => void;
  onPlayFavouritePlaylist: () => void;
  onPauseOrResume: () => void;
  onNextTrack: () => void;
  onPreviousTrack: () => void;
  onShufflePlaylist: () => void;
}

export const MyFavouriteMusicCard: React.FC<MyFavouriteMusicCardProps> = ({
  palette,
  activeUserId,
  config,
  playback,
  isOnline,
  onSavePlaylist,
  onToggleDefault,
  onConnectSpotify,
  onDisconnectSpotify,
  onRemovePlaylist,
  onPlayFavouritePlaylist,
  onPauseOrResume,
  onNextTrack,
  onPreviousTrack,
  onShufflePlaylist,
}) => {
  const [urlInput, setUrlInput] = useState(config.playlistUrl || '');
  const [nameInput, setNameInput] = useState(config.playlistName || '');
  const [validationError, setValidationError] = useState('');
  const [feedbackMessage, setFeedbackMessage] = useState('');

  useEffect(() => {
    setUrlInput(config.playlistUrl || '');
    setNameInput(config.playlistName || '');
    setValidationError('');
    setFeedbackMessage('');
  }, [activeUserId, config.playlistUrl, config.playlistName]);

  const handleSave = (e: React.FormEvent) => {
    e.preventDefault();
    const parsed = parseAndValidateSpotifyPlaylist(urlInput);
    if (!parsed.isValid) {
      setValidationError(parsed.errorMessage);
      setFeedbackMessage('');
      return;
    }
    setValidationError('');
    const resolvedName =
      nameInput.trim() ||
      (parsed.playlistId === SPOTIFY_DEFAULTS.playlistId
        ? SPOTIFY_DEFAULTS.playlistName
        : `Spotify Playlist (${parsed.playlistId.slice(0, 6)})`);
    onSavePlaylist({
      playlistUrl: parsed.canonicalUrl,
      playlistUri: parsed.playlistUri,
      playlistId: parsed.playlistId,
      playlistName: resolvedName,
    });
    setFeedbackMessage('Favourite Spotify playlist saved for this profile.');
  };

  const handleTestPlaylist = () => {
    const targetUrl = urlInput.trim() || config.playlistUrl;
    const parsed = parseAndValidateSpotifyPlaylist(targetUrl);
    if (!parsed.isValid) {
      setValidationError(parsed.errorMessage);
      setFeedbackMessage('');
      return;
    }
    if (!isOnline) {
      setValidationError('Internet is unavailable. Connect to verify and stream your Spotify playlist.');
      setFeedbackMessage('');
      return;
    }
    setValidationError('');
    setFeedbackMessage(
      `Playlist verified (${parsed.playlistUri}). Status: ${config.connectionStatus}.`,
    );
  };

  const isConnected = config.connectionStatus === 'CONNECTED';
  const hasSavedPlaylist = Boolean(config.playlistId);
  const playbackStatusLabel = playback.lastError
    ? `Error: ${playback.lastError}`
    : playback.isPlaying && !playback.isPaused
      ? playback.isShuffling
        ? 'Playing (Shuffle On)'
        : 'Playing'
      : playback.isPaused
        ? 'Paused'
        : 'Idle';

  return (
    <div
      className="rounded-2xl border border-slate-800 bg-[#0b0e18] p-5 space-y-4"
      data-testid="my-favourite-music-card"
    >
      <div className="flex flex-wrap items-center justify-between gap-2">
        <div className="flex items-center gap-2">
          <Music2 className="w-4 h-4 text-emerald-400" />
          <h3 className="text-base font-semibold text-white">My Favourite Music</h3>
        </div>
        <span
          data-testid="spotify-connection-status"
          className={`text-xs font-mono-tabular px-2.5 py-1 rounded-lg border ${
            isConnected
              ? 'border-emerald-500/40 bg-emerald-500/10 text-emerald-300'
              : config.connectionStatus === 'ERROR'
                ? 'border-rose-500/40 bg-rose-500/10 text-rose-300'
                : 'border-slate-700 bg-slate-900 text-slate-300'
          }`}
        >
          Spotify: {config.connectionStatus} · Scope: {activeUserId}
        </span>
      </div>

      <p className="text-xs text-slate-400">
        Save your Spotify favourite playlist per profile. Commands like &ldquo;Play music&rdquo; or
        &ldquo;Yadu music chalao&rdquo; play it directly without opening random YouTube videos.
      </p>

      {/* Status Summary Grid */}
      <div className="rounded-xl border border-slate-800/90 bg-slate-950/60 p-3.5 space-y-1.5 text-xs">
        <div className="flex flex-wrap justify-between gap-2">
          <span className="text-slate-400">Playlist Name:</span>
          <span className="font-medium text-white" data-testid="spotify-playlist-name">
            {config.playlistName || (hasSavedPlaylist ? `Playlist (${config.playlistId})` : 'Not configured')}
          </span>
        </div>
        <div className="flex flex-wrap justify-between gap-2">
          <span className="text-slate-400">Playlist Status:</span>
          <span className="font-mono-tabular text-sky-300" data-testid="spotify-playlist-status">
            {hasSavedPlaylist
              ? config.isDefault
                ? 'Saved · Default Playlist'
                : 'Saved · Custom Playlist'
              : 'Empty'}
          </span>
        </div>
        <div className="flex flex-wrap justify-between gap-2">
          <span className="text-slate-400">Saved Playlist URL:</span>
          <span className="font-mono-tabular text-slate-200 truncate max-w-[320px]" data-testid="spotify-saved-url">
            {config.playlistUrl || 'None'}
          </span>
        </div>
        <div className="flex flex-wrap justify-between gap-2">
          <span className="text-slate-400">Playback Status:</span>
          <span className="font-mono-tabular text-emerald-300" data-testid="spotify-playback-status">
            {playbackStatusLabel}
          </span>
        </div>
        {(playback.trackTitle || playback.trackArtist) && (
          <div className="flex flex-wrap justify-between gap-2">
            <span className="text-slate-400">Current Track:</span>
            <span className="text-white" data-testid="spotify-current-track">
              {playback.trackTitle}
              {playback.trackArtist ? ` — ${playback.trackArtist}` : ''}
            </span>
          </div>
        )}
      </div>

      {/* Playlist Form */}
      <form onSubmit={handleSave} className="space-y-2.5 text-xs">
        <div className="grid grid-cols-1 sm:grid-cols-3 gap-2">
          <div className="sm:col-span-2">
            <label htmlFor="spotify-playlist-url" className="block text-slate-400 mb-1">
              Spotify Playlist URL or URI
            </label>
            <input
              id="spotify-playlist-url"
              type="text"
              value={urlInput}
              onChange={(e) => {
                setUrlInput(e.target.value);
                if (validationError) setValidationError('');
              }}
              placeholder="https://open.spotify.com/playlist/{id} or spotify:playlist:{id}"
              className="w-full rounded-xl border border-slate-700 bg-slate-900 px-3 py-2 text-xs text-white"
            />
          </div>
          <div>
            <label htmlFor="spotify-playlist-name" className="block text-slate-400 mb-1">
              Playlist Label (optional)
            </label>
            <input
              id="spotify-playlist-name"
              type="text"
              value={nameInput}
              onChange={(e) => setNameInput(e.target.value)}
              placeholder="My Favourite Playlist"
              className="w-full rounded-xl border border-slate-700 bg-slate-900 px-3 py-2 text-xs text-white"
            />
          </div>
        </div>

        <label className="flex items-center justify-between px-3 py-2.5 rounded-xl border border-slate-800 text-slate-200 cursor-pointer">
          <span>Use as Default Favourite Playlist for &ldquo;Play music&rdquo;</span>
          <input
            type="checkbox"
            aria-label="Default playlist toggle"
            checked={config.isDefault}
            onChange={(e) => onToggleDefault(e.target.checked)}
            className="accent-sky-400 w-4 h-4"
          />
        </label>

        {validationError && (
          <p className="text-xs text-rose-400" role="alert" data-testid="spotify-validation-error">
            {validationError}
          </p>
        )}
        {feedbackMessage && (
          <p className="text-xs text-emerald-400 flex items-center gap-1.5" data-testid="spotify-feedback">
            <CheckCircle2 className="w-3.5 h-3.5" />
            {feedbackMessage}
          </p>
        )}

        {/* Primary Action Buttons */}
        <div className="flex flex-wrap gap-2 pt-1">
          <button
            type="submit"
            className="inline-flex items-center gap-1.5 px-3.5 py-2 rounded-xl font-semibold text-slate-950 min-h-[38px]"
            style={{ backgroundColor: palette.accent }}
          >
            <Link2 className="w-3.5 h-3.5" />
            Save Playlist
          </button>

          {!isConnected ? (
            <button
              type="button"
              onClick={onConnectSpotify}
              className="inline-flex items-center gap-1.5 px-3.5 py-2 rounded-xl border border-emerald-500/40 bg-emerald-500/15 text-emerald-300 font-medium min-h-[38px]"
            >
              Connect Spotify
            </button>
          ) : (
            <button
              type="button"
              onClick={onDisconnectSpotify}
              className="inline-flex items-center gap-1.5 px-3.5 py-2 rounded-xl border border-slate-700 text-slate-300 hover:text-white min-h-[38px]"
            >
              <Unplug className="w-3.5 h-3.5" />
              Disconnect Spotify
            </button>
          )}

          <button
            type="button"
            onClick={handleTestPlaylist}
            className="inline-flex items-center gap-1.5 px-3 py-2 rounded-xl border border-slate-700 text-slate-200 hover:border-slate-500 min-h-[38px]"
          >
            Test Playlist
          </button>

          <button
            type="button"
            onClick={onPlayFavouritePlaylist}
            className="inline-flex items-center gap-1.5 px-3.5 py-2 rounded-xl border border-sky-500/40 bg-sky-500/15 text-sky-300 font-medium min-h-[38px]"
          >
            <Play className="w-3.5 h-3.5" />
            Play Favourite Playlist
          </button>

          {hasSavedPlaylist && (
            <button
              type="button"
              onClick={onRemovePlaylist}
              className="inline-flex items-center gap-1.5 px-3 py-2 rounded-xl border border-rose-500/40 text-rose-400 hover:bg-rose-500/10 min-h-[38px]"
            >
              <Trash2 className="w-3.5 h-3.5" />
              Remove Playlist
            </button>
          )}

          {isDeveloperDefaultUserScope(activeUserId) && !hasSavedPlaylist && (
            <button
              type="button"
              onClick={() =>
                onSavePlaylist({
                  playlistUrl: SPOTIFY_DEFAULTS.playlistUrl,
                  playlistUri: SPOTIFY_DEFAULTS.playlistUri,
                  playlistId: SPOTIFY_DEFAULTS.playlistId,
                  playlistName: SPOTIFY_DEFAULTS.playlistName,
                })
              }
              className="inline-flex items-center gap-1.5 px-3 py-2 rounded-xl border border-slate-700 text-slate-300 min-h-[38px]"
            >
              Restore Developer Default
            </button>
          )}
        </div>
      </form>

      {/* Playback Controls & Embedded Spotify Preview */}
      {hasSavedPlaylist && (
        <div className="border-t border-slate-800 pt-3 flex flex-wrap items-center justify-between gap-2 text-xs">
          <div className="flex flex-wrap items-center gap-1.5">
            <button
              type="button"
              onClick={onPreviousTrack}
              aria-label="Previous Spotify track"
              className="p-2 rounded-lg border border-slate-700 text-slate-200 hover:bg-slate-800"
            >
              <SkipBack className="w-3.5 h-3.5" />
            </button>
            <button
              type="button"
              onClick={onPauseOrResume}
              className="inline-flex items-center gap-1 px-3 py-1.5 rounded-lg border border-slate-700 text-slate-200 hover:bg-slate-800"
            >
              {playback.isPlaying && !playback.isPaused ? (
                <>
                  <Pause className="w-3.5 h-3.5" />
                  <span>Pause</span>
                </>
              ) : (
                <>
                  <Play className="w-3.5 h-3.5" />
                  <span>Resume</span>
                </>
              )}
            </button>
            <button
              type="button"
              onClick={onNextTrack}
              aria-label="Next Spotify track"
              className="p-2 rounded-lg border border-slate-700 text-slate-200 hover:bg-slate-800"
            >
              <SkipForward className="w-3.5 h-3.5" />
            </button>
            <button
              type="button"
              onClick={onShufflePlaylist}
              className={`inline-flex items-center gap-1 px-2.5 py-1.5 rounded-lg border ${
                playback.isShuffling
                  ? 'border-emerald-400/50 text-emerald-300 bg-emerald-500/10'
                  : 'border-slate-700 text-slate-300'
              }`}
            >
              <Shuffle className="w-3.5 h-3.5" />
              <span>Shuffle</span>
            </button>
          </div>

          <a
            href={config.playlistUrl}
            target="_blank"
            rel="noopener noreferrer"
            className="inline-flex items-center gap-1 text-sky-400 hover:underline"
          >
            <ExternalLink className="w-3.5 h-3.5" />
            <span>Open in Spotify</span>
          </a>
        </div>
      )}
    </div>
  );
};
