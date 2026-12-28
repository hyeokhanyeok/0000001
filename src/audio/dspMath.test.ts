import test from 'node:test';
import assert from 'node:assert/strict';
import {
  buildSaturationCurve,
  calculateWindowRattleZone,
  computeAntiDuckingCompensation,
  dbToGain,
  findClosestResonanceSurface,
  freqToNoteLabel,
  gainToDb,
  logFreqToNorm,
  normToLogFreq,
  semitonesToPlaybackRate,
  validatePresetPayload,
} from './dspMath';
import {
  COMP_PRESETS,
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
  EQ_32_PRESETS,
  VOCAL_CONTROLS_META,
  WOOFER_EFFECT_PRESETS,
} from './presets';

test('preset banks contain the exact requested counts', () => {
  assert.equal(
    WOOFER_EFFECT_PRESETS.filter((p) => p.category === 'subwoofer').length,
    6
  );
  assert.equal(
    WOOFER_EFFECT_PRESETS.filter((p) => p.category === 'super_woofer').length,
    6
  );
  assert.equal(
    WOOFER_EFFECT_PRESETS.filter((p) => p.category === 'super_woofer_loud').length,
    6
  );
  assert.equal(DEFAULT_DRUMS.length, 16);
  assert.equal(DEFAULT_CYMBALS.length, 12);
  assert.equal(VOCAL_CONTROLS_META.length, 24);
  assert.equal(Object.keys(DEFAULT_VOCAL_PARAMS).length, 24);
});

test('dB and linear gain conversions round-trip accurately', () => {
  assert.equal(Math.round(dbToGain(0) * 1000) / 1000, 1);
  assert.ok(Math.abs(gainToDb(dbToGain(6)) - 6) < 0.05);
  assert.ok(Math.abs(gainToDb(dbToGain(-12)) + 12) < 0.05);
  assert.equal(gainToDb(0), -60);
});

test('frequency to note conversion returns expected musical notes', () => {
  assert.equal(freqToNoteLabel(440), 'A4');
  assert.equal(freqToNoteLabel(55), 'A1');
  assert.equal(freqToNoteLabel(110), 'A2');
});

test('logarithmic frequency slider mapping round-trips smoothly', () => {
  for (const hz of [20, 40, 120, 1000, 8000]) {
    const norm = logFreqToNorm(hz);
    const back = normToLogFreq(norm);
    assert.ok(Math.abs(back - hz) / hz < 0.02, `expected ${hz} got ${back}`);
  }
});

test('anti-ducking compensation protects vocals when subwoofer is boosted', () => {
  const parallel = computeAntiDuckingCompensation({
    subBoostDb: 12,
    vocalMasterDb: 2,
    routingMode: 'parallel_protected',
    antiDucking: true,
    harmonicRatio: 0.9,
  });

  const classic = computeAntiDuckingCompensation({
    subBoostDb: 12,
    vocalMasterDb: 2,
    routingMode: 'classic_ducking',
    antiDucking: false,
    harmonicRatio: 0.9,
  });

  assert.equal(parallel.simulatedDuckingLossDb, 0);
  assert.ok(parallel.vocalGain >= dbToGain(2), 'parallel mode must never drop vocal gain');
  assert.ok(classic.simulatedDuckingLossDb < -6, 'classic mode models vocal ducking drop');
  assert.ok(classic.vocalGain < parallel.vocalGain);
});

test('saturation curve stays bounded between -1 and 1 with smooth symmetry', () => {
  const curve = buildSaturationCurve(0.85, 256);
  assert.equal(curve.length, 256);
  for (let i = 0; i < curve.length; i++) {
    assert.ok(curve[i] >= -1 && curve[i] <= 1);
  }
  assert.ok(curve[255] > 0.9);
  assert.ok(curve[0] < -0.9);
});

test('resonance surface helpers match expected window and floor zones', () => {
  const glass = findClosestResonanceSurface(22);
  assert.ok(glass.surface.toLowerCase().includes('ventana'));

  const zone = calculateWindowRattleZone(24);
  assert.equal(zone.intensity, 1.0);
  assert.ok(zone.label.includes('vidrios'));

  assert.equal(semitonesToPlaybackRate(12), 2);
  assert.equal(semitonesToPlaybackRate(-12), 0.5);
});

test('validatePresetPayload rejects malformed objects and accepts valid presets', () => {
  assert.equal(validatePresetPayload(null), false);
  assert.equal(validatePresetPayload({ name: '' }), false);
  assert.equal(
    validatePresetPayload({
      name: 'Mi Sub Loud',
      createdAt: '2026-12-23T00:00:00Z',
      wooferEffectId: 'loud-maximo-26-60',
      wooferFreqHz: 34,
      wooferGainDb: 8,
      wooferHarmonics: 0.85,
      wooferDrive: 0.7,
      wooferPulseHz: 1.4,
      bass: DEFAULT_BASS_BUS,
      tremor: {},
      cabinet: {},
      surround: {},
      vocal: DEFAULT_VOCAL_PARAMS,
    }),
    true
  );
});

test('all default effect parameters start cleanly at 0 / disabled', () => {
  assert.equal(DEFAULT_TONE_GEN.enabled, false);
  assert.equal(DEFAULT_TONE_GEN.gainDb, 0);
  assert.equal(DEFAULT_TONE_GEN.harmonics2, 0);
  assert.equal(DEFAULT_TONE_GEN.harmonics3, 0);
  assert.equal(DEFAULT_TONE_GEN.harmonics4, 0);
  assert.equal(DEFAULT_TONE_GEN.lfoRateHz, 0);
  assert.equal(DEFAULT_TONE_GEN.stereoDetuneHz, 0);

  assert.equal(DEFAULT_BASS_BUS.subLowDb, 0);
  assert.equal(DEFAULT_BASS_BUS.lowPunchDb, 0);
  assert.equal(DEFAULT_BASS_BUS.upperBassDb, 0);
  assert.equal(DEFAULT_BASS_BUS.harmonics, 0);
  assert.equal(DEFAULT_BASS_BUS.wooferDrive, 0);
  assert.equal(DEFAULT_BASS_BUS.subCompressorDb, 0);
  assert.equal(DEFAULT_BASS_BUS.makeupBoostDb, 0);

  assert.equal(DEFAULT_TREMOR.enabled, false);
  assert.equal(DEFAULT_TREMOR.rateHz, 0);
  assert.equal(DEFAULT_TREMOR.depth, 0);
  assert.equal(DEFAULT_TREMOR.phaseSpreadDeg, 0);
  assert.equal(DEFAULT_TREMOR.rumbleLevel, 0);

  assert.equal(DEFAULT_CABINET.enabled, false);
  assert.equal(DEFAULT_CABINET.damping, 0);
  assert.equal(DEFAULT_CABINET.woodColor, 0);
  assert.equal(DEFAULT_CABINET.airPressure, 0);

  assert.equal(DEFAULT_SURROUND.azimuthDeg, 0);
  assert.equal(DEFAULT_SURROUND.elevationDeg, 0);
  assert.equal(DEFAULT_SURROUND.distance, 0);
  assert.equal(DEFAULT_SURROUND.orbitEnabled, false);
  assert.equal(DEFAULT_SURROUND.orbitRateHz, 0);
  assert.equal(DEFAULT_SURROUND.haasDelayMs, 0);
  assert.equal(DEFAULT_SURROUND.reverbMix, 0);
  assert.equal(DEFAULT_SURROUND.crossfeed, 0);
  assert.equal(DEFAULT_SURROUND.airBrightnessDb, 0);
  assert.equal(DEFAULT_SURROUND.balance, 0);

  assert.ok(DEFAULT_DRUMS.every((d) => !d.enabled && d.gainDb === 0 && d.drive === 0 && d.subWeight === 0));
  assert.ok(DEFAULT_CYMBALS.every((c) => !c.enabled && c.gainDb === 0));

  for (const key of [
    'bodyLowDb',
    'warmthDb',
    'nasalBoxDb',
    'clarityDb',
    'presenceDb',
    'biteDb',
    'deEsserDb',
    'airDb',
    'pitchSemi',
    'detuneCents',
    'formantShift',
    'parallelBoost',
    'compThresholdDb',
    'midSideFocus',
    'tubeWarmth',
    'vocalExciter',
    'chorusDepth',
    'microDelayMs',
    'reverbWet',
    'masterVocalDb',
  ] as const) {
    assert.equal(DEFAULT_VOCAL_PARAMS[key], 0, `expected ${key} to start at 0`);
  }
  assert.equal(DEFAULT_VOCAL_PARAMS.compRatio, 1);
});

test('master compressor and 32-band EQ start cleanly at 0 / neutral', () => {
  assert.equal(DEFAULT_MASTER_COMP.enabled, false);
  assert.equal(DEFAULT_MASTER_COMP.thresholdDb, 0);
  assert.equal(DEFAULT_MASTER_COMP.ratio, 1);
  assert.equal(DEFAULT_MASTER_COMP.kneeDb, 0);
  assert.equal(DEFAULT_MASTER_COMP.makeupGainDb, 0);
  assert.equal(COMP_PRESETS.length, 4);

  assert.equal(DEFAULT_EQ_32_BANDS.length, 32);
  assert.equal(DEFAULT_EQ_32_BANDS[0].freqHz, 16);
  assert.equal(DEFAULT_EQ_32_BANDS[31].freqHz, 20000);
  assert.ok(DEFAULT_EQ_32_BANDS.every((b) => b.gainDb === 0 && b.enabled));
  assert.ok(EQ_32_PRESETS.every((p) => p.gains.length === 32));
});

test('song library helpers navigate playlists and validate session snapshots', async () => {
  const {
    createTrackId,
    formatBytes,
    getNextTrackId,
    getPrevTrackId,
    isValidSessionState,
  } = await import('./songLibrary');

  const idA = createTrackId('Mi Canción 1.mp3');
  const idB = createTrackId('Mi Canción 2.wav');
  assert.notEqual(idA, idB);
  assert.ok(idA.length > 5);

  const ids = ['a', 'b', 'c'];
  assert.equal(getNextTrackId([], null), null);
  assert.equal(getNextTrackId(ids, null), 'a');
  assert.equal(getNextTrackId(ids, 'a'), 'b');
  assert.equal(getNextTrackId(ids, 'c'), 'a');
  assert.equal(getNextTrackId(ids, 'missing'), 'a');

  assert.equal(getPrevTrackId([], null), null);
  assert.equal(getPrevTrackId(ids, null), 'c');
  assert.equal(getPrevTrackId(ids, 'a'), 'c');
  assert.equal(getPrevTrackId(ids, 'b'), 'a');
  assert.equal(getPrevTrackId(ids, 'missing'), 'a');

  assert.equal(formatBytes(512), '1 KB');
  assert.equal(formatBytes(4096), '4 KB');
  assert.equal(formatBytes(5 * 1024 * 1024), '5.0 MB');

  assert.equal(isValidSessionState(null), false);
  assert.equal(isValidSessionState({ version: 1 }), false);
  assert.equal(
    isValidSessionState({
      version: 2,
      activeTab: 'eq',
      masterVol: 0.75,
      bypassed: false,
      sourceMode: 'file',
      activeTrackId: 'a',
      lastTrackTime: 42.5,
      repeatMode: 'all',
      woofer: {
        selectedEffectId: WOOFER_EFFECT_PRESETS[0].id,
        active: false,
        freqHz: 34,
        gainDb: 0,
        harmonics: 0,
        drive: 0,
        pulseHz: 0,
      },
      toneGen: DEFAULT_TONE_GEN,
      bass: DEFAULT_BASS_BUS,
      tremor: DEFAULT_TREMOR,
      cabinet: DEFAULT_CABINET,
      surround: DEFAULT_SURROUND,
      vocal: DEFAULT_VOCAL_PARAMS,
      drums: DEFAULT_DRUMS,
      cymbals: DEFAULT_CYMBALS,
      masterComp: DEFAULT_MASTER_COMP,
      eq32Enabled: false,
      eq32Bands: DEFAULT_EQ_32_BANDS,
    }),
    true
  );
});

test('settingsCodec exports, parses, clamps, and restores every single DSP control and frequency', async () => {
  const {
    buildExportFilename,
    buildFullPresetPayload,
    buildFullSettingsBundle,
    countActiveDspModules,
    parseImportedSettingsJson,
    presetToFullSettings,
  } = await import('./settingsCodec');

  const customDrums = DEFAULT_DRUMS.map((d, idx) =>
    idx === 0 ? { ...d, enabled: true, gainDb: 7.5, pitch: 1.15, q: 2.4 } : { ...d }
  );
  const customCymbals = DEFAULT_CYMBALS.map((c, idx) =>
    idx === 2 ? { ...c, enabled: true, gainDb: 4.0 } : { ...c }
  );
  const customEq = DEFAULT_EQ_32_BANDS.map((b, idx) =>
    idx === 1 ? { ...b, gainDb: 9.5, q: 3.1 } : { ...b }
  );

  const settings = {
    activeTab: 'eq' as const,
    masterVol: 0.91,
    bypassed: false,
    repeatMode: 'one' as const,
    woofer: {
      selectedEffectId: 'loud-maximo-26-60',
      active: true,
      freqHz: 29,
      gainDb: 11,
      harmonics: 0.85,
      drive: 0.65,
      pulseHz: 1.8,
    },
    toneGen: { ...DEFAULT_TONE_GEN, enabled: true, freqHz: 28, gainDb: 6, harmonics2: 0.5 },
    bass: { ...DEFAULT_BASS_BUS, subLowDb: 8, lowPunchDb: 4, crossoverHz: 130 },
    tremor: { ...DEFAULT_TREMOR, enabled: true, rateHz: 5.5, depth: 0.6 },
    cabinet: { ...DEFAULT_CABINET, enabled: true, tuningHz: 34, airPressure: 0.5 },
    surround: { ...DEFAULT_SURROUND, reverbMix: 0.35, haasDelayMs: 14, roomType: 'hall' as const },
    vocal: { ...DEFAULT_VOCAL_PARAMS, clarityDb: 4.5, presenceDb: 3.0, reverbWet: 18, masterVocalDb: 2.5 },
    drums: customDrums,
    cymbals: customCymbals,
    masterComp: { ...DEFAULT_MASTER_COMP, enabled: true, thresholdDb: -16, ratio: 4, makeupGainDb: 3 },
    eq32Enabled: true,
    eq32Bands: customEq,
  };

  assert.equal(countActiveDspModules(settings), 11);

  const savedPreset = buildFullPresetPayload('Preset Vidrios Max', settings);
  const bundle = buildFullSettingsBundle('Ajustes Auto SPL', settings, [savedPreset]);
  const jsonText = JSON.stringify(bundle);

  const parsed = parseImportedSettingsJson(jsonText);
  assert.equal(parsed.ok, true);
  if (!parsed.ok) return;

  assert.equal(parsed.name, 'Ajustes Auto SPL');
  assert.equal(parsed.activeModulesCount, 11);
  assert.equal(parsed.settings.woofer.freqHz, 29);
  assert.equal(parsed.settings.woofer.active, true);
  assert.equal(parsed.settings.toneGen.enabled, true);
  assert.equal(parsed.settings.toneGen.freqHz, 28);
  assert.equal(parsed.settings.drums[0].gainDb, 7.5);
  assert.equal(parsed.settings.cymbals[2].gainDb, 4.0);
  assert.equal(parsed.settings.vocal.clarityDb, 4.5);
  assert.equal(parsed.settings.masterComp.enabled, true);
  assert.equal(parsed.settings.masterComp.thresholdDb, -16);
  assert.equal(parsed.settings.eq32Enabled, true);
  assert.equal(parsed.settings.eq32Bands[1].gainDb, 9.5);
  assert.equal(parsed.settings.masterVol, 0.91);
  assert.equal(parsed.presets.length, 1);

  // Round-trip single preset
  const restored = presetToFullSettings(savedPreset);
  assert.equal(restored.drums[0].pitch, 1.15);
  assert.equal(restored.eq32Bands[1].gainDb, 9.5);

  // Invalid JSON rejected cleanly
  assert.equal(parseImportedSettingsJson('{bad json').ok, false);
  assert.equal(parseImportedSettingsJson('{"foo":"bar"}').ok, false);

  // Sparse import must NOT bleed onto slot 0
  const sparseParsed = parseImportedSettingsJson(
    JSON.stringify({
      format: 'vibralab-settings',
      version: 2,
      name: 'Sparse',
      exportedAt: new Date().toISOString(),
      settings: {
        cymbals: [{ id: 'cym-03', enabled: true, gainDb: 4.0 }],
        eq32Enabled: true,
        eq32Bands: [{ index: 2, freqHz: 20, gainDb: 9.5, q: 3.1, enabled: true }],
      },
    })
  );
  assert.equal(sparseParsed.ok, true);
  if (sparseParsed.ok) {
    assert.equal(sparseParsed.settings.cymbals[0].gainDb, 0);
    assert.equal(sparseParsed.settings.cymbals[2].gainDb, 4.0);
    assert.equal(sparseParsed.settings.eq32Bands[0].gainDb, 0);
    assert.equal(sparseParsed.settings.eq32Bands[1].gainDb, 9.5);
  }

  // Safe export filename
  const fn = buildExportFilename('Vidrios Máximo 24Hz!');
  assert.ok(fn.startsWith('vibralab-vidrios-maximo-24hz-'));
  assert.ok(fn.endsWith('.json'));
});


