import React, { useEffect, useRef } from 'react';
import { Compass } from 'lucide-react';
import { ControlSlider } from './ControlSlider';
import { ROOM_TYPES } from '../audio/presets';
import { clamp } from '../audio/dspMath';
import type { SurroundParams } from '../audio/types';

interface SurroundPanelProps {
  surround: SurroundParams;
  onChangeSurround: (patch: Partial<SurroundParams>) => void;
}

export const SurroundPanel: React.FC<SurroundPanelProps> = ({
  surround,
  onChangeSurround,
}) => {
  const radarRef = useRef<HTMLCanvasElement | null>(null);
  const draggingRef = useRef(false);

  useEffect(() => {
    const canvas = radarRef.current;
    if (!canvas) return;
    const ctx = canvas.getContext('2d');
    if (!ctx) return;

    const w = canvas.width;
    const h = canvas.height;
    const cx = w / 2;
    const cy = h / 2;
    const maxR = Math.min(w, h) * 0.43;

    ctx.clearRect(0, 0, w, h);
    ctx.fillStyle = '#0D1016';
    ctx.fillRect(0, 0, w, h);

    // Concentric distance rings
    ctx.strokeStyle = 'rgba(255,255,255,0.08)';
    ctx.lineWidth = 1;
    for (let i = 1; i <= 4; i++) {
      ctx.beginPath();
      ctx.arc(cx, cy, (maxR * i) / 4, 0, Math.PI * 2);
      ctx.stroke();
    }

    // Crosshair axes
    ctx.beginPath();
    ctx.moveTo(cx - maxR, cy);
    ctx.lineTo(cx + maxR, cy);
    ctx.moveTo(cx, cy - maxR);
    ctx.lineTo(cx, cy + maxR);
    ctx.stroke();

    // Direction labels
    ctx.fillStyle = '#7B8498';
    ctx.font = '11px "JetBrains Mono", monospace';
    ctx.textAlign = 'center';
    ctx.fillText('FRENTE', cx, cy - maxR - 8);
    ctx.fillText('ATRÁS', cx, cy + maxR + 15);
    ctx.textAlign = 'left';
    ctx.fillText('I', cx - maxR - 14, cy + 4);
    ctx.textAlign = 'right';
    ctx.fillText('D', cx + maxR + 14, cy + 4);

    // Listener head at center
    ctx.fillStyle = '#232834';
    ctx.strokeStyle = '#38BDF8';
    ctx.lineWidth = 1.5;
    ctx.beginPath();
    ctx.arc(cx, cy, 10, 0, Math.PI * 2);
    ctx.fill();
    ctx.stroke();

    // Source position
    const angleRad = ((surround.azimuthDeg - 90) * Math.PI) / 180;
    const distR = clamp(surround.distance, 0, 1) * maxR;
    const sx = cx + Math.cos(angleRad) * distR;
    const sy = cy + Math.sin(angleRad) * distR;

    // Acoustic beam line
    ctx.strokeStyle = 'rgba(245, 158, 11, 0.35)';
    ctx.lineWidth = 2;
    ctx.beginPath();
    ctx.moveTo(cx, cy);
    ctx.lineTo(sx, sy);
    ctx.stroke();

    // Stereo width arc
    const spreadRad = ((surround.width / 200) * 1.1) / 2;
    ctx.strokeStyle = 'rgba(56, 189, 248, 0.45)';
    ctx.lineWidth = 2;
    ctx.beginPath();
    ctx.arc(cx, cy, distR, angleRad - spreadRad, angleRad + spreadRad);
    ctx.stroke();

    // Source puck
    ctx.fillStyle = '#F59E0B';
    ctx.beginPath();
    ctx.arc(sx, sy, 9, 0, Math.PI * 2);
    ctx.fill();
    ctx.strokeStyle = '#0B0D11';
    ctx.lineWidth = 2;
    ctx.stroke();
  }, [surround.azimuthDeg, surround.distance, surround.width]);

  const updateFromPointer = (clientX: number, clientY: number) => {
    const canvas = radarRef.current;
    if (!canvas) return;
    const rect = canvas.getBoundingClientRect();
    const cx = rect.left + rect.width / 2;
    const cy = rect.top + rect.height / 2;
    const dx = clientX - cx;
    const dy = clientY - cy;
    const maxR = Math.min(rect.width, rect.height) * 0.43;
    const dist = clamp(Math.sqrt(dx * dx + dy * dy) / maxR, 0, 1);
    const angleDeg = (Math.atan2(dy, dx) * 180) / Math.PI + 90;
    const normalizedAz = angleDeg > 180 ? angleDeg - 360 : angleDeg;
    onChangeSurround({
      azimuthDeg: Math.round(normalizedAz),
      distance: Number(dist.toFixed(2)),
    });
  };

  return (
    <div className="grid grid-cols-1 lg:grid-cols-12 gap-6 items-stretch">
      {/* Interactive 3D Polar Field */}
      <section className="lg:col-span-5 rounded-lg border border-white/[0.08] bg-[#12151C] p-5 flex flex-col gap-4">
        <div className="flex items-center justify-between gap-2 border-b border-white/[0.07] pb-3">
          <div className="flex items-center gap-2">
            <Compass className="w-4 h-4 text-amber-400" />
            <h2 className="font-display text-base font-semibold text-[#F1F3F7]">
              Campo Surround 3D
            </h2>
          </div>
          <span className="font-mono text-xs text-[#9AA3B5] tabular-nums">
            {surround.azimuthDeg}° · {Math.round(surround.distance * 100)}%
          </span>
        </div>

        <p className="text-xs text-[#9AA3B5]">
          Arrastra el punto ámbar para mover la fuente sonora alrededor de tus oídos o la habitación.
        </p>

        <div className="relative flex-1 flex items-center justify-center rounded-md border border-white/[0.07] bg-[#0D1016] p-2">
          <canvas
            ref={radarRef}
            width={340}
            height={300}
            data-testid="surround-radar-canvas"
            className="w-full max-w-[340px] h-[280px] cursor-crosshair touch-none"
            onPointerDown={(e) => {
              draggingRef.current = true;
              e.currentTarget.setPointerCapture(e.pointerId);
              updateFromPointer(e.clientX, e.clientY);
            }}
            onPointerMove={(e) => {
              if (!draggingRef.current) return;
              updateFromPointer(e.clientX, e.clientY);
            }}
            onPointerUp={() => {
              draggingRef.current = false;
            }}
          />
        </div>

        <div className="flex items-center justify-between gap-2">
          <button
            type="button"
            onClick={() => onChangeSurround({ azimuthDeg: 0, distance: 0, elevationDeg: 0 })}
            className="px-3 py-1.5 rounded border border-white/[0.12] text-xs font-medium text-[#C5CBD6] hover:text-white transition-colors"
          >
            Centrar fuente
          </button>
          <button
            type="button"
            onClick={() => onChangeSurround({ orbitEnabled: !surround.orbitEnabled })}
            className={`px-3.5 py-1.5 rounded text-xs font-semibold transition-colors ${
              surround.orbitEnabled
                ? 'bg-amber-500 text-[#0B0D11]'
                : 'border border-white/[0.12] text-[#C5CBD6] hover:text-white'
            }`}
          >
            {surround.orbitEnabled ? 'Órbita 360° activa' : 'Activar órbita 360°'}
          </button>
        </div>
      </section>

      {/* Surround Parameters & Acoustic Rooms */}
      <section className="lg:col-span-7 rounded-lg border border-white/[0.08] bg-[#12151C] p-5 flex flex-col gap-5">
        <div className="border-b border-white/[0.07] pb-3">
          <h3 className="font-display text-base font-semibold text-[#F1F3F7]">
            Ajustes Espaciales, Profundidad y Salas Acústicas
          </h3>
        </div>

        <div className="grid grid-cols-1 sm:grid-cols-2 gap-x-5 gap-y-4">
          <ControlSlider
            id="surr-width"
            label="Anchura estéreo (M/S)"
            value={surround.width}
            min={0}
            max={200}
            step={1}
            unit="%"
            defaultValue={100}
            onChange={(v) => onChangeSurround({ width: v })}
          />
          <ControlSlider
            id="surr-az"
            label="Azimut (Giro horizontal)"
            value={surround.azimuthDeg}
            min={-180}
            max={180}
            step={1}
            unit="°"
            defaultValue={0}
            onChange={(v) => onChangeSurround({ azimuthDeg: v })}
          />
          <ControlSlider
            id="surr-elev"
            label="Elevación / Altura"
            value={surround.elevationDeg}
            min={-45}
            max={90}
            step={1}
            unit="°"
            defaultValue={0}
            onChange={(v) => onChangeSurround({ elevationDeg: v })}
          />
          <ControlSlider
            id="surr-dist"
            label="Distancia de sala"
            value={Math.round(surround.distance * 100)}
            min={0}
            max={100}
            step={1}
            unit="%"
            defaultValue={0}
            onChange={(v) => onChangeSurround({ distance: v / 100 })}
          />
          <ControlSlider
            id="surr-orbit"
            label="Velocidad órbita LFO"
            value={surround.orbitRateHz}
            min={0}
            max={2.0}
            step={0.05}
            unit="Hz"
            defaultValue={0}
            formatValue={(v) => v.toFixed(2)}
            onChange={(v) => onChangeSurround({ orbitRateHz: v })}
          />
          <ControlSlider
            id="surr-haas"
            label="Efecto Haas (Retardo L/R)"
            value={surround.haasDelayMs}
            min={0}
            max={35}
            step={0.5}
            unit="ms"
            defaultValue={0}
            onChange={(v) => onChangeSurround({ haasDelayMs: v })}
          />
          <ControlSlider
            id="surr-reverb"
            label="Mezcla de Reverb"
            value={Math.round(surround.reverbMix * 100)}
            min={0}
            max={100}
            step={1}
            unit="%"
            defaultValue={0}
            onChange={(v) => onChangeSurround({ reverbMix: v / 100 })}
          />
          <ControlSlider
            id="surr-crossfeed"
            label="Crossfeed (Audífonos)"
            value={Math.round(surround.crossfeed * 100)}
            min={0}
            max={100}
            step={1}
            unit="%"
            defaultValue={0}
            onChange={(v) => onChangeSurround({ crossfeed: v / 100 })}
          />
          <ControlSlider
            id="surr-air"
            label="Brillo de aire espacial"
            value={surround.airBrightnessDb}
            min={-6}
            max={12}
            step={0.5}
            unit="dB"
            defaultValue={0}
            onChange={(v) => onChangeSurround({ airBrightnessDb: v })}
          />
          <ControlSlider
            id="surr-balance"
            label="Balance Izquierda / Derecha"
            value={Math.round(surround.balance * 100)}
            min={-100}
            max={100}
            step={1}
            unit="%"
            defaultValue={0}
            onChange={(v) => onChangeSurround({ balance: v / 100 })}
          />
        </div>

        <div className="flex flex-col gap-2.5 pt-2 border-t border-white/[0.07]">
          <span className="text-xs font-medium text-[#C5CBD6]">
            Sala Acústica (Respuesta al impulso)
          </span>
          <div className="grid grid-cols-2 sm:grid-cols-3 gap-2">
            {ROOM_TYPES.map((room) => (
              <button
                key={room.id}
                type="button"
                onClick={() => onChangeSurround({ roomType: room.id })}
                className={`p-3 rounded-md border text-left transition-colors ${
                  surround.roomType === room.id
                    ? 'border-amber-500/80 bg-amber-500/[0.08] text-amber-300'
                    : 'border-white/[0.07] bg-[#0D1016] text-[#C5CBD6] hover:border-white/[0.18]'
                }`}
              >
                <div className="text-xs font-semibold truncate">{room.label}</div>
                <div className="text-[11px] font-mono text-[#7B8498] mt-0.5">
                  {room.size} · {room.decaySec}s
                </div>
              </button>
            ))}
          </div>
        </div>
      </section>
    </div>
  );
};
