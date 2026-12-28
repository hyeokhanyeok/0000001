import React from 'react';
import { Play, ShieldCheck, AlertTriangle } from 'lucide-react';
import { SURFACE_RESONANCE_GUIDE } from '../audio/presets';
import type { RoutingMode } from '../audio/types';

interface GuidePanelProps {
  routingMode: RoutingMode;
  onTestSurfaceFrequency: (freqHz: number, effectId: string) => void;
  onToggleRouting: (mode: RoutingMode) => void;
}

export const GuidePanel: React.FC<GuidePanelProps> = ({
  routingMode,
  onTestSurfaceFrequency,
  onToggleRouting,
}) => {
  return (
    <div className="flex flex-col gap-6">
      {/* Explanation 1: Why Boosting Subwoofer Drops Vocals */}
      <section className="rounded-lg border border-white/[0.08] bg-[#12151C] p-6 flex flex-col gap-5">
        <div className="flex flex-col md:flex-row md:items-start justify-between gap-4 border-b border-white/[0.07] pb-4">
          <div className="flex flex-col gap-1.5 max-w-3xl">
            <h2 className="font-display text-xl font-semibold text-[#F1F3F7]">
              ¿Por qué al subir el subwoofer baja el volumen de la voz y del resto?
            </h2>
            <p className="text-sm text-[#9AA3B5] leading-relaxed">
              Las frecuencias graves (20–60 Hz) tienen muchísima más energía física que las voces. Cuando una app o un ecualizador común envía <strong className="text-[#E6E9EF]">todo junto</strong> a un solo limitador final, el golpe del subwoofer dispara el limitador y <strong className="text-rose-300">aplasta toda la canción hacia abajo</strong> (efecto pumping o ducking).
            </p>
          </div>

          <div className="flex items-center gap-1 p-1 rounded-md bg-[#0B0D11] border border-white/[0.07] self-start shrink-0">
            <button
              type="button"
              onClick={() => onToggleRouting('parallel_protected')}
              className={`px-3 py-1.5 rounded text-xs font-medium whitespace-nowrap transition-colors ${
                routingMode !== 'classic_ducking'
                  ? 'bg-sky-500 text-[#0B0D11]'
                  : 'text-[#9AA3B5] hover:text-white'
              }`}
            >
              Usar paralelo arreglado
            </button>
            <button
              type="button"
              onClick={() => onToggleRouting('classic_ducking')}
              className={`px-3 py-1.5 rounded text-xs font-medium whitespace-nowrap transition-colors ${
                routingMode === 'classic_ducking'
                  ? 'bg-rose-500 text-white'
                  : 'text-[#9AA3B5] hover:text-white'
              }`}
            >
              Simular fallo clásico
            </button>
          </div>
        </div>

        <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
          <div className="rounded-md border border-rose-500/25 bg-[#0D1016] p-4 flex flex-col gap-2">
            <div className="flex items-center gap-2 text-sm font-semibold text-rose-300">
              <AlertTriangle className="w-4 h-4 shrink-0" />
              <span>Cómo fallan los ecualizadores simples</span>
            </div>
            <p className="text-xs text-[#9AA3B5] leading-relaxed">
              Subes +10 dB al subwoofer → la señal supera 0 dB → el limitador global baja TODA la música -8 dB → la voz y los platillos suenan apagados y lejanos cada vez que entra un bombo.
            </p>
          </div>

          <div className="rounded-md border border-sky-500/30 bg-[#0D1016] p-4 flex flex-col gap-2">
            <div className="flex items-center gap-2 text-sm font-semibold text-sky-300">
              <ShieldCheck className="w-4 h-4 shrink-0" />
              <span>Cómo lo arregla VibraLab</span>
            </div>
            <p className="text-xs text-[#9AA3B5] leading-relaxed">
              La señal se divide en 3 rutas paralelas: <strong className="text-[#E6E9EF]">Sub-Woofer</strong> (con su propio compresor y saturación armónica), <strong className="text-[#E6E9EF]">Voz (24 controles)</strong> y <strong className="text-[#E6E9EF]">Brillo</strong>. Así el subwoofer puede retumbar fuerte sin bajar nunca la voz.
            </p>
          </div>
        </div>
      </section>

      {/* Explanation 2: Surface Resonance Table with 1-Click Testing */}
      <section className="rounded-lg border border-white/[0.08] bg-[#12151C] p-6 flex flex-col gap-4">
        <div className="flex flex-col gap-1 border-b border-white/[0.07] pb-3">
          <h2 className="font-display text-lg font-semibold text-[#F1F3F7]">
            Qué frecuencias hacen vibrar vidrios, ventanas, pisos y paredes
          </h2>
          <p className="text-xs text-[#9AA3B5]">
            Cada objeto físico tiene una frecuencia de resonancia natural. Pulsa &ldquo;Aplicar&rdquo; para enfocar esa frecuencia sobre la canción que reproduces.
          </p>
        </div>

        <div className="overflow-x-auto">
          <table className="w-full text-left border-collapse text-xs">
            <thead>
              <tr className="border-b border-white/[0.08] text-[#7B8498] font-mono">
                <th className="py-2.5 pr-4 font-medium">Superficie / Objeto</th>
                <th className="py-2.5 pr-4 font-medium whitespace-nowrap">Rango clave</th>
                <th className="py-2.5 pr-4 font-medium whitespace-nowrap">Fundamental + Arm.</th>
                <th className="py-2.5 pr-4 font-medium">Efecto recomendado</th>
                <th className="py-2.5 pr-4 font-medium">Por qué vibra</th>
                <th className="py-2.5 text-right font-medium">Acción</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-white/[0.06]">
              {SURFACE_RESONANCE_GUIDE.map((item) => (
                <tr key={item.id} className="hover:bg-white/[0.02] transition-colors">
                  <td className="py-3 pr-4 font-semibold text-[#F1F3F7] whitespace-nowrap">
                    {item.surface}
                  </td>
                  <td className="py-3 pr-4 font-mono text-amber-400 tabular-nums whitespace-nowrap">
                    {item.freqRange}
                  </td>
                  <td className="py-3 pr-4 font-mono text-[#C5CBD6] tabular-nums whitespace-nowrap">
                    {item.primaryHz} / {item.harmonicHz} Hz
                  </td>
                  <td className="py-3 pr-4 text-[#C5CBD6] whitespace-nowrap">
                    {item.effectName}
                  </td>
                  <td className="py-3 pr-4 text-[#9AA3B5] max-w-sm leading-relaxed">
                    {item.physicalExplanation}
                  </td>
                  <td className="py-3 text-right whitespace-nowrap">
                    <button
                      type="button"
                      onClick={() => onTestSurfaceFrequency(item.primaryHz, item.bestEffectId)}
                      className="px-3 py-1.5 rounded bg-amber-500 text-[#0B0D11] font-semibold inline-flex items-center gap-1 hover:bg-amber-400 transition-colors"
                    >
                      <Play className="w-3 h-3" />
                      Aplicar {item.primaryHz} Hz
                    </button>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </section>

      {/* Explanation 3: Why Super-Woofer Loud Works on Small Speakers */}
      <section className="rounded-lg border border-white/[0.08] bg-[#12151C] p-6 grid grid-cols-1 md:grid-cols-3 gap-5">
        <div className="flex flex-col gap-1.5">
          <h3 className="text-sm font-semibold text-[#F1F3F7]">
            Por qué casi no se escuchan los sub-graves puros
          </h3>
          <p className="text-xs text-[#9AA3B5] leading-relaxed">
            Una onda senoidal pura de 25 Hz casi no la pueden reproducir las bocinas de laptop, teléfono o audífonos pequeños. Para escucharla fuerte, el oído necesita sus <strong className="text-[#E6E9EF]">armónicos (x2 y x3)</strong>: 50 Hz y 75 Hz.
          </p>
        </div>
        <div className="flex flex-col gap-1.5">
          <h3 className="text-sm font-semibold text-[#F1F3F7]">
            Qué hacen los modos Super-Woofer Loud
          </h3>
          <p className="text-xs text-[#9AA3B5] leading-relaxed">
            Mantienen la onda sub-grave real para hacer vibrar el subwoofer físico y, en paralelo, suman armónicos controlados mediante saturación suave para que el retumbe se escuche potente en cualquier equipo.
          </p>
        </div>
        <div className="flex flex-col gap-1.5">
          <h3 className="text-sm font-semibold text-[#F1F3F7]">
            Recomendación segura de prueba
          </h3>
          <p className="text-xs text-[#9AA3B5] leading-relaxed">
            Empieza con el volumen maestro al 40–60% cuando pruebes ondas continuas debajo de 30 Hz. Los tonos puros prolongados a máxima excursión pueden recalentar bobinas de altavoces pequeños.
          </p>
        </div>
      </section>
    </div>
  );
};
