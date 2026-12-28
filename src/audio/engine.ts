import {
  buildSaturationCurve,
  clamp,
  computeAntiDuckingCompensation,
  dbToGain,
  gainToDb,
} from './dspMath';
import { DEFAULT_CYMBALS, DEFAULT_DRUMS, DEFAULT_EQ_32_BANDS, ROOM_TYPES, WOOFER_EFFECT_PRESETS } from './presets';
import type {
  BassBusParams,
  CabinetParams,
  CymbalParams,
  DrumParams,
  EngineBandsTelemetry,
  Eq32Band,
  FullDspSettings,
  MasterCompressorParams,
  RoomType,
  SurroundParams,
  ToneGeneratorParams,
  TremorParams,
  VocalParams,
  WooferEffectPreset,
} from './types';

function createRoomImpulseBuffer(ctx: AudioContext, roomType: RoomType): AudioBuffer {
  const meta = ROOM_TYPES.find((r) => r.id === roomType) ?? ROOM_TYPES[2];
  // Cap convolution impulse duration to keep real-time audio silky smooth on mobile & laptops
  const duration = Math.min(meta.decaySec, 1.85);
  const sampleRate = ctx.sampleRate;
  const length = Math.max(1024, Math.floor(sampleRate * duration));
  const impulse = ctx.createBuffer(2, length, sampleRate);
  const decayFactor = roomType === 'car' ? 5.5 : roomType === 'cathedral' ? 2.4 : 3.2;

  for (let ch = 0; ch < 2; ch++) {
    const channelData = impulse.getChannelData(ch);
    for (let i = 0; i < length; i++) {
      const t = i / length;
      const env = Math.pow(1 - t, decayFactor);
      const earlyReflect = i < sampleRate * 0.025 && i % 240 === 0 ? 0.55 : 1;
      channelData[i] = (Math.random() * 2 - 1) * env * earlyReflect;
    }
  }
  return impulse;
}

/**
 * Song-Only Parallel Multi-Band Mastering Engine
 * Every single effect (18 Woofer/Super-Woofer/Loud modes, Resonance Tuner, Bass,
 * Tremor, Cabinet, Surround 3D, 16 Drum Shapers, 12 Cymbal Shapers, and 24 Vocal Controls)
 * applies EXCLUSIVELY to the playing song (uploaded audio file or built-in demo song).
 * Zero standalone oscillators or drum machines play without music.
 */
export class AcousticEngine {
  private ctx: AudioContext | null = null;
  private isStarted = false;

  // Master & A/B Bypass
  private sourceBus: GainNode | null = null;
  private musicFadeGain: GainNode | null = null;
  private wetBus: GainNode | null = null;
  private dryBypassGain: GainNode | null = null;
  private wetBypassGain: GainNode | null = null;
  private masterGain: GainNode | null = null;
  private masterLimiter: DynamicsCompressorNode | null = null;
  private masterAnalyser: AnalyserNode | null = null;
  private subAnalyser: AnalyserNode | null = null;
  private vocalAnalyser: AnalyserNode | null = null;
  private airAnalyser: AnalyserNode | null = null;

  private masterWaveData = new Float32Array(512);
  private masterFreqData = new Uint8Array(512);
  private subWaveData = new Float32Array(256);
  private vocalWaveData = new Float32Array(256);
  private airWaveData = new Float32Array(256);
  private currentRoomType: RoomType = 'studio';
  private roomImpulseCache: Map<RoomType, AudioBuffer> = new Map();
  private surroundReverbConnected = false;
  private vocalReverbConnected = false;
  private eq32Connected = false;
  private lastVocalMasterDb = 0;

  // Streaming music element & pre-rendered looping demo buffer (ZERO decodeAudioData RAM spikes, ZERO setInterval throttling!)
  private musicAudioEl: HTMLAudioElement | null = null;
  private musicMediaSource: MediaElementAudioSourceNode | null = null;
  private musicObjectUrl: string | null = null;
  private currentTrackName = '';
  private currentTrackDuration = 0;
  private musicPlaying = false;
  private demoBuffer: AudioBuffer | null = null;
  private demoSourceNode: AudioBufferSourceNode | null = null;
  private demoPlaying = false;

  // Callbacks for UI sync without polling entire App
  private onTrackEndedCb: (() => void) | null = null;
  private onDurationCb: ((duration: number) => void) | null = null;
  private onPlayingChangeCb: ((playing: boolean) => void) | null = null;

  // WaveShaper curve caches (prevents crackling/clicks during slider drags)
  private lastWooferCurveDrive = -1;
  private lastVocalCurveDrive = -1;

  // Parallel Split Bands (ALL fed strictly from sourceBus!)
  // 1. Sub / Bass / Woofer / Super-Woofer-Loud Bus
  private subSplitLP: BiquadFilterNode | null = null;
  private subLowShelf: BiquadFilterNode | null = null;
  private lowPunchFilter: BiquadFilterNode | null = null;
  private upperBassFilter: BiquadFilterNode | null = null;
  private wooferTargetFilter: BiquadFilterNode | null = null;
  private wooferHarmonicFilter: BiquadFilterNode | null = null;
  private wooferShaper: WaveShaperNode | null = null;
  private wooferPulseGain: GainNode | null = null;
  private wooferPulseLFO: OscillatorNode | null = null;
  private wooferPulseDepth: GainNode | null = null;
  private wooferDriveGain: GainNode | null = null;
  private subComp: DynamicsCompressorNode | null = null;
  private subBusGain: GainNode | null = null;

  // Resonance Tuner (targets exact Hz inside the song!)
  private resPrimaryEQ: BiquadFilterNode | null = null;
  private resH2EQ: BiquadFilterNode | null = null;
  private resH3EQ: BiquadFilterNode | null = null;
  private resH4EQ: BiquadFilterNode | null = null;
  private resLFO: OscillatorNode | null = null;
  private resLFODepth: GainNode | null = null;

  // 16 Drum Band Shapers (wired on low/mid percussive path of the song!)
  private drumFilters: Map<string, BiquadFilterNode> = new Map();

  // 12 Cymbal Band Shapers (wired on high/air path of the song!)
  private cymbalFilters: Map<string, BiquadFilterNode> = new Map();

  // Cabinet / Caja resonator
  private cabPeakFilter: BiquadFilterNode | null = null;
  private cabWoodFilter: BiquadFilterNode | null = null;
  private cabOutGain: GainNode | null = null;

  // 2. Vocal / Midrange 24-Control Bus
  private vocalHPF: BiquadFilterNode | null = null;
  private vocalBody: BiquadFilterNode | null = null;
  private vocalWarmth: BiquadFilterNode | null = null;
  private vocalNasal: BiquadFilterNode | null = null;
  private vocalClarity: BiquadFilterNode | null = null;
  private vocalPresence: BiquadFilterNode | null = null;
  private vocalBite: BiquadFilterNode | null = null;
  private vocalDeEsser: BiquadFilterNode | null = null;
  private vocalAir: BiquadFilterNode | null = null;
  private vocalShaper: WaveShaperNode | null = null;
  private vocalExciterHP: BiquadFilterNode | null = null;
  private vocalExciterGain: GainNode | null = null;
  private vocalParallelGain: GainNode | null = null;
  private vocalComp: DynamicsCompressorNode | null = null;
  private vocalDelay: DelayNode | null = null;
  private vocalDelayGain: GainNode | null = null;
  private vocalChorusLFO: OscillatorNode | null = null;
  private vocalChorusDelay: DelayNode | null = null;
  private vocalChorusDepth: GainNode | null = null;
  private vocalChorusGain: GainNode | null = null;
  private vocalReverb: ConvolverNode | null = null;
  private vocalReverbGain: GainNode | null = null;
  private vocalOutGain: GainNode | null = null;

  // 3. High / Air Bus
  private airSplitHP: BiquadFilterNode | null = null;
  private airShelf: BiquadFilterNode | null = null;
  private airOutGain: GainNode | null = null;

  // Surround 3D Stage
  private surroundInput: GainNode | null = null;
  private surroundAirShelf: BiquadFilterNode | null = null;
  private surroundPanner: StereoPannerNode | null = null;
  private surroundHaasDelay: DelayNode | null = null;
  private surroundReverb: ConvolverNode | null = null;
  private surroundReverbWet: GainNode | null = null;
  private surroundOrbitLFO: OscillatorNode | null = null;
  private surroundOrbitGain: GainNode | null = null;
  private surroundSplitter: ChannelSplitterNode | null = null;
  private surroundMerger: ChannelMergerNode | null = null;

  // Tremor Modulation (strictly modulates the song's low-end output — NO standalone rumble noise!)
  private tremorGain: GainNode | null = null;
  private tremorLFO: OscillatorNode | null = null;
  private tremorLFODepth: GainNode | null = null;

  // 32-Band ISO Master EQ & Parallel Master Compressor (shapes EVERYTHING on wetBus!)
  private eq32Filters: BiquadFilterNode[] = [];
  private eq32OutBus: GainNode | null = null;
  private masterCompDryGain: GainNode | null = null;
  private masterCompWetGain: GainNode | null = null;
  private masterCompNode: DynamicsCompressorNode | null = null;
  private masterCompMakeup: GainNode | null = null;
  private masterCompOutBus: GainNode | null = null;

  // Cached state
  private masterVolume = 0.82;
  private bypassed = false;
  private lastBassParams: BassBusParams | null = null;
  private lastVocalParams: VocalParams | null = null;
  private lastSurroundParams: SurroundParams | null = null;
  private lastCabinetParams: CabinetParams | null = null;
  private lastTremorParams: TremorParams | null = null;
  private lastToneParams: ToneGeneratorParams | null = null;
  private lastDrums: DrumParams[] = DEFAULT_DRUMS;
  private lastCymbals: CymbalParams[] = DEFAULT_CYMBALS;
  private lastEq32Enabled = false;
  private lastEq32Bands: Eq32Band[] = DEFAULT_EQ_32_BANDS;
  private lastMasterComp: MasterCompressorParams | null = null;
  private lastWooferConfig: {
    active: boolean;
    preset: WooferEffectPreset;
    freqHz: number;
    gainDb: number;
    harmonics: number;
    drive: number;
    pulseHz: number;
  } | null = null;

  public setCallbacks(cbs: {
    onTrackEnded?: () => void;
    onDuration?: (duration: number) => void;
    onPlayingChange?: (playing: boolean) => void;
  }): void {
    this.onTrackEndedCb = cbs.onTrackEnded ?? null;
    this.onDurationCb = cbs.onDuration ?? null;
    this.onPlayingChangeCb = cbs.onPlayingChange ?? null;
  }

  public async ensureStarted(): Promise<AudioContext> {
    if (!this.ctx) {
      const AudioCtx =
        window.AudioContext ||
        (window as unknown as { webkitAudioContext: typeof AudioContext }).webkitAudioContext;
      // 'playback' uses larger hardware buffering so audio stays smooth during file loads & background tabs
      this.ctx = new AudioCtx({ latencyHint: 'playback' });
      this.buildGraph(this.ctx);
    }
    if (this.ctx.state === 'suspended') {
      try {
        await this.ctx.resume();
      } catch {
        // Ignore resume failure before user gesture
      }
    }
    this.isStarted = true;
    return this.ctx;
  }

  public resumeIfNeeded(): void {
    if (this.ctx && this.ctx.state === 'suspended') {
      void this.ctx.resume().catch(() => {
        // ignore if blocked
      });
    }
  }

  public getIsStarted(): boolean {
    return this.isStarted && this.ctx?.state === 'running';
  }

  private ensureAudioElement(ctx?: AudioContext): HTMLAudioElement {
    if (!this.musicAudioEl) {
      const el = document.createElement('audio');
      el.preload = 'auto';
      el.crossOrigin = 'anonymous';
      el.setAttribute('playsinline', '');
      el.addEventListener('loadedmetadata', () => {
        const dur = Number.isFinite(el.duration) && el.duration > 0 ? el.duration : 0;
        this.currentTrackDuration = dur;
        this.onDurationCb?.(dur);
      });
      el.addEventListener('play', () => {
        this.musicPlaying = true;
        this.onPlayingChangeCb?.(true);
      });
      el.addEventListener('pause', () => {
        // Don't emit false pause when track ends and advances cleanly
        if (!el.ended) {
          this.musicPlaying = false;
          this.onPlayingChangeCb?.(false);
        }
      });
      el.addEventListener('ended', () => {
        if (this.onTrackEndedCb) {
          this.onTrackEndedCb();
        } else {
          this.musicPlaying = false;
          this.onPlayingChangeCb?.(false);
        }
      });
      this.musicAudioEl = el;
    }

    if (ctx && !this.musicMediaSource && this.musicFadeGain) {
      this.musicMediaSource = ctx.createMediaElementSource(this.musicAudioEl);
      this.musicMediaSource.connect(this.musicFadeGain);
    }

    return this.musicAudioEl;
  }

  private buildGraph(ctx: AudioContext): void {
    this.sourceBus = ctx.createGain();
    this.sourceBus.gain.value = 1;
    this.musicFadeGain = ctx.createGain();
    this.musicFadeGain.gain.value = 1;
    this.musicFadeGain.connect(this.sourceBus);
    this.wetBus = ctx.createGain();

    // A/B Dry/Wet Bypass crossfade (so users hear Original song vs Processed song cleanly!)
    this.dryBypassGain = ctx.createGain();
    this.dryBypassGain.gain.value = 0;
    this.wetBypassGain = ctx.createGain();
    this.wetBypassGain.gain.value = 1;

    this.masterLimiter = ctx.createDynamicsCompressor();
    this.masterLimiter.threshold.value = -1.0;
    this.masterLimiter.knee.value = 6;
    this.masterLimiter.ratio.value = 4;
    this.masterLimiter.attack.value = 0.005;
    this.masterLimiter.release.value = 0.12;

    this.masterGain = ctx.createGain();
    this.masterGain.gain.value = this.masterVolume;

    this.masterAnalyser = ctx.createAnalyser();
    this.masterAnalyser.fftSize = 1024;
    this.masterAnalyser.smoothingTimeConstant = 0.78;
    this.masterFreqData = new Uint8Array(this.masterAnalyser.frequencyBinCount);
    this.masterWaveData = new Float32Array(this.masterAnalyser.fftSize);

    // Dry path goes straight to master output (bypasses all effects!)
    this.sourceBus.connect(this.dryBypassGain);
    this.dryBypassGain.connect(this.masterGain);

    // Wet path: wetBus -> (optional 32-Band ISO EQ, bypassed cleanly when OFF!) -> eq32OutBus -> Parallel Master Compressor -> masterLimiter -> master output
    this.eq32OutBus = ctx.createGain();
    this.eq32OutBus.gain.value = 1;
    this.eq32Filters = [];
    let prevEqNode: AudioNode | null = null;
    for (const band of this.lastEq32Bands) {
      const f = ctx.createBiquadFilter();
      f.type = 'peaking';
      f.frequency.value = clamp(band.freqHz, 16, 20000);
      f.Q.value = clamp(band.q, 0.5, 12);
      f.gain.value = 0;
      if (prevEqNode) {
        prevEqNode.connect(f);
      }
      prevEqNode = f;
      this.eq32Filters.push(f);
    }
    if (prevEqNode) {
      prevEqNode.connect(this.eq32OutBus);
    }
    // Start bypassed directly (zero CPU for all 32 biquads until user enables EQ!)
    this.wetBus.connect(this.eq32OutBus);
    this.eq32Connected = false;

    this.masterCompDryGain = ctx.createGain();
    this.masterCompDryGain.gain.value = 1;
    this.masterCompWetGain = ctx.createGain();
    this.masterCompWetGain.gain.value = 0;

    this.masterCompNode = ctx.createDynamicsCompressor();
    this.masterCompNode.threshold.value = 0;
    this.masterCompNode.ratio.value = 1;
    this.masterCompNode.knee.value = 0;
    this.masterCompNode.attack.value = 0.01;
    this.masterCompNode.release.value = 0.1;

    this.masterCompMakeup = ctx.createGain();
    this.masterCompMakeup.gain.value = 1;

    this.masterCompOutBus = ctx.createGain();
    this.masterCompOutBus.gain.value = 1;

    this.eq32OutBus.connect(this.masterCompDryGain);
    this.masterCompDryGain.connect(this.masterCompOutBus);

    this.eq32OutBus.connect(this.masterCompNode);
    this.masterCompNode.connect(this.masterCompMakeup);
    this.masterCompMakeup.connect(this.masterCompWetGain);
    this.masterCompWetGain.connect(this.masterCompOutBus);

    this.masterCompOutBus.connect(this.masterLimiter);
    this.masterLimiter.connect(this.wetBypassGain);
    this.wetBypassGain.connect(this.masterGain);

    this.masterGain.connect(this.masterAnalyser);
    this.masterAnalyser.connect(ctx.destination);

    // --- SURROUND 3D BUS ---
    this.surroundInput = ctx.createGain();
    this.surroundAirShelf = ctx.createBiquadFilter();
    this.surroundAirShelf.type = 'highshelf';
    this.surroundAirShelf.frequency.value = 6500;
    this.surroundAirShelf.gain.value = 0;

    this.surroundPanner = ctx.createStereoPanner();
    this.surroundPanner.pan.value = 0;

    this.surroundOrbitLFO = ctx.createOscillator();
    this.surroundOrbitLFO.frequency.value = 0.22;
    this.surroundOrbitGain = ctx.createGain();
    this.surroundOrbitGain.gain.value = 0;
    this.surroundOrbitLFO.connect(this.surroundOrbitGain);
    this.surroundOrbitGain.connect(this.surroundPanner.pan);
    this.surroundOrbitLFO.start();

    this.surroundSplitter = ctx.createChannelSplitter(2);
    this.surroundMerger = ctx.createChannelMerger(2);
    this.surroundHaasDelay = ctx.createDelay(0.08);
    this.surroundHaasDelay.delayTime.value = 0;

    this.surroundReverb = ctx.createConvolver();
    this.surroundReverb.buffer = this.getOrCreateImpulse(ctx, this.currentRoomType);
    this.surroundReverbWet = ctx.createGain();
    this.surroundReverbWet.gain.value = 0;

    this.surroundInput.connect(this.surroundAirShelf);
    this.surroundAirShelf.connect(this.surroundPanner);
    this.surroundPanner.connect(this.surroundSplitter);
    this.surroundSplitter.connect(this.surroundMerger, 0, 0);
    this.surroundSplitter.connect(this.surroundHaasDelay, 1);
    this.surroundHaasDelay.connect(this.surroundMerger, 0, 1);

    // ConvolverNode stays disconnected until reverbMix > 0 (massive CPU savings!)
    this.surroundReverb.connect(this.surroundReverbWet);
    this.surroundReverbWet.connect(this.wetBus);
    this.surroundReverbConnected = false;
    this.surroundMerger.connect(this.wetBus);

    // --- TREMOR MODULATION BUS (modulates song bass ONLY) ---
    this.tremorGain = ctx.createGain();
    this.tremorGain.gain.value = 1.0;
    this.tremorLFO = ctx.createOscillator();
    this.tremorLFO.frequency.value = 6.5;
    this.tremorLFODepth = ctx.createGain();
    this.tremorLFODepth.gain.value = 0;
    this.tremorLFO.connect(this.tremorLFODepth);
    this.tremorLFODepth.connect(this.tremorGain.gain);
    this.tremorLFO.start();

    // --- CABINET / CAJA RESONATOR (strictly shapes song bass) ---
    this.cabPeakFilter = ctx.createBiquadFilter();
    this.cabPeakFilter.type = 'peaking';
    this.cabPeakFilter.frequency.value = 38;
    this.cabPeakFilter.Q.value = 2.4;
    this.cabPeakFilter.gain.value = 0;

    this.cabWoodFilter = ctx.createBiquadFilter();
    this.cabWoodFilter.type = 'peaking';
    this.cabWoodFilter.frequency.value = 145;
    this.cabWoodFilter.Q.value = 1.4;
    this.cabWoodFilter.gain.value = 0;

    this.cabOutGain = ctx.createGain();
    this.cabOutGain.gain.value = 1.0;

    this.cabPeakFilter.connect(this.cabWoodFilter);
    this.cabWoodFilter.connect(this.cabOutGain);
    this.cabOutGain.connect(this.tremorGain);
    this.tremorGain.connect(this.surroundInput);

    // --- 1. SUB / BASS / WOOFER / SUPER-WOOFER-LOUD PARALLEL SONG BUS ---
    this.subSplitLP = ctx.createBiquadFilter();
    this.subSplitLP.type = 'lowpass';
    this.subSplitLP.frequency.value = 135;
    this.subSplitLP.Q.value = 0.707;

    this.subLowShelf = ctx.createBiquadFilter();
    this.subLowShelf.type = 'lowshelf';
    this.subLowShelf.frequency.value = 54;
    this.subLowShelf.gain.value = 0;

    this.lowPunchFilter = ctx.createBiquadFilter();
    this.lowPunchFilter.type = 'peaking';
    this.lowPunchFilter.frequency.value = 88;
    this.lowPunchFilter.Q.value = 1.2;
    this.lowPunchFilter.gain.value = 0;

    this.upperBassFilter = ctx.createBiquadFilter();
    this.upperBassFilter.type = 'peaking';
    this.upperBassFilter.frequency.value = 165;
    this.upperBassFilter.Q.value = 1.1;
    this.upperBassFilter.gain.value = 0;

    // Woofer / Super-Woofer / Super-Woofer Loud resonant processor on the SONG
    this.wooferTargetFilter = ctx.createBiquadFilter();
    this.wooferTargetFilter.type = 'peaking';
    this.wooferTargetFilter.frequency.value = 34;
    this.wooferTargetFilter.Q.value = 2.2;
    this.wooferTargetFilter.gain.value = 0;

    this.wooferHarmonicFilter = ctx.createBiquadFilter();
    this.wooferHarmonicFilter.type = 'peaking';
    this.wooferHarmonicFilter.frequency.value = 68;
    this.wooferHarmonicFilter.Q.value = 1.5;
    this.wooferHarmonicFilter.gain.value = 0;

    this.wooferShaper = ctx.createWaveShaper();
    this.wooferShaper.curve = buildSaturationCurve(0) as Float32Array<ArrayBuffer>;
    this.wooferShaper.oversample = 'none';

    this.wooferPulseGain = ctx.createGain();
    this.wooferPulseGain.gain.value = 1.0;
    this.wooferPulseLFO = ctx.createOscillator();
    this.wooferPulseLFO.frequency.value = 1.4;
    this.wooferPulseDepth = ctx.createGain();
    this.wooferPulseDepth.gain.value = 0;
    this.wooferPulseLFO.connect(this.wooferPulseDepth);
    this.wooferPulseDepth.connect(this.wooferPulseGain.gain);
    this.wooferPulseLFO.start();

    this.wooferDriveGain = ctx.createGain();
    this.wooferDriveGain.gain.value = 1.0;

    // Resonance Tuner EQ (tracks vidrios/pisos frequencies directly inside the song!)
    this.resPrimaryEQ = ctx.createBiquadFilter();
    this.resPrimaryEQ.type = 'peaking';
    this.resPrimaryEQ.frequency.value = 36;
    this.resPrimaryEQ.Q.value = 2.8;
    this.resPrimaryEQ.gain.value = 0;

    this.resH2EQ = ctx.createBiquadFilter();
    this.resH2EQ.type = 'peaking';
    this.resH2EQ.frequency.value = 72;
    this.resH2EQ.Q.value = 2.2;
    this.resH2EQ.gain.value = 0;

    this.resH3EQ = ctx.createBiquadFilter();
    this.resH3EQ.type = 'peaking';
    this.resH3EQ.frequency.value = 108;
    this.resH3EQ.Q.value = 2.2;
    this.resH3EQ.gain.value = 0;

    this.resH4EQ = ctx.createBiquadFilter();
    this.resH4EQ.type = 'peaking';
    this.resH4EQ.frequency.value = 144;
    this.resH4EQ.Q.value = 2.2;
    this.resH4EQ.gain.value = 0;

    this.resLFO = ctx.createOscillator();
    this.resLFO.frequency.value = 0;
    this.resLFODepth = ctx.createGain();
    this.resLFODepth.gain.value = 0;
    this.resLFO.connect(this.resLFODepth);
    this.resLFODepth.connect(this.resPrimaryEQ.frequency);
    this.resLFO.start();

    this.subComp = ctx.createDynamicsCompressor();
    this.subComp.threshold.value = 0;
    this.subComp.ratio.value = 1;
    this.subComp.attack.value = 0.012;
    this.subComp.release.value = 0.14;

    this.subBusGain = ctx.createGain();
    this.subBusGain.gain.value = 1.0;

    this.subAnalyser = ctx.createAnalyser();
    this.subAnalyser.fftSize = 256;
    this.subWaveData = new Float32Array(this.subAnalyser.fftSize);

    // Wire 16 real Drum Band EQ Shapers in series on the song's low/mid percussive path!
    let prevDrumNode: AudioNode = this.sourceBus;
    this.drumFilters.clear();
    for (const d of this.lastDrums) {
      const f = ctx.createBiquadFilter();
      f.type = 'peaking';
      f.frequency.value = clamp(d.basePitchHz * d.pitch, 24, 600);
      f.Q.value = clamp(d.q, 0.5, 8);
      f.gain.value = d.enabled ? d.gainDb : 0;
      prevDrumNode.connect(f);
      prevDrumNode = f;
      this.drumFilters.set(d.id, f);
    }

    // Wire Low/Bass/Woofer chain strictly from drum-shaped song bus
    prevDrumNode.connect(this.subSplitLP);
    this.subSplitLP.connect(this.subLowShelf);
    this.subLowShelf.connect(this.lowPunchFilter);
    this.lowPunchFilter.connect(this.upperBassFilter);
    this.upperBassFilter.connect(this.wooferTargetFilter);
    this.wooferTargetFilter.connect(this.wooferHarmonicFilter);
    this.wooferHarmonicFilter.connect(this.resPrimaryEQ);
    this.resPrimaryEQ.connect(this.resH2EQ);
    this.resH2EQ.connect(this.resH3EQ);
    this.resH3EQ.connect(this.resH4EQ);
    this.resH4EQ.connect(this.wooferShaper);
    this.wooferShaper.connect(this.wooferDriveGain);
    this.wooferDriveGain.connect(this.wooferPulseGain);
    this.wooferPulseGain.connect(this.subComp);
    this.subComp.connect(this.subBusGain);
    this.subBusGain.connect(this.subAnalyser);
    this.subAnalyser.connect(this.cabPeakFilter);

    // --- 2. VOCAL / MIDRANGE 24-CONTROL BUS (processes song's vocals in parallel!) ---
    this.vocalHPF = ctx.createBiquadFilter();
    this.vocalHPF.type = 'highpass';
    this.vocalHPF.frequency.value = 20;
    this.vocalHPF.Q.value = 0.707;

    this.vocalBody = ctx.createBiquadFilter();
    this.vocalBody.type = 'peaking';
    this.vocalBody.frequency.value = 185;
    this.vocalBody.Q.value = 1.1;

    this.vocalWarmth = ctx.createBiquadFilter();
    this.vocalWarmth.type = 'peaking';
    this.vocalWarmth.frequency.value = 360;
    this.vocalWarmth.Q.value = 1.2;

    this.vocalNasal = ctx.createBiquadFilter();
    this.vocalNasal.type = 'peaking';
    this.vocalNasal.frequency.value = 780;
    this.vocalNasal.Q.value = 1.6;

    this.vocalClarity = ctx.createBiquadFilter();
    this.vocalClarity.type = 'peaking';
    this.vocalClarity.frequency.value = 1750;
    this.vocalClarity.Q.value = 1.3;

    this.vocalPresence = ctx.createBiquadFilter();
    this.vocalPresence.type = 'peaking';
    this.vocalPresence.frequency.value = 3400;
    this.vocalPresence.Q.value = 1.4;

    this.vocalBite = ctx.createBiquadFilter();
    this.vocalBite.type = 'peaking';
    this.vocalBite.frequency.value = 5400;
    this.vocalBite.Q.value = 1.8;

    this.vocalDeEsser = ctx.createBiquadFilter();
    this.vocalDeEsser.type = 'peaking';
    this.vocalDeEsser.frequency.value = 7400;
    this.vocalDeEsser.Q.value = 3.0;

    this.vocalAir = ctx.createBiquadFilter();
    this.vocalAir.type = 'highshelf';
    this.vocalAir.frequency.value = 10500;

    this.vocalShaper = ctx.createWaveShaper();
    this.vocalShaper.curve = buildSaturationCurve(0) as Float32Array<ArrayBuffer>;

    this.vocalExciterHP = ctx.createBiquadFilter();
    this.vocalExciterHP.type = 'highpass';
    this.vocalExciterHP.frequency.value = 3800;
    this.vocalExciterGain = ctx.createGain();
    this.vocalExciterGain.gain.value = 0;

    this.vocalParallelGain = ctx.createGain();
    this.vocalParallelGain.gain.value = 0;

    this.vocalComp = ctx.createDynamicsCompressor();
    this.vocalComp.threshold.value = 0;
    this.vocalComp.ratio.value = 1;
    this.vocalComp.attack.value = 0.001;
    this.vocalComp.release.value = 0.03;

    this.vocalDelay = ctx.createDelay(0.25);
    this.vocalDelay.delayTime.value = 0.001;
    this.vocalDelayGain = ctx.createGain();
    this.vocalDelayGain.gain.value = 0;

    this.vocalChorusDelay = ctx.createDelay(0.05);
    this.vocalChorusDelay.delayTime.value = 0.014;
    this.vocalChorusLFO = ctx.createOscillator();
    this.vocalChorusLFO.frequency.value = 1.4;
    this.vocalChorusDepth = ctx.createGain();
    this.vocalChorusDepth.gain.value = 0;
    this.vocalChorusGain = ctx.createGain();
    this.vocalChorusGain.gain.value = 0;
    this.vocalChorusLFO.connect(this.vocalChorusDepth);
    this.vocalChorusDepth.connect(this.vocalChorusDelay.delayTime);
    this.vocalChorusLFO.start();

    this.vocalReverb = ctx.createConvolver();
    this.vocalReverb.buffer = this.getOrCreateImpulse(ctx, 'studio');
    this.vocalReverbGain = ctx.createGain();
    this.vocalReverbGain.gain.value = 0;

    this.vocalOutGain = ctx.createGain();
    this.vocalOutGain.gain.value = 1.0;

    this.vocalAnalyser = ctx.createAnalyser();
    this.vocalAnalyser.fftSize = 256;
    this.vocalWaveData = new Float32Array(this.vocalAnalyser.fftSize);

    // Wire vocal chain straight from drum-shaped song bus (parallel to sub!)
    prevDrumNode.connect(this.vocalHPF);
    this.vocalHPF.connect(this.vocalBody);
    this.vocalBody.connect(this.vocalWarmth);
    this.vocalWarmth.connect(this.vocalNasal);
    this.vocalNasal.connect(this.vocalClarity);
    this.vocalClarity.connect(this.vocalPresence);
    this.vocalPresence.connect(this.vocalBite);
    this.vocalBite.connect(this.vocalDeEsser);
    this.vocalDeEsser.connect(this.vocalAir);

    this.vocalAir.connect(this.vocalComp);
    this.vocalAir.connect(this.vocalParallelGain);
    this.vocalParallelGain.connect(this.vocalOutGain);

    this.vocalAir.connect(this.vocalShaper);
    this.vocalShaper.connect(this.vocalExciterHP);
    this.vocalExciterHP.connect(this.vocalExciterGain);
    this.vocalExciterGain.connect(this.vocalOutGain);

    this.vocalComp.connect(this.vocalOutGain);
    this.vocalComp.connect(this.vocalDelay);
    this.vocalDelay.connect(this.vocalDelayGain);
    this.vocalDelayGain.connect(this.vocalOutGain);

    this.vocalComp.connect(this.vocalChorusDelay);
    this.vocalChorusDelay.connect(this.vocalChorusGain);
    this.vocalChorusGain.connect(this.vocalOutGain);

    // Vocal ConvolverNode stays disconnected until reverbWet > 0 (massive CPU savings!)
    this.vocalReverb.connect(this.vocalReverbGain);
    this.vocalReverbGain.connect(this.vocalOutGain);
    this.vocalReverbConnected = false;

    this.vocalOutGain.connect(this.vocalAnalyser);
    this.vocalAnalyser.connect(this.surroundInput);

    // --- 3. HIGH / AIR / 12 CYMBAL SHAPERS BUS ---
    this.airSplitHP = ctx.createBiquadFilter();
    this.airSplitHP.type = 'highpass';
    this.airSplitHP.frequency.value = 3200;

    let prevCymNode: AudioNode = this.airSplitHP;
    this.cymbalFilters.clear();
    for (const c of this.lastCymbals) {
      const f = ctx.createBiquadFilter();
      f.type = 'peaking';
      f.frequency.value = clamp(c.baseFreqHz * c.pitch, 900, 14500);
      f.Q.value = clamp(c.q, 0.5, 8);
      f.gain.value = c.enabled ? c.gainDb : 0;
      prevCymNode.connect(f);
      prevCymNode = f;
      this.cymbalFilters.set(c.id, f);
    }

    this.airShelf = ctx.createBiquadFilter();
    this.airShelf.type = 'highshelf';
    this.airShelf.frequency.value = 8000;
    this.airShelf.gain.value = 0;
    this.airOutGain = ctx.createGain();
    this.airOutGain.gain.value = 1.0;

    this.airAnalyser = ctx.createAnalyser();
    this.airAnalyser.fftSize = 256;
    this.airWaveData = new Float32Array(this.airAnalyser.fftSize);

    this.sourceBus.connect(this.airSplitHP);
    prevCymNode.connect(this.airShelf);
    this.airShelf.connect(this.airOutGain);
    this.airOutGain.connect(this.airAnalyser);
    this.airAnalyser.connect(this.surroundInput);

    // Apply cached params
    if (this.lastBassParams) this.updateBassParams(this.lastBassParams);
    if (this.lastVocalParams) this.updateVocalParams(this.lastVocalParams);
    if (this.lastSurroundParams) this.updateSurroundParams(this.lastSurroundParams);
    if (this.lastCabinetParams) this.updateCabinetParams(this.lastCabinetParams);
    if (this.lastTremorParams) this.updateTremorParams(this.lastTremorParams);
    if (this.lastToneParams) this.updateToneResonator(this.lastToneParams);
    this.updateEq32Bands(this.lastEq32Enabled, this.lastEq32Bands);
    if (this.lastMasterComp) this.updateMasterCompressor(this.lastMasterComp);
    if (this.lastWooferConfig) {
      this.applyWooferProcessor(
        this.lastWooferConfig.active,
        this.lastWooferConfig.preset,
        this.lastWooferConfig
      );
    }
    this.setBypassed(this.bypassed);
  }

  private getOrCreateImpulse(ctx: AudioContext, roomType: RoomType): AudioBuffer {
    const cached = this.roomImpulseCache.get(roomType);
    if (cached && cached.sampleRate === ctx.sampleRate) return cached;
    const built = createRoomImpulseBuffer(ctx, roomType);
    this.roomImpulseCache.set(roomType, built);
    return built;
  }

  public updateEq32Bands(enabled: boolean, bands: Eq32Band[]): void {
    this.lastEq32Enabled = enabled;
    this.lastEq32Bands = bands;
    if (!this.ctx || !this.wetBus || !this.eq32OutBus || this.eq32Filters.length === 0) return;

    // Dynamically bypass all 32 biquads when EQ is OFF for zero idle CPU
    if (enabled && !this.eq32Connected) {
      try {
        this.wetBus.disconnect(this.eq32OutBus);
      } catch {
        // ignore
      }
      this.wetBus.connect(this.eq32Filters[0]);
      this.eq32Connected = true;
    } else if (!enabled && this.eq32Connected) {
      try {
        this.wetBus.disconnect(this.eq32Filters[0]);
      } catch {
        // ignore
      }
      this.wetBus.connect(this.eq32OutBus);
      this.eq32Connected = false;
    }

    if (!enabled) return;
    const now = this.ctx.currentTime;
    const count = Math.min(this.eq32Filters.length, bands.length);
    for (let i = 0; i < count; i++) {
      const f = this.eq32Filters[i];
      const b = bands[i];
      const nextFreq = clamp(b.freqHz, 16, 20000);
      const nextQ = clamp(b.q, 0.5, 12);
      const nextGain = b.enabled ? clamp(b.gainDb, -15, 15) : 0;
      if (Math.abs(f.frequency.value - nextFreq) > 0.25) {
        f.frequency.setTargetAtTime(nextFreq, now, 0.02);
      }
      if (Math.abs(f.Q.value - nextQ) > 0.02) {
        f.Q.setTargetAtTime(nextQ, now, 0.02);
      }
      if (Math.abs(f.gain.value - nextGain) > 0.05) {
        f.gain.setTargetAtTime(nextGain, now, 0.02);
      }
    }
  }

  public updateMasterCompressor(params: MasterCompressorParams): void {
    this.lastMasterComp = params;
    if (
      !this.ctx ||
      !this.masterCompNode ||
      !this.masterCompDryGain ||
      !this.masterCompWetGain ||
      !this.masterCompMakeup
    ) {
      return;
    }
    const now = this.ctx.currentTime;
    if (!params.enabled) {
      this.masterCompDryGain.gain.setTargetAtTime(1, now, 0.025);
      this.masterCompWetGain.gain.setTargetAtTime(0, now, 0.025);
      this.masterCompNode.threshold.setTargetAtTime(0, now, 0.025);
      this.masterCompNode.ratio.setTargetAtTime(1, now, 0.025);
      this.masterCompNode.knee.setTargetAtTime(0, now, 0.025);
      this.masterCompMakeup.gain.setTargetAtTime(1, now, 0.025);
      return;
    }
    const wet = clamp(params.mix / 100, 0, 1);
    this.masterCompNode.threshold.setTargetAtTime(clamp(params.thresholdDb, -48, 0), now, 0.025);
    this.masterCompNode.ratio.setTargetAtTime(clamp(params.ratio, 1, 20), now, 0.025);
    this.masterCompNode.knee.setTargetAtTime(clamp(params.kneeDb, 0, 40), now, 0.025);
    this.masterCompNode.attack.setTargetAtTime(clamp(params.attackMs / 1000, 0.0005, 0.5), now, 0.025);
    this.masterCompNode.release.setTargetAtTime(clamp(params.releaseMs / 1000, 0.01, 1.0), now, 0.025);
    this.masterCompMakeup.gain.setTargetAtTime(dbToGain(clamp(params.makeupGainDb, -12, 24)), now, 0.025);
    this.masterCompDryGain.gain.setTargetAtTime(1 - wet, now, 0.025);
    this.masterCompWetGain.gain.setTargetAtTime(wet, now, 0.025);
  }

  public setBypassed(bypass: boolean): void {
    this.bypassed = bypass;
    if (!this.ctx || !this.dryBypassGain || !this.wetBypassGain) return;
    const now = this.ctx.currentTime;
    this.dryBypassGain.gain.setTargetAtTime(bypass ? 1 : 0, now, 0.02);
    this.wetBypassGain.gain.setTargetAtTime(bypass ? 0 : 1, now, 0.02);
  }

  public setMasterVolume(norm: number): void {
    this.masterVolume = clamp(norm, 0, 1.4);
    if (this.masterGain && this.ctx) {
      this.masterGain.gain.setTargetAtTime(this.masterVolume, this.ctx.currentTime, 0.02);
    }
  }

  public updateBassParams(params: BassBusParams): void {
    this.lastBassParams = params;
    if (!this.ctx || !this.subSplitLP || !this.subLowShelf || !this.lowPunchFilter || !this.upperBassFilter || !this.subComp || !this.subBusGain || !this.masterLimiter) {
      return;
    }
    const now = this.ctx.currentTime;
    this.subSplitLP.frequency.setTargetAtTime(clamp(params.crossoverHz, 55, 240), now, 0.03);
    this.subLowShelf.gain.setTargetAtTime(params.subLowDb, now, 0.03);
    this.lowPunchFilter.gain.setTargetAtTime(params.lowPunchDb, now, 0.03);
    this.upperBassFilter.gain.setTargetAtTime(params.upperBassDb, now, 0.03);
    if (params.subCompressorDb <= 0) {
      this.subComp.threshold.setTargetAtTime(0, now, 0.04);
      this.subComp.ratio.setTargetAtTime(1, now, 0.04);
    } else {
      this.subComp.threshold.setTargetAtTime(-6 - params.subCompressorDb * 1.4, now, 0.04);
      this.subComp.ratio.setTargetAtTime(4, now, 0.04);
    }

    const comp = computeAntiDuckingCompensation({
      subBoostDb: params.subLowDb + params.makeupBoostDb,
      vocalMasterDb: this.lastVocalParams?.masterVocalDb ?? 0,
      routingMode: params.routingMode,
      antiDucking: params.antiDucking,
      harmonicRatio: params.harmonics,
    });

    this.subBusGain.gain.setTargetAtTime(comp.subGain * (1 + params.harmonics * 0.28), now, 0.03);
    this.masterLimiter.threshold.setTargetAtTime(
      params.routingMode === 'classic_ducking' ? -22 : comp.limiterCeilingDb,
      now,
      0.04
    );
    this.masterLimiter.ratio.setTargetAtTime(
      params.routingMode === 'classic_ducking' ? 16 : 4,
      now,
      0.04
    );

    if (this.vocalOutGain) {
      this.vocalOutGain.gain.setTargetAtTime(comp.vocalGain, now, 0.03);
    }
    if (this.airOutGain) {
      this.airOutGain.gain.setTargetAtTime(comp.airGain, now, 0.03);
    }
  }

  public applyWooferProcessor(
    active: boolean,
    preset: WooferEffectPreset,
    overrides: { freqHz: number; gainDb: number; harmonics: number; drive: number; pulseHz: number }
  ): void {
    this.lastWooferConfig = { active, preset, ...overrides };
    if (!this.ctx || !this.wooferTargetFilter || !this.wooferHarmonicFilter || !this.wooferShaper || !this.wooferPulseLFO || !this.wooferPulseDepth || !this.wooferDriveGain) {
      return;
    }
    const now = this.ctx.currentTime;
    if (!active) {
      this.wooferTargetFilter.gain.setTargetAtTime(0, now, 0.05);
      this.wooferHarmonicFilter.gain.setTargetAtTime(0, now, 0.05);
      this.wooferPulseDepth.gain.setTargetAtTime(0, now, 0.05);
      if (this.lastWooferCurveDrive !== 0) {
        this.lastWooferCurveDrive = 0;
        this.wooferShaper.curve = buildSaturationCurve(0) as Float32Array<ArrayBuffer>;
      }
      this.wooferDriveGain.gain.setTargetAtTime(1.0, now, 0.05);
      return;
    }

    const baseF = clamp(overrides.freqHz, 16, 140);
    this.wooferTargetFilter.frequency.setTargetAtTime(baseF, now, 0.04);
    this.wooferTargetFilter.Q.setTargetAtTime(clamp(preset.q, 0.7, 6), now, 0.04);
    this.wooferTargetFilter.gain.setTargetAtTime(clamp(overrides.gainDb, -6, 18), now, 0.04);

    this.wooferHarmonicFilter.frequency.setTargetAtTime(preset.secondaryFreqHz ?? baseF * 2, now, 0.04);
    this.wooferHarmonicFilter.gain.setTargetAtTime(clamp(overrides.harmonics * 11, 0, 14), now, 0.04);

    const nextWooferDrive = clamp(overrides.drive * 0.8 + overrides.harmonics * 0.35, 0, 1);
    if (Math.abs(nextWooferDrive - this.lastWooferCurveDrive) > 0.005) {
      this.lastWooferCurveDrive = nextWooferDrive;
      this.wooferShaper.curve = buildSaturationCurve(nextWooferDrive) as Float32Array<ArrayBuffer>;
    }
    this.wooferDriveGain.gain.setTargetAtTime(1 + Math.max(0, overrides.gainDb) * 0.06, now, 0.04);

    if (overrides.pulseHz > 0.05) {
      this.wooferPulseLFO.frequency.setTargetAtTime(clamp(overrides.pulseHz, 0.2, 14), now, 0.04);
      this.wooferPulseDepth.gain.setTargetAtTime(0.32, now, 0.04);
    } else {
      this.wooferPulseDepth.gain.setTargetAtTime(0, now, 0.04);
    }
  }

  public updateToneResonator(params: ToneGeneratorParams): void {
    this.lastToneParams = params;
    if (!this.ctx || !this.resPrimaryEQ || !this.resH2EQ || !this.resH3EQ || !this.resH4EQ || !this.resLFO || !this.resLFODepth) {
      return;
    }
    const now = this.ctx.currentTime;
    if (!params.enabled) {
      this.resPrimaryEQ.gain.setTargetAtTime(0, now, 0.04);
      this.resH2EQ.gain.setTargetAtTime(0, now, 0.04);
      this.resH3EQ.gain.setTargetAtTime(0, now, 0.04);
      this.resH4EQ.gain.setTargetAtTime(0, now, 0.04);
      this.resLFODepth.gain.setTargetAtTime(0, now, 0.04);
      return;
    }

    const f = clamp(params.freqHz, 16, 12000);
    const boost = clamp(params.gainDb, -12, 16);
    this.resPrimaryEQ.frequency.setTargetAtTime(f, now, 0.03);
    this.resPrimaryEQ.gain.setTargetAtTime(boost, now, 0.03);

    this.resH2EQ.frequency.setTargetAtTime(Math.min(16000, f * 2 + params.stereoDetuneHz), now, 0.03);
    this.resH2EQ.gain.setTargetAtTime(params.harmonics2 * boost * 0.75, now, 0.03);

    this.resH3EQ.frequency.setTargetAtTime(Math.min(16000, f * 3), now, 0.03);
    this.resH3EQ.gain.setTargetAtTime(params.harmonics3 * boost * 0.65, now, 0.03);

    this.resH4EQ.frequency.setTargetAtTime(Math.min(16000, f * 4), now, 0.03);
    this.resH4EQ.gain.setTargetAtTime(params.harmonics4 * boost * 0.55, now, 0.03);

    this.resLFO.frequency.setTargetAtTime(clamp(params.lfoRateHz, 0, 16), now, 0.03);
    this.resLFODepth.gain.setTargetAtTime(params.lfoRateHz > 0 ? f * 0.25 : 0, now, 0.03);
  }

  public updateDrumFilters(drums: DrumParams[]): void {
    this.lastDrums = drums;
    if (!this.ctx) return;
    const now = this.ctx.currentTime;
    for (const d of drums) {
      const f = this.drumFilters.get(d.id);
      if (!f) continue;
      const nextFreq = clamp(d.basePitchHz * d.pitch, 24, 600);
      const nextQ = clamp(d.q, 0.5, 8);
      const nextGain = d.enabled ? clamp(d.gainDb, -12, 12) : 0;
      if (Math.abs(f.frequency.value - nextFreq) > 0.25) f.frequency.setTargetAtTime(nextFreq, now, 0.03);
      if (Math.abs(f.Q.value - nextQ) > 0.02) f.Q.setTargetAtTime(nextQ, now, 0.03);
      if (Math.abs(f.gain.value - nextGain) > 0.05) f.gain.setTargetAtTime(nextGain, now, 0.03);
    }
  }

  public updateCymbalFilters(cymbals: CymbalParams[]): void {
    this.lastCymbals = cymbals;
    if (!this.ctx) return;
    const now = this.ctx.currentTime;
    for (const c of cymbals) {
      const f = this.cymbalFilters.get(c.id);
      if (!f) continue;
      const nextFreq = clamp(c.baseFreqHz * c.pitch, 900, 14500);
      const nextQ = clamp(c.q, 0.5, 8);
      const nextGain = c.enabled ? clamp(c.gainDb, -12, 12) : 0;
      if (Math.abs(f.frequency.value - nextFreq) > 0.5) f.frequency.setTargetAtTime(nextFreq, now, 0.03);
      if (Math.abs(f.Q.value - nextQ) > 0.02) f.Q.setTargetAtTime(nextQ, now, 0.03);
      if (Math.abs(f.gain.value - nextGain) > 0.05) f.gain.setTargetAtTime(nextGain, now, 0.03);
    }
  }

  public updateCabinetParams(params: CabinetParams): void {
    this.lastCabinetParams = params;
    if (!this.ctx || !this.cabPeakFilter || !this.cabWoodFilter || !this.cabOutGain) return;
    const now = this.ctx.currentTime;
    if (!params.enabled) {
      this.cabPeakFilter.gain.setTargetAtTime(0, now, 0.04);
      this.cabWoodFilter.gain.setTargetAtTime(0, now, 0.04);
      this.cabOutGain.gain.setTargetAtTime(1.0, now, 0.04);
      return;
    }

    const typeGainBoost =
      params.type === 'bandpass' ? 8.5 :
      params.type === 'stadium' ? 7.5 :
      params.type === 'bass_reflex' ? 6.0 :
      params.type === 'horn' ? 5.0 :
      params.type === 'open_baffle' ? 2.0 : 3.2;

    this.cabPeakFilter.frequency.setTargetAtTime(clamp(params.tuningHz, 22, 120), now, 0.04);
    this.cabPeakFilter.Q.setTargetAtTime(clamp(params.resonanceQ * (1.2 - params.damping * 0.55), 0.7, 12), now, 0.04);
    this.cabPeakFilter.gain.setTargetAtTime(typeGainBoost + params.airPressure * 4.5, now, 0.04);

    this.cabWoodFilter.frequency.setTargetAtTime(params.type === 'horn' ? 210 : 138, now, 0.04);
    this.cabWoodFilter.gain.setTargetAtTime(params.woodColor * 5.0, now, 0.04);
    this.cabOutGain.gain.setTargetAtTime(1.0 + params.airPressure * 0.28, now, 0.04);
  }

  public updateTremorParams(params: TremorParams): void {
    this.lastTremorParams = params;
    if (!this.ctx || !this.tremorLFO || !this.tremorLFODepth) return;
    const now = this.ctx.currentTime;
    if (!params.enabled || params.rateHz <= 0 || params.depth <= 0) {
      this.tremorLFODepth.gain.setTargetAtTime(0, now, 0.05);
      return;
    }
    this.tremorLFO.type = params.waveform === 'seismic' ? 'sawtooth' : params.waveform;
    this.tremorLFO.frequency.setTargetAtTime(clamp(params.rateHz, 0.5, 24), now, 0.03);
    this.tremorLFODepth.gain.setTargetAtTime(clamp(params.depth * 0.45, 0, 0.55), now, 0.03);
  }

  public updateSurroundParams(params: SurroundParams): void {
    this.lastSurroundParams = params;
    if (!this.ctx || !this.surroundAirShelf || !this.surroundPanner || !this.surroundHaasDelay || !this.surroundReverbWet || !this.surroundOrbitLFO || !this.surroundOrbitGain || !this.surroundReverb) {
      return;
    }
    const now = this.ctx.currentTime;
    const azPan = Math.sin((params.azimuthDeg * Math.PI) / 180);
    this.surroundPanner.pan.setTargetAtTime(clamp(azPan + params.balance * 0.5, -1, 1), now, 0.04);
    this.surroundHaasDelay.delayTime.setTargetAtTime(clamp(params.haasDelayMs / 1000, 0, 0.035), now, 0.04);
    this.surroundAirShelf.gain.setTargetAtTime(params.airBrightnessDb + (params.elevationDeg / 90) * 3, now, 0.04);
    const wetLevel = clamp(params.reverbMix * (0.6 + params.distance * 0.6), 0, 0.85);
    if (wetLevel > 0.005) {
      if (params.roomType !== this.currentRoomType) {
        this.currentRoomType = params.roomType;
        this.surroundReverb.buffer = this.getOrCreateImpulse(this.ctx, params.roomType);
      }
      if (!this.surroundReverbConnected) {
        this.surroundAirShelf.connect(this.surroundReverb);
        this.surroundReverbConnected = true;
      }
      this.surroundReverbWet.gain.setTargetAtTime(wetLevel, now, 0.05);
    } else {
      this.surroundReverbWet.gain.setTargetAtTime(0, now, 0.03);
      if (this.surroundReverbConnected) {
        try {
          this.surroundAirShelf.disconnect(this.surroundReverb);
        } catch {
          // ignore
        }
        this.surroundReverbConnected = false;
      }
    }

    this.surroundOrbitLFO.frequency.setTargetAtTime(clamp(params.orbitRateHz, 0.05, 2.5), now, 0.05);
    this.surroundOrbitGain.gain.setTargetAtTime(params.orbitEnabled && params.orbitRateHz > 0 ? 0.72 : 0, now, 0.06);
  }

  public updateVocalParams(params: VocalParams): void {
    this.lastVocalParams = params;
    if (!this.ctx || !this.vocalHPF || !this.vocalBody || !this.vocalWarmth || !this.vocalNasal || !this.vocalClarity || !this.vocalPresence || !this.vocalBite || !this.vocalDeEsser || !this.vocalAir || !this.vocalShaper || !this.vocalExciterGain || !this.vocalParallelGain || !this.vocalComp || !this.vocalDelay || !this.vocalDelayGain || !this.vocalChorusDepth || !this.vocalChorusGain || !this.vocalReverbGain || !this.vocalReverb) {
      return;
    }
    const now = this.ctx.currentTime;
    this.vocalHPF.frequency.setTargetAtTime(clamp(params.hpfHz, 20, 260), now, 0.03);
    this.vocalBody.gain.setTargetAtTime(params.bodyLowDb, now, 0.03);
    this.vocalWarmth.gain.setTargetAtTime(params.warmthDb, now, 0.03);
    this.vocalNasal.gain.setTargetAtTime(params.nasalBoxDb, now, 0.03);
    this.vocalClarity.gain.setTargetAtTime(params.clarityDb, now, 0.03);
    this.vocalPresence.gain.setTargetAtTime(params.presenceDb, now, 0.03);
    this.vocalBite.gain.setTargetAtTime(params.biteDb, now, 0.03);
    this.vocalDeEsser.gain.setTargetAtTime(params.deEsserDb, now, 0.03);
    this.vocalAir.gain.setTargetAtTime(params.airDb, now, 0.03);

    const nextVocalDrive = clamp(params.tubeWarmth / 100, 0, 1);
    if (Math.abs(nextVocalDrive - this.lastVocalCurveDrive) > 0.005) {
      this.lastVocalCurveDrive = nextVocalDrive;
      this.vocalShaper.curve = buildSaturationCurve(nextVocalDrive) as Float32Array<ArrayBuffer>;
    }
    this.vocalExciterGain.gain.setTargetAtTime((params.vocalExciter / 100) * 0.65, now, 0.03);
    this.vocalParallelGain.gain.setTargetAtTime((params.parallelBoost / 100) * 0.85, now, 0.03);

    this.vocalComp.threshold.setTargetAtTime(params.compThresholdDb, now, 0.03);
    this.vocalComp.ratio.setTargetAtTime(clamp(params.compRatio, 1, 12), now, 0.03);
    this.vocalComp.attack.setTargetAtTime(params.compAttackMs / 1000, now, 0.03);
    this.vocalComp.release.setTargetAtTime(params.compReleaseMs / 1000, now, 0.03);

    this.vocalDelay.delayTime.setTargetAtTime(clamp(params.microDelayMs / 1000, 0.001, 0.14), now, 0.03);
    this.vocalDelayGain.gain.setTargetAtTime(params.microDelayMs > 0 ? 0.18 : 0, now, 0.03);

    this.vocalChorusDepth.gain.setTargetAtTime((params.chorusDepth / 100) * 0.0045, now, 0.03);
    this.vocalChorusGain.gain.setTargetAtTime((params.chorusDepth / 100) * 0.35, now, 0.03);

    const vocalRevWet = (params.reverbWet / 100) * 0.55;
    if (vocalRevWet > 0.005) {
      if (!this.vocalReverbConnected) {
        this.vocalComp.connect(this.vocalReverb);
        this.vocalReverbConnected = true;
      }
      this.vocalReverbGain.gain.setTargetAtTime(vocalRevWet, now, 0.04);
    } else {
      this.vocalReverbGain.gain.setTargetAtTime(0, now, 0.03);
      if (this.vocalReverbConnected) {
        try {
          this.vocalComp.disconnect(this.vocalReverb);
        } catch {
          // ignore
        }
        this.vocalReverbConnected = false;
      }
    }

    if (this.lastBassParams && Math.abs(params.masterVocalDb - this.lastVocalMasterDb) > 0.01) {
      this.lastVocalMasterDb = params.masterVocalDb;
      this.updateBassParams(this.lastBassParams);
    }
  }

  /**
   * Atomically applies an entire exported/imported configuration straight onto the live DSP graph.
   */
  public applyFullSettings(settings: FullDspSettings): void {
    const preset =
      WOOFER_EFFECT_PRESETS.find((p) => p.id === settings.woofer.selectedEffectId) ??
      WOOFER_EFFECT_PRESETS[0];
    this.lastVocalMasterDb = settings.vocal.masterVocalDb;
    this.setMasterVolume(settings.masterVol);
    this.setBypassed(settings.bypassed);
    this.updateDrumFilters(settings.drums);
    this.updateCymbalFilters(settings.cymbals);
    this.updateCabinetParams(settings.cabinet);
    this.updateTremorParams(settings.tremor);
    this.updateSurroundParams(settings.surround);
    this.updateToneResonator(settings.toneGen);
    this.updateVocalParams(settings.vocal);
    this.updateBassParams(settings.bass);
    this.applyWooferProcessor(settings.woofer.active, preset, settings.woofer);
    this.updateEq32Bands(settings.eq32Enabled, settings.eq32Bands);
    this.updateMasterCompressor(settings.masterComp);
  }

  private updateMediaSession(title: string, playing: boolean): void {
    if (typeof navigator === 'undefined' || !('mediaSession' in navigator)) return;
    try {
      if (typeof MediaMetadata !== 'undefined') {
        navigator.mediaSession.metadata = new MediaMetadata({
          title: title || 'VibraLab',
          artist: 'VibraLab Studio',
        });
      }
      navigator.mediaSession.playbackState = playing ? 'playing' : 'paused';
    } catch {
      // Ignore unsupported media session implementations
    }
  }

  /**
   * Streams any uploaded File/Blob immediately via HTMLAudioElement (zero PCM decoding freeze, tiny RAM!).
   * Keeps the currently playing audio running until the new blob URL is ready, with a smooth micro fade.
   */
  public async loadAudioBlob(
    blob: Blob,
    name: string,
    opts?: { startAt?: number; autoPlay?: boolean }
  ): Promise<{ duration: number; name: string }> {
    const shouldPlay = opts?.autoPlay ?? false;
    const startAt = Math.max(0, opts?.startAt ?? 0);
    const ctx = shouldPlay ? await this.ensureStarted() : this.ctx;
    const el = this.ensureAudioElement(ctx ?? undefined);

    // Build the new object URL before touching current audio
    const nextUrl = URL.createObjectURL(blob);
    const prevUrl = this.musicObjectUrl;

    // Smooth micro fade-out if something is playing (avoids pop/click)
    if (ctx && this.musicFadeGain && (this.musicPlaying || this.demoPlaying)) {
      const now = ctx.currentTime;
      this.musicFadeGain.gain.cancelScheduledValues(now);
      this.musicFadeGain.gain.setTargetAtTime(0.01, now, 0.015);
      await new Promise((r) => window.setTimeout(r, 45));
    }

    // Stop demo buffer only once we are actually switching
    this.stopDemoTrack();

    this.musicObjectUrl = nextUrl;
    this.currentTrackName = name;
    this.currentTrackDuration = 0;

    el.src = nextUrl;
    el.load();

    // Release previous URL cleanly after replacing src
    if (prevUrl) {
      window.setTimeout(() => {
        try {
          URL.revokeObjectURL(prevUrl);
        } catch {
          // ignore
        }
      }, 250);
    }

    // Wait briefly for metadata (non-blocking if slow)
    const duration = await new Promise<number>((resolve) => {
      if (Number.isFinite(el.duration) && el.duration > 0) {
        resolve(el.duration);
        return;
      }
      const finish = () => {
        window.clearTimeout(timer);
        el.removeEventListener('loadedmetadata', onMeta);
        el.removeEventListener('error', onErr);
        resolve(Number.isFinite(el.duration) && el.duration > 0 ? el.duration : 0);
      };
      const onMeta = () => finish();
      const onErr = () => finish();
      const timer = window.setTimeout(finish, 2500);
      el.addEventListener('loadedmetadata', onMeta, { once: true });
      el.addEventListener('error', onErr, { once: true });
    });

    this.currentTrackDuration = duration;

    if (startAt > 0 && (!duration || startAt < duration - 0.5)) {
      try {
        el.currentTime = startAt;
      } catch {
        // ignore seek before seekable
      }
    }

    if (ctx && this.musicFadeGain) {
      const now = ctx.currentTime;
      this.musicFadeGain.gain.cancelScheduledValues(now);
      this.musicFadeGain.gain.setValueAtTime(1, now);
    }

    if (shouldPlay) {
      await this.playMusic();
    } else {
      this.musicPlaying = false;
      this.updateMediaSession(name, false);
    }

    return { duration, name };
  }

  public async loadAudioFile(file: File): Promise<{ duration: number; name: string }> {
    return this.loadAudioBlob(file, file.name, { startAt: 0, autoPlay: true });
  }

  public async playMusic(): Promise<void> {
    const ctx = await this.ensureStarted();
    const el = this.ensureAudioElement(ctx);
    if (!el.src) return;
    this.stopDemoTrack();
    if (this.musicFadeGain) {
      const now = ctx.currentTime;
      this.musicFadeGain.gain.cancelScheduledValues(now);
      this.musicFadeGain.gain.setValueAtTime(0.05, now);
      this.musicFadeGain.gain.setTargetAtTime(1, now, 0.025);
    }
    try {
      await el.play();
      this.musicPlaying = true;
      this.updateMediaSession(this.currentTrackName, true);
      this.onPlayingChangeCb?.(true);
    } catch {
      this.musicPlaying = false;
      this.onPlayingChangeCb?.(false);
    }
  }

  public pauseMusic(): void {
    if (!this.musicAudioEl) return;
    if (this.ctx && this.musicFadeGain && this.musicPlaying) {
      const now = this.ctx.currentTime;
      this.musicFadeGain.gain.cancelScheduledValues(now);
      this.musicFadeGain.gain.setTargetAtTime(0.05, now, 0.015);
    }
    this.musicAudioEl.pause();
    this.musicPlaying = false;
    this.updateMediaSession(this.currentTrackName, false);
    this.onPlayingChangeCb?.(false);
  }

  public seekMusic(seconds: number): void {
    if (!this.musicAudioEl || !this.musicAudioEl.src) return;
    const dur = this.currentTrackDuration || this.musicAudioEl.duration || 0;
    const maxSec = dur > 0.2 ? dur - 0.1 : Math.max(0, seconds);
    try {
      this.musicAudioEl.currentTime = clamp(seconds, 0, maxSec);
    } catch {
      // ignore if stream not seekable yet
    }
  }

  public stopMusic(): void {
    if (this.musicAudioEl) {
      this.musicAudioEl.pause();
      try {
        this.musicAudioEl.currentTime = 0;
      } catch {
        // ignore
      }
    }
    this.musicPlaying = false;
    this.onPlayingChangeCb?.(false);
  }

  public getMusicProgress(): { current: number; duration: number; playing: boolean } {
    if (!this.musicAudioEl || !this.musicAudioEl.src) {
      return { current: 0, duration: 0, playing: false };
    }
    const dur =
      Number.isFinite(this.musicAudioEl.duration) && this.musicAudioEl.duration > 0
        ? this.musicAudioEl.duration
        : this.currentTrackDuration;
    const cur = Number.isFinite(this.musicAudioEl.currentTime) ? this.musicAudioEl.currentTime : 0;
    return {
      current: cur,
      duration: dur,
      playing: !this.musicAudioEl.paused && !this.musicAudioEl.ended,
    };
  }

  /**
   * Generates a clean 2.048-second looping demo song AudioBuffer ONCE (16 steps @ 128ms)
   * so switching browser tabs/windows never throttles or stutters the demo track!
   */
  private getOrBuildDemoBuffer(ctx: AudioContext): AudioBuffer {
    if (this.demoBuffer && this.demoBuffer.sampleRate === ctx.sampleRate) {
      return this.demoBuffer;
    }
    const stepSec = 0.128;
    const totalSec = stepSec * 16;
    const sr = ctx.sampleRate;
    const len = Math.floor(sr * totalSec);
    const buf = ctx.createBuffer(2, len, sr);
    const L = buf.getChannelData(0);
    const R = buf.getChannelData(1);

    const bassNotes = [41.2, 41.2, 49.0, 41.2, 55.0, 49.0, 41.2, 36.7];
    const melodyFreqs = [329.6, 0, 392.0, 440.0, 392.0, 0, 329.6, 293.7];

    // Simple deterministic pseudo-random generator for clean snare/hats
    let seed = 1337;
    const rand = () => {
      seed = (seed * 16807) % 2147483647;
      return (seed / 1073741823.5) - 1;
    };

    for (let step = 0; step < 16; step++) {
      const startSample = Math.floor(step * stepSec * sr);

      // Kick every 4 steps
      if (step % 4 === 0) {
        const kLen = Math.min(Math.floor(0.32 * sr), len - startSample);
        let phase = 0;
        for (let i = 0; i < kLen; i++) {
          const t = i / sr;
          const freq = 42 + 105 * Math.exp(-t * 28);
          phase += (2 * Math.PI * freq) / sr;
          const env = Math.exp(-t * 11);
          const s = Math.sin(phase) * env * 0.72;
          L[startSample + i] += s;
          R[startSample + i] += s;
        }
      }

      // Bassline every 2 steps
      if (step % 2 === 0) {
        const bFreq = bassNotes[(step / 2) % bassNotes.length];
        const bLen = Math.min(Math.floor(0.23 * sr), len - startSample);
        for (let i = 0; i < bLen; i++) {
          const t = i / sr;
          const env = Math.exp(-t * 10);
          const s = (Math.sin(2 * Math.PI * bFreq * t) * 0.75 + Math.sin(4 * Math.PI * bFreq * t) * 0.25) * env * 0.3;
          L[startSample + i] += s;
          R[startSample + i] += s;
        }
      }

      // Snare on 4 & 12
      if (step === 4 || step === 12) {
        const nLen = Math.min(Math.floor(0.13 * sr), len - startSample);
        let prev = 0;
        for (let i = 0; i < nLen; i++) {
          const t = i / sr;
          const env = Math.exp(-t * 26);
          const raw = rand();
          const hp = raw - prev * 0.85;
          prev = raw;
          const s = hp * env * 0.22;
          L[startSample + i] += s * 0.95;
          R[startSample + i] += s * 1.05;
        }
      }

      // Hi-hats on odd steps
      if (step % 2 === 1) {
        const hLen = Math.min(Math.floor(0.055 * sr), len - startSample);
        let prev = 0;
        for (let i = 0; i < hLen; i++) {
          const t = i / sr;
          const env = Math.exp(-t * 60);
          const raw = rand();
          const hp = raw - prev;
          prev = raw;
          const s = hp * env * 0.08;
          L[startSample + i] += s * 0.85;
          R[startSample + i] += s * 1.15;
        }
      }

      // Vocal-range melodic synth every 2 steps
      const vFreq = melodyFreqs[Math.floor(step / 2) % melodyFreqs.length];
      if (vFreq > 0 && step % 2 === 0) {
        const vLen = Math.min(Math.floor(0.32 * sr), len - startSample);
        for (let i = 0; i < vLen; i++) {
          const t = i / sr;
          const env = Math.min(1, t / 0.015) * Math.exp(-t * 8.5);
          const s = (Math.sin(2 * Math.PI * vFreq * t) * 0.6 + Math.sin(4 * Math.PI * vFreq * t) * 0.25 + Math.sin(6 * Math.PI * vFreq * t) * 0.15) * env * 0.24;
          L[startSample + i] += s;
          R[startSample + i] += s;
        }
      }
    }

    // Soft clamp
    for (let i = 0; i < len; i++) {
      L[i] = clamp(L[i], -0.95, 0.95);
      R[i] = clamp(R[i], -0.95, 0.95);
    }

    this.demoBuffer = buf;
    return buf;
  }

  public async startDemoTrack(): Promise<void> {
    const ctx = await this.ensureStarted();
    if (this.demoPlaying || !this.musicFadeGain) return;
    if (this.musicAudioEl && !this.musicAudioEl.paused) {
      this.musicAudioEl.pause();
    }
    this.musicPlaying = false;

    const src = ctx.createBufferSource();
    src.buffer = this.getOrBuildDemoBuffer(ctx);
    src.loop = true;
    src.connect(this.musicFadeGain);

    const now = ctx.currentTime;
    this.musicFadeGain.gain.cancelScheduledValues(now);
    this.musicFadeGain.gain.setValueAtTime(0.05, now);
    this.musicFadeGain.gain.setTargetAtTime(1, now, 0.025);

    src.start(now);
    this.demoSourceNode = src;
    this.demoPlaying = true;
    this.updateMediaSession('Pista demo · VibraLab', true);
    this.onPlayingChangeCb?.(true);
  }

  public stopDemoTrack(): void {
    if (this.demoSourceNode) {
      try {
        this.demoSourceNode.stop();
        this.demoSourceNode.disconnect();
      } catch {
        // ignore if already stopped
      }
      this.demoSourceNode = null;
    }
    if (this.demoPlaying) {
      this.demoPlaying = false;
      if (!this.musicPlaying) {
        this.updateMediaSession('Pista demo · VibraLab', false);
        this.onPlayingChangeCb?.(false);
      }
    }
  }

  public getSpectrumAndWave(): {
    freqData: Uint8Array;
    waveData: Float32Array;
    sampleRate: number;
  } {
    if (this.masterAnalyser) {
      this.masterAnalyser.getByteFrequencyData(this.masterFreqData);
      this.masterAnalyser.getFloatTimeDomainData(this.masterWaveData);
    }
    return {
      freqData: this.masterFreqData,
      waveData: this.masterWaveData,
      sampleRate: this.ctx?.sampleRate ?? 48000,
    };
  }

  private computeRmsDb(data: Float32Array): number {
    let sum = 0;
    for (let i = 0; i < data.length; i++) {
      sum += data[i] * data[i];
    }
    const rms = Math.sqrt(sum / data.length);
    return gainToDb(rms);
  }

  public getBandsTelemetry(): EngineBandsTelemetry {
    if (this.subAnalyser) this.subAnalyser.getFloatTimeDomainData(this.subWaveData);
    if (this.vocalAnalyser) this.vocalAnalyser.getFloatTimeDomainData(this.vocalWaveData);
    if (this.airAnalyser) this.airAnalyser.getFloatTimeDomainData(this.airWaveData);

    const subDb = this.ctx ? this.computeRmsDb(this.subWaveData) : -60;
    const vocalDb = this.ctx ? this.computeRmsDb(this.vocalWaveData) : -60;
    const airDb = this.ctx ? this.computeRmsDb(this.airWaveData) : -60;
    const masterDb = this.ctx ? this.computeRmsDb(this.masterWaveData) : -60;

    const comp = this.lastBassParams
      ? computeAntiDuckingCompensation({
          subBoostDb: this.lastBassParams.subLowDb + this.lastBassParams.makeupBoostDb,
          vocalMasterDb: this.lastVocalParams?.masterVocalDb ?? 0,
          routingMode: this.lastBassParams.routingMode,
          antiDucking: this.lastBassParams.antiDucking,
          harmonicRatio: this.lastBassParams.harmonics,
        })
      : { simulatedDuckingLossDb: 0 };

    const compReductionDb =
      this.masterCompNode && this.lastMasterComp?.enabled && !this.bypassed
        ? Number((this.masterCompNode.reduction || 0).toFixed(1))
        : 0;

    return {
      subDb,
      vocalDb,
      airDb,
      masterDb,
      duckingLossDb: this.bypassed ? 0 : comp.simulatedDuckingLossDb,
      compReductionDb,
      peakClipRisk: masterDb > -0.5,
    };
  }

  public async stopAll(): Promise<void> {
    this.stopDemoTrack();
    this.stopMusic();
  }
}

export const acousticEngine = new AcousticEngine();
