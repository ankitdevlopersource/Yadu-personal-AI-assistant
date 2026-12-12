import React, { useEffect, useRef } from 'react';
import type { AssistantCoreState, ThemePalette } from '../engine/types';

interface YaduCoreCanvasProps {
  coreState: AssistantCoreState;
  isOnline: boolean;
  palette: ThemePalette;
  assistantName: string;
  animationSpeed: number;
  audioLevel: number;
  paused?: boolean;
  onCoreClick: () => void;
}

function getSiriSpectrum(palette: ThemePalette, mode: AssistantCoreState): string[] {
  if (mode === 'offline') {
    return ['#38bdf8', '#f59e0b', '#fb7185', '#2dd4bf'];
  }
  if (palette.id === 'siri-prism') {
    return ['#38bdf8', '#6366f1', '#ec4899', '#2dd4bf', '#a855f7'];
  }
  return [palette.accent, palette.accentSecondary, '#ec4899', '#38bdf8'];
}

export const YaduCoreCanvas: React.FC<YaduCoreCanvasProps> = ({
  coreState,
  isOnline,
  palette,
  assistantName,
  animationSpeed,
  audioLevel,
  paused = false,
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
    paused,
  });

  useEffect(() => {
    stateRef.current = {
      coreState,
      isOnline,
      palette,
      assistantName,
      animationSpeed,
      audioLevel,
      paused,
    };
  }, [coreState, isOnline, palette, assistantName, animationSpeed, audioLevel, paused]);

  useEffect(() => {
    const canvas = canvasRef.current;
    if (!canvas) return;
    const ctx = canvas.getContext('2d');
    if (!ctx) return;

    let rafId = 0;
    let phase = 0;
    let lastTick = 0;
    const prefersReduced =
      typeof window !== 'undefined' &&
      window.matchMedia('(prefers-reduced-motion: reduce)').matches;

    const renderFrame = (ts = 0) => {
      const {
        coreState: mode,
        isOnline: online,
        palette: pal,
        animationSpeed: spd,
        audioLevel: level,
        paused: isPaused,
      } = stateRef.current;

      if (isPaused) {
        rafId = requestAnimationFrame(renderFrame);
        return;
      }

      const targetInterval = mode === 'sleeping' || mode === 'offline' ? 32 : 16;
      if (lastTick && ts - lastTick < targetInterval) {
        rafId = requestAnimationFrame(renderFrame);
        return;
      }
      lastTick = ts;

      const effectiveMode: AssistantCoreState =
        mode === 'sleeping' && !online ? 'offline' : mode;

      const dpr = Math.min(window.devicePixelRatio || 1, 2);
      const size = 360;
      if (canvas.width !== size * dpr || canvas.height !== size * dpr) {
        canvas.width = size * dpr;
        canvas.height = size * dpr;
      }

      ctx.save();
      ctx.scale(dpr, dpr);
      ctx.clearRect(0, 0, size, size);

      const cx = size / 2;
      const cy = size / 2;
      const baseStep =
        effectiveMode === 'listening'
          ? 0.036
          : effectiveMode === 'speaking'
            ? 0.044
            : effectiveMode === 'processing'
              ? 0.05
              : 0.014;
      phase += (prefersReduced ? 0.004 : baseStep) * spd;

      const colors = getSiriSpectrum(pal, effectiveMode);
      const c1 = colors[0];
      const c2 = colors[1];
      const c3 = colors[2] || colors[0];
      const c4 = colors[3] || colors[1];

      const breathe =
        effectiveMode === 'listening'
          ? 1 + level * 0.09 + Math.sin(phase * 1.8) * 0.025
          : effectiveMode === 'speaking'
            ? 1 + level * 0.11 + Math.sin(phase * 2.2) * 0.03
            : effectiveMode === 'processing'
              ? 0.96 + Math.sin(phase * 2.6) * 0.025
              : 1 + Math.sin(phase * 0.9) * 0.02;

      const orbRadius = 96 * breathe;

      const auraRadius = effectiveMode === 'sleeping' || effectiveMode === 'offline' ? 148 : 172;
      const aura = ctx.createRadialGradient(cx, cy, orbRadius * 0.35, cx, cy, auraRadius);
      aura.addColorStop(0, `${c2}44`);
      aura.addColorStop(0.45, `${c3}24`);
      aura.addColorStop(0.75, `${c1}14`);
      aura.addColorStop(1, 'rgba(4, 4, 8, 0)');
      ctx.fillStyle = aura;
      ctx.beginPath();
      ctx.arc(cx, cy, auraRadius, 0, Math.PI * 2);
      ctx.fill();

      const baseSphere = ctx.createRadialGradient(
        cx - orbRadius * 0.25,
        cy - orbRadius * 0.28,
        orbRadius * 0.12,
        cx,
        cy,
        orbRadius,
      );
      baseSphere.addColorStop(0, '#182338');
      baseSphere.addColorStop(0.65, '#090d1a');
      baseSphere.addColorStop(1, '#04050c');
      ctx.fillStyle = baseSphere;
      ctx.beginPath();
      ctx.arc(cx, cy, orbRadius, 0, Math.PI * 2);
      ctx.fill();

      ctx.save();
      ctx.beginPath();
      ctx.arc(cx, cy, orbRadius - 1, 0, Math.PI * 2);
      ctx.clip();

      ctx.globalCompositeOperation = 'screen';

      const ribbonSpecs =
        effectiveMode === 'processing'
          ? [
              { color: c1, orbit: 24, angleOffset: 0, speed: 1.7, r: orbRadius * 0.72 },
              { color: c2, orbit: 28, angleOffset: 2.1, speed: -1.4, r: orbRadius * 0.68 },
              { color: c3, orbit: 22, angleOffset: 4.2, speed: 1.9, r: orbRadius * 0.65 },
              { color: c4, orbit: 18, angleOffset: 1.1, speed: -1.6, r: orbRadius * 0.6 },
            ]
          : [
              { color: c1, orbit: 26, angleOffset: 0, speed: 0.9, r: orbRadius * 0.85 },
              { color: c2, orbit: 30, angleOffset: 1.6, speed: -0.75, r: orbRadius * 0.82 },
              { color: c3, orbit: 28, angleOffset: 3.1, speed: 1.05, r: orbRadius * 0.78 },
              { color: c4, orbit: 24, angleOffset: 4.7, speed: -0.85, r: orbRadius * 0.74 },
            ];

      ribbonSpecs.forEach((blob, i) => {
        const dynOrbit =
          blob.orbit *
          (effectiveMode === 'listening' || effectiveMode === 'speaking' ? 1.15 + level * 0.45 : 0.75);
        const bx = cx + Math.cos(phase * blob.speed + blob.angleOffset) * dynOrbit;
        const by = cy + Math.sin(phase * (blob.speed * 1.15) + blob.angleOffset + i * 0.6) * dynOrbit;

        const g = ctx.createRadialGradient(bx, by, 2, bx, by, blob.r);
        const alpha =
          effectiveMode === 'sleeping' || effectiveMode === 'offline' ? '88' : 'cc';
        g.addColorStop(0, `${blob.color}${alpha}`);
        g.addColorStop(0.55, `${blob.color}44`);
        g.addColorStop(1, `${blob.color}00`);
        ctx.fillStyle = g;
        ctx.beginPath();
        ctx.arc(bx, by, blob.r, 0, Math.PI * 2);
        ctx.fill();
      });

      const waveCount = effectiveMode === 'speaking' ? 4 : effectiveMode === 'listening' ? 3 : 2;
      for (let w = 0; w < waveCount; w++) {
        const waveColor = colors[w % colors.length];
        const amp =
          effectiveMode === 'speaking'
            ? (18 + level * 26) * (1 - w * 0.14)
            : effectiveMode === 'listening'
              ? (12 + level * 20) * (1 - w * 0.16)
              : effectiveMode === 'processing'
                ? 10
                : 7;
        const freq = 0.032 + w * 0.011;
        const speed = (w % 2 === 0 ? 1 : -1) * (1.8 + w * 0.45);

        ctx.beginPath();
        for (let x = cx - orbRadius; x <= cx + orbRadius; x += 2) {
          const norm = (x - (cx - orbRadius)) / (orbRadius * 2);
          const env = Math.sin(norm * Math.PI);
          const y =
            cy +
            Math.sin((x - cx) * freq + phase * speed + w * 1.2) * amp * env +
            Math.cos((x - cx) * freq * 0.6 - phase * 1.1) * (amp * 0.35) * env;
          if (x === cx - orbRadius) ctx.moveTo(x, y);
          else ctx.lineTo(x, y);
        }
        ctx.strokeStyle = w === 0 ? 'rgba(255,255,255,0.72)' : `${waveColor}cc`;
        ctx.lineWidth = w === 0 ? 2.6 : 2.2;
        ctx.stroke();

        ctx.lineTo(cx + orbRadius, cy + orbRadius);
        ctx.lineTo(cx - orbRadius, cy + orbRadius);
        ctx.closePath();
        const ribbonGrad = ctx.createLinearGradient(cx, cy - amp, cx, cy + orbRadius);
        ribbonGrad.addColorStop(0, `${waveColor}38`);
        ribbonGrad.addColorStop(1, `${waveColor}00`);
        ctx.fillStyle = ribbonGrad;
        ctx.fill();
      }

      ctx.restore();

      const gloss = ctx.createRadialGradient(
        cx - orbRadius * 0.34,
        cy - orbRadius * 0.36,
        2,
        cx - orbRadius * 0.28,
        cy - orbRadius * 0.3,
        orbRadius * 0.65,
      );
      gloss.addColorStop(0, 'rgba(255, 255, 255, 0.36)');
      gloss.addColorStop(0.35, 'rgba(255, 255, 255, 0.08)');
      gloss.addColorStop(1, 'rgba(255, 255, 255, 0)');
      ctx.fillStyle = gloss;
      ctx.beginPath();
      ctx.arc(cx, cy, orbRadius - 1, 0, Math.PI * 2);
      ctx.fill();

      const rim = ctx.createLinearGradient(
        cx - orbRadius,
        cy - orbRadius,
        cx + orbRadius,
        cy + orbRadius,
      );
      rim.addColorStop(0, 'rgba(255, 255, 255, 0.45)');
      rim.addColorStop(0.5, `${c1}88`);
      rim.addColorStop(1, `${c3}88`);
      ctx.strokeStyle = rim;
      ctx.lineWidth = effectiveMode === 'listening' || effectiveMode === 'speaking' ? 2.2 : 1.4;
      ctx.beginPath();
      ctx.arc(cx, cy, orbRadius, 0, Math.PI * 2);
      ctx.stroke();

      ctx.restore();
      rafId = requestAnimationFrame(renderFrame);
    };

    rafId = requestAnimationFrame(renderFrame);
    return () => cancelAnimationFrame(rafId);
  }, []);

  const displayedState = coreState === 'sleeping' && !isOnline ? 'offline' : coreState;
  const stateLabel: Record<AssistantCoreState, string> = {
    sleeping: `Tap orb or say "${assistantName}"`,
    listening: 'Listening…',
    processing: 'Thinking…',
    speaking: 'Speaking…',
    offline: 'Offline Mode · Local Voice Ready',
  };

  return (
    <div className="flex flex-col items-center justify-center select-none">
      <button
        type="button"
        onClick={onCoreClick}
        aria-label={`${assistantName} voice orb currently ${displayedState}. Tap to talk`}
        data-testid="yadu-core-button"
        data-core-state={displayedState}
        className="relative rounded-full p-2 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-sky-400 transition-transform duration-200 hover:scale-[1.03] active:scale-[0.97]"
      >
        <canvas
          ref={canvasRef}
          data-testid="yadu-core-canvas"
          className="w-[240px] h-[240px] sm:w-[290px] sm:h-[290px] block"
        />
      </button>
      <p className="mt-1 text-xs tracking-wide text-slate-400 font-medium">
        {stateLabel[displayedState]}
      </p>
    </div>
  );
};
