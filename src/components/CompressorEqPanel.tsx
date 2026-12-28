import React, { useEffect, useState } from 'react';
import { Gauge, SlidersHorizontal, RotateCcw } from 'lucide-react';
import { ControlSlider } from './ControlSlider';
import { acousticEngine } from '../audio/engine';
import {
  COMP_PRESETS,
  DEFAULT_EQ_32_BANDS,
  DEFAULT_MASTER_COMP,
  EQ_32_PRESETS,
} from '../audio/presets';
import { clamp, freqToNoteLabel } from '../audio/dspMath';
import type { Eq32Band, MasterCompressorParams } from '../audio/types';

interface CompressorEqPanelProps {
  masterComp: MasterCompressorParams;
  onChangeMasterComp: (patch: Partial<MasterCompressorParams>) => void;
  onReplaceMasterComp: (next: MasterCompressorParams) => void;
  eq32Enabled: boolean;
  onToggleEq32Enabled: (enabled: boolean) => void;
  eq32Bands: Eq32Band[];
  onUpdateEq32Band: (index: number, patch: Partial<Eq32Band>) => void;
  onReplaceEq32Bands: (next: Eq32Band[], enabled: boolean) => void;
}

export const CompressorEqPanel: React.FC<CompressorEqPanelProps> = ({
  masterComp,
  onChangeMasterComp,
  onReplaceMasterComp,
  eq32Enabled,
  onToggleEq32Enabled,
  eq32Bands,
  onUpdateEq32Band,
  onReplaceEq32Bands,
}) => {
  const [selectedBandIdx, setSelectedBandIdx] = useState<number>(1);
  const [gainReductionDb, setGainReductionDb] = useState<number>(0);

  useEffect(() => {
    if (!masterComp.enabled) {
      setGainReductionDb(0);
      return;
    }
    const id = window.setInterval(() => {
      const tel = acousticEngine.getBandsTelemetry();
      setGainReductionDb(tel.compReductionDb);
    }, 90);
    return () => window.clearInterval(id);
  }, [masterComp.enabled]);

  const selectedBand =
    eq32Bands.find((b) => b.index === selectedBandIdx) ?? eq32Bands[0];
  const activeModifiedCount = eq32Bands.filter(
    (b) => b.enabled && Math.abs(b.gainDb) > 0.01
  ).length;

  // Build smooth SVG polyline path for the 32-band response preview
  const svgW = 960;
  const svgH = 92;
  const midY = svgH / 2;
  const points = eq32Bands.map((band, i) => {
    const x = (i / Math.max(1, eq32Bands.length - 1)) * svgW;
    const effectiveGain = eq32Enabled && band.enabled ? band.gainDb : 0;
    const y = midY - (clamp(effectiveGain, -15, 15) / 15) * (svgH * 0.42);
    return { x, y };
  });
  const linePath = points
    .map((p, idx) => `${idx === 0 ? 'M' : 'L'} ${p.x.toFixed(1)} ${p.y.toFixed(1)}`)
    .join(' ');
  const fillPath = `${linePath} L ${svgW} ${midY} L 0 ${midY} Z`;

  const grBarPct = clamp((Math.abs(gainReductionDb) / 24) * 100, 0, 100);

  return (
    <div className="flex flex-col gap-6">
      {/* 1. Master Compressor Rack */}
      <section className="rounded-lg border border-white/[0.08] bg-[#12151C] p-5 flex flex-col gap-5">
        <div className="flex flex-col lg:flex-row lg:items-center justify-between gap-4 border-b border-white/[0.07] pb-4">
          <div className="flex flex-col gap-1">
            <div className="flex items-center gap-2">
              <Gauge className="w-4 h-4 text-amber-400" />
              <h2 className="font-display text-lg font-semibold text-[#F1F3F7] tracking-tight">
                Compresor Maestro (sobre toda la canción)
              </h2>
            </div>
            <p className="text-xs text-[#9AA3B5]">
              Controla la dinámica final de graves, batería, voces y platillos juntos. Incluye mezcla paralela (NY) y medidor de reducción en vivo.
            </p>
          </div>

          <div className="flex flex-wrap items-center gap-2 shrink-0">
            <button
              type="button"
              onClick={() => onReplaceMasterComp({ ...DEFAULT_MASTER_COMP })}
              className="px-2.5 py-1.5 rounded border border-white/[0.12] text-xs font-medium text-[#9AA3B5] hover:text-white inline-flex items-center gap-1 whitespace-nowrap transition-colors"
            >
              <RotateCcw className="w-3 h-3" />
              Reset
            </button>
            <button
              type="button"
              onClick={() => onChangeMasterComp({ enabled: !masterComp.enabled })}
              className={`px-3.5 py-1.5 rounded text-xs font-semibold whitespace-nowrap transition-colors ${
                masterComp.enabled
                  ? 'bg-amber-500 text-[#0B0D11] hover:bg-amber-400'
                  : 'border border-white/[0.16] bg-[#161A23] text-[#E6E9EF] hover:border-amber-500/70'
              }`}
            >
              {masterComp.enabled ? 'Compresor activo' : 'Activar'}
            </button>
          </div>
        </div>

        {/* 4 Quick Compressor Presets */}
        <div className="flex flex-wrap items-center gap-1.5">
          {COMP_PRESETS.map((preset) => (
            <button
              key={preset.id}
              type="button"
              title={preset.desc}
              onClick={() => onReplaceMasterComp({ ...preset.params, enabled: true })}
              className="px-2.5 py-1 rounded border border-white/[0.1] bg-[#0D1016] text-xs font-medium text-[#C5CBD6] hover:border-amber-500/70 hover:text-amber-300 whitespace-nowrap transition-colors"
            >
              {preset.label}
            </button>
          ))}
        </div>

        {/* Live Gain Reduction Meter */}
        <div className="rounded-md bg-[#0D1016] border border-white/[0.07] px-4 py-3 flex flex-col sm:flex-row sm:items-center gap-3">
          <div className="flex items-center justify-between sm:justify-start gap-3 shrink-0 min-w-[175px]">
            <span className="text-xs font-medium text-[#9AA3B5]">Reducción (GR)</span>
            <span
              data-testid="comp-gr-readout"
              className={`font-mono text-xs tabular-nums font-semibold ${
                gainReductionDb < -0.5 ? 'text-amber-400' : 'text-[#7B8498]'
              }`}
            >
              {gainReductionDb.toFixed(1)} dB
            </span>
          </div>
          <div className="flex-1 h-2 rounded-full bg-[#1C212C] overflow-hidden relative">
            <div
              className="h-full bg-amber-500 transition-[width] duration-75 ml-auto rounded-full"
              style={{ width: `${grBarPct}%` }}
            />
          </div>
          <div className="hidden sm:flex items-center gap-3 font-mono text-[10px] text-[#5F6778] shrink-0">
            <span>-24</span>
            <span>-12</span>
            <span>-6</span>
            <span>0 dB</span>
          </div>
        </div>

        {/* 7 Master Compressor Sliders */}
        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-x-5 gap-y-4">
          <ControlSlider
            id="comp-threshold"
            label="Umbral (Threshold)"
            value={masterComp.thresholdDb}
            min={-48}
            max={0}
            step={0.5}
            unit="dB"
            defaultValue={0}
            hint="Nivel a partir del cual empieza a comprimir."
            onChange={(v) => onChangeMasterComp({ thresholdDb: v, enabled: true })}
          />
          <ControlSlider
            id="comp-ratio"
            label="Ratio"
            value={masterComp.ratio}
            min={1}
            max={20}
            step={0.5}
            unit=":1"
            defaultValue={1}
            hint="Intensidad de compresión (1:1 = sin efecto)."
            onChange={(v) => onChangeMasterComp({ ratio: v, enabled: true })}
          />
          <ControlSlider
            id="comp-knee"
            label="Rodilla (Knee)"
            value={masterComp.kneeDb}
            min={0}
            max={40}
            step={1}
            unit="dB"
            defaultValue={0}
            hint="0 dB = transición dura; alto = más suave."
            onChange={(v) => onChangeMasterComp({ kneeDb: v, enabled: true })}
          />
          <ControlSlider
            id="comp-attack"
            label="Ataque (Attack)"
            value={masterComp.attackMs}
            min={0.5}
            max={200}
            step={0.5}
            unit="ms"
            defaultValue={10}
            hint="Rápido controla picos; lento deja pasar pegada."
            onChange={(v) => onChangeMasterComp({ attackMs: v, enabled: true })}
          />
          <ControlSlider
            id="comp-release"
            label="Liberación (Release)"
            value={masterComp.releaseMs}
            min={10}
            max={1000}
            step={5}
            unit="ms"
            defaultValue={100}
            hint="Tiempo en recuperar el volumen original."
            onChange={(v) => onChangeMasterComp({ releaseMs: v, enabled: true })}
          />
          <ControlSlider
            id="comp-makeup"
            label="Ganancia (Makeup)"
            value={masterComp.makeupGainDb}
            min={-12}
            max={24}
            step={0.5}
            unit="dB"
            defaultValue={0}
            hint="Recupera o eleva el volumen tras comprimir."
            onChange={(v) => onChangeMasterComp({ makeupGainDb: v, enabled: true })}
          />
          <ControlSlider
            id="comp-mix"
            variant="vocal"
            label="Mezcla paralela (Wet)"
            value={masterComp.mix}
            min={0}
            max={100}
            step={1}
            unit="%"
            defaultValue={100}
            hint="Combina la señal comprimida con la señal directa."
            onChange={(v) => onChangeMasterComp({ mix: v, enabled: true })}
          />
        </div>
      </section>

      {/* 2. 32-Band ISO Graphic / Parametric EQ Rack */}
      <section className="rounded-lg border border-white/[0.08] bg-[#12151C] p-5 flex flex-col gap-5">
        <div className="flex flex-col lg:flex-row lg:items-center justify-between gap-4 border-b border-white/[0.07] pb-4">
          <div className="flex flex-col gap-1">
            <div className="flex items-center gap-2">
              <SlidersHorizontal className="w-4 h-4 text-amber-400" />
              <h2 className="font-display text-lg font-semibold text-[#F1F3F7] tracking-tight">
                Ecualizador de 32 Bandas (16 Hz – 20 kHz)
              </h2>
            </div>
            <p className="text-xs text-[#9AA3B5]">
              Ajuste fino en tercios de octava sobre toda la canción: desde vibración de vidrios (16–40 Hz) hasta aire y brillo (10–20 kHz). Doble clic en un fader para volver a 0 dB.
            </p>
          </div>

          <div className="flex flex-wrap items-center gap-2">
            <span className="font-mono text-xs text-amber-400 tabular-nums mr-1">
              {activeModifiedCount} / 32 movidas
            </span>
            <button
              type="button"
              onClick={() => onReplaceEq32Bands(DEFAULT_EQ_32_BANDS.map((b) => ({ ...b })), false)}
              className="px-2.5 py-1.5 rounded border border-white/[0.12] text-xs font-medium text-[#9AA3B5] hover:text-white inline-flex items-center gap-1 whitespace-nowrap transition-colors"
            >
              <RotateCcw className="w-3 h-3" />
              Plana 0 dB
            </button>
            <button
              type="button"
              onClick={() => onToggleEq32Enabled(!eq32Enabled)}
              className={`px-3.5 py-1.5 rounded text-xs font-semibold whitespace-nowrap transition-colors ${
                eq32Enabled
                  ? 'bg-amber-500 text-[#0B0D11] hover:bg-amber-400'
                  : 'border border-white/[0.16] bg-[#161A23] text-[#E6E9EF] hover:border-amber-500/70'
              }`}
            >
              {eq32Enabled ? 'EQ 32 activo' : 'Activar EQ'}
            </button>
          </div>
        </div>

        {/* 6 Quick Curve Presets */}
        <div className="flex flex-wrap items-center gap-1.5">
          {EQ_32_PRESETS.map((preset) => (
            <button
              key={preset.id}
              type="button"
              onClick={() => {
                const nextBands = DEFAULT_EQ_32_BANDS.map((band, idx) => ({
                  ...band,
                  gainDb: preset.gains[idx] ?? 0,
                  enabled: true,
                }));
                onReplaceEq32Bands(nextBands, preset.id !== 'flat');
              }}
              className="px-2.5 py-1 rounded border border-white/[0.1] bg-[#0D1016] text-xs font-medium text-[#C5CBD6] hover:border-amber-500/70 hover:text-amber-300 whitespace-nowrap transition-colors"
            >
              {preset.label}
            </button>
          ))}
        </div>

        {/* SVG Frequency Response Preview Curve */}
        <div className="rounded-md bg-[#0D1016] border border-white/[0.07] px-3 pt-2 pb-1">
          <div className="flex items-center justify-between font-mono text-[10px] text-[#7B8498] mb-1">
            <span>Vidrios / Sub (16–63 Hz)</span>
            <span className="hidden sm:inline">Graves / Pegada (80–250 Hz)</span>
            <span>Medios / Voz (315–4k Hz)</span>
            <span>Brillo / Aire (5k–20k Hz)</span>
          </div>
          <svg
            viewBox={`0 0 ${svgW} ${svgH}`}
            preserveAspectRatio="none"
            className="w-full h-20 block"
            aria-label="Curva de respuesta del ecualizador de 32 bandas"
          >
            <line x1={0} y1={midY} x2={svgW} y2={midY} stroke="rgba(255,255,255,0.12)" strokeDasharray="4 4" />
            <line x1={0} y1={midY - svgH * 0.21} x2={svgW} y2={midY - svgH * 0.21} stroke="rgba(255,255,255,0.04)" />
            <line x1={0} y1={midY + svgH * 0.21} x2={svgW} y2={midY + svgH * 0.21} stroke="rgba(255,255,255,0.04)" />
            <path d={fillPath} fill={eq32Enabled ? 'rgba(245,158,11,0.16)' : 'rgba(148,163,184,0.08)'} />
            <path
              d={linePath}
              fill="none"
              stroke={eq32Enabled ? '#F59E0B' : '#64748B'}
              strokeWidth={2}
              strokeLinejoin="round"
            />
          </svg>
        </div>

        {/* 32 Vertical Graphic EQ Faders */}
        <div className="overflow-x-auto studio-scroll pb-2">
          <div
            data-testid="eq32-faders-grid"
            className="grid gap-1 min-w-[960px]"
            style={{ gridTemplateColumns: 'repeat(32, minmax(0, 1fr))' }}
          >
            {eq32Bands.map((band) => {
              const isSelected = band.index === selectedBandIdx;
              const isSub = band.freqHz <= 63;
              const isVocal = band.freqHz >= 315 && band.freqHz <= 4000;
              return (
                <div
                  key={band.index}
                  onClick={() => setSelectedBandIdx(band.index)}
                  className={`flex flex-col items-center gap-1 py-2 rounded border transition-colors cursor-pointer ${
                    isSelected
                      ? 'bg-amber-500/[0.08] border-amber-500/60'
                      : 'bg-[#0D1016] border-white/[0.04] hover:border-white/[0.14]'
                  }`}
                >
                  <span
                    className={`font-mono text-[9px] tabular-nums ${
                      !band.enabled
                        ? 'text-[#4B5563]'
                        : band.gainDb > 0
                          ? 'text-amber-300'
                          : band.gainDb < 0
                            ? 'text-sky-300'
                            : 'text-[#7B8498]'
                    }`}
                  >
                    {band.gainDb > 0 ? `+${band.gainDb.toFixed(1)}` : band.gainDb.toFixed(1)}
                  </span>

                  <input
                    id={`eq32-band-${band.index}`}
                    type="range"
                    min={-15}
                    max={15}
                    step={0.5}
                    value={band.gainDb}
                    aria-label={`Banda ${band.index}: ${band.label} Hz (${band.gainDb.toFixed(1)} dB)`}
                    onDoubleClick={() => onUpdateEq32Band(band.index, { gainDb: 0 })}
                    onFocus={() => setSelectedBandIdx(band.index)}
                    onChange={(e) => {
                      const val = parseFloat(e.target.value);
                      onUpdateEq32Band(band.index, { gainDb: val, enabled: true });
                      if (!eq32Enabled) onToggleEq32Enabled(true);
                    }}
                    className={`studio-vslider ${
                      !band.enabled
                        ? 'vslider-muted'
                        : isVocal
                          ? 'vslider-vocal'
                          : ''
                    }`}
                  />

                  <span
                    className={`font-mono text-[9px] leading-none ${
                      isSub ? 'text-amber-400/90' : isVocal ? 'text-sky-400/90' : 'text-[#9AA3B5]'
                    }`}
                  >
                    {band.label}
                  </span>
                </div>
              );
            })}
          </div>
        </div>

        {/* Selected Band Fine Parametric Inspector */}
        {selectedBand && (
          <div className="rounded-md bg-[#0D1016] border border-white/[0.07] p-4 flex flex-col gap-3">
            <div className="flex flex-wrap items-center justify-between gap-2 border-b border-white/[0.06] pb-2">
              <div className="flex items-center gap-2">
                <span className="font-mono text-xs text-amber-400 font-semibold">
                  Banda {String(selectedBand.index).padStart(2, '0')} / 32
                </span>
                <span className="text-sm font-semibold text-[#F1F3F7]">
                  {selectedBand.freqHz >= 1000
                    ? `${(selectedBand.freqHz / 1000).toFixed(2).replace(/\.?0+$/, '')} kHz`
                    : `${selectedBand.freqHz} Hz`}
                </span>
                <span className="font-mono text-xs text-[#7B8498]">
                  ({freqToNoteLabel(selectedBand.freqHz)})
                </span>
              </div>

              <div className="flex items-center gap-2">
                <button
                  type="button"
                  onClick={() =>
                    onUpdateEq32Band(selectedBand.index, {
                      gainDb: 0,
                      q: 4.3,
                      freqHz: DEFAULT_EQ_32_BANDS[selectedBand.index - 1]?.freqHz ?? selectedBand.freqHz,
                    })
                  }
                  className="px-2.5 py-1 rounded border border-white/[0.12] text-[11px] text-[#C5CBD6] hover:text-white transition-colors"
                >
                  Reset banda
                </button>
                <button
                  type="button"
                  onClick={() =>
                    onUpdateEq32Band(selectedBand.index, { enabled: !selectedBand.enabled })
                  }
                  className={`px-3 py-1 rounded text-[11px] font-semibold transition-colors ${
                    selectedBand.enabled
                      ? 'bg-amber-500 text-[#0B0D11]'
                      : 'border border-white/[0.15] text-[#C5CBD6] hover:text-white'
                  }`}
                >
                  {selectedBand.enabled ? 'Activa' : 'Silenciada'}
                </button>
              </div>
            </div>

            <div className="grid grid-cols-1 sm:grid-cols-3 gap-4">
              <ControlSlider
                id="eq32-selected-gain"
                label="Ganancia de banda"
                value={selectedBand.gainDb}
                min={-15}
                max={15}
                step={0.5}
                unit="dB"
                defaultValue={0}
                onChange={(v) => {
                  onUpdateEq32Band(selectedBand.index, { gainDb: v, enabled: true });
                  if (!eq32Enabled) onToggleEq32Enabled(true);
                }}
              />
              <ControlSlider
                id="eq32-selected-freq"
                label="Frecuencia exacta"
                value={selectedBand.freqHz}
                min={16}
                max={20000}
                step={1}
                unit="Hz"
                defaultValue={DEFAULT_EQ_32_BANDS[selectedBand.index - 1]?.freqHz ?? 1000}
                onChange={(v) => onUpdateEq32Band(selectedBand.index, { freqHz: v })}
              />
              <ControlSlider
                id="eq32-selected-q"
                label="Ancho de banda (Q)"
                value={selectedBand.q}
                min={0.5}
                max={12}
                step={0.1}
                defaultValue={4.3}
                onChange={(v) => onUpdateEq32Band(selectedBand.index, { q: v })}
              />
            </div>
          </div>
        )}
      </section>
    </div>
  );
};
