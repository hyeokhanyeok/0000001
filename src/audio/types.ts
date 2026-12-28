export type AppTab = 'woofer' | 'surround' | 'drums' | 'voices' | 'eq' | 'guide';

export type RoutingMode = 'parallel_protected' | 'crossover_clean' | 'classic_ducking';

export type WooferCategory = 'subwoofer' | 'super_woofer' | 'super_woofer_loud';

export type OscillatorWave = 'sine' | 'triangle' | 'sawtooth' | 'square';

export type TremorWave = 'sine' | 'square' | 'sawtooth' | 'seismic';

export type CabinetType = 'sealed' | 'bass_reflex' | 'bandpass' | 'horn' | 'open_baffle' | 'stadium';

export type RoomType = 'car' | 'bedroom' | 'studio' | 'hall' | 'cathedral' | 'garage';

export type SourceMode = 'idle' | 'demo' | 'file';

export interface WooferEffectPreset {
  id: string;
  name: string;
  category: WooferCategory;
  freqHz: number;
  secondaryFreqHz?: number;
  harmonicRatio: number; // 0..1 psychoacoustic bass harmonic blend
  drive: number; // 0..1 saturation
  decaySec: number;
  q: number;
  pulseRateHz: number; // 0 = continuous
  lowpassHz: number;
  gainDb: number;
  waveform: OscillatorWave;
  surfaceTag: string;
  description: string;
}

export interface SurfaceResonanceItem {
  id: string;
  surface: string;
  freqRange: string;
  primaryHz: number;
  harmonicHz: number;
  bestEffectId: string;
  effectName: string;
  physicalExplanation: string;
}

export interface ToneGeneratorParams {
  enabled: boolean;
  freqHz: number;
  waveform: OscillatorWave;
  gainDb: number;
  harmonics2: number; // 0..1
  harmonics3: number; // 0..1
  harmonics4: number; // 0..1
  lfoRateHz: number;
  lfoDepth: number; // 0..1
  stereoDetuneHz: number; // binaural / beating offset
}

export interface BassBusParams {
  subLowDb: number; // 20-60 Hz
  lowPunchDb: number; // 60-120 Hz
  upperBassDb: number; // 120-250 Hz
  crossoverHz: number; // 60-220 Hz split separating bass from vocals
  harmonics: number; // 0..1 exciter so small speakers hear sub-bass loudly
  wooferDrive: number; // 0..1 warm saturation
  subCompressorDb: number; // 0..18 dB sub-only leveling
  makeupBoostDb: number; // 0..12 dB independent woofer output level
  antiDucking: boolean;
  routingMode: RoutingMode;
}

export interface TremorParams {
  enabled: boolean;
  rateHz: number; // 0.5..30 Hz
  depth: number; // 0..1
  waveform: TremorWave;
  phaseSpreadDeg: number; // 0..180 deg stereo wave feel
  rumbleLevel: number; // 0..1 structural brown/pink filtered noise
  rumbleFreqHz: number; // 18..90 Hz
}

export interface CabinetParams {
  enabled: boolean;
  type: CabinetType;
  tuningHz: number; // port tuning frequency 24..110 Hz
  resonanceQ: number; // 0.7..12
  damping: number; // 0..1
  woodColor: number; // 0..1 box warmth resonance
  airPressure: number; // 0..1 dynamic port boost
}

export interface SurroundParams {
  width: number; // 0..200% M/S width
  azimuthDeg: number; // -180..180
  elevationDeg: number; // -45..90
  distance: number; // 0.1..1
  orbitEnabled: boolean;
  orbitRateHz: number; // 0.05..2 Hz
  haasDelayMs: number; // 0..35 ms
  roomType: RoomType;
  reverbMix: number; // 0..1
  crossfeed: number; // 0..1
  airBrightnessDb: number; // -6..12 dB
  balance: number; // -1..1
}

export interface DrumParams {
  id: string;
  index: number;
  name: string;
  shortName: string;
  keyBind: string;
  group: 'bombo' | 'taiko' | 'tom' | 'caja' | 'percusion';
  enabled: boolean;
  basePitchHz: number;
  pitchEnvHz: number;
  pitch: number; // 0.5..2 multiplier
  gainDb: number; // -12..+12 dB applied directly to song band
  q: number; // 0.5..8 filter resonance width
  decay: number; // kept for harmonic feel label
  attack: number; // 0..1 punch presence
  subWeight: number; // 0..1 sub layer
  drive: number; // 0..1 saturation
  pan: number; // -1..1
  volume: number; // 0..1.4
  toneHz: number; // filter cutoff
}

export interface CymbalParams {
  id: string;
  index: number;
  name: string;
  shortName: string;
  keyBind: string;
  group: 'hihat' | 'crash' | 'ride' | 'efecto';
  enabled: boolean;
  baseFreqHz: number;
  pitch: number; // 0.5..2 multiplier
  gainDb: number; // -12..+12 dB applied directly to song band
  q: number; // 0.5..8 filter resonance width
  brightness: number; // 0..1 filter openness
  decay: number;
  attack: number; // 0..1 crispness
  pan: number; // -1..1
  volume: number; // 0..1.2
}

export type VocalControlId =
  | 'hpfHz'
  | 'bodyLowDb'
  | 'warmthDb'
  | 'nasalBoxDb'
  | 'clarityDb'
  | 'presenceDb'
  | 'biteDb'
  | 'deEsserDb'
  | 'airDb'
  | 'pitchSemi'
  | 'detuneCents'
  | 'formantShift'
  | 'parallelBoost'
  | 'compThresholdDb'
  | 'compRatio'
  | 'compAttackMs'
  | 'compReleaseMs'
  | 'midSideFocus'
  | 'tubeWarmth'
  | 'vocalExciter'
  | 'chorusDepth'
  | 'microDelayMs'
  | 'reverbWet'
  | 'masterVocalDb';

export type VocalParams = Record<VocalControlId, number>;

export interface VocalControlMeta {
  id: VocalControlId;
  number: number;
  label: string;
  group: 'rango' | 'tonos' | 'dinamica' | 'efectos';
  min: number;
  max: number;
  step: number;
  defaultValue: number;
  unit: string;
  hint: string;
}

export interface SequencerPattern {
  id: string;
  name: string;
  bpm: number;
  drums: Record<string, boolean[]>; // 16 steps
  cymbals: Record<string, boolean[]>; // 16 steps
}

export interface MasterCompressorParams {
  enabled: boolean;
  thresholdDb: number; // -48..0 dB
  ratio: number; // 1..20 (:1)
  kneeDb: number; // 0..40 dB
  attackMs: number; // 0.5..200 ms
  releaseMs: number; // 10..1000 ms
  makeupGainDb: number; // -12..24 dB
  mix: number; // 0..100% wet (parallel compression)
}

export interface Eq32Band {
  index: number; // 1..32
  freqHz: number;
  label: string;
  gainDb: number; // -15..+15 dB
  q: number; // 0.5..12
  enabled: boolean;
}

export interface EngineBandsTelemetry {
  subDb: number;
  vocalDb: number;
  airDb: number;
  masterDb: number;
  duckingLossDb: number; // negative when classic ducking suppresses vocals
  compReductionDb: number; // negative gain reduction from master compressor
  peakClipRisk: boolean;
}

export interface SavedLabPreset {
  name: string;
  createdAt: string;
  masterVol?: number;
  bypassed?: boolean;
  wooferActive?: boolean;
  wooferEffectId: string;
  wooferFreqHz: number;
  wooferGainDb: number;
  wooferHarmonics: number;
  wooferDrive: number;
  wooferPulseHz: number;
  toneGen?: ToneGeneratorParams;
  bass: BassBusParams;
  tremor: TremorParams;
  cabinet: CabinetParams;
  surround: SurroundParams;
  vocal: VocalParams;
  drums?: DrumParams[];
  cymbals?: CymbalParams[];
  masterComp?: MasterCompressorParams;
  eq32Enabled?: boolean;
  eq32Bands?: Eq32Band[];
}

export interface FullDspSettings {
  activeTab: AppTab;
  masterVol: number;
  bypassed: boolean;
  repeatMode: 'all' | 'one';
  woofer: {
    selectedEffectId: string;
    active: boolean;
    freqHz: number;
    gainDb: number;
    harmonics: number;
    drive: number;
    pulseHz: number;
  };
  toneGen: ToneGeneratorParams;
  bass: BassBusParams;
  tremor: TremorParams;
  cabinet: CabinetParams;
  surround: SurroundParams;
  vocal: VocalParams;
  drums: DrumParams[];
  cymbals: CymbalParams[];
  masterComp: MasterCompressorParams;
  eq32Enabled: boolean;
  eq32Bands: Eq32Band[];
}

export interface VibraLabSettingsBundle {
  format: 'vibralab-settings';
  version: 2;
  name: string;
  exportedAt: string;
  settings: FullDspSettings;
  presets?: SavedLabPreset[];
}

