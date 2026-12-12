// Local Web Audio synthesizer (activation chimes, timer alerts, ambient tone)
// and browser Web Speech API (SpeechRecognition + SpeechSynthesis) wrapper.
// Zero cloud AI APIs used anywhere.

let sharedAudioCtx: AudioContext | null = null;
let musicOscillators: OscillatorNode[] = [];
let musicGain: GainNode | null = null;

function getAudioContext(): AudioContext | null {
  if (typeof window === 'undefined') return null;
  const AudioCtx = window.AudioContext || (window as unknown as { webkitAudioContext?: typeof AudioContext }).webkitAudioContext;
  if (!AudioCtx) return null;
  if (!sharedAudioCtx) {
    sharedAudioCtx = new AudioCtx();
  }
  if (sharedAudioCtx.state === 'suspended') {
    sharedAudioCtx.resume().catch(() => {});
  }
  return sharedAudioCtx;
}

export function playActivationChime(): void {
  const ctx = getAudioContext();
  if (!ctx) return;

  const now = ctx.currentTime;
  const freqs = [520, 780, 1040];
  freqs.forEach((f, idx) => {
    const osc = ctx.createOscillator();
    const gain = ctx.createGain();
    osc.type = 'sine';
    osc.frequency.setValueAtTime(f, now + idx * 0.055);
    gain.gain.setValueAtTime(0.001, now + idx * 0.055);
    gain.gain.exponentialRampToValueAtTime(0.08, now + idx * 0.055 + 0.02);
    gain.gain.exponentialRampToValueAtTime(0.0001, now + idx * 0.055 + 0.22);
    osc.connect(gain);
    gain.connect(ctx.destination);
    osc.start(now + idx * 0.055);
    osc.stop(now + idx * 0.055 + 0.24);
  });
}

export function playTimerAlert(): void {
  const ctx = getAudioContext();
  if (!ctx) return;
  const now = ctx.currentTime;
  [0, 0.25, 0.5].forEach((offset) => {
    const osc = ctx.createOscillator();
    const gain = ctx.createGain();
    osc.type = 'triangle';
    osc.frequency.setValueAtTime(880, now + offset);
    gain.gain.setValueAtTime(0.001, now + offset);
    gain.gain.exponentialRampToValueAtTime(0.12, now + offset + 0.03);
    gain.gain.exponentialRampToValueAtTime(0.0001, now + offset + 0.2);
    osc.connect(gain);
    gain.connect(ctx.destination);
    osc.start(now + offset);
    osc.stop(now + offset + 0.22);
  });
}

export function toggleAmbientSynth(play: boolean): boolean {
  const ctx = getAudioContext();
  if (!ctx) return false;

  if (!play) {
    musicOscillators.forEach((o) => {
      try {
        o.stop();
      } catch {}
    });
    musicOscillators = [];
    if (musicGain) {
      musicGain.disconnect();
      musicGain = null;
    }
    return false;
  }

  if (musicOscillators.length > 0) return true;
  const gain = ctx.createGain();
  gain.gain.setValueAtTime(0.035, ctx.currentTime);
  gain.connect(ctx.destination);
  musicGain = gain;

  const chord = [220, 277.18, 329.63, 440];
  musicOscillators = chord.map((freq) => {
    const osc = ctx.createOscillator();
    osc.type = 'sine';
    osc.frequency.setValueAtTime(freq, ctx.currentTime);
    osc.connect(gain);
    osc.start();
    return osc;
  });
  return true;
}

export function speakLocally(
  text: string,
  options: {
    voiceName?: string;
    rate?: number;
    pitch?: number;
    lang?: 'en' | 'hi';
    onStart?: () => void;
    onEnd?: () => void;
  },
): void {
  if (typeof window === 'undefined' || !('speechSynthesis' in window)) {
    options.onStart?.();
    setTimeout(() => options.onEnd?.(), Math.min(2400, Math.max(900, text.length * 32)));
    return;
  }

  try {
    window.speechSynthesis.cancel();
    const utterance = new SpeechSynthesisUtterance(text);
    utterance.rate = options.rate ?? 1.0;
    utterance.pitch = options.pitch ?? 1.0;
    utterance.lang = options.lang === 'hi' ? 'en-IN' : 'en-US';

    const voices = window.speechSynthesis.getVoices();
    if (options.voiceName) {
      const selected = voices.find(
        (v) => v.voiceURI === options.voiceName || v.name === options.voiceName,
      );
      if (selected) utterance.voice = selected;
    } else {
      const indianOrEnglish =
        voices.find((v) => v.lang.includes('en-IN')) ||
        voices.find((v) => v.lang.startsWith('en'));
      if (indianOrEnglish) utterance.voice = indianOrEnglish;
    }

    let ended = false;
    const finish = () => {
      if (!ended) {
        ended = true;
        options.onEnd?.();
      }
    };

    utterance.onstart = () => options.onStart?.();
    utterance.onend = finish;
    utterance.onerror = finish;

    options.onStart?.();
    window.speechSynthesis.speak(utterance);

    setTimeout(finish, Math.min(6000, Math.max(1500, text.length * 55)));
  } catch {
    options.onStart?.();
    setTimeout(() => options.onEnd?.(), 1200);
  }
}

export function cancelSpeechSynthesis(): void {
  if (typeof window !== 'undefined' && 'speechSynthesis' in window) {
    try {
      window.speechSynthesis.cancel();
    } catch {}
  }
}

export interface SpeechRecognitionHandle {
  supported: boolean;
  start: () => void;
  stop: () => void;
  abort: () => void;
}

interface SpeechRecognitionEventLike {
  resultIndex: number;
  results: ArrayLike<{
    isFinal: boolean;
    0: { transcript: string };
  }>;
}

interface SpeechRecognitionInstanceLike {
  continuous: boolean;
  interimResults: boolean;
  lang: string;
  onstart: (() => void) | null;
  onresult: ((ev: SpeechRecognitionEventLike) => void) | null;
  onerror: ((ev: { error: string }) => void) | null;
  onend: (() => void) | null;
  start: () => void;
  stop: () => void;
  abort?: () => void;
}

function sanitizeSpeechTranscript(raw: string): string {
  return raw
    .trim()
    .replace(/\s+/g, ' ')
    .replace(/\b([a-z]{3,12})open\s+\1([a-z]*)/gi, '$1$2')
    .replace(/\s+/g, ' ')
    .trim();
}

export function createSpeechListener(callbacks: {
  continuous: boolean;
  language?: 'auto' | 'en' | 'hi';
  onStart?: () => void;
  onInterim: (text: string) => void;
  onFinal: (text: string) => void;
  onError: (msg: string, errorCode?: string) => void;
  onEnd: () => void;
}): SpeechRecognitionHandle {
  if (typeof window === 'undefined') {
    return { supported: false, start: () => {}, stop: () => {}, abort: () => {} };
  }

  const w = window as unknown as {
    SpeechRecognition?: new () => SpeechRecognitionInstanceLike;
    webkitSpeechRecognition?: new () => SpeechRecognitionInstanceLike;
  };
  const RecCtor = w.SpeechRecognition || w.webkitSpeechRecognition;
  if (!RecCtor) {
    return { supported: false, start: () => {}, stop: () => {}, abort: () => {} };
  }

  const recognition = new RecCtor();
  recognition.continuous = false;
  recognition.interimResults = true;
  recognition.lang =
    callbacks.language === 'hi'
      ? 'hi-IN'
      : callbacks.language === 'en'
        ? 'en-US'
        : 'en-IN';

  let started = false;
  let stoppedByUser = false;
  let emittedFinal = false;
  let latestInterim = '';

  recognition.onstart = () => {
    callbacks.onStart?.();
  };

  recognition.onresult = (event) => {
    let interim = '';
    let finalChunk = '';
    for (let i = event.resultIndex; i < event.results.length; i++) {
      const phrase = event.results[i][0].transcript;
      if (event.results[i].isFinal) {
        finalChunk += phrase;
      } else {
        interim += phrase;
      }
    }
    const cleanInterim = sanitizeSpeechTranscript(interim);
    if (cleanInterim) {
      latestInterim = cleanInterim;
      callbacks.onInterim(cleanInterim);
    }
    const cleanFinal = sanitizeSpeechTranscript(finalChunk);
    if (cleanFinal) {
      emittedFinal = true;
      latestInterim = '';
      callbacks.onFinal(cleanFinal);
    }
  };

  recognition.onerror = (ev) => {
    started = false;
    if (ev.error === 'aborted' && stoppedByUser) return;
    if (ev.error === 'no-speech' && latestInterim.trim() && !emittedFinal) {
      emittedFinal = true;
      const recovered = sanitizeSpeechTranscript(latestInterim);
      latestInterim = '';
      if (recovered) {
        callbacks.onFinal(recovered);
        return;
      }
    }
    const friendly =
      ev.error === 'not-allowed' || ev.error === 'service-not-allowed'
        ? 'Microphone permission denied in Chrome.'
        : ev.error === 'audio-capture'
          ? 'Microphone hardware is busy or unavailable.'
          : ev.error === 'no-speech'
            ? 'No speech detected. Tap the mic and speak clearly.'
            : `Speech recognition error: ${ev.error}`;
    callbacks.onError(friendly, ev.error);
  };

  recognition.onend = () => {
    started = false;
    if (!emittedFinal && latestInterim.trim() && !stoppedByUser) {
      emittedFinal = true;
      const recovered = sanitizeSpeechTranscript(latestInterim);
      latestInterim = '';
      if (recovered) {
        callbacks.onFinal(recovered);
      }
    }
    callbacks.onEnd();
  };

  return {
    supported: true,
    start: () => {
      if (started) return;
      cancelSpeechSynthesis();
      started = true;
      stoppedByUser = false;
      emittedFinal = false;
      latestInterim = '';
      try {
        recognition.start();
      } catch (err) {
        started = false;
        callbacks.onError(err instanceof Error ? err.message : 'Unable to start speech recognition.', 'start-failed');
      }
    },
    stop: () => {
      stoppedByUser = true;
      if (!started) return;
      started = false;
      try {
        recognition.stop();
      } catch {}
    },
    abort: () => {
      stoppedByUser = true;
      started = false;
      try {
        if (recognition.abort) {
          recognition.abort();
        } else {
          recognition.stop();
        }
      } catch {}
    },
  };
}
