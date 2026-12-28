import React, { useState } from 'react';
import { RotateCcw } from 'lucide-react';
import { ControlSlider } from './ControlSlider';
import type { CymbalParams, DrumParams } from '../audio/types';

interface DrumsPanelProps {
  drums: DrumParams[];
  cymbals: CymbalParams[];
  onUpdateDrum: (id: string, patch: Partial<DrumParams>) => void;
  onUpdateCymbal: (id: string, patch: Partial<CymbalParams>) => void;
  onResetDrums: () => void;
  onResetCymbals: () => void;
}

export const DrumsPanel: React.FC<DrumsPanelProps> = ({
  drums,
  cymbals,
  onUpdateDrum,
  onUpdateCymbal,
  onResetDrums,
  onResetCymbals,
}) => {
  const [selectedDrumId, setSelectedDrumId] = useState<string>(drums[0]?.id ?? 'drum-01');
  const [selectedCymbalId, setSelectedCymbalId] = useState<string>(cymbals[0]?.id ?? 'cym-01');

  const selectedDrum = drums.find((d) => d.id === selectedDrumId) ?? drums[0];
  const selectedCymbal = cymbals.find((c) => c.id === selectedCymbalId) ?? cymbals[0];
  const activeDrumsCount = drums.filter((d) => d.enabled).length;
  const activeCymbalsCount = cymbals.filter((c) => c.enabled).length;

  return (
    <div className="flex flex-col gap-6">
      {/* 16 Procesadores de Tambores aplicados a la canción */}
      <section className="rounded-lg border border-white/[0.08] bg-[#12151C] p-5 flex flex-col gap-5">
        <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3 border-b border-white/[0.07] pb-3">
          <div>
            <h2 className="font-display text-lg font-semibold text-[#F1F3F7]">
              16 Ajustes de Tambores (sobre la canción)
            </h2>
            <p className="text-xs text-[#9AA3B5]">
              Activa o esculpe las bandas de bombos, taikos, toms, tarolas y percusión directamente en la canción que estás escuchando.
            </p>
          </div>
          <div className="flex items-center gap-3 shrink-0">
            <span className="font-mono text-xs text-amber-400 tabular-nums">
              {activeDrumsCount} / {drums.length} activos
            </span>
            <button
              type="button"
              onClick={onResetDrums}
              className="px-2.5 py-1 rounded border border-white/[0.12] text-xs text-[#C5CBD6] hover:text-white inline-flex items-center gap-1 whitespace-nowrap"
            >
              <RotateCcw className="w-3 h-3" />
              Reset
            </button>
          </div>
        </div>

        <div className="grid grid-cols-1 lg:grid-cols-12 gap-5 items-stretch">
          <div
            data-testid="drum-pads-grid"
            className="lg:col-span-8 grid grid-cols-2 sm:grid-cols-4 gap-2.5"
          >
            {drums.map((drum) => {
              const isSel = drum.id === selectedDrumId;
              return (
                <button
                  key={drum.id}
                  type="button"
                  onClick={() => setSelectedDrumId(drum.id)}
                  aria-label={`Tambor ${drum.index}: ${drum.name}, ${drum.enabled ? 'activo' : 'apagado'}, ${drum.gainDb} dB`}
                  className={`rounded-md border p-3 text-left transition-colors flex flex-col justify-between min-h-[78px] ${
                    isSel
                      ? 'bg-amber-500/[0.14] border-amber-500 text-[#F1F3F7]'
                      : drum.enabled
                        ? 'bg-[#151A24] border-amber-500/40 text-[#E6E9EF] hover:border-amber-500/70'
                        : 'bg-[#0D1016] border-white/[0.07] text-[#9AA3B5] hover:border-white/[0.2]'
                  }`}
                >
                  <div className="flex items-center justify-between gap-1 w-full font-mono text-[10px]">
                    <span className="text-[#7B8498]">T{String(drum.index).padStart(2, '0')}</span>
                    <span className={drum.enabled ? 'text-amber-400 font-semibold' : 'text-[#5F6778]'}>
                      {drum.enabled ? 'ON' : 'OFF'}
                    </span>
                  </div>
                  <div className="text-xs font-semibold truncate">{drum.shortName}</div>
                  <div className="text-[10px] font-mono tabular-nums flex justify-between text-[#7B8498]">
                    <span>{Math.round(drum.basePitchHz * drum.pitch)} Hz</span>
                    <span className={drum.enabled ? 'text-amber-300' : ''}>
                      {drum.gainDb >= 0 ? `+${drum.gainDb.toFixed(1)}` : drum.gainDb.toFixed(1)} dB
                    </span>
                  </div>
                </button>
              );
            })}
          </div>

          {selectedDrum && (
            <div className="lg:col-span-4 rounded-md border border-white/[0.07] bg-[#0D1016] p-4 flex flex-col gap-3.5">
              <div className="flex items-center justify-between gap-2 border-b border-white/[0.06] pb-2">
                <div className="min-w-0">
                  <div className="text-xs font-mono text-amber-400">
                    Banda Tambor {String(selectedDrum.index).padStart(2, '0')} / 16
                  </div>
                  <div className="text-sm font-semibold text-[#F1F3F7] truncate">
                    {selectedDrum.name}
                  </div>
                </div>
                <button
                  type="button"
                  onClick={() => onUpdateDrum(selectedDrum.id, { enabled: !selectedDrum.enabled })}
                  className={`px-3 py-1 rounded text-[11px] font-semibold whitespace-nowrap transition-colors ${
                    selectedDrum.enabled
                      ? 'bg-amber-500 text-[#0B0D11]'
                      : 'border border-white/[0.15] text-[#C5CBD6] hover:text-white'
                  }`}
                >
                  {selectedDrum.enabled ? 'Activo' : 'Apagado'}
                </button>
              </div>

              <div className="grid grid-cols-1 gap-3.5">
                <ControlSlider
                  id="drum-gain"
                  label="Realce en la canción"
                  value={selectedDrum.gainDb}
                  min={-12}
                  max={12}
                  step={0.5}
                  unit="dB"
                  onChange={(v) => onUpdateDrum(selectedDrum.id, { gainDb: v, enabled: true })}
                />
                <ControlSlider
                  id="drum-pitch"
                  label="Frecuencia objetivo"
                  value={selectedDrum.pitch}
                  min={0.5}
                  max={2.0}
                  step={0.02}
                  formatValue={(v) => `${Math.round(selectedDrum.basePitchHz * v)} Hz`}
                  onChange={(v) => onUpdateDrum(selectedDrum.id, { pitch: v })}
                />
                <ControlSlider
                  id="drum-q"
                  label="Ancho de banda (Q)"
                  value={selectedDrum.q}
                  min={0.5}
                  max={8}
                  step={0.1}
                  onChange={(v) => onUpdateDrum(selectedDrum.id, { q: v })}
                />
                <ControlSlider
                  id="drum-sub"
                  label="Peso sub-grave (referencia)"
                  value={Math.round(selectedDrum.subWeight * 100)}
                  min={0}
                  max={100}
                  step={1}
                  unit="%"
                  onChange={(v) => onUpdateDrum(selectedDrum.id, { subWeight: v / 100 })}
                />
              </div>
            </div>
          )}
        </div>
      </section>

      {/* 12 Procesadores de Platillos aplicados a la canción */}
      <section className="rounded-lg border border-white/[0.08] bg-[#12151C] p-5 flex flex-col gap-5">
        <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3 border-b border-white/[0.07] pb-3">
          <div>
            <h2 className="font-display text-lg font-semibold text-[#F1F3F7]">
              12 Ajustes de Platillos (sobre la canción)
            </h2>
            <p className="text-xs text-[#9AA3B5]">
              Controla el brillo y presencia de hi-hats, crashes, rides, splash, china y gong directamente dentro de la pista.
            </p>
          </div>
          <div className="flex items-center gap-3 shrink-0">
            <span className="font-mono text-xs text-sky-400 tabular-nums">
              {activeCymbalsCount} / {cymbals.length} activos
            </span>
            <button
              type="button"
              onClick={onResetCymbals}
              className="px-2.5 py-1 rounded border border-white/[0.12] text-xs text-[#C5CBD6] hover:text-white inline-flex items-center gap-1 whitespace-nowrap"
            >
              <RotateCcw className="w-3 h-3" />
              Reset
            </button>
          </div>
        </div>

        <div className="grid grid-cols-1 lg:grid-cols-12 gap-5 items-stretch">
          <div
            data-testid="cymbal-pads-grid"
            className="lg:col-span-8 grid grid-cols-2 sm:grid-cols-4 lg:grid-cols-6 gap-2.5"
          >
            {cymbals.map((cym) => {
              const isSel = cym.id === selectedCymbalId;
              return (
                <button
                  key={cym.id}
                  type="button"
                  onClick={() => setSelectedCymbalId(cym.id)}
                  aria-label={`Platillo ${cym.index}: ${cym.name}, ${cym.enabled ? 'activo' : 'apagado'}, ${cym.gainDb} dB`}
                  className={`rounded-md border p-3 text-left transition-colors flex flex-col justify-between min-h-[82px] ${
                    isSel
                      ? 'bg-sky-500/[0.16] border-sky-400 text-[#F1F3F7]'
                      : cym.enabled
                        ? 'bg-[#151A24] border-sky-400/40 text-[#E6E9EF] hover:border-sky-400/70'
                        : 'bg-[#0D1016] border-white/[0.07] text-[#9AA3B5] hover:border-white/[0.2]'
                  }`}
                >
                  <div className="flex items-center justify-between gap-1 w-full font-mono text-[10px]">
                    <span className="text-[#7B8498]">P{String(cym.index).padStart(2, '0')}</span>
                    <span className={cym.enabled ? 'text-sky-400 font-semibold' : 'text-[#5F6778]'}>
                      {cym.enabled ? 'ON' : 'OFF'}
                    </span>
                  </div>
                  <div className="text-xs font-semibold truncate">{cym.shortName}</div>
                  <div className="text-[10px] font-mono tabular-nums text-[#7B8498]">
                    {cym.gainDb >= 0 ? `+${cym.gainDb.toFixed(1)}` : cym.gainDb.toFixed(1)} dB
                  </div>
                </button>
              );
            })}
          </div>

          {selectedCymbal && (
            <div className="lg:col-span-4 rounded-md border border-white/[0.07] bg-[#0D1016] p-4 flex flex-col gap-3.5">
              <div className="flex items-center justify-between gap-2 border-b border-white/[0.06] pb-2">
                <div className="min-w-0">
                  <div className="text-xs font-mono text-sky-400">
                    Banda Platillo {String(selectedCymbal.index).padStart(2, '0')} / 12
                  </div>
                  <div className="text-sm font-semibold text-[#F1F3F7] truncate">
                    {selectedCymbal.name}
                  </div>
                </div>
                <button
                  type="button"
                  onClick={() => onUpdateCymbal(selectedCymbal.id, { enabled: !selectedCymbal.enabled })}
                  className={`px-3 py-1 rounded text-[11px] font-semibold whitespace-nowrap transition-colors ${
                    selectedCymbal.enabled
                      ? 'bg-sky-500 text-[#0B0D11]'
                      : 'border border-white/[0.15] text-[#C5CBD6] hover:text-white'
                  }`}
                >
                  {selectedCymbal.enabled ? 'Activo' : 'Apagado'}
                </button>
              </div>

              <ControlSlider
                id="cym-gain"
                variant="vocal"
                label="Realce en la canción"
                value={selectedCymbal.gainDb}
                min={-12}
                max={12}
                step={0.5}
                unit="dB"
                onChange={(v) => onUpdateCymbal(selectedCymbal.id, { gainDb: v, enabled: true })}
              />
              <ControlSlider
                id="cym-pitch"
                variant="vocal"
                label="Frecuencia objetivo"
                value={selectedCymbal.pitch}
                min={0.5}
                max={2.0}
                step={0.02}
                formatValue={(v) => `${Math.round(selectedCymbal.baseFreqHz * v)} Hz`}
                onChange={(v) => onUpdateCymbal(selectedCymbal.id, { pitch: v })}
              />
              <ControlSlider
                id="cym-q"
                variant="vocal"
                label="Ancho de banda (Q)"
                value={selectedCymbal.q}
                min={0.5}
                max={8}
                step={0.1}
                onChange={(v) => onUpdateCymbal(selectedCymbal.id, { q: v })}
              />
            </div>
          )}
        </div>
      </section>
    </div>
  );
};
