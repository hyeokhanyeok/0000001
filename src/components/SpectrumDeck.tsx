import React, { memo, useEffect, useRef, useState } from 'react';
import { acousticEngine } from '../audio/engine';
import { clamp } from '../audio/dspMath';
import type { EngineBandsTelemetry, RoutingMode } from '../audio/types';

interface SpectrumDeckProps {
  audioRunning: boolean;
  bypassed: boolean;
  routingMode: RoutingMode;
  activeFreqHz: number;
  antiDucking: boolean;
  onToggleRouting: (mode: RoutingMode) => void;
}

const BAND_MARKERS = [
  { hz: 24, label: 'Vidrio' },
  { hz: 40, label: 'Piso' },
  { hz: 80, label: 'Sub' },
  { hz: 220, label: 'Grave' },
  { hz: 1000, label: 'Voz' },
  { hz: 3500, label: 'Pres.' },
  { hz: 10000, label: 'Plat.' },
];

function hzToX(hz: number, width: number): number {
  const minLog = Math.log10(16);
  const maxLog = Math.log10(18000);
  const ratio = (Math.log10(clamp(hz, 16, 18000)) - minLog) / (maxLog - minLog);
  return ratio * width;
}

function meterPercent(db: number): number {
  return clamp(((db + 60) / 60) * 100, 0, 100);
}

export const SpectrumDeck: React.FC<SpectrumDeckProps> = memo(({
  audioRunning,
  bypassed,
  routingMode,
  activeFreqHz,
  antiDucking,
  onToggleRouting,
}) => {
  const specCanvasRef = useRef<HTMLCanvasElement | null>(null);
  const waveCanvasRef = useRef<HTMLCanvasElement | null>(null);
  const gradRef = useRef<{ width: number; grad: CanvasGradient } | null>(null);
  const lastTelemetryRef = useRef<EngineBandsTelemetry>({
    subDb: -60,
    vocalDb: -60,
    airDb: -60,
    masterDb: -60,
    duckingLossDb: 0,
    compReductionDb: 0,
    peakClipRisk: false,
  });
  const [telemetry, setTelemetry] = useState<EngineBandsTelemetry>(lastTelemetryRef.current);

  useEffect(() => {
    let rafId = 0;
    let lastTelemetryTime = 0;
    let cancelled = false;

    const renderFrame = (time: number) => {
      const { freqData, waveData, sampleRate } = acousticEngine.getSpectrumAndWave();
      const specCanvas = specCanvasRef.current;
      const waveCanvas = waveCanvasRef.current;

      if (specCanvas) {
        const ctx = specCanvas.getContext('2d');
        if (ctx) {
          const w = specCanvas.width;
          const h = specCanvas.height;
          ctx.clearRect(0, 0, w, h);

          // Subtle background
          ctx.fillStyle = '#0D1016';
          ctx.fillRect(0, 0, w, h);

          // Resonance highlight zone (16 - 48 Hz: Vidrios & Pisos)
          const x1 = hzToX(16, w);
          const x2 = hzToX(48, w);
          ctx.fillStyle = 'rgba(245, 158, 11, 0.08)';
          ctx.fillRect(x1, 0, x2 - x1, h);

          // Vocal protection zone (400 - 4000 Hz)
          const vx1 = hzToX(400, w);
          const vx2 = hzToX(4000, w);
          ctx.fillStyle = 'rgba(56, 189, 248, 0.05)';
          ctx.fillRect(vx1, 0, vx2 - vx1, h);

          // Horizontal grid lines
          ctx.strokeStyle = 'rgba(255, 255, 255, 0.05)';
          ctx.lineWidth = 1;
          for (let i = 1; i <= 3; i++) {
            const gy = (h * i) / 4;
            ctx.beginPath();
            ctx.moveTo(0, gy);
            ctx.lineTo(w, gy);
            ctx.stroke();
          }

          // Vertical frequency grid markers
          ctx.font = '10px "JetBrains Mono", monospace';
          ctx.textAlign = 'center';
          for (const marker of BAND_MARKERS) {
            const mx = hzToX(marker.hz, w);
            ctx.strokeStyle = 'rgba(255, 255, 255, 0.07)';
            ctx.beginPath();
            ctx.moveTo(mx, 0);
            ctx.lineTo(mx, h - 18);
            ctx.stroke();
            ctx.fillStyle = marker.hz <= 80 ? '#C79238' : marker.hz <= 3500 ? '#5FA8CC' : '#7B8498';
            ctx.fillText(marker.label, mx, h - 5);
          }

          // Spectrum area
          const binCount = freqData.length;
          const nyquist = sampleRate / 2;
          ctx.beginPath();
          ctx.moveTo(0, h - 18);
          for (let x = 0; x < w; x += 2) {
            const norm = x / w;
            const hz = 16 * Math.pow(18000 / 16, norm);
            const bin = clamp(Math.round((hz / nyquist) * binCount), 0, binCount - 1);
            const val = freqData[bin] / 255;
            const barH = val * (h - 28);
            ctx.lineTo(x, h - 18 - barH);
          }
          ctx.lineTo(w, h - 18);
          ctx.closePath();

          if (!gradRef.current || gradRef.current.width !== w) {
            const grad = ctx.createLinearGradient(0, 0, w, 0);
            grad.addColorStop(0, 'rgba(245, 158, 11, 0.42)');
            grad.addColorStop(0.32, 'rgba(245, 158, 11, 0.25)');
            grad.addColorStop(0.55, 'rgba(56, 189, 248, 0.28)');
            grad.addColorStop(1, 'rgba(148, 163, 184, 0.22)');
            gradRef.current = { width: w, grad };
          }
          ctx.fillStyle = gradRef.current.grad;
          ctx.fill();

          ctx.strokeStyle = '#F59E0B';
          ctx.lineWidth = 1.6;
          ctx.beginPath();
          for (let x = 0; x < w; x += 2) {
            const norm = x / w;
            const hz = 16 * Math.pow(18000 / 16, norm);
            const bin = clamp(Math.round((hz / nyquist) * binCount), 0, binCount - 1);
            const val = freqData[bin] / 255;
            const y = h - 18 - val * (h - 28);
            if (x === 0) ctx.moveTo(x, y);
            else ctx.lineTo(x, y);
          }
          ctx.stroke();

          // Active target frequency cursor
          const fx = hzToX(activeFreqHz, w);
          ctx.strokeStyle = 'rgba(245, 158, 11, 0.85)';
          ctx.setLineDash([3, 3]);
          ctx.beginPath();
          ctx.moveTo(fx, 22);
          ctx.lineTo(fx, h - 18);
          ctx.stroke();
          ctx.setLineDash([]);
        }
      }

      if (waveCanvas) {
        const ctx = waveCanvas.getContext('2d');
        if (ctx) {
          const w = waveCanvas.width;
          const h = waveCanvas.height;
          ctx.clearRect(0, 0, w, h);
          ctx.fillStyle = '#0D1016';
          ctx.fillRect(0, 0, w, h);

          ctx.strokeStyle = 'rgba(255,255,255,0.08)';
          ctx.lineWidth = 1;
          ctx.beginPath();
          ctx.moveTo(0, h / 2);
          ctx.lineTo(w, h / 2);
          ctx.stroke();

          ctx.strokeStyle = routingMode === 'classic_ducking' ? '#FB7185' : '#38BDF8';
          ctx.lineWidth = 1.7;
          ctx.beginPath();
          const step = w / waveData.length;
          for (let i = 0; i < waveData.length; i++) {
            const x = i * step;
            const y = h / 2 - waveData[i] * (h * 0.44);
            if (i === 0) ctx.moveTo(x, y);
            else ctx.lineTo(x, y);
          }
          ctx.stroke();
        }
      }

      // Skip unnecessary React re-renders if meters barely changed
      if (time === 0 || time - lastTelemetryTime > 180) {
        lastTelemetryTime = time;
        const next = acousticEngine.getBandsTelemetry();
        const prev = lastTelemetryRef.current;
        const changed =
          Math.abs(next.subDb - prev.subDb) > 0.4 ||
          Math.abs(next.vocalDb - prev.vocalDb) > 0.4 ||
          Math.abs(next.airDb - prev.airDb) > 0.4 ||
          Math.abs(next.masterDb - prev.masterDb) > 0.4 ||
          Math.abs(next.duckingLossDb - prev.duckingLossDb) > 0.25 ||
          next.peakClipRisk !== prev.peakClipRisk;
        if (changed) {
          lastTelemetryRef.current = next;
          setTelemetry(next);
        }
      }
    };

    const stopLoop = () => {
      if (rafId) {
        cancelAnimationFrame(rafId);
        rafId = 0;
      }
    };

    let lastDrawTime = 0;
    const loop = (time: number) => {
      if (cancelled || document.hidden) {
        rafId = 0;
        return;
      }
      // Cap canvas redraw at ~30fps so audio thread & UI controls never stutter
      if (lastDrawTime === 0 || time - lastDrawTime >= 33) {
        lastDrawTime = time;
        renderFrame(time);
      }
      rafId = requestAnimationFrame(loop);
    };

    const startIfVisible = () => {
      stopLoop();
      if (document.hidden) return;
      if (audioRunning) {
        rafId = requestAnimationFrame(loop);
      } else {
        // Draw one clean static frame when paused so canvas never stays blank
        renderFrame(0);
      }
    };

    const onVisibility = () => {
      if (document.hidden) {
        stopLoop();
      } else {
        startIfVisible();
      }
    };

    startIfVisible();
    document.addEventListener('visibilitychange', onVisibility);
    return () => {
      cancelled = true;
      stopLoop();
      document.removeEventListener('visibilitychange', onVisibility);
    };
  }, [activeFreqHz, routingMode, audioRunning]);

  const duckingWarning = routingMode === 'classic_ducking';

  return (
    <section
      aria-label="Monitor de espectro acústico y protección vocal"
      className="bg-[#12151C] border-b border-white/[0.08]"
    >
      <div className="max-w-[1440px] mx-auto px-4 lg:px-6 py-3 grid grid-cols-1 lg:grid-cols-12 gap-3 items-stretch">
        {/* Spectrum Analyzer */}
        <div className="lg:col-span-6 relative rounded-md border border-white/[0.07] overflow-hidden bg-[#0D1016]">
          <canvas
            ref={specCanvasRef}
            width={680}
            height={112}
            data-testid="spectrum-canvas"
            className="w-full h-[106px] block"
          />
          <div className="absolute top-1.5 left-2.5 right-2.5 flex items-center justify-between gap-2 text-[11px] font-mono pointer-events-none">
            <span className="text-[#9AA3B5] whitespace-nowrap truncate">
              Espectro 16 Hz – 18 kHz · <span className="text-amber-400">Foco {Math.round(activeFreqHz)} Hz</span>
            </span>
            <span className="hidden sm:inline text-[#7B8498] whitespace-nowrap shrink-0">
              {bypassed ? 'Original (sin efectos)' : audioRunning ? 'Canción en vivo' : 'Sin canción'}
            </span>
          </div>
        </div>

        {/* Oscilloscope */}
        <div className="lg:col-span-3 relative rounded-md border border-white/[0.07] overflow-hidden bg-[#0D1016]">
          <canvas
            ref={waveCanvasRef}
            width={340}
            height={112}
            data-testid="oscilloscope-canvas"
            className="w-full h-[106px] block"
          />
          <div className="absolute top-1.5 left-2.5 right-2.5 flex items-center justify-between text-[11px] font-mono pointer-events-none">
            <span className="text-[#9AA3B5]">Excursión de onda</span>
            <span className={telemetry.peakClipRisk ? 'text-rose-400' : 'text-[#7B8498]'}>
              {telemetry.masterDb.toFixed(1)} dB
            </span>
          </div>
        </div>

        {/* Multi-band anti-ducking monitor */}
        <div className="lg:col-span-3 rounded-md border border-white/[0.07] bg-[#0D1016] p-2.5 flex flex-col justify-between gap-2">
          <div className="flex items-center justify-between gap-2">
            <span className="text-[11px] font-medium text-[#C5CBD6] whitespace-nowrap">
              Protección vocal
            </span>
            <div className="flex items-center gap-0.5 bg-[#161A23] p-0.5 rounded">
              <button
                type="button"
                onClick={() => onToggleRouting('parallel_protected')}
                className={`px-2 py-0.5 text-[10px] font-medium rounded whitespace-nowrap transition-colors ${
                  routingMode !== 'classic_ducking'
                    ? 'bg-sky-500/20 text-sky-300'
                    : 'text-[#7B8498] hover:text-[#E6E9EF]'
                }`}
              >
                Paralelo
              </button>
              <button
                type="button"
                onClick={() => onToggleRouting('classic_ducking')}
                className={`px-2 py-0.5 text-[10px] font-medium rounded whitespace-nowrap transition-colors ${
                  routingMode === 'classic_ducking'
                    ? 'bg-rose-500/20 text-rose-300'
                    : 'text-[#7B8498] hover:text-[#E6E9EF]'
                }`}
              >
                Con bombeo
              </button>
            </div>
          </div>

          <div className="flex flex-col gap-1.5">
            <MeterRow label="Sub / Woofer" db={telemetry.subDb} colorClass="bg-amber-500" />
            <MeterRow label="Voz / Medios" db={telemetry.vocalDb} colorClass={duckingWarning ? 'bg-rose-400' : 'bg-sky-400'} />
            <MeterRow label="Brillo / Plat." db={telemetry.airDb} colorClass="bg-slate-300" />
          </div>

          <div className="text-[10px] font-mono tabular-nums flex items-center justify-between text-[#7B8498]">
            <span>
              {duckingWarning
                ? 'Voz aplastada por limitador'
                : antiDucking
                  ? 'Sin bajada de voz'
                  : 'Bandas separadas'}
            </span>
            <span className={duckingWarning ? 'text-rose-400' : 'text-sky-300'}>
              {telemetry.duckingLossDb < 0 ? `${telemetry.duckingLossDb.toFixed(1)} dB` : '+0.0 dB'}
            </span>
          </div>
        </div>
      </div>
    </section>
  );
});

SpectrumDeck.displayName = 'SpectrumDeck';

const MeterRow: React.FC<{ label: string; db: number; colorClass: string }> = ({
  label,
  db,
  colorClass,
}) => (
  <div className="grid grid-cols-[90px_1fr_40px] items-center gap-2 text-[10px] font-mono">
    <span className="text-[#9AA3B5] truncate">{label}</span>
    <div className="h-1.5 rounded-full bg-[#1C212C] overflow-hidden">
      <div
        className={`h-full rounded-full transition-all duration-100 ${colorClass}`}
        style={{ width: `${meterPercent(db)}%` }}
      />
    </div>
    <span className="text-right tabular-nums text-[#C5CBD6]">{db <= -59 ? '-∞' : `${Math.round(db)}dB`}</span>
  </div>
);
