import React, { useEffect, useRef } from 'react';
import type { AssistantCoreState, ThemePalette } from '../engine/types';

interface YaduCoreCanvasProps {
  coreState: AssistantCoreState;
  isOnline: boolean;
  palette: ThemePalette;
  assistantName: string;
  animationSpeed: number;
  audioLevel: number;
  onCoreClick: () => void;
}

export const YaduCoreCanvas: React.FC<YaduCoreCanvasProps> = ({
  coreState,
  isOnline,
  palette,
  assistantName,
  animationSpeed,
  audioLevel,
  onCoreClick,
}) => {
  const canvasRef = useRef<HTMLCanvasElement | null>(null);
  const stateRef = useRef({
    coreState,
    isOnline,
    palette,
    assistantName,
    animationSpeed,
    audioLevel,
  });

  useEffect(() => {
    stateRef.current = {
      coreState,
      isOnline,
      palette,
      assistantName,
      animationSpeed,
      audioLevel,
    };
  }, [coreState, isOnline, palette, assistantName, animationSpeed, audioLevel]);

  useEffect(() => {
    const canvas = canvasRef.current;
    if (!canvas) return;
    const ctx = canvas.getContext('2d');
    if (!ctx) return;

    let rafId = 0;
    let phase = 0;
    const prefersReduced =
      typeof window !== 'undefined' &&
      window.matchMedia('(prefers-reduced-motion: reduce)').matches;

    const renderFrame = () => {
      const {
        coreState: mode,
        isOnline: online,
        palette: pal,
        assistantName: name,
        animationSpeed: spd,
        audioLevel: level,
      } = stateRef.current;

      const effectiveMode: AssistantCoreState =
        mode === 'sleeping' && !online ? 'offline' : mode;

      const dpr = Math.min(window.devicePixelRatio || 1, 2);
      const size = 380;
      if (canvas.width !== size * dpr || canvas.height !== size * dpr) {
        canvas.width = size * dpr;
        canvas.height = size * dpr;
      }

      ctx.save();
      ctx.scale(dpr, dpr);
      ctx.clearRect(0, 0, size, size);

      const cx = size / 2;
      const cy = size / 2;
      const step = prefersReduced ? 0.004 : 0.022 * spd;
      phase += step;

      const primary = effectiveMode === 'offline' ? '#38bdf8' : pal.accent;
      const secondary = effectiveMode === 'offline' ? '#f59e0b' : pal.accentSecondary;

      // Deep radial glow
      const glowRadius = effectiveMode === 'sleeping' || effectiveMode === 'offline' ? 142 : 176;
      const bgGrad = ctx.createRadialGradient(cx, cy, 16, cx, cy, glowRadius);
      bgGrad.addColorStop(0, `${primary}33`);
      bgGrad.addColorStop(0.5, `${secondary}18`);
      bgGrad.addColorStop(1, 'rgba(2, 4, 10, 0)');
      ctx.fillStyle = bgGrad;
      ctx.beginPath();
      ctx.arc(cx, cy, glowRadius, 0, Math.PI * 2);
      ctx.fill();

      // State 1 & 5: Sleeping / Offline — Subtle glowing circular core
      if (effectiveMode === 'sleeping' || effectiveMode === 'offline') {
        const breathe = 1 + Math.sin(phase * 1.05) * 0.018;

        ctx.save();
        ctx.translate(cx, cy);
        ctx.rotate(phase * 0.14);
        for (let i = 0; i < 60; i++) {
          const ang = (i / 60) * Math.PI * 2;
          const major = i % 5 === 0;
          ctx.strokeStyle = major ? `${primary}bb` : `${primary}33`;
          ctx.lineWidth = major ? 2 : 1;
          ctx.beginPath();
          ctx.moveTo(Math.cos(ang) * 130 * breathe, Math.sin(ang) * 130 * breathe);
          ctx.lineTo(
            Math.cos(ang) * (major ? 142 : 135) * breathe,
            Math.sin(ang) * (major ? 142 : 135) * breathe,
          );
          ctx.stroke();
        }
        ctx.restore();

        ctx.strokeStyle = `${primary}88`;
        ctx.lineWidth = 2.5;
        ctx.beginPath();
        ctx.arc(cx, cy, 110 * breathe, 0, Math.PI * 2);
        ctx.stroke();

        ctx.strokeStyle = secondary;
        ctx.lineWidth = 5;
        ctx.beginPath();
        ctx.arc(cx, cy, 92 * breathe, phase * 0.45, phase * 0.45 + Math.PI * 1.25);
        ctx.stroke();

        ctx.strokeStyle = primary;
        ctx.lineWidth = 1.5;
        ctx.beginPath();
        ctx.arc(cx, cy, 74 * breathe, 0, Math.PI * 2);
        ctx.stroke();

        ctx.fillStyle = '#e0f2fe';
        ctx.font = '600 24px Outfit, sans-serif';
        ctx.textAlign = 'center';
        ctx.textBaseline = 'middle';
        ctx.fillText(name.toUpperCase(), cx, effectiveMode === 'offline' ? cy - 8 : cy);

        if (effectiveMode === 'offline') {
          ctx.fillStyle = '#fbbf24';
          ctx.font = '500 10px "JetBrains Mono", monospace';
          ctx.fillText('OFFLINE CORE', cx, cy + 16);
        }
      }

      // State 2: Listening — Radial microphone spectrum & geometric mesh
      if (effectiveMode === 'listening') {
        const pulse = 1 + level * 0.14 + Math.sin(phase * 3.2) * 0.03;

        const bars = 56;
        for (let i = 0; i < bars; i++) {
          const ang = (i / bars) * Math.PI * 2 + phase * 0.35;
          const wave = Math.abs(Math.sin(phase * 5 + i * 0.4)) * (20 + level * 32);
          const r1 = 92;
          const r2 = r1 + 6 + wave;
          ctx.strokeStyle = i % 2 === 0 ? primary : secondary;
          ctx.lineWidth = 2.5;
          ctx.beginPath();
          ctx.moveTo(cx + Math.cos(ang) * r1, cy + Math.sin(ang) * r1);
          ctx.lineTo(cx + Math.cos(ang) * r2, cy + Math.sin(ang) * r2);
          ctx.stroke();
        }

        ctx.save();
        ctx.translate(cx, cy);
        ctx.rotate(-phase * 0.65);
        ctx.strokeStyle = `${primary}aa`;
        ctx.lineWidth = 1.5;
        ctx.beginPath();
        for (let k = 0; k <= 8; k++) {
          const a = (k / 8) * Math.PI * 2;
          const px = Math.cos(a) * 74 * pulse;
          const py = Math.sin(a) * 74 * pulse;
          if (k === 0) ctx.moveTo(px, py);
          else ctx.lineTo(px, py);
        }
        ctx.stroke();
        ctx.restore();

        ctx.strokeStyle = primary;
        ctx.lineWidth = 3;
        ctx.beginPath();
        ctx.arc(cx, cy, 50 * pulse, 0, Math.PI * 2);
        ctx.stroke();

        for (let b = -3; b <= 3; b++) {
          const h = 10 + Math.abs(Math.sin(phase * 6.5 + b * 0.85)) * 24;
          ctx.fillStyle = '#f0f9ff';
          ctx.fillRect(cx + b * 7 - 1.5, cy - h / 2, 3, h);
        }
      }

      // State 3: Processing — Orbiting isometric holographic arcs
      if (effectiveMode === 'processing') {
        [0, Math.PI / 3, -Math.PI / 3].forEach((tilt, idx) => {
          ctx.save();
          ctx.translate(cx, cy);
          ctx.rotate(tilt + phase * (idx % 2 === 0 ? 1.2 : -0.95));
          ctx.scale(1, 0.42);
          ctx.strokeStyle = idx === 0 ? primary : `${secondary}dd`;
          ctx.lineWidth = 2.5;
          ctx.beginPath();
          ctx.arc(0, 0, 122, 0, Math.PI * 2);
          ctx.stroke();
          ctx.restore();
        });

        ctx.save();
        ctx.translate(cx, cy);
        ctx.rotate(phase * 1.5);
        const r = 48;
        ctx.strokeStyle = '#e0f2fe';
        ctx.fillStyle = `${primary}33`;
        ctx.lineWidth = 2;
        ctx.beginPath();
        for (let i = 0; i < 6; i++) {
          const a = (i / 6) * Math.PI * 2;
          const x = Math.cos(a) * r;
          const y = Math.sin(a) * r;
          if (i === 0) ctx.moveTo(x, y);
          else ctx.lineTo(x, y);
        }
        ctx.closePath();
        ctx.fill();
        ctx.stroke();
        ctx.restore();
      }

      // State 4: Speaking — Audio-reactive dual-sine voice waveform sphere
      if (effectiveMode === 'speaking') {
        const ringPulse = 1 + Math.sin(phase * 3.8) * 0.035;

        ctx.strokeStyle = `${secondary}cc`;
        ctx.lineWidth = 10;
        ctx.beginPath();
        ctx.arc(cx, cy, 118 * ringPulse, 0, Math.PI * 2);
        ctx.stroke();

        ctx.strokeStyle = primary;
        ctx.lineWidth = 2.5;
        ctx.beginPath();
        ctx.arc(cx, cy, 104 * ringPulse, 0, Math.PI * 2);
        ctx.stroke();

        ctx.save();
        ctx.beginPath();
        ctx.arc(cx, cy, 98 * ringPulse, 0, Math.PI * 2);
        ctx.clip();

        [
          { amp: 28, freq: 0.052, speed: 5.8, color: primary, width: 2.8 },
          { amp: 18, freq: 0.075, speed: -4.4, color: '#e0f2fe', width: 2.0 },
          { amp: 14, freq: 0.038, speed: 3.3, color: secondary, width: 2.2 },
        ].forEach((wave) => {
          ctx.strokeStyle = wave.color;
          ctx.lineWidth = wave.width;
          ctx.beginPath();
          for (let x = cx - 100; x <= cx + 100; x += 3) {
            const norm = (x - (cx - 100)) / 200;
            const envelope = Math.sin(norm * Math.PI);
            const y =
              cy +
              Math.sin((x - cx) * wave.freq + phase * wave.speed) *
                wave.amp *
                envelope *
                (0.75 + level * 0.65);
            if (x === cx - 100) ctx.moveTo(x, y);
            else ctx.lineTo(x, y);
          }
          ctx.stroke();
        });
        ctx.restore();
      }

      ctx.restore();
      rafId = requestAnimationFrame(renderFrame);
    };

    rafId = requestAnimationFrame(renderFrame);
    return () => cancelAnimationFrame(rafId);
  }, []);

  const displayedState = coreState === 'sleeping' && !isOnline ? 'offline' : coreState;
  const stateLabel: Record<AssistantCoreState, string> = {
    sleeping: 'Sleeping · Say "Yadu" or tap core',
    listening: 'Listening · Speak your command',
    processing: 'Processing · Local command engine',
    speaking: 'Speaking · Voice active',
    offline: 'Offline Mode · Local core active',
  };

  return (
    <div className="flex flex-col items-center justify-center select-none">
      <button
        type="button"
        onClick={onCoreClick}
        aria-label={`YADU core currently ${displayedState}. Tap to listen`}
        data-testid="yadu-core-button"
        data-core-state={displayedState}
        className="relative rounded-full p-2 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-cyan-400 transition-transform duration-200 hover:scale-[1.02] active:scale-[0.98]"
      >
        <canvas
          ref={canvasRef}
          data-testid="yadu-core-canvas"
          className="w-[290px] h-[290px] sm:w-[350px] sm:h-[350px] block"
        />
      </button>
      <p className="mt-2 text-xs font-mono-tabular tracking-wide text-slate-400">
        {stateLabel[displayedState]}
      </p>
    </div>
  );
};
