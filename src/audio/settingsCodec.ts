import { clamp, validatePresetPayload } from './dspMath';
import {
  DEFAULT_BASS_BUS,
  DEFAULT_CABINET,
  DEFAULT_CYMBALS,
  DEFAULT_DRUMS,
  DEFAULT_EQ_32_BANDS,
  DEFAULT_MASTER_COMP,
  DEFAULT_SURROUND,
  DEFAULT_TONE_GEN,
  DEFAULT_TREMOR,
  DEFAULT_VOCAL_PARAMS,
  WOOFER_EFFECT_PRESETS,
} from './presets';
import type {
  AppTab,
  BassBusParams,
  CabinetParams,
  CymbalParams,
  DrumParams,
  Eq32Band,
  FullDspSettings,
  MasterCompressorParams,
  SavedLabPreset,
  SurroundParams,
  ToneGeneratorParams,
  TremorParams,
  VocalParams,
  VibraLabSettingsBundle,
} from './types';

const VALID_TABS: ReadonlySet<AppTab> = new Set([
  'woofer',
  'surround',
  'drums',
  'voices',
  'eq',
  'guide',
]);

function isRecord(val: unknown): val is Record<string, unknown> {
  return typeof val === 'object' && val !== null && !Array.isArray(val);
}

function asFiniteNumber(val: unknown, fallback: number, min: number, max: number): number {
  return typeof val === 'number' && Number.isFinite(val) ? clamp(val, min, max) : fallback;
}

function asBoolean(val: unknown, fallback: boolean): boolean {
  return typeof val === 'boolean' ? val : fallback;
}

function cloneDrums(input?: unknown): DrumParams[] {
  if (!Array.isArray(input)) return DEFAULT_DRUMS.map((d) => ({ ...d }));
  return DEFAULT_DRUMS.map((def, idx) => {
    const byId = input.find((row) => isRecord(row) && row.id === def.id);
    const positional =
      isRecord(input[idx]) && typeof input[idx].id !== 'string' ? input[idx] : null;
    const found = byId ?? positional;
    if (!isRecord(found)) return { ...def };
    return {
      ...def,
      enabled: asBoolean(found.enabled, def.enabled),
      pitch: asFiniteNumber(found.pitch, def.pitch, 0.5, 2),
      gainDb: asFiniteNumber(found.gainDb, def.gainDb, -12, 12),
      q: asFiniteNumber(found.q, def.q, 0.5, 8),
      decay: asFiniteNumber(found.decay, def.decay, 0.05, 4),
      attack: asFiniteNumber(found.attack, def.attack, 0, 1),
      subWeight: asFiniteNumber(found.subWeight, def.subWeight, 0, 1),
      drive: asFiniteNumber(found.drive, def.drive, 0, 1),
      pan: asFiniteNumber(found.pan, def.pan, -1, 1),
      volume: asFiniteNumber(found.volume, def.volume, 0, 1.4),
      toneHz: asFiniteNumber(found.toneHz, def.toneHz, 60, 12000),
    };
  });
}

function cloneCymbals(input?: unknown): CymbalParams[] {
  if (!Array.isArray(input)) return DEFAULT_CYMBALS.map((c) => ({ ...c }));
  return DEFAULT_CYMBALS.map((def, idx) => {
    const byId = input.find((row) => isRecord(row) && row.id === def.id);
    const positional =
      isRecord(input[idx]) && typeof input[idx].id !== 'string' ? input[idx] : null;
    const found = byId ?? positional;
    if (!isRecord(found)) return { ...def };
    return {
      ...def,
      enabled: asBoolean(found.enabled, def.enabled),
      pitch: asFiniteNumber(found.pitch, def.pitch, 0.5, 2),
      gainDb: asFiniteNumber(found.gainDb, def.gainDb, -12, 12),
      q: asFiniteNumber(found.q, def.q, 0.5, 8),
      brightness: asFiniteNumber(found.brightness, def.brightness, 0, 1),
      decay: asFiniteNumber(found.decay, def.decay, 0.02, 5),
      attack: asFiniteNumber(found.attack, def.attack, 0, 1),
      pan: asFiniteNumber(found.pan, def.pan, -1, 1),
      volume: asFiniteNumber(found.volume, def.volume, 0, 1.2),
    };
  });
}

function cloneEq32(input?: unknown): Eq32Band[] {
  if (!Array.isArray(input)) return DEFAULT_EQ_32_BANDS.map((b) => ({ ...b }));
  return DEFAULT_EQ_32_BANDS.map((def, idx) => {
    const byIndex = input.find((row) => isRecord(row) && row.index === def.index);
    const positional =
      isRecord(input[idx]) && typeof input[idx].index !== 'number' ? input[idx] : null;
    const found = byIndex ?? positional;
    if (!isRecord(found)) return { ...def };
    return {
      ...def,
      freqHz: asFiniteNumber(found.freqHz, def.freqHz, 16, 20000),
      gainDb: asFiniteNumber(found.gainDb, def.gainDb, -15, 15),
      q: asFiniteNumber(found.q, def.q, 0.5, 12),
      enabled: asBoolean(found.enabled, def.enabled),
    };
  });
}

function cloneVocal(input?: unknown): VocalParams {
  if (!isRecord(input)) return { ...DEFAULT_VOCAL_PARAMS };
  const out = { ...DEFAULT_VOCAL_PARAMS };
  for (const key of Object.keys(DEFAULT_VOCAL_PARAMS) as Array<keyof VocalParams>) {
    if (typeof input[key] === 'number' && Number.isFinite(input[key] as number)) {
      out[key] = input[key] as number;
    }
  }
  return out;
}

function mergeObjectDefaults<T extends Record<string, unknown>>(def: T, raw: unknown): T {
  if (!isRecord(raw)) return { ...def };
  const out = { ...def } as Record<string, unknown>;
  for (const key of Object.keys(def)) {
    const defVal = def[key];
    const nextVal = raw[key];
    if (typeof defVal === 'number' && typeof nextVal === 'number' && Number.isFinite(nextVal)) {
      out[key] = nextVal;
    } else if (typeof defVal === 'boolean' && typeof nextVal === 'boolean') {
      out[key] = nextVal;
    } else if (typeof defVal === 'string' && typeof nextVal === 'string') {
      out[key] = nextVal;
    }
  }
  return out as T;
}

function normalizeFullSettingsObject(raw: Record<string, unknown>): FullDspSettings {
  const defaultWoofer = WOOFER_EFFECT_PRESETS[0];
  const rawWoofer = isRecord(raw.woofer) ? raw.woofer : {};
  const rawEffectId =
    typeof rawWoofer.selectedEffectId === 'string'
      ? rawWoofer.selectedEffectId
      : typeof raw.wooferEffectId === 'string'
        ? raw.wooferEffectId
        : defaultWoofer.id;
  const knownPreset = WOOFER_EFFECT_PRESETS.find((p) => p.id === rawEffectId) ?? defaultWoofer;

  const activeTab: AppTab =
    typeof raw.activeTab === 'string' && VALID_TABS.has(raw.activeTab as AppTab)
      ? (raw.activeTab as AppTab)
      : 'woofer';

  const wooferGain =
    rawWoofer.gainDb ?? raw.wooferGainDb ?? 0;
  const wooferHarmonics =
    rawWoofer.harmonics ?? raw.wooferHarmonics ?? 0;
  const wooferDrive =
    rawWoofer.drive ?? raw.wooferDrive ?? 0;
  const wooferPulseHz =
    rawWoofer.pulseHz ?? raw.wooferPulseHz ?? 0;
  const wooferActive =
    typeof rawWoofer.active === 'boolean'
      ? rawWoofer.active
      : typeof raw.wooferActive === 'boolean'
        ? raw.wooferActive
        : (typeof wooferGain === 'number' && wooferGain !== 0) ||
          (typeof wooferHarmonics === 'number' && wooferHarmonics > 0) ||
          (typeof wooferDrive === 'number' && wooferDrive > 0);

  return {
    activeTab,
    masterVol: asFiniteNumber(raw.masterVol, 0.82, 0, 1.25),
    bypassed: asBoolean(raw.bypassed, false),
    repeatMode: raw.repeatMode === 'one' ? 'one' : 'all',
    woofer: {
      selectedEffectId: knownPreset.id,
      active: wooferActive,
      freqHz: asFiniteNumber(rawWoofer.freqHz ?? raw.wooferFreqHz, knownPreset.freqHz, 16, 140),
      gainDb: asFiniteNumber(wooferGain, 0, -6, 18),
      harmonics: asFiniteNumber(wooferHarmonics, 0, 0, 1),
      drive: asFiniteNumber(wooferDrive, 0, 0, 1),
      pulseHz: asFiniteNumber(wooferPulseHz, 0, 0, 14),
    },
    toneGen: mergeObjectDefaults(
      DEFAULT_TONE_GEN as unknown as Record<string, unknown>,
      raw.toneGen
    ) as unknown as ToneGeneratorParams,
    bass: mergeObjectDefaults(
      DEFAULT_BASS_BUS as unknown as Record<string, unknown>,
      raw.bass
    ) as unknown as BassBusParams,
    tremor: mergeObjectDefaults(
      DEFAULT_TREMOR as unknown as Record<string, unknown>,
      raw.tremor
    ) as unknown as TremorParams,
    cabinet: mergeObjectDefaults(
      DEFAULT_CABINET as unknown as Record<string, unknown>,
      raw.cabinet
    ) as unknown as CabinetParams,
    surround: mergeObjectDefaults(
      DEFAULT_SURROUND as unknown as Record<string, unknown>,
      raw.surround
    ) as unknown as SurroundParams,
    vocal: cloneVocal(raw.vocal),
    drums: cloneDrums(raw.drums),
    cymbals: cloneCymbals(raw.cymbals),
    masterComp: mergeObjectDefaults(
      DEFAULT_MASTER_COMP as unknown as Record<string, unknown>,
      raw.masterComp
    ) as unknown as MasterCompressorParams,
    eq32Enabled: asBoolean(raw.eq32Enabled, false),
    eq32Bands: cloneEq32(raw.eq32Bands),
  };
}

export function buildFullPresetPayload(name: string, settings: FullDspSettings): SavedLabPreset {
  return {
    name: name.trim(),
    createdAt: new Date().toISOString(),
    masterVol: settings.masterVol,
    bypassed: settings.bypassed,
    wooferActive: settings.woofer.active,
    wooferEffectId: settings.woofer.selectedEffectId,
    wooferFreqHz: settings.woofer.freqHz,
    wooferGainDb: settings.woofer.gainDb,
    wooferHarmonics: settings.woofer.harmonics,
    wooferDrive: settings.woofer.drive,
    wooferPulseHz: settings.woofer.pulseHz,
    toneGen: { ...settings.toneGen },
    bass: { ...settings.bass },
    tremor: { ...settings.tremor },
    cabinet: { ...settings.cabinet },
    surround: { ...settings.surround },
    vocal: { ...settings.vocal },
    drums: settings.drums.map((d) => ({ ...d })),
    cymbals: settings.cymbals.map((c) => ({ ...c })),
    masterComp: { ...settings.masterComp },
    eq32Enabled: settings.eq32Enabled,
    eq32Bands: settings.eq32Bands.map((b) => ({ ...b })),
  };
}

export function presetToFullSettings(preset: SavedLabPreset, fallbackTab: AppTab = 'woofer'): FullDspSettings {
  return normalizeFullSettingsObject({
    ...(preset as unknown as Record<string, unknown>),
    activeTab: fallbackTab,
  });
}

export function buildFullSettingsBundle(
  name: string,
  settings: FullDspSettings,
  presets: SavedLabPreset[] = []
): VibraLabSettingsBundle {
  return {
    format: 'vibralab-settings',
    version: 2,
    name: name.trim() || 'Ajustes VibraLab',
    exportedAt: new Date().toISOString(),
    settings: {
      ...settings,
      woofer: { ...settings.woofer },
      toneGen: { ...settings.toneGen },
      bass: { ...settings.bass },
      tremor: { ...settings.tremor },
      cabinet: { ...settings.cabinet },
      surround: { ...settings.surround },
      vocal: { ...settings.vocal },
      drums: settings.drums.map((d) => ({ ...d })),
      cymbals: settings.cymbals.map((c) => ({ ...c })),
      masterComp: { ...settings.masterComp },
      eq32Bands: settings.eq32Bands.map((b) => ({ ...b })),
    },
    presets: presets.map((p) => ({ ...p })),
  };
}

export function buildExportFilename(name: string): string {
  const slug = name
    .toLowerCase()
    .normalize('NFD')
    .replace(/[\u0300-\u036f]/g, '')
    .replace(/[^a-z0-9]+/g, '-')
    .replace(/^-+|-+$/g, '')
    .slice(0, 36);
  const date = new Date().toISOString().slice(0, 10);
  return `vibralab-${slug || 'ajustes'}-${date}.json`;
}

export interface ImportedSettingsResult {
  ok: true;
  name: string;
  settings: FullDspSettings;
  presets: SavedLabPreset[];
  activeModulesCount: number;
}

export interface ImportedSettingsError {
  ok: false;
  error: string;
}

export function countActiveDspModules(settings: FullDspSettings): number {
  let count = 0;
  if (settings.woofer.active) count++;
  if (settings.toneGen.enabled) count++;
  if (
    settings.bass.subLowDb !== 0 ||
    settings.bass.lowPunchDb !== 0 ||
    settings.bass.upperBassDb !== 0 ||
    settings.bass.harmonics !== 0 ||
    settings.bass.wooferDrive !== 0 ||
    settings.bass.subCompressorDb !== 0 ||
    settings.bass.makeupBoostDb !== 0
  ) {
    count++;
  }
  if (settings.tremor.enabled) count++;
  if (settings.cabinet.enabled) count++;
  if (
    settings.surround.reverbMix > 0 ||
    settings.surround.haasDelayMs > 0 ||
    settings.surround.orbitEnabled ||
    settings.surround.azimuthDeg !== 0 ||
    settings.surround.airBrightnessDb !== 0
  ) {
    count++;
  }
  if (settings.drums.some((d) => d.enabled && d.gainDb !== 0)) count++;
  if (settings.cymbals.some((c) => c.enabled && c.gainDb !== 0)) count++;
  if (
    Object.entries(settings.vocal).some(([k, v]) =>
      k === 'hpfHz'
        ? v !== 20
        : k === 'compRatio'
          ? v !== 1
          : k === 'compAttackMs'
            ? v !== 1
            : k === 'compReleaseMs'
              ? v !== 30
              : v !== 0
    )
  ) {
    count++;
  }
  if (settings.masterComp.enabled) count++;
  if (settings.eq32Enabled && settings.eq32Bands.some((b) => b.enabled && b.gainDb !== 0)) count++;
  return count;
}

export function parseImportedSettingsJson(
  jsonText: string
): ImportedSettingsResult | ImportedSettingsError {
  let parsed: unknown;
  try {
    parsed = JSON.parse(jsonText);
  } catch {
    return {
      ok: false,
      error: 'El archivo JSON no es válido o está dañado.',
    };
  }

  // Case 1: Array of saved presets
  if (Array.isArray(parsed)) {
    const validPresets = parsed.filter(validatePresetPayload);
    if (validPresets.length === 0) {
      return { ok: false, error: 'El JSON no contiene presets válidos de VibraLab.' };
    }
    const settings = presetToFullSettings(validPresets[0]);
    return {
      ok: true,
      name: validPresets[0].name,
      settings,
      presets: validPresets,
      activeModulesCount: countActiveDspModules(settings),
    };
  }

  if (!isRecord(parsed)) {
    return { ok: false, error: 'Formato JSON no reconocido.' };
  }

  // Case 2: Full VibraLabSettingsBundle (v2 export)
  if (parsed.format === 'vibralab-settings' && isRecord(parsed.settings)) {
    const settings = normalizeFullSettingsObject(parsed.settings);
    const presets = Array.isArray(parsed.presets)
      ? parsed.presets.filter(validatePresetPayload)
      : [];
    const name =
      typeof parsed.name === 'string' && parsed.name.trim().length > 0
        ? parsed.name.trim()
        : 'Ajustes importados';
    return {
      ok: true,
      name,
      settings,
      presets,
      activeModulesCount: countActiveDspModules(settings),
    };
  }

  // Case 3: Raw PersistedSessionState snapshot or full settings object
  if (isRecord(parsed.woofer) && isRecord(parsed.bass) && isRecord(parsed.vocal)) {
    const settings = normalizeFullSettingsObject(parsed);
    const name =
      typeof parsed.name === 'string' && parsed.name.trim().length > 0
        ? parsed.name.trim()
        : 'Ajustes importados';
    return {
      ok: true,
      name,
      settings,
      presets: [],
      activeModulesCount: countActiveDspModules(settings),
    };
  }

  // Case 4: Single SavedLabPreset object
  if (validatePresetPayload(parsed)) {
    const settings = presetToFullSettings(parsed);
    return {
      ok: true,
      name: parsed.name,
      settings,
      presets: [parsed],
      activeModulesCount: countActiveDspModules(settings),
    };
  }

  return {
    ok: false,
    error: 'Este archivo JSON no corresponde a ajustes de VibraLab.',
  };
}
