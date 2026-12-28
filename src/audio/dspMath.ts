import type { RoutingMode, SavedLabPreset, SurfaceResonanceItem } from './types';
import { SURFACE_RESONANCE_GUIDE } from './presets';

const NOTE_NAMES = ['C', 'C#', 'D', 'D#', 'E', 'F', 'F#', 'G', 'G#', 'A', 'A#', 'B'];

export function clamp(value: number, min: number, max: number): number {
  if (!Number.isFinite(value)) return min;
  return Math.max(min, Math.min(max, value));
}

export function dbToGain(db: number): number {
  const safeDb = clamp(db, -60, 24);
  return Math.pow(10, safeDb / 20);
}

export function gainToDb(gain: number): number {
  if (!Number.isFinite(gain) || gain <= 0.00001) return -60;
  return clamp(20 * Math.log10(gain), -60, 24);
}

export function freqToNoteLabel(freqHz: number): string {
  const f = clamp(freqHz, 12, 20000);
  const midi = Math.round(12 * Math.log2(f / 440) + 69);
  const noteName = NOTE_NAMES[((midi % 12) + 12) % 12];
  const octave = Math.floor(midi / 12) - 1;
  return `${noteName}${octave}`;
}

export function semitonesToPlaybackRate(semitones: number, detuneCents = 0): number {
  const totalSemis = clamp(semitones, -24, 24) + clamp(detuneCents, -100, 100) / 100;
  return Math.pow(2, totalSemis / 12);
}

/**
 * Computes logarithmic slider mappings (0..1 <-> 10 Hz..16000 Hz)
 */
export function normToLogFreq(norm: number, minHz = 14, maxHz = 16000): number {
  const t = clamp(norm, 0, 1);
  return Math.round(minHz * Math.pow(maxHz / minHz, t));
}

export function logFreqToNorm(freqHz: number, minHz = 14, maxHz = 16000): number {
  const f = clamp(freqHz, minHz, maxHz);
  return Math.log(f / minHz) / Math.log(maxHz / minHz);
}

/**
 * Core Acoustic Fix: Parallel Anti-Ducking Compensation
 * Explains & prevents why boosting subwoofer drops vocals.
 *
 * In `classic_ducking`, a single-band limiter clamps the ENTIRE mix downward whenever
 * sub energy exceeds headroom — suppressing vocals by up to 10-14 dB.
 *
 * In `parallel_protected`, low energy is isolated and soft-clipped independently while
 * vocal/midrange makeup gain stays >= 0 dB (neutral or boosted).
 */
export interface GainCompensationResult {
  subGain: number;
  vocalGain: number;
  airGain: number;
  simulatedDuckingLossDb: number;
  limiterCeilingDb: number;
}

export function computeAntiDuckingCompensation(params: {
  subBoostDb: number;
  vocalMasterDb: number;
  routingMode: RoutingMode;
  antiDucking: boolean;
  harmonicRatio: number;
}): GainCompensationResult {
  const subBoost = clamp(params.subBoostDb, -12, 18);
  const vocalMaster = clamp(params.vocalMasterDb, -12, 12);
  const harmonics = clamp(params.harmonicRatio, 0, 1);

  if (params.routingMode === 'classic_ducking') {
    // Models classic single-band master limiter pumping when sub energy rises
    const excessSubDb = Math.max(0, subBoost + harmonics * 3);
    const duckingLossDb = -clamp(excessSubDb * 0.72, 0, 14);
    return {
      subGain: dbToGain(subBoost * 0.9),
      vocalGain: dbToGain(vocalMaster + duckingLossDb),
      airGain: dbToGain(duckingLossDb * 0.55),
      simulatedDuckingLossDb: Number(duckingLossDb.toFixed(1)),
      limiterCeilingDb: -0.5,
    };
  }

  // Parallel Protected or Crossover Clean: vocals are isolated from sub excursion
  const vocalMakeupDb = params.antiDucking && subBoost > 3 ? Math.min(3.0, (subBoost - 3) * 0.25) : 0;
  const effectiveVocalDb = params.routingMode === 'parallel_protected'
    ? vocalMaster + vocalMakeupDb
    : vocalMaster;

  const effectiveAirDb = params.antiDucking && subBoost > 4 ? Math.min(2.0, (subBoost - 4) * 0.16) : 0;

  return {
    subGain: dbToGain(subBoost),
    vocalGain: dbToGain(effectiveVocalDb),
    airGain: dbToGain(effectiveAirDb),
    simulatedDuckingLossDb: 0,
    limiterCeilingDb: -1.0,
  };
}

/**
 * Creates a smooth soft-clipper saturation curve for psychoacoustic bass harmonics
 * so Super-Woofer & Loud effects are genuinely loud and full even on small speakers.
 */
export function buildSaturationCurve(drive: number, samples = 512): Float32Array {
  const curve = new Float32Array(samples);
  const k = 1 + clamp(drive, 0, 1) * 18;
  const norm = Math.tanh(k);
  for (let i = 0; i < samples; i++) {
    const x = (i * 2) / (samples - 1) - 1;
    // Slight asymmetric even-harmonic warmth for rich woofer overtones
    const shaped = Math.tanh(k * (x + 0.08 * drive * x * x)) / norm;
    curve[i] = clamp(shaped, -1, 1);
  }
  return curve;
}

export function findClosestResonanceSurface(freqHz: number): SurfaceResonanceItem {
  let best = SURFACE_RESONANCE_GUIDE[0];
  let bestDist = Infinity;
  for (const item of SURFACE_RESONANCE_GUIDE) {
    const dist = Math.abs(item.primaryHz - freqHz);
    if (dist < bestDist) {
      bestDist = dist;
      best = item;
    }
  }
  return best;
}

export function calculateWindowRattleZone(freqHz: number): {
  label: string;
  intensity: number; // 0..1
} {
  if (freqHz < 16) return { label: 'Sub-audible / Presión pura', intensity: 0.45 };
  if (freqHz <= 28) return { label: 'Resonancia directa de vidrios', intensity: 1.0 };
  if (freqHz <= 46) return { label: 'Resonancia de pisos y marcos', intensity: 0.92 };
  if (freqHz <= 75) return { label: 'Retumbe estructural / pecho', intensity: 0.78 };
  if (freqHz <= 140) return { label: 'Pegada grave de bombo', intensity: 0.55 };
  if (freqHz <= 300) return { label: 'Cuerpo / calor de graves altos', intensity: 0.3 };
  return { label: 'Rango vocal y armónicos', intensity: 0.1 };
}

export function validatePresetPayload(raw: unknown): raw is SavedLabPreset {
  if (!raw || typeof raw !== 'object') return false;
  const candidate = raw as Record<string, unknown>;
  return (
    typeof candidate.name === 'string' &&
    candidate.name.trim().length > 0 &&
    typeof candidate.wooferEffectId === 'string' &&
    typeof candidate.wooferFreqHz === 'number' &&
    Number.isFinite(candidate.wooferFreqHz) &&
    candidate.bass !== null &&
    typeof candidate.bass === 'object' &&
    candidate.vocal !== null &&
    typeof candidate.vocal === 'object'
  );
}
