import React from 'react';
import { Mic, RotateCcw } from 'lucide-react';
import { ControlSlider } from './ControlSlider';
import { DEFAULT_VOCAL_PARAMS, VOCAL_CONTROLS_META } from '../audio/presets';
import type { VocalControlId, VocalParams } from '../audio/types';

interface VoicesPanelProps {
  vocal: VocalParams;
  onChangeVocal: (id: VocalControlId, value: number) => void;
  onReplaceVocal: (next: VocalParams) => void;
}

const VOCAL_GROUPS: Array<{ id: 'rango' | 'tonos' | 'dinamica' | 'efectos'; title: string; subtitle: string }> = [
  { id: 'rango', title: 'Grupo 1 — Rango y Presencia Vocal (01–06)', subtitle: 'Limpia el lodo grave y coloca la voz al frente sin pelear con el subwoofer.' },
  { id: 'tonos', title: 'Grupo 2 — Tonos, Brillo y Formantes (07–12)', subtitle: 'Articulación, de-esser, aire y matiz tonal sobre la canción.' },
  { id: 'dinamica', title: 'Grupo 3 — Dinámica y Separación Anti-Bajada (13–18)', subtitle: 'Compresión independiente del canal vocal y refuerzo paralelo.' },
  { id: 'efectos', title: 'Grupo 4 — Efectos, Espacio y Color Vocal (19–24)', subtitle: 'Calor analógico, doblaje, profundidad espacial y nivel maestro.' },
];

const VOCAL_PRESETS: Array<{ id: string; label: string; patch: Partial<VocalParams> }> = [
  {
    id: 'anti-sub',
    label: 'Anti-Sub Clara',
    patch: { hpfHz: 120, clarityDb: 3.5, presenceDb: 4.0, parallelBoost: 55, midSideFocus: 78, masterVocalDb: 4.0 },
  },
  {
    id: 'broadcast',
    label: 'Radio / Broadcast',
    patch: { hpfHz: 85, bodyLowDb: 3.0, warmthDb: 2.0, clarityDb: 3.0, compThresholdDb: -26, compRatio: 5.5, tubeWarmth: 40, microDelayMs: 12 },
  },
  {
    id: 'estudio',
    label: 'Estudio Brillante',
    patch: { hpfHz: 100, nasalBoxDb: -2.0, presenceDb: 3.0, airDb: 5.0, deEsserDb: -4.0, vocalExciter: 45, reverbWet: 28 },
  },
  {
    id: 'profunda',
    label: 'Voz Grave',
    patch: { bodyLowDb: 4.5, warmthDb: 3.0, pitchSemi: -3, formantShift: -28, tubeWarmth: 35, reverbWet: 22 },
  },
];

export const VoicesPanel: React.FC<VoicesPanelProps> = ({
  vocal,
  onChangeVocal,
  onReplaceVocal,
}) => {
  return (
    <div className="flex flex-col gap-6">
      <section className="rounded-lg border border-white/[0.08] bg-[#12151C] p-5 flex flex-col gap-4">
        <div className="flex flex-col lg:flex-row lg:items-center justify-between gap-4">
          <div className="flex flex-col gap-1">
            <div className="flex items-center gap-2">
              <Mic className="w-4 h-4 text-sky-400" />
              <h2 className="font-display text-lg font-semibold text-[#F1F3F7]">
                24 Ajustes de Voces, Tonos y Frecuencias
              </h2>
            </div>
            <p className="text-xs text-[#9AA3B5]">
              Esta cadena procesa la voz de tu canción en paralelo al subwoofer: puedes subir los graves al máximo sin aplastar ni bajar la voz.
            </p>
          </div>

          <div className="flex flex-wrap items-center gap-2">
            {VOCAL_PRESETS.map((preset) => (
              <button
                key={preset.id}
                type="button"
                onClick={() => onReplaceVocal({ ...DEFAULT_VOCAL_PARAMS, ...preset.patch })}
                className="px-3 py-1.5 rounded border border-white/[0.12] bg-[#0D1016] text-xs font-medium text-[#C5CBD6] hover:border-sky-400/70 hover:text-sky-300 whitespace-nowrap transition-colors"
              >
                {preset.label}
              </button>
            ))}
            <button
              type="button"
              onClick={() => onReplaceVocal({ ...DEFAULT_VOCAL_PARAMS })}
              className="px-3 py-1.5 rounded border border-white/[0.12] text-xs font-medium text-[#9AA3B5] hover:text-white inline-flex items-center gap-1.5 whitespace-nowrap transition-colors"
            >
              <RotateCcw className="w-3.5 h-3.5" />
              Restablecer 24
            </button>
          </div>
        </div>
      </section>

      <div data-testid="vocal-controls-grid" className="flex flex-col gap-5">
        {VOCAL_GROUPS.map((group) => {
          const items = VOCAL_CONTROLS_META.filter((c) => c.group === group.id);
          return (
            <section
              key={group.id}
              className="rounded-lg border border-white/[0.08] bg-[#12151C] p-5 flex flex-col gap-4"
            >
              <div className="flex flex-col sm:flex-row sm:items-baseline justify-between gap-1 border-b border-white/[0.06] pb-2.5">
                <h3 className="font-display text-sm font-semibold text-[#F1F3F7]">
                  {group.title}
                </h3>
                <span className="text-xs text-[#7B8498]">{group.subtitle}</span>
              </div>

              <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-x-6 gap-y-4">
                {items.map((ctrl) => (
                  <ControlSlider
                    key={ctrl.id}
                    id={`vocal-${ctrl.id}`}
                    variant="vocal"
                    numberBadge={ctrl.number}
                    label={ctrl.label}
                    value={vocal[ctrl.id]}
                    min={ctrl.min}
                    max={ctrl.max}
                    step={ctrl.step}
                    unit={ctrl.unit}
                    defaultValue={ctrl.defaultValue}
                    hint={ctrl.hint}
                    onChange={(val) => onChangeVocal(ctrl.id, val)}
                  />
                ))}
              </div>
            </section>
          );
        })}
      </div>
    </div>
  );
};
