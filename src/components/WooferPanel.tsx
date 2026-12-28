import React, { useState } from 'react';
import { Power, Sliders, Box, Activity } from 'lucide-react';
import { ControlSlider } from './ControlSlider';
import {
  CABINET_TYPES,
  SURFACE_RESONANCE_GUIDE,
  WOOFER_EFFECT_PRESETS,
} from '../audio/presets';
import {
  calculateWindowRattleZone,
  freqToNoteLabel,
  logFreqToNorm,
  normToLogFreq,
} from '../audio/dspMath';
import type {
  BassBusParams,
  CabinetParams,
  OscillatorWave,
  ToneGeneratorParams,
  TremorParams,
  TremorWave,
  WooferCategory,
  WooferEffectPreset,
} from '../audio/types';

interface WooferPanelProps {
  selectedEffectId: string;
  wooferActive: boolean;
  wooferFreqHz: number;
  wooferGainDb: number;
  wooferHarmonics: number;
  wooferDrive: number;
  wooferPulseHz: number;
  onSelectEffect: (preset: WooferEffectPreset) => void;
  onToggleWooferActive: (active: boolean) => void;
  onWooferOverrideChange: (patch: {
    freqHz?: number;
    gainDb?: number;
    harmonics?: number;
    drive?: number;
    pulseHz?: number;
  }) => void;
  toneGen: ToneGeneratorParams;
  onChangeToneGen: (patch: Partial<ToneGeneratorParams>) => void;
  bass: BassBusParams;
  onChangeBass: (patch: Partial<BassBusParams>) => void;
  tremor: TremorParams;
  onChangeTremor: (patch: Partial<TremorParams>) => void;
  cabinet: CabinetParams;
  onChangeCabinet: (patch: Partial<CabinetParams>) => void;
}

const CATEGORIES: Array<{ id: WooferCategory; label: string; count: number }> = [
  { id: 'subwoofer', label: 'Subwoofer', count: 6 },
  { id: 'super_woofer', label: 'Super-Woofer', count: 6 },
  { id: 'super_woofer_loud', label: 'Super-Woofer Loud', count: 6 },
];

const CURVE_MODES: Array<{ id: OscillatorWave; label: string }> = [
  { id: 'sine', label: 'Suave' },
  { id: 'triangle', label: 'Media' },
  { id: 'sawtooth', label: 'Agresiva' },
  { id: 'square', label: 'Densa' },
];

const TREMOR_WAVES: Array<{ id: TremorWave; label: string }> = [
  { id: 'sine', label: 'Seno' },
  { id: 'square', label: 'Pulso' },
  { id: 'sawtooth', label: 'Rampa' },
  { id: 'seismic', label: 'Sísmico' },
];

export const WooferPanel: React.FC<WooferPanelProps> = ({
  selectedEffectId,
  wooferActive,
  wooferFreqHz,
  wooferGainDb,
  wooferHarmonics,
  wooferDrive,
  wooferPulseHz,
  onSelectEffect,
  onToggleWooferActive,
  onWooferOverrideChange,
  toneGen,
  onChangeToneGen,
  bass,
  onChangeBass,
  tremor,
  onChangeTremor,
  cabinet,
  onChangeCabinet,
}) => {
  const [activeCategory, setActiveCategory] = useState<WooferCategory>('super_woofer_loud');
  const selectedPreset =
    WOOFER_EFFECT_PRESETS.find((p) => p.id === selectedEffectId) ?? WOOFER_EFFECT_PRESETS[0];

  const categoryEffects = WOOFER_EFFECT_PRESETS.filter((p) => p.category === activeCategory);
  const rattleInfo = calculateWindowRattleZone(wooferFreqHz);

  return (
    <div className="flex flex-col gap-6">
      {/* 1. Bank of 18 Woofer / Super-Woofer / Loud Song Processors */}
      <section className="rounded-lg border border-white/[0.08] bg-[#12151C] p-5 flex flex-col gap-5">
        <div className="flex flex-col md:flex-row md:items-center justify-between gap-4 border-b border-white/[0.07] pb-4">
          <div className="flex flex-col gap-1">
            <h2 className="font-display text-lg font-semibold text-[#F1F3F7] tracking-tight">
              18 Procesadores Woofer para la Canción
            </h2>
            <p className="text-xs text-[#9AA3B5]">
              Solo actúan sobre la canción que reproduces. Los modos Super-Woofer Loud añaden armónicos para sonar potentes sin bajar la voz.
            </p>
          </div>

          <div className="flex flex-wrap items-center gap-1 p-1 rounded-md bg-[#0B0D11] border border-white/[0.07] self-start md:self-auto max-w-full">
            {CATEGORIES.map((cat) => (
              <button
                key={cat.id}
                type="button"
                onClick={() => setActiveCategory(cat.id)}
                className={`px-2.5 sm:px-3 py-1.5 text-[11px] sm:text-xs font-medium rounded whitespace-nowrap transition-colors ${
                  activeCategory === cat.id
                    ? 'bg-amber-500 text-[#0B0D11]'
                    : 'text-[#9AA3B5] hover:text-[#E6E9EF]'
                }`}
              >
                {cat.label} ({cat.count})
              </button>
            ))}
          </div>
        </div>

        {/* 6 Effect Cards in Active Category */}
        <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-3">
          {categoryEffects.map((preset) => {
            const isSelected = wooferActive && preset.id === selectedEffectId;
            return (
              <button
                key={preset.id}
                type="button"
                onClick={() => onSelectEffect(preset)}
                className={`text-left rounded-md p-3.5 border transition-colors flex flex-col gap-1.5 min-h-[104px] ${
                  isSelected
                    ? 'border-amber-500/80 bg-amber-500/[0.08]'
                    : 'border-white/[0.07] bg-[#0D1016] hover:border-white/[0.18]'
                }`}
              >
                <div className="flex items-center justify-between gap-2 w-full">
                  <span className={`text-sm font-semibold truncate ${isSelected ? 'text-amber-300' : 'text-[#E6E9EF]'}`}>
                    {preset.name}
                  </span>
                  <span className="font-mono text-xs tabular-nums text-[#9AA3B5] shrink-0">
                    {preset.freqHz} Hz
                  </span>
                </div>
                <p className="text-xs text-[#9AA3B5] leading-relaxed line-clamp-2">
                  {preset.description}
                </p>
                <div className="mt-auto pt-1 flex items-center gap-2 text-[11px] font-mono text-[#7B8498]">
                  <span>{preset.surfaceTag}</span>
                  <span aria-hidden="true">·</span>
                  <span>Arm. {Math.round(preset.harmonicRatio * 100)}%</span>
                </div>
              </button>
            );
          })}
        </div>

        {/* Selected Effect Live Control Deck */}
        <div className="rounded-md bg-[#0D1016] border border-white/[0.07] p-4 flex flex-col gap-4">
          <div className="flex flex-wrap items-center justify-between gap-3">
            <div className="flex flex-col gap-0.5 min-w-0">
              <div className="flex items-center gap-2 text-sm font-semibold text-[#F1F3F7]">
                <span>{selectedPreset.name}</span>
                <span className="text-xs font-mono font-normal text-amber-400">
                  {Math.round(wooferFreqHz)} Hz ({freqToNoteLabel(wooferFreqHz)})
                </span>
              </div>
              <span className="text-xs text-[#7B8498]">
                Zona física en la canción: {rattleInfo.label} · Intensidad {Math.round(rattleInfo.intensity * 100)}%
              </span>
            </div>

            <button
              type="button"
              onClick={() => onToggleWooferActive(!wooferActive)}
              className={`px-4 py-2 rounded-md text-xs font-semibold inline-flex items-center gap-1.5 whitespace-nowrap transition-colors ${
                wooferActive
                  ? 'bg-amber-500 text-[#0B0D11] hover:bg-amber-400'
                  : 'border border-white/[0.16] bg-[#161A23] text-[#E6E9EF] hover:border-amber-500/70'
              }`}
            >
              <Power className="w-3.5 h-3.5" />
              {wooferActive ? 'Aplicando a la canción' : 'Activar efecto'}
            </button>
          </div>

          <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-5 gap-4">
            <ControlSlider
              id="woofer-freq"
              label="Frecuencia objetivo"
              value={wooferFreqHz}
              min={16}
              max={130}
              step={1}
              unit="Hz"
              defaultValue={selectedPreset.freqHz}
              onChange={(v) => onWooferOverrideChange({ freqHz: v })}
            />
            <ControlSlider
              id="woofer-gain"
              label="Realce / Loudness"
              value={wooferGainDb}
              min={-6}
              max={15}
              step={0.5}
              unit="dB"
              defaultValue={0}
              onChange={(v) => onWooferOverrideChange({ gainDb: v })}
            />
            <ControlSlider
              id="woofer-harm"
              label="Armónicos audibles"
              value={Math.round(wooferHarmonics * 100)}
              min={0}
              max={100}
              step={1}
              unit="%"
              defaultValue={0}
              onChange={(v) => onWooferOverrideChange({ harmonics: v / 100 })}
            />
            <ControlSlider
              id="woofer-drive"
              label="Saturación / Drive"
              value={Math.round(wooferDrive * 100)}
              min={0}
              max={100}
              step={1}
              unit="%"
              defaultValue={0}
              onChange={(v) => onWooferOverrideChange({ drive: v / 100 })}
            />
            <ControlSlider
              id="woofer-pulse"
              label="Pulso dinámico LFO"
              value={wooferPulseHz}
              min={0}
              max={12}
              step={0.1}
              unit="Hz"
              defaultValue={0}
              formatValue={(v) => (v === 0 ? 'Fijo' : v.toFixed(1))}
              onChange={(v) => onWooferOverrideChange({ pulseHz: v })}
            />
          </div>
        </div>
      </section>

      {/* 2. Resonance Tuner (EQ on Song) + Bass Anti-Ducking Bus */}
      <div className="grid grid-cols-1 lg:grid-cols-2 gap-6 items-stretch">
        {/* Sintonizador de Resonancia sobre la canción */}
        <section className="rounded-lg border border-white/[0.08] bg-[#12151C] p-5 flex flex-col gap-4">
          <div className="flex items-center justify-between gap-3 border-b border-white/[0.07] pb-3">
            <div className="flex items-center gap-2">
              <Sliders className="w-4 h-4 text-amber-400" />
              <h3 className="font-display text-base font-semibold text-[#F1F3F7]">
                Sintonizador de Resonancia (EQ canción)
              </h3>
            </div>
            <button
              type="button"
              onClick={() => onChangeToneGen({ enabled: !toneGen.enabled })}
              className={`px-3 py-1.5 rounded text-xs font-semibold whitespace-nowrap transition-colors ${
                toneGen.enabled
                  ? 'bg-amber-500 text-[#0B0D11]'
                  : 'border border-white/[0.14] text-[#C5CBD6] hover:text-white'
              }`}
            >
              {toneGen.enabled ? 'Activo' : 'Activar'}
            </button>
          </div>

          <div className="flex flex-wrap items-center gap-3">
            <div className="flex items-baseline gap-2 flex-1 min-w-[160px]">
              <label htmlFor="exact-freq-input" className="text-xs text-[#9AA3B5] whitespace-nowrap">
                Hz exactos
              </label>
              <input
                id="exact-freq-input"
                type="number"
                min={16}
                max={12000}
                value={Math.round(toneGen.freqHz)}
                onChange={(e) => {
                  const parsed = parseFloat(e.target.value);
                  if (Number.isFinite(parsed)) {
                    onChangeToneGen({ freqHz: Math.max(16, Math.min(12000, parsed)) });
                  }
                }}
                className="w-24 px-2.5 py-1.5 rounded bg-[#0D1016] border border-white/[0.12] font-mono text-sm tabular-nums text-[#F1F3F7] focus:outline-none focus:border-amber-500"
              />
              <span className="font-mono text-xs text-amber-400">{freqToNoteLabel(toneGen.freqHz)}</span>
            </div>

            <div className="flex items-center gap-1 bg-[#0B0D11] p-0.5 rounded border border-white/[0.07]">
              {CURVE_MODES.map((wf) => (
                <button
                  key={wf.id}
                  type="button"
                  onClick={() => onChangeToneGen({ waveform: wf.id })}
                  className={`px-2 py-1 text-[11px] font-medium rounded whitespace-nowrap transition-colors ${
                    toneGen.waveform === wf.id
                      ? 'bg-[#232834] text-amber-300'
                      : 'text-[#7B8498] hover:text-[#E6E9EF]'
                  }`}
                >
                  {wf.label}
                </button>
              ))}
            </div>
          </div>

          <div className="flex flex-col gap-1">
            <label htmlFor="tone-log-slider" className="text-xs text-[#9AA3B5] flex justify-between font-mono">
              <span>Barrido de frecuencia en la canción</span>
              <span>16 Hz — 12,000 Hz</span>
            </label>
            <input
              id="tone-log-slider"
              type="range"
              min={0}
              max={1}
              step={0.002}
              value={logFreqToNorm(toneGen.freqHz, 16, 12000)}
              onChange={(e) => onChangeToneGen({ freqHz: normToLogFreq(parseFloat(e.target.value), 16, 12000) })}
              className="studio-slider"
            />
          </div>

          <div className="flex flex-wrap gap-1.5">
            {SURFACE_RESONANCE_GUIDE.slice(0, 6).map((item) => (
              <button
                key={item.id}
                type="button"
                onClick={() => onChangeToneGen({ freqHz: item.primaryHz, enabled: true })}
                className="px-2.5 py-1 rounded text-[11px] font-mono bg-[#0D1016] border border-white/[0.08] text-[#C5CBD6] hover:border-amber-500/60 hover:text-amber-300 transition-colors whitespace-nowrap"
              >
                {item.primaryHz} Hz · {item.surface.split(' ')[0].replace(/[,.;:]+$/, '')}
              </button>
            ))}
          </div>

          <div className="grid grid-cols-2 sm:grid-cols-3 gap-3.5 pt-1">
            <ControlSlider
              id="tone-gain"
              label="Realce resonante"
              value={toneGen.gainDb}
              min={-12}
              max={16}
              step={0.5}
              unit="dB"
              defaultValue={0}
              onChange={(v) => onChangeToneGen({ gainDb: v })}
            />
            <ControlSlider
              id="tone-h2"
              label="2do Armónico (x2)"
              value={Math.round(toneGen.harmonics2 * 100)}
              min={0}
              max={100}
              step={1}
              unit="%"
              onChange={(v) => onChangeToneGen({ harmonics2: v / 100 })}
            />
            <ControlSlider
              id="tone-h3"
              label="3er Armónico (x3)"
              value={Math.round(toneGen.harmonics3 * 100)}
              min={0}
              max={100}
              step={1}
              unit="%"
              onChange={(v) => onChangeToneGen({ harmonics3: v / 100 })}
            />
            <ControlSlider
              id="tone-h4"
              label="4to Armónico (x4)"
              value={Math.round(toneGen.harmonics4 * 100)}
              min={0}
              max={100}
              step={1}
              unit="%"
              onChange={(v) => onChangeToneGen({ harmonics4: v / 100 })}
            />
            <ControlSlider
              id="tone-lfo-rate"
              label="Barrido LFO"
              value={toneGen.lfoRateHz}
              min={0}
              max={12}
              step={0.2}
              unit="Hz"
              onChange={(v) => onChangeToneGen({ lfoRateHz: v })}
            />
            <ControlSlider
              id="tone-detune"
              label="Desplazamiento x2"
              value={toneGen.stereoDetuneHz}
              min={0}
              max={10}
              step={0.1}
              unit="Hz"
              onChange={(v) => onChangeToneGen({ stereoDetuneHz: v })}
            />
          </div>
        </section>

        {/* Bass Maestro Anti-Recorte */}
        <section className="rounded-lg border border-white/[0.08] bg-[#12151C] p-5 flex flex-col gap-4">
          <div className="flex items-center justify-between gap-3 border-b border-white/[0.07] pb-3">
            <h3 className="font-display text-base font-semibold text-[#F1F3F7]">
              Bass Maestro Anti-Bajada de Voz
            </h3>
            <label className="inline-flex items-center gap-2 text-xs text-[#C5CBD6] cursor-pointer">
              <input
                type="checkbox"
                checked={bass.antiDucking}
                onChange={(e) => onChangeBass({ antiDucking: e.target.checked })}
                className="accent-sky-400 w-3.5 h-3.5"
              />
              Compensar voz
            </label>
          </div>

          <div className="grid grid-cols-1 sm:grid-cols-3 gap-1 p-1 rounded-md bg-[#0B0D11] border border-white/[0.07]">
            {[
              { id: 'parallel_protected', label: 'Paralelo protegido' },
              { id: 'crossover_clean', label: 'Crossover limpio' },
              { id: 'classic_ducking', label: 'Clásico (con bombeo)' },
            ].map((mode) => (
              <button
                key={mode.id}
                type="button"
                onClick={() => onChangeBass({ routingMode: mode.id as BassBusParams['routingMode'] })}
                className={`px-2 py-1.5 rounded text-[11px] font-medium whitespace-nowrap transition-colors ${
                  bass.routingMode === mode.id
                    ? mode.id === 'classic_ducking'
                      ? 'bg-rose-500/25 text-rose-300'
                      : 'bg-sky-500/25 text-sky-300'
                    : 'text-[#7B8498] hover:text-[#E6E9EF]'
                }`}
              >
                {mode.label}
              </button>
            ))}
          </div>

          <div className="grid grid-cols-2 gap-x-4 gap-y-3.5">
            <ControlSlider
              id="bass-sublow"
              label="Sub-Low (20–60 Hz)"
              value={bass.subLowDb}
              min={-12}
              max={15}
              step={0.5}
              unit="dB"
              defaultValue={0}
              onChange={(v) => onChangeBass({ subLowDb: v })}
            />
            <ControlSlider
              id="bass-punch"
              label="Low Punch (60–120 Hz)"
              value={bass.lowPunchDb}
              min={-12}
              max={12}
              step={0.5}
              unit="dB"
              defaultValue={0}
              onChange={(v) => onChangeBass({ lowPunchDb: v })}
            />
            <ControlSlider
              id="bass-upper"
              label="Upper Bass (120–250 Hz)"
              value={bass.upperBassDb}
              min={-12}
              max={12}
              step={0.5}
              unit="dB"
              defaultValue={0}
              onChange={(v) => onChangeBass({ upperBassDb: v })}
            />
            <ControlSlider
              id="bass-xover"
              label="Crossover separación"
              value={bass.crossoverHz}
              min={60}
              max={220}
              step={1}
              unit="Hz"
              defaultValue={115}
              onChange={(v) => onChangeBass({ crossoverHz: v })}
            />
            <ControlSlider
              id="bass-harmonics"
              label="Exciter armónico sub"
              value={Math.round(bass.harmonics * 100)}
              min={0}
              max={100}
              step={1}
              unit="%"
              defaultValue={0}
              onChange={(v) => onChangeBass({ harmonics: v / 100 })}
            />
            <ControlSlider
              id="bass-drive"
              label="Calor / Saturación"
              value={Math.round(bass.wooferDrive * 100)}
              min={0}
              max={100}
              step={1}
              unit="%"
              defaultValue={0}
              onChange={(v) => onChangeBass({ wooferDrive: v / 100 })}
            />
            <ControlSlider
              id="bass-comp"
              label="Compresor solo Sub"
              value={bass.subCompressorDb}
              min={0}
              max={18}
              step={0.5}
              unit="dB"
              defaultValue={0}
              onChange={(v) => onChangeBass({ subCompressorDb: v })}
            />
            <ControlSlider
              id="bass-makeup"
              label="Empuje Woofer extra"
              value={bass.makeupBoostDb}
              min={0}
              max={12}
              step={0.5}
              unit="dB"
              defaultValue={0}
              onChange={(v) => onChangeBass({ makeupBoostDb: v })}
            />
          </div>
        </section>
      </div>

      {/* 3. Tremor (modulates song bass) & Caja Acústica */}
      <div className="grid grid-cols-1 lg:grid-cols-2 gap-6 items-stretch">
        <section className="rounded-lg border border-white/[0.08] bg-[#12151C] p-5 flex flex-col gap-4">
          <div className="flex items-center justify-between gap-3 border-b border-white/[0.07] pb-3">
            <div className="flex items-center gap-2">
              <Activity className="w-4 h-4 text-amber-400" />
              <h3 className="font-display text-base font-semibold text-[#F1F3F7]">
                Tremor (Pulso en bajos de la canción)
              </h3>
            </div>
            <button
              type="button"
              onClick={() => onChangeTremor({ enabled: !tremor.enabled })}
              className={`px-3 py-1.5 rounded text-xs font-semibold whitespace-nowrap transition-colors ${
                tremor.enabled
                  ? 'bg-amber-500 text-[#0B0D11]'
                  : 'border border-white/[0.14] text-[#C5CBD6] hover:text-white'
              }`}
            >
              {tremor.enabled ? 'Tremor activo' : 'Activar'}
            </button>
          </div>

          <div className="flex items-center gap-1 bg-[#0B0D11] p-1 rounded border border-white/[0.07]">
            {TREMOR_WAVES.map((tw) => (
              <button
                key={tw.id}
                type="button"
                onClick={() => onChangeTremor({ waveform: tw.id })}
                className={`flex-1 px-2 py-1 rounded text-[11px] font-medium transition-colors whitespace-nowrap ${
                  tremor.waveform === tw.id
                    ? 'bg-[#232834] text-amber-300'
                    : 'text-[#7B8498] hover:text-[#E6E9EF]'
                }`}
              >
                {tw.label}
              </button>
            ))}
          </div>

          <div className="grid grid-cols-2 gap-x-4 gap-y-3.5">
            <ControlSlider
              id="tremor-rate"
              label="Velocidad de temblor"
              value={tremor.rateHz}
              min={0}
              max={24}
              step={0.1}
              unit="Hz"
              defaultValue={0}
              onChange={(v) => onChangeTremor({ rateHz: v })}
            />
            <ControlSlider
              id="tremor-depth"
              label="Profundidad"
              value={Math.round(tremor.depth * 100)}
              min={0}
              max={100}
              step={1}
              unit="%"
              onChange={(v) => onChangeTremor({ depth: v / 100 })}
            />
            <ControlSlider
              id="tremor-phase"
              label="Ondulación estéreo"
              value={tremor.phaseSpreadDeg}
              min={0}
              max={180}
              step={1}
              unit="°"
              onChange={(v) => onChangeTremor({ phaseSpreadDeg: v })}
            />
            <ControlSlider
              id="tremor-rumble-freq"
              label="Frecuencia de piso"
              value={tremor.rumbleFreqHz}
              min={18}
              max={90}
              step={1}
              unit="Hz"
              onChange={(v) => onChangeTremor({ rumbleFreqHz: v })}
            />
          </div>
        </section>

        <section className="rounded-lg border border-white/[0.08] bg-[#12151C] p-5 flex flex-col gap-4">
          <div className="flex items-center justify-between gap-3 border-b border-white/[0.07] pb-3">
            <div className="flex items-center gap-2">
              <Box className="w-4 h-4 text-amber-400" />
              <h3 className="font-display text-base font-semibold text-[#F1F3F7]">
                Caja Acústica / Resonador
              </h3>
            </div>
            <button
              type="button"
              onClick={() => onChangeCabinet({ enabled: !cabinet.enabled })}
              className={`px-3 py-1.5 rounded text-xs font-semibold whitespace-nowrap transition-colors ${
                cabinet.enabled
                  ? 'bg-amber-500 text-[#0B0D11]'
                  : 'border border-white/[0.14] text-[#C5CBD6] hover:text-white'
              }`}
            >
              {cabinet.enabled ? 'Caja activa' : 'Desactivada'}
            </button>
          </div>

          <div className="grid grid-cols-2 sm:grid-cols-3 gap-1.5">
            {CABINET_TYPES.map((ct) => (
              <button
                key={ct.id}
                type="button"
                onClick={() =>
                  onChangeCabinet({
                    type: ct.id,
                    tuningHz: ct.defaultTune,
                    resonanceQ: ct.q,
                  })
                }
                className={`px-2.5 py-2 rounded border text-left transition-colors ${
                  cabinet.type === ct.id
                    ? 'border-amber-500/80 bg-amber-500/[0.08] text-amber-300'
                    : 'border-white/[0.07] bg-[#0D1016] text-[#C5CBD6] hover:border-white/[0.18]'
                }`}
              >
                <div className="text-xs font-semibold truncate">{ct.label}</div>
                <div className="text-[10px] text-[#7B8498] font-mono">{ct.defaultTune} Hz</div>
              </button>
            ))}
          </div>

          <div className="grid grid-cols-2 gap-x-4 gap-y-3.5">
            <ControlSlider
              id="cab-tuning"
              label="Sintonía de puerto"
              value={cabinet.tuningHz}
              min={22}
              max={110}
              step={1}
              unit="Hz"
              onChange={(v) => onChangeCabinet({ tuningHz: v })}
            />
            <ControlSlider
              id="cab-q"
              label="Resonancia (Q)"
              value={cabinet.resonanceQ}
              min={0.7}
              max={10}
              step={0.1}
              unit=""
              onChange={(v) => onChangeCabinet({ resonanceQ: v })}
            />
            <ControlSlider
              id="cab-damping"
              label="Amortiguamiento"
              value={Math.round(cabinet.damping * 100)}
              min={0}
              max={100}
              step={1}
              unit="%"
              onChange={(v) => onChangeCabinet({ damping: v / 100 })}
            />
            <ControlSlider
              id="cab-wood"
              label="Resonancia madera"
              value={Math.round(cabinet.woodColor * 100)}
              min={0}
              max={100}
              step={1}
              unit="%"
              onChange={(v) => onChangeCabinet({ woodColor: v / 100 })}
            />
            <ControlSlider
              id="cab-air"
              label="Presión de aire"
              value={Math.round(cabinet.airPressure * 100)}
              min={0}
              max={100}
              step={1}
              unit="%"
              onChange={(v) => onChangeCabinet({ airPressure: v / 100 })}
            />
          </div>
        </section>
      </div>
    </div>
  );
};
