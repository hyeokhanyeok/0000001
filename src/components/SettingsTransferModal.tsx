import React, { useRef, useState } from 'react';
import { Download, Upload, Copy, Check, X, SlidersHorizontal, AlertCircle } from 'lucide-react';
import {
  buildExportFilename,
  buildFullSettingsBundle,
  countActiveDspModules,
  parseImportedSettingsJson,
} from '../audio/settingsCodec';
import type { ImportedSettingsResult } from '../audio/settingsCodec';
import type { FullDspSettings, SavedLabPreset } from '../audio/types';

interface SettingsTransferModalProps {
  open: boolean;
  onClose: () => void;
  currentSettings: FullDspSettings;
  savedPresets: SavedLabPreset[];
  onApplyImported: (result: ImportedSettingsResult, saveAsPreset: boolean) => void;
}

export const SettingsTransferModal: React.FC<SettingsTransferModalProps> = ({
  open,
  onClose,
  currentSettings,
  savedPresets,
  onApplyImported,
}) => {
  const [exportName, setExportName] = useState('Mis Ajustes VibraLab');
  const [includePresets, setIncludePresets] = useState(true);
  const [pasteJson, setPasteJson] = useState('');
  const [saveAsPreset, setSaveAsPreset] = useState(true);
  const [copied, setCopied] = useState(false);
  const [feedback, setFeedback] = useState<{ type: 'ok' | 'err'; text: string } | null>(null);
  const jsonFileInputRef = useRef<HTMLInputElement | null>(null);

  if (!open) return null;

  const activeCount = countActiveDspModules(currentSettings);
  const eqActiveCount = currentSettings.eq32Bands.filter((b) => b.enabled && b.gainDb !== 0).length;
  const drumActiveCount = currentSettings.drums.filter((d) => d.enabled && d.gainDb !== 0).length;
  const cymActiveCount = currentSettings.cymbals.filter((c) => c.enabled && c.gainDb !== 0).length;

  const buildJsonString = () => {
    const bundle = buildFullSettingsBundle(
      exportName,
      currentSettings,
      includePresets ? savedPresets : []
    );
    return JSON.stringify(bundle, null, 2);
  };

  const handleDownloadExport = () => {
    setFeedback(null);
    const json = buildJsonString();
    const blob = new Blob([json], { type: 'application/json' });
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = buildExportFilename(exportName);
    document.body.appendChild(a);
    a.click();
    document.body.removeChild(a);
    window.setTimeout(() => URL.revokeObjectURL(url), 500);
    setFeedback({
      type: 'ok',
      text: `Exportado: ${a.download} (${activeCount} módulos activos)`,
    });
  };

  const handleCopyJson = async () => {
    setFeedback(null);
    const json = buildJsonString();
    try {
      await navigator.clipboard.writeText(json);
      setCopied(true);
      setFeedback({ type: 'ok', text: 'JSON completo copiado al portapapeles' });
      window.setTimeout(() => setCopied(false), 1800);
    } catch {
      setPasteJson(json);
      setFeedback({
        type: 'ok',
        text: 'Mostrado abajo para copiar manualmente',
      });
    }
  };

  const applyJsonText = (rawText: string) => {
    setFeedback(null);
    const result = parseImportedSettingsJson(rawText);
    if (!result.ok) {
      setFeedback({ type: 'err', text: result.error });
      return;
    }
    onApplyImported(result, saveAsPreset);
    setFeedback({
      type: 'ok',
      text: `Aplicado "${result.name}" · ${result.activeModulesCount} módulos activos con todos sus valores y frecuencias`,
    });
  };

  const handleFileImport = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    e.target.value = '';
    if (!file) return;
    try {
      const text = await file.text();
      setPasteJson(text);
      applyJsonText(text);
    } catch {
      setFeedback({ type: 'err', text: 'No se pudo leer el archivo seleccionado.' });
    }
  };

  return (
    <div
      role="dialog"
      aria-modal="true"
      aria-label="Exportar e importar todos los ajustes"
      className="fixed inset-0 z-50 bg-black/70 flex items-center justify-center p-4"
      onClick={(e) => {
        if (e.target === e.currentTarget) onClose();
      }}
    >
      <div className="w-full max-w-2xl rounded-lg border border-white/[0.12] bg-[#12151C] text-[#E6E9EF] shadow-2xl overflow-hidden flex flex-col max-h-[90vh]">
        <div className="px-5 py-3.5 border-b border-white/[0.08] flex items-center justify-between gap-3">
          <div className="flex items-center gap-2">
            <SlidersHorizontal className="w-4 h-4 text-amber-400" />
            <h2 className="text-sm font-semibold text-[#F5F7FA]">
              Exportar e importar todos los ajustes y valores
            </h2>
          </div>
          <button
            type="button"
            onClick={onClose}
            aria-label="Cerrar ventana"
            className="p-1 rounded text-[#9AA3B5] hover:text-white transition-colors"
          >
            <X className="w-4 h-4" />
          </button>
        </div>

        <div className="p-5 overflow-y-auto studio-scroll flex flex-col gap-5">
          {/* Export section */}
          <div className="rounded-md border border-white/[0.08] bg-[#0B0D11] p-4 flex flex-col gap-3">
            <div className="flex items-center justify-between gap-2 flex-wrap">
              <span className="text-xs font-semibold text-[#F5F7FA]">
                1. Exportar configuración completa (.json)
              </span>
              <span className="font-mono text-[11px] text-amber-400 tabular-nums">
                {activeCount} activos · {eqActiveCount} EQ · {drumActiveCount} tambores · {cymActiveCount} platillos
              </span>
            </div>
            <p className="text-[11px] text-[#8E98AB]">
              Guarda absolutamente todo: efecto Woofer/Super-Woofer/Loud, frecuencia, armónicos, drive,
              resonador, bass, tremor, caja, surround 3D, 16 tambores, 12 platillos, 24 voces,
              compresor maestro, las 32 bandas EQ y volumen maestro.
            </p>
            <div className="flex flex-wrap items-center gap-2">
              <input
                type="text"
                value={exportName}
                onChange={(e) => setExportName(e.target.value)}
                aria-label="Nombre de la exportación"
                placeholder="Nombre de los ajustes..."
                className="flex-1 min-w-[180px] px-3 py-1.5 rounded bg-[#161A23] border border-white/[0.1] text-xs text-[#E6E9EF] focus:outline-none focus:border-amber-500"
              />
              <button
                type="button"
                onClick={handleDownloadExport}
                className="px-3.5 py-1.5 rounded bg-amber-500 hover:bg-amber-400 text-[#0B0D11] text-xs font-semibold inline-flex items-center gap-1.5 whitespace-nowrap transition-colors"
              >
                <Download className="w-3.5 h-3.5" />
                Exportar JSON
              </button>
              <button
                type="button"
                onClick={() => void handleCopyJson()}
                className="px-3 py-1.5 rounded border border-white/[0.12] bg-[#161A23] hover:bg-[#1E2330] text-xs text-[#E6E9EF] inline-flex items-center gap-1.5 whitespace-nowrap transition-colors"
              >
                {copied ? <Check className="w-3.5 h-3.5 text-emerald-400" /> : <Copy className="w-3.5 h-3.5" />}
                {copied ? 'Copiado' : 'Copiar'}
              </button>
            </div>
            {savedPresets.length > 0 && (
              <label className="inline-flex items-center gap-2 text-[11px] text-[#9AA3B5] cursor-pointer w-fit">
                <input
                  type="checkbox"
                  checked={includePresets}
                  onChange={(e) => setIncludePresets(e.target.checked)}
                  className="accent-amber-500"
                />
                Incluir también mis presets guardados ({savedPresets.length})
              </label>
            )}
          </div>

          {/* Import section */}
          <div className="rounded-md border border-white/[0.08] bg-[#0B0D11] p-4 flex flex-col gap-3">
            <span className="text-xs font-semibold text-[#F5F7FA]">
              2. Importar y aplicar ajustes al instante
            </span>
            <p className="text-[11px] text-[#8E98AB]">
              Carga un archivo JSON exportado (o un preset guardado) y se aplicarán inmediatamente
              todos sus valores, frecuencias, interruptores y curvas a tu canción.
            </p>

            <div className="flex flex-wrap items-center gap-3">
              <button
                type="button"
                onClick={() => jsonFileInputRef.current?.click()}
                className="px-3.5 py-1.5 rounded bg-sky-500 hover:bg-sky-400 text-[#0B0D11] text-xs font-semibold inline-flex items-center gap-1.5 whitespace-nowrap transition-colors"
              >
                <Upload className="w-3.5 h-3.5" />
                Elegir archivo .json
              </button>
              <input
                ref={jsonFileInputRef}
                type="file"
                accept="application/json,.json"
                onChange={handleFileImport}
                className="hidden"
                aria-label="Importar archivo de ajustes JSON"
              />
              <label className="inline-flex items-center gap-2 text-[11px] text-[#9AA3B5] cursor-pointer">
                <input
                  type="checkbox"
                  checked={saveAsPreset}
                  onChange={(e) => setSaveAsPreset(e.target.checked)}
                  className="accent-amber-500"
                />
                Guardar también en mis presets
              </label>
            </div>

            <textarea
              value={pasteJson}
              onChange={(e) => setPasteJson(e.target.value)}
              rows={5}
              placeholder="O pega aquí el texto JSON exportado y pulsa Aplicar ahora..."
              aria-label="Pegar ajustes JSON"
              className="w-full rounded bg-[#161A23] border border-white/[0.1] p-2.5 text-[11px] font-mono text-[#C5CBD6] placeholder:text-[#5F6778] focus:outline-none focus:border-sky-400"
            />
            <div className="flex justify-end">
              <button
                type="button"
                disabled={!pasteJson.trim()}
                onClick={() => applyJsonText(pasteJson)}
                className="px-4 py-1.5 rounded bg-amber-500 hover:bg-amber-400 disabled:opacity-40 text-[#0B0D11] text-xs font-semibold transition-colors"
              >
                Aplicar ahora
              </button>
            </div>
          </div>

          {feedback && (
            <div
              className={`px-3 py-2 rounded border text-xs flex items-center gap-2 ${
                feedback.type === 'ok'
                  ? 'border-emerald-500/40 bg-emerald-500/10 text-emerald-300'
                  : 'border-rose-500/40 bg-rose-500/10 text-rose-300'
              }`}
            >
              {feedback.type === 'err' ? (
                <AlertCircle className="w-4 h-4 shrink-0" />
              ) : (
                <Check className="w-4 h-4 shrink-0" />
              )}
              <span>{feedback.text}</span>
            </div>
          )}
        </div>
      </div>
    </div>
  );
};
