/**
 * @license
 * SPDX-License-Identifier: Apache-2.0
 */

import React, { useCallback, useEffect, useRef, useState } from 'react';
import {
  Volume2,
  Upload,
  Play,
  Pause,
  Bookmark,
  Music,
  ArrowLeftRight,
  RotateCcw,
  SkipBack,
  SkipForward,
  Repeat,
  Repeat1,
  ListMusic,
  Trash2,
  SlidersHorizontal,
} from 'lucide-react';
import { acousticEngine } from './audio/engine';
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
} from './audio/presets';
import { validatePresetPayload } from './audio/dspMath';
import {
  buildFullPresetPayload,
  presetToFullSettings,
} from './audio/settingsCodec';
import type { ImportedSettingsResult } from './audio/settingsCodec';
import {
  createTrackId,
  deleteSongFromLibrary,
  formatBytes,
  getNextTrackId,
  getPrevTrackId,
  getSongFromLibrary,
  listSongsMeta,
  loadSessionState,
  probeAudioDuration,
  saveSessionState,
  saveSongToLibrary,
  updateSongDuration,
} from './audio/songLibrary';
import type { PersistedSessionState, StoredSongMeta } from './audio/songLibrary';
import type {
  AppTab,
  BassBusParams,
  CabinetParams,
  CymbalParams,
  DrumParams,
  Eq32Band,
  FullDspSettings,
  MasterCompressorParams,
  RoutingMode,
  SavedLabPreset,
  SourceMode,
  SurroundParams,
  ToneGeneratorParams,
  TremorParams,
  VocalControlId,
  VocalParams,
  WooferEffectPreset,
} from './audio/types';
import { SpectrumDeck } from './components/SpectrumDeck';
import { SongSeekBar, formatSongTime } from './components/SongSeekBar';
import { SettingsTransferModal } from './components/SettingsTransferModal';
import { WooferPanel } from './components/WooferPanel';
import { SurroundPanel } from './components/SurroundPanel';
import { DrumsPanel } from './components/DrumsPanel';
import { VoicesPanel } from './components/VoicesPanel';
import { CompressorEqPanel } from './components/CompressorEqPanel';
import { GuidePanel } from './components/GuidePanel';

const STORAGE_KEY = 'vibralab_presets_v1';

const NAV_TABS: Array<{ id: AppTab; label: string }> = [
  { id: 'woofer', label: 'Graves' },
  { id: 'surround', label: 'Espacio' },
  { id: 'drums', label: 'Batería' },
  { id: 'voices', label: 'Voces 24' },
  { id: 'eq', label: 'Comp / 32 EQ' },
  { id: 'guide', label: 'Guía' },
];

const VALID_TAB_IDS = new Set<AppTab>(NAV_TABS.map((t) => t.id));

function readInitialSession(): PersistedSessionState | null {
  return loadSessionState();
}

export default function App() {
  // Hydrate once synchronously so returning users never lose their last settings or tab
  const initialSessionRef = useRef<PersistedSessionState | null>(null);
  if (initialSessionRef.current === null && typeof window !== 'undefined') {
    initialSessionRef.current = readInitialSession();
  }
  const init = initialSessionRef.current;
  const defaultWoofer = WOOFER_EFFECT_PRESETS[0];

  const [activeTab, setActiveTab] = useState<AppTab>(() =>
    init && VALID_TAB_IDS.has(init.activeTab) ? init.activeTab : 'woofer'
  );
  const [masterVol, setMasterVol] = useState(() =>
    init && Number.isFinite(init.masterVol) ? init.masterVol : 0.82
  );
  const [bypassed, setBypassed] = useState(() => init?.bypassed ?? false);

  // Persistent song library & streaming playback state
  const [sourceMode, setSourceMode] = useState<SourceMode>(() =>
    init?.sourceMode === 'file' ? 'file' : 'idle'
  );
  const [playlist, setPlaylist] = useState<StoredSongMeta[]>([]);
  const [playlistOpen, setPlaylistOpen] = useState(false);
  const [activeTrackId, setActiveTrackId] = useState<string | null>(() => init?.activeTrackId ?? null);
  const [loadedFileName, setLoadedFileName] = useState<string>('');
  const [trackDuration, setTrackDuration] = useState(0);
  const [seekInitialTime, setSeekInitialTime] = useState(() =>
    init && Number.isFinite(init.lastTrackTime) ? Math.max(0, init.lastTrackTime) : 0
  );
  const [repeatMode, setRepeatMode] = useState<'all' | 'one'>(() =>
    init?.repeatMode === 'one' ? 'one' : 'all'
  );
  const [musicPlaying, setMusicPlaying] = useState(false);
  const [loadingTrack, setLoadingTrack] = useState(false);
  const [uploadError, setUploadError] = useState<string>('');
  const fileInputRef = useRef<HTMLInputElement | null>(null);
  const lastKnownTimeRef = useRef<number>(
    init && Number.isFinite(init.lastTrackTime) ? Math.max(0, init.lastTrackTime) : 0
  );
  const sessionReadyRef = useRef(false);

  // 18 Woofer / Super-Woofer / Super-Woofer Loud song processors (all start OFF / 0 on first visit)
  const [selectedEffectId, setSelectedEffectId] = useState(
    () => init?.woofer?.selectedEffectId ?? defaultWoofer.id
  );
  const [wooferActive, setWooferActive] = useState(() => init?.woofer?.active ?? false);
  const [wooferFreqHz, setWooferFreqHz] = useState(
    () => init?.woofer?.freqHz ?? defaultWoofer.freqHz
  );
  const [wooferGainDb, setWooferGainDb] = useState(() => init?.woofer?.gainDb ?? 0);
  const [wooferHarmonics, setWooferHarmonics] = useState(() => init?.woofer?.harmonics ?? 0);
  const [wooferDrive, setWooferDrive] = useState(() => init?.woofer?.drive ?? 0);
  const [wooferPulseHz, setWooferPulseHz] = useState(() => init?.woofer?.pulseHz ?? 0);

  // Song Resonance EQ tuner
  const [toneGen, setToneGen] = useState<ToneGeneratorParams>(() =>
    init?.toneGen ? { ...DEFAULT_TONE_GEN, ...init.toneGen } : DEFAULT_TONE_GEN
  );

  // Bass / Tremor / Cabinet / Surround / Vocal (24)
  const [bass, setBass] = useState<BassBusParams>(() =>
    init?.bass ? { ...DEFAULT_BASS_BUS, ...init.bass } : DEFAULT_BASS_BUS
  );
  const [tremor, setTremor] = useState<TremorParams>(() =>
    init?.tremor ? { ...DEFAULT_TREMOR, ...init.tremor } : DEFAULT_TREMOR
  );
  const [cabinet, setCabinet] = useState<CabinetParams>(() =>
    init?.cabinet ? { ...DEFAULT_CABINET, ...init.cabinet } : DEFAULT_CABINET
  );
  const [surround, setSurround] = useState<SurroundParams>(() =>
    init?.surround ? { ...DEFAULT_SURROUND, ...init.surround } : DEFAULT_SURROUND
  );
  const [vocal, setVocal] = useState<VocalParams>(() =>
    init?.vocal ? { ...DEFAULT_VOCAL_PARAMS, ...init.vocal } : DEFAULT_VOCAL_PARAMS
  );

  // 16 Drum & 12 Cymbal song EQ band shapers
  const [drums, setDrums] = useState<DrumParams[]>(() =>
    init && Array.isArray(init.drums) && init.drums.length === DEFAULT_DRUMS.length
      ? init.drums
      : DEFAULT_DRUMS
  );
  const [cymbals, setCymbals] = useState<CymbalParams[]>(() =>
    init && Array.isArray(init.cymbals) && init.cymbals.length === DEFAULT_CYMBALS.length
      ? init.cymbals
      : DEFAULT_CYMBALS
  );

  // Master Compressor & 32-Band ISO EQ (both start OFF / 0 dB on first visit)
  const [masterComp, setMasterComp] = useState<MasterCompressorParams>(() =>
    init?.masterComp ? { ...DEFAULT_MASTER_COMP, ...init.masterComp } : DEFAULT_MASTER_COMP
  );
  const [eq32Enabled, setEq32Enabled] = useState(() => init?.eq32Enabled ?? false);
  const [eq32Bands, setEq32Bands] = useState<Eq32Band[]>(() =>
    init && Array.isArray(init.eq32Bands) && init.eq32Bands.length === 32
      ? init.eq32Bands
      : DEFAULT_EQ_32_BANDS
  );

  // Saved presets in localStorage
  const [savedPresets, setSavedPresets] = useState<SavedLabPreset[]>(() => {
    try {
      const raw = localStorage.getItem(STORAGE_KEY);
      if (!raw) return [];
      const parsed = JSON.parse(raw);
      return Array.isArray(parsed) ? parsed.filter(validatePresetPayload) : [];
    } catch {
      return [];
    }
  });
  const [presetNameInput, setPresetNameInput] = useState('');
  const [statusNotice, setStatusNotice] = useState('');

  const selectedWooferPreset =
    WOOFER_EFFECT_PRESETS.find((p) => p.id === selectedEffectId) ?? WOOFER_EFFECT_PRESETS[0];

  const showNotice = useCallback((msg: string) => {
    setStatusNotice(msg);
    window.setTimeout(() => {
      setStatusNotice((prev) => (prev === msg ? '' : prev));
    }, 2600);
  }, []);

  // Build snapshot helper for debounced & immediate session saving
  const latestStateRef = useRef<PersistedSessionState>({
    version: 2,
    activeTab,
    masterVol,
    bypassed,
    sourceMode,
    activeTrackId,
    lastTrackTime: lastKnownTimeRef.current,
    repeatMode,
    woofer: {
      selectedEffectId,
      active: wooferActive,
      freqHz: wooferFreqHz,
      gainDb: wooferGainDb,
      harmonics: wooferHarmonics,
      drive: wooferDrive,
      pulseHz: wooferPulseHz,
    },
    toneGen,
    bass,
    tremor,
    cabinet,
    surround,
    vocal,
    drums,
    cymbals,
    masterComp,
    eq32Enabled,
    eq32Bands,
  });

  latestStateRef.current = {
    version: 2,
    activeTab,
    masterVol,
    bypassed,
    sourceMode,
    activeTrackId,
    lastTrackTime: lastKnownTimeRef.current,
    repeatMode,
    woofer: {
      selectedEffectId,
      active: wooferActive,
      freqHz: wooferFreqHz,
      gainDb: wooferGainDb,
      harmonics: wooferHarmonics,
      drive: wooferDrive,
      pulseHz: wooferPulseHz,
    },
    toneGen,
    bass,
    tremor,
    cabinet,
    surround,
    vocal,
    drums,
    cymbals,
    masterComp,
    eq32Enabled,
    eq32Bands,
  };

  const flushSessionNow = useCallback(() => {
    if (latestStateRef.current.sourceMode === 'file') {
      const p = acousticEngine.getMusicProgress();
      if (Number.isFinite(p.current) && p.current > 0) {
        lastKnownTimeRef.current = p.current;
      }
    }
    saveSessionState({
      ...latestStateRef.current,
      lastTrackTime: lastKnownTimeRef.current,
    });
  }, []);

  // Debounced auto-save whenever DSP settings, tab, or track changes
  useEffect(() => {
    if (!sessionReadyRef.current) {
      sessionReadyRef.current = true;
      return;
    }
    const id = window.setTimeout(() => {
      flushSessionNow();
    }, 650);
    return () => window.clearTimeout(id);
  }, [
    activeTab,
    masterVol,
    bypassed,
    sourceMode,
    activeTrackId,
    repeatMode,
    selectedEffectId,
    wooferActive,
    wooferFreqHz,
    wooferGainDb,
    wooferHarmonics,
    wooferDrive,
    wooferPulseHz,
    toneGen,
    bass,
    tremor,
    cabinet,
    surround,
    vocal,
    drums,
    cymbals,
    masterComp,
    eq32Enabled,
    eq32Bands,
    flushSessionNow,
  ]);

  // Keep audio active across tab/window switches and flush exact position when hidden or closing
  useEffect(() => {
    const onVisibility = () => {
      if (document.hidden) {
        flushSessionNow();
      } else {
        acousticEngine.resumeIfNeeded();
      }
    };
    const onPageHide = () => {
      flushSessionNow();
    };
    document.addEventListener('visibilitychange', onVisibility);
    window.addEventListener('pagehide', onPageHide);
    window.addEventListener('beforeunload', onPageHide);
    return () => {
      document.removeEventListener('visibilitychange', onVisibility);
      window.removeEventListener('pagehide', onPageHide);
      window.removeEventListener('beforeunload', onPageHide);
    };
  }, [flushSessionNow]);

  // Load saved song library from IndexedDB on mount and restore last track + timestamp
  useEffect(() => {
    let cancelled = false;
    void (async () => {
      const songs = await listSongsMeta();
      if (cancelled) return;
      setPlaylist(songs);
      if (songs.length === 0) {
        if (latestStateRef.current.sourceMode === 'file') {
          setSourceMode('idle');
          setActiveTrackId(null);
        }
        return;
      }
      const preferredId = latestStateRef.current.activeTrackId;
      const targetMeta = songs.find((s) => s.id === preferredId) ?? songs[songs.length - 1];
      const rec = await getSongFromLibrary(targetMeta.id);
      if (cancelled || !rec) return;

      setActiveTrackId(rec.id);
      setLoadedFileName(rec.name);
      setTrackDuration(rec.duration);
      const restoreAt = preferredId === rec.id ? lastKnownTimeRef.current : 0;
      setSeekInitialTime(restoreAt);
      setSourceMode('file');

      await acousticEngine.loadAudioBlob(rec.blob, rec.name, {
        startAt: restoreAt,
        autoPlay: false,
      });
    })();
    return () => {
      cancelled = true;
    };
  }, []);

  // Switch seamlessly to any track inside the saved IndexedDB library
  const playlistRef = useRef<StoredSongMeta[]>(playlist);
  playlistRef.current = playlist;
  const activeTrackIdRef = useRef<string | null>(activeTrackId);
  activeTrackIdRef.current = activeTrackId;
  const repeatModeRef = useRef<'all' | 'one'>(repeatMode);
  repeatModeRef.current = repeatMode;
  const sourceModeRef = useRef<SourceMode>(sourceMode);
  sourceModeRef.current = sourceMode;
  const musicPlayingRef = useRef<boolean>(musicPlaying);
  musicPlayingRef.current = musicPlaying;

  const playTrackById = useCallback(
    async (trackId: string, startAt = 0, autoPlay = true) => {
      setUploadError('');
      setLoadingTrack(true);
      try {
        const rec = await getSongFromLibrary(trackId);
        if (!rec) {
          setUploadError('Esta canción ya no está disponible.');
          return;
        }
        setActiveTrackId(rec.id);
        setLoadedFileName(rec.name);
        setTrackDuration(rec.duration);
        setSeekInitialTime(startAt);
        lastKnownTimeRef.current = startAt;
        setSourceMode('file');

        const info = await acousticEngine.loadAudioBlob(rec.blob, rec.name, {
          startAt,
          autoPlay,
        });
        if (info.duration > 0) {
          setTrackDuration(info.duration);
          updateSongDuration(rec.id, info.duration);
          setPlaylist((prev) =>
            prev.map((s) => (s.id === rec.id ? { ...s, duration: info.duration } : s))
          );
        }
        flushSessionNow();
      } catch {
        setUploadError('No se pudo reproducir este archivo.');
      } finally {
        setLoadingTrack(false);
      }
    },
    [flushSessionNow]
  );

  const handleNextTrack = useCallback(async () => {
    const ids = playlistRef.current.map((s) => s.id);
    const nextId = getNextTrackId(ids, activeTrackIdRef.current);
    if (!nextId) return;
    await playTrackById(nextId, 0, true);
  }, [playTrackById]);

  const handlePrevTrack = useCallback(async () => {
    const prog = acousticEngine.getMusicProgress();
    if (prog.current > 3) {
      acousticEngine.seekMusic(0);
      lastKnownTimeRef.current = 0;
      setSeekInitialTime(0);
      return;
    }
    const ids = playlistRef.current.map((s) => s.id);
    const prevId = getPrevTrackId(ids, activeTrackIdRef.current);
    if (!prevId) return;
    await playTrackById(prevId, 0, true);
  }, [playTrackById]);

  // Event-driven engine callbacks (auto-advance, duration persist, exact play/pause sync)
  useEffect(() => {
    acousticEngine.setCallbacks({
      onPlayingChange: (playing) => {
        setMusicPlaying(playing);
      },
      onDuration: (dur) => {
        const curId = activeTrackIdRef.current;
        if (dur > 0) {
          setTrackDuration(dur);
          if (curId) {
            updateSongDuration(curId, dur);
            setPlaylist((prev) =>
              prev.map((s) => (s.id === curId ? { ...s, duration: dur } : s))
            );
          }
        }
      },
      onTrackEnded: () => {
        const curId = activeTrackIdRef.current;
        const ids = playlistRef.current.map((s) => s.id);
        if (repeatModeRef.current === 'one' && curId) {
          acousticEngine.seekMusic(0);
          lastKnownTimeRef.current = 0;
          void acousticEngine.playMusic();
          return;
        }
        if (ids.length > 1) {
          const nextId = getNextTrackId(ids, curId);
          if (nextId) {
            void playTrackById(nextId, 0, true);
            return;
          }
        }
        // Single song: loop cleanly from the start
        if (curId) {
          acousticEngine.seekMusic(0);
          lastKnownTimeRef.current = 0;
          void acousticEngine.playMusic();
        }
      },
    });
    return () => {
      acousticEngine.setCallbacks({});
    };
  }, [playTrackById]);

  // Wire OS / lock-screen Media Session controls so background playback stays responsive
  useEffect(() => {
    if (typeof navigator === 'undefined' || !('mediaSession' in navigator)) return;
    const ms = navigator.mediaSession;
    try {
      ms.setActionHandler('play', () => {
        if (sourceModeRef.current === 'file') {
          void acousticEngine.playMusic();
        } else {
          void acousticEngine.startDemoTrack();
        }
      });
      ms.setActionHandler('pause', () => {
        if (sourceModeRef.current === 'file') {
          acousticEngine.pauseMusic();
        } else {
          acousticEngine.stopDemoTrack();
        }
      });
      ms.setActionHandler('previoustrack', () => {
        if (playlistRef.current.length > 0) void handlePrevTrack();
      });
      ms.setActionHandler('nexttrack', () => {
        if (playlistRef.current.length > 0) void handleNextTrack();
      });
    } catch {
      // Ignore unsupported handlers
    }
  }, [handleNextTrack, handlePrevTrack]);

  // Sync all DSP parameters strictly onto the song graph
  useEffect(() => {
    acousticEngine.setMasterVolume(masterVol);
  }, [masterVol]);

  useEffect(() => {
    acousticEngine.setBypassed(bypassed);
  }, [bypassed]);

  useEffect(() => {
    acousticEngine.updateBassParams(bass);
  }, [bass]);

  useEffect(() => {
    acousticEngine.updateCabinetParams(cabinet);
  }, [cabinet]);

  useEffect(() => {
    acousticEngine.updateTremorParams(tremor);
  }, [tremor]);

  useEffect(() => {
    acousticEngine.updateSurroundParams(surround);
  }, [surround]);

  useEffect(() => {
    acousticEngine.updateVocalParams(vocal);
  }, [vocal]);

  useEffect(() => {
    acousticEngine.updateToneResonator(toneGen);
  }, [toneGen]);

  useEffect(() => {
    acousticEngine.updateDrumFilters(drums);
  }, [drums]);

  useEffect(() => {
    acousticEngine.updateCymbalFilters(cymbals);
  }, [cymbals]);

  useEffect(() => {
    acousticEngine.updateMasterCompressor(masterComp);
  }, [masterComp]);

  useEffect(() => {
    acousticEngine.updateEq32Bands(eq32Enabled, eq32Bands);
  }, [eq32Enabled, eq32Bands]);

  useEffect(() => {
    acousticEngine.applyWooferProcessor(wooferActive, selectedWooferPreset, {
      freqHz: wooferFreqHz,
      gainDb: wooferGainDb,
      harmonics: wooferHarmonics,
      drive: wooferDrive,
      pulseHz: wooferPulseHz,
    });
  }, [
    wooferActive,
    selectedWooferPreset,
    wooferFreqHz,
    wooferGainDb,
    wooferHarmonics,
    wooferDrive,
    wooferPulseHz,
  ]);

  const handleUploadClick = () => {
    setUploadError('');
    fileInputRef.current?.click();
  };

  // Multi-file non-blocking upload: streams immediately and saves blobs into IndexedDB in background
  const handleFileChange = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const fileList = e.target.files;
    if (!fileList || fileList.length === 0) return;
    const files = Array.from(fileList);
    e.target.value = '';
    setUploadError('');
    setLoadingTrack(true);

    try {
      const now = Date.now();
      const newMetas: StoredSongMeta[] = files.map((file, idx) => ({
        id: createTrackId(file.name),
        name: file.name,
        mimeType: file.type || 'audio/mpeg',
        size: file.size,
        duration: 0,
        addedAt: now + idx,
      }));

      // 1. Add to visible playlist right away
      setPlaylist((prev) => [...prev, ...newMetas]);

      // 2. Start streaming the first new song immediately (zero PCM decode freeze!)
      const firstFile = files[0];
      const firstMeta = newMetas[0];
      setActiveTrackId(firstMeta.id);
      setLoadedFileName(firstMeta.name);
      setSeekInitialTime(0);
      lastKnownTimeRef.current = 0;
      setTrackDuration(0);
      setSourceMode('file');

      const loadPromise = acousticEngine.loadAudioBlob(firstFile, firstFile.name, {
        startAt: 0,
        autoPlay: true,
      });

      // 3. Persist all uploaded blobs to IndexedDB asynchronously (without blocking playback)
      const savePromises = files.map(async (file, idx) => {
        const meta = newMetas[idx];
        const dur = await probeAudioDuration(file);
        await saveSongToLibrary({ ...meta, duration: dur, blob: file });
        if (dur > 0) {
          setPlaylist((prev) =>
            prev.map((s) => (s.id === meta.id ? { ...s, duration: dur } : s))
          );
          if (idx === 0) setTrackDuration(dur);
        }
      });

      const info = await loadPromise;
      if (info.duration > 0) {
        setTrackDuration(info.duration);
        updateSongDuration(firstMeta.id, info.duration);
        setPlaylist((prev) =>
          prev.map((s) => (s.id === firstMeta.id ? { ...s, duration: info.duration } : s))
        );
      }

      void Promise.allSettled(savePromises).then(() => {
        flushSessionNow();
      });

      showNotice(
        files.length > 1
          ? `${files.length} canciones guardadas · Reproduciendo ${firstFile.name}`
          : `Guardada y reproduciendo: ${firstFile.name}`
      );
    } catch {
      setUploadError('No se pudo abrir este archivo. Prueba con MP3, WAV, OGG o M4A.');
    } finally {
      setLoadingTrack(false);
    }
  };

  const handleDeleteSong = async (trackId: string) => {
    try {
      await deleteSongFromLibrary(trackId);
    } catch {
      // ignore
    }
    const remaining = playlistRef.current.filter((s) => s.id !== trackId);
    setPlaylist(remaining);

    if (activeTrackIdRef.current === trackId) {
      if (remaining.length > 0) {
        await playTrackById(remaining[0].id, 0, musicPlayingRef.current);
      } else {
        acousticEngine.stopMusic();
        setActiveTrackId(null);
        setLoadedFileName('');
        setTrackDuration(0);
        setSeekInitialTime(0);
        lastKnownTimeRef.current = 0;
        setSourceMode('idle');
        flushSessionNow();
      }
    }
    showNotice('Canción eliminada de la lista');
  };

  const handleStartDemo = async () => {
    setUploadError('');
    if (sourceMode === 'demo' && musicPlaying) {
      acousticEngine.stopDemoTrack();
      setMusicPlaying(false);
      return;
    }
    setSourceMode('demo');
    await acousticEngine.startDemoTrack();
    setMusicPlaying(true);
    showNotice('Pista demo reproduciéndose con todos los efectos');
  };

  const handleTogglePlayPause = async () => {
    if (sourceMode === 'idle') {
      if (playlist.length > 0) {
        await playTrackById(playlist[0].id, 0, true);
        return;
      }
      await handleStartDemo();
      return;
    }
    if (sourceMode === 'demo') {
      if (musicPlaying) {
        acousticEngine.stopDemoTrack();
        setMusicPlaying(false);
      } else {
        await acousticEngine.startDemoTrack();
        setMusicPlaying(true);
      }
      return;
    }
    if (sourceMode === 'file') {
      if (musicPlaying) {
        acousticEngine.pauseMusic();
        setMusicPlaying(false);
        flushSessionNow();
      } else {
        await acousticEngine.playMusic();
        setMusicPlaying(true);
      }
    }
  };

  const handleSelectWooferEffect = (preset: WooferEffectPreset) => {
    setSelectedEffectId(preset.id);
    setWooferFreqHz(preset.freqHz);
    setWooferGainDb(preset.gainDb);
    setWooferHarmonics(preset.harmonicRatio);
    setWooferDrive(preset.drive);
    setWooferPulseHz(preset.pulseRateHz);
    setWooferActive(true);
  };

  const handleApplySurfaceFrequency = (freqHz: number, effectId: string) => {
    const preset = WOOFER_EFFECT_PRESETS.find((p) => p.id === effectId) ?? WOOFER_EFFECT_PRESETS[0];
    setSelectedEffectId(preset.id);
    setWooferFreqHz(freqHz);
    setWooferGainDb(preset.gainDb);
    setWooferHarmonics(preset.harmonicRatio);
    setWooferDrive(preset.drive);
    setWooferPulseHz(preset.pulseRateHz);
    setWooferActive(true);
    setToneGen((prev) => ({ ...prev, freqHz, enabled: true }));
    setActiveTab('woofer');
    showNotice(`Aplicado ${freqHz} Hz (${preset.name}) a la canción`);
  };

  const [transferModalOpen, setTransferModalOpen] = useState(false);

  const getCurrentFullSettings = useCallback((): FullDspSettings => ({
    activeTab,
    masterVol,
    bypassed,
    repeatMode,
    woofer: {
      selectedEffectId,
      active: wooferActive,
      freqHz: wooferFreqHz,
      gainDb: wooferGainDb,
      harmonics: wooferHarmonics,
      drive: wooferDrive,
      pulseHz: wooferPulseHz,
    },
    toneGen,
    bass,
    tremor,
    cabinet,
    surround,
    vocal,
    drums,
    cymbals,
    masterComp,
    eq32Enabled,
    eq32Bands,
  }), [
    activeTab,
    masterVol,
    bypassed,
    repeatMode,
    selectedEffectId,
    wooferActive,
    wooferFreqHz,
    wooferGainDb,
    wooferHarmonics,
    wooferDrive,
    wooferPulseHz,
    toneGen,
    bass,
    tremor,
    cabinet,
    surround,
    vocal,
    drums,
    cymbals,
    masterComp,
    eq32Enabled,
    eq32Bands,
  ]);

  const applyFullSettingsToApp = useCallback((next: FullDspSettings, keepTab = false) => {
    if (!keepTab) setActiveTab(next.activeTab);
    setMasterVol(next.masterVol);
    setBypassed(next.bypassed);
    setRepeatMode(next.repeatMode);
    setSelectedEffectId(next.woofer.selectedEffectId);
    setWooferActive(next.woofer.active);
    setWooferFreqHz(next.woofer.freqHz);
    setWooferGainDb(next.woofer.gainDb);
    setWooferHarmonics(next.woofer.harmonics);
    setWooferDrive(next.woofer.drive);
    setWooferPulseHz(next.woofer.pulseHz);
    setToneGen(next.toneGen);
    setBass(next.bass);
    setTremor(next.tremor);
    setCabinet(next.cabinet);
    setSurround(next.surround);
    setVocal(next.vocal);
    setDrums(next.drums);
    setCymbals(next.cymbals);
    setMasterComp(next.masterComp);
    setEq32Enabled(next.eq32Enabled);
    setEq32Bands(next.eq32Bands);
    // Immediately apply every single value & frequency straight onto the live DSP graph!
    acousticEngine.applyFullSettings(next);
  }, []);

  const persistPresetsList = useCallback((nextList: SavedLabPreset[]) => {
    setSavedPresets(nextList);
    try {
      localStorage.setItem(STORAGE_KEY, JSON.stringify(nextList));
    } catch {
      // ignore storage quota
    }
  }, []);

  const handleSavePreset = () => {
    const trimmed = presetNameInput.trim();
    if (!trimmed) {
      showNotice('Escribe un nombre para guardar');
      return;
    }
    const nextPreset = buildFullPresetPayload(trimmed, getCurrentFullSettings());
    const nextList = [nextPreset, ...savedPresets.filter((p) => p.name !== trimmed)].slice(0, 20);
    persistPresetsList(nextList);
    setPresetNameInput('');
    showNotice(`Preset "${trimmed}" guardado con todos los ajustes`);
  };

  const handleLoadPreset = (preset: SavedLabPreset) => {
    const full = presetToFullSettings(preset, activeTab);
    applyFullSettingsToApp(full, true);
    showNotice(`Preset aplicado: ${preset.name}`);
  };

  const handleApplyImportedSettings = (
    result: ImportedSettingsResult,
    saveAsPreset: boolean
  ) => {
    applyFullSettingsToApp(result.settings, false);
    if (saveAsPreset) {
      const mergedMap = new Map<string, SavedLabPreset>();
      for (const p of savedPresets) mergedMap.set(p.name, p);
      for (const p of result.presets) mergedMap.set(p.name, p);
      const importedAsPreset = buildFullPresetPayload(result.name, result.settings);
      mergedMap.set(importedAsPreset.name, importedAsPreset);
      const nextList = [
        importedAsPreset,
        ...Array.from(mergedMap.values()).filter((p) => p.name !== importedAsPreset.name),
      ].slice(0, 20);
      persistPresetsList(nextList);
    }
    window.setTimeout(() => flushSessionNow(), 50);
    showNotice(`Ajustes aplicados: "${result.name}"`);
  };

  const handleToggleRouting = (mode: RoutingMode) => {
    setBass((prev) => ({ ...prev, routingMode: mode }));
    showNotice(
      mode === 'classic_ducking'
        ? 'Modo clásico: escucha cómo el grave baja la voz'
        : 'Modo paralelo: voz protegida del subwoofer'
    );
  };

  const handleResetAllToZero = () => {
    setWooferActive(false);
    setWooferGainDb(0);
    setWooferHarmonics(0);
    setWooferDrive(0);
    setWooferPulseHz(0);
    setToneGen(DEFAULT_TONE_GEN);
    setBass(DEFAULT_BASS_BUS);
    setTremor(DEFAULT_TREMOR);
    setCabinet(DEFAULT_CABINET);
    setSurround(DEFAULT_SURROUND);
    setVocal(DEFAULT_VOCAL_PARAMS);
    setDrums(DEFAULT_DRUMS);
    setCymbals(DEFAULT_CYMBALS);
    setMasterComp(DEFAULT_MASTER_COMP);
    setEq32Enabled(false);
    setEq32Bands(DEFAULT_EQ_32_BANDS.map((b) => ({ ...b })));
    setBypassed(false);
    showNotice('Todos los efectos restablecidos en 0 (tu lista sigue guardada)');
  };

  const activeFocusFreq = toneGen.enabled ? toneGen.freqHz : wooferFreqHz;

  return (
    <div className="min-h-screen bg-[#0B0D11] text-[#E6E9EF] flex flex-col">
      {/* Strict 3-Zone Top Bar Contract */}
      <header className="sticky top-0 z-30 bg-[#0B0D11] border-b border-white/[0.08]">
        <div className="max-w-[1440px] mx-auto px-4 lg:px-6 h-14 flex items-center justify-between gap-4 lg:gap-8">
          <button
            type="button"
            onClick={() => setActiveTab('woofer')}
            className="font-display text-lg font-bold tracking-tight text-[#F5F7FA] whitespace-nowrap shrink-0"
          >
            VibraLab
          </button>

          <nav
            aria-label="Secciones del laboratorio"
            className="hidden md:flex items-center gap-6 text-sm font-medium"
          >
            {NAV_TABS.map((tab) => (
              <button
                key={tab.id}
                type="button"
                onClick={() => setActiveTab(tab.id)}
                className={`whitespace-nowrap shrink-0 pb-0.5 transition-colors border-b-2 ${
                  activeTab === tab.id
                    ? 'text-amber-400 border-amber-400'
                    : 'text-[#9AA3B5] border-transparent hover:text-[#F1F3F7]'
                }`}
              >
                {tab.label}
              </button>
            ))}
          </nav>

          <button
            type="button"
            onClick={handleUploadClick}
            className="px-4 py-2 rounded-md bg-amber-500 text-[#0B0D11] hover:bg-amber-400 text-xs font-semibold inline-flex items-center gap-1.5 whitespace-nowrap shrink-0 transition-colors"
          >
            <Upload className="w-3.5 h-3.5" />
            Subir canción
          </button>
        </div>

        {/* Mobile Tab Strip */}
        <nav
          aria-label="Navegación móvil"
          className="flex md:hidden items-center gap-1 px-3 py-1.5 border-t border-white/[0.06] overflow-x-auto studio-scroll"
        >
          {NAV_TABS.map((tab) => (
            <button
              key={tab.id}
              type="button"
              onClick={() => setActiveTab(tab.id)}
              className={`px-3 py-1 rounded text-xs font-medium whitespace-nowrap shrink-0 transition-colors ${
                activeTab === tab.id
                  ? 'bg-amber-500 text-[#0B0D11]'
                  : 'text-[#9AA3B5] hover:text-[#F1F3F7]'
              }`}
            >
              {tab.label}
            </button>
          ))}
        </nav>
      </header>

      {/* Live Dual Spectrum / Oscilloscope / Vocal Protection Deck */}
      <SpectrumDeck
        audioRunning={musicPlaying}
        bypassed={bypassed}
        routingMode={bass.routingMode}
        activeFreqHz={activeFocusFreq}
        antiDucking={bass.antiDucking}
        onToggleRouting={handleToggleRouting}
      />

      {/* Song Transport Bar & Persistent Library */}
      <section
        aria-label="Reproductor de canción y lista guardada"
        className="bg-[#0F1218] border-b border-white/[0.06]"
      >
        <div className="max-w-[1440px] mx-auto px-4 lg:px-6 py-2.5 flex flex-col gap-2">
          <div className="flex flex-wrap items-center justify-between gap-3">
            <div className="flex flex-wrap items-center gap-2">
              {playlist.length > 0 && (
                <button
                  type="button"
                  onClick={() => void handlePrevTrack()}
                  className="p-1.5 rounded border border-white/[0.12] bg-[#161A23] text-[#C5CBD6] hover:text-white transition-colors"
                  title="Canción anterior"
                  aria-label="Canción anterior"
                >
                  <SkipBack className="w-3.5 h-3.5" />
                </button>
              )}

              <button
                type="button"
                onClick={() => void handleTogglePlayPause()}
                disabled={loadingTrack}
                className="px-3 py-1.5 rounded bg-amber-500 text-[#0B0D11] hover:bg-amber-400 disabled:opacity-60 text-xs font-semibold inline-flex items-center gap-1.5 whitespace-nowrap transition-colors"
              >
                {musicPlaying ? <Pause className="w-3.5 h-3.5" /> : <Play className="w-3.5 h-3.5" />}
                {musicPlaying ? 'Pausar' : sourceMode === 'idle' ? 'Escuchar demo' : 'Reproducir'}
              </button>

              {playlist.length > 0 && (
                <>
                  <button
                    type="button"
                    onClick={() => void handleNextTrack()}
                    className="p-1.5 rounded border border-white/[0.12] bg-[#161A23] text-[#C5CBD6] hover:text-white transition-colors"
                    title="Siguiente canción"
                    aria-label="Siguiente canción"
                  >
                    <SkipForward className="w-3.5 h-3.5" />
                  </button>

                  <button
                    type="button"
                    onClick={() => setRepeatMode((prev) => (prev === 'all' ? 'one' : 'all'))}
                    className={`p-1.5 rounded border transition-colors ${
                      repeatMode === 'one'
                        ? 'border-amber-500/70 bg-amber-500/15 text-amber-300'
                        : 'border-white/[0.12] bg-[#161A23] text-[#C5CBD6] hover:text-white'
                    }`}
                    title={repeatMode === 'one' ? 'Repetir canción actual' : 'Repetir toda la lista'}
                    aria-label={repeatMode === 'one' ? 'Repetir una canción' : 'Repetir lista'}
                  >
                    {repeatMode === 'one' ? (
                      <Repeat1 className="w-3.5 h-3.5" />
                    ) : (
                      <Repeat className="w-3.5 h-3.5" />
                    )}
                  </button>

                  <button
                    type="button"
                    onClick={() => setPlaylistOpen((prev) => !prev)}
                    className={`px-2.5 py-1.5 rounded border text-xs font-medium inline-flex items-center gap-1 whitespace-nowrap transition-colors ${
                      playlistOpen
                        ? 'border-amber-500/70 bg-amber-500/15 text-amber-300'
                        : 'border-white/[0.12] bg-[#161A23] text-[#C5CBD6] hover:text-white'
                    }`}
                    aria-expanded={playlistOpen}
                  >
                    <ListMusic className="w-3.5 h-3.5" />
                    Lista ({playlist.length})
                  </button>
                </>
              )}

              <button
                type="button"
                onClick={() => void handleStartDemo()}
                className={`px-2.5 py-1.5 rounded border text-xs font-medium inline-flex items-center gap-1 whitespace-nowrap transition-colors ${
                  sourceMode === 'demo' && musicPlaying
                    ? 'border-amber-500/70 bg-amber-500/15 text-amber-300'
                    : 'border-white/[0.12] bg-[#161A23] text-[#C5CBD6] hover:text-white'
                }`}
              >
                <Music className="w-3 h-3" />
                Pista demo
              </button>

              <button
                type="button"
                onClick={() => setBypassed((prev) => !prev)}
                className={`px-2.5 py-1.5 rounded border text-xs font-medium inline-flex items-center gap-1 whitespace-nowrap transition-colors ${
                  bypassed
                    ? 'border-sky-400/70 bg-sky-500/20 text-sky-300'
                    : 'border-white/[0.12] bg-[#161A23] text-[#C5CBD6] hover:text-white'
                }`}
                title="Comparar canción original vs canción con efectos"
              >
                <ArrowLeftRight className="w-3 h-3" />
                {bypassed ? 'Original (sin efectos)' : 'Con efectos'}
              </button>

              <button
                type="button"
                onClick={handleResetAllToZero}
                className="px-2.5 py-1.5 rounded border border-white/[0.12] bg-[#161A23] text-[#C5CBD6] hover:text-white text-xs font-medium inline-flex items-center gap-1 whitespace-nowrap transition-colors"
                title="Poner todos los efectos y ajustes en 0"
              >
                <RotateCcw className="w-3 h-3" />
                Todo en 0
              </button>

              <input
                ref={fileInputRef}
                type="file"
                accept="audio/*"
                multiple
                onChange={handleFileChange}
                className="hidden"
                aria-label="Subir una o varias canciones de audio"
              />

              {uploadError ? (
                <span className="text-xs text-rose-400">{uploadError}</span>
              ) : statusNotice ? (
                <span className="text-xs font-mono text-amber-300">{statusNotice}</span>
              ) : sourceMode === 'file' && loadedFileName ? (
                <span className="text-xs font-mono text-[#E6E9EF] truncate max-w-[210px]" title={loadedFileName}>
                  {loadedFileName}
                </span>
              ) : (
                <span className="text-xs text-[#7B8498]">
                  Sube tus canciones (se guardan en tu dispositivo) o pulsa Pista demo
                </span>
              )}
            </div>

            <div className="flex flex-wrap items-center gap-4">
              <div className="flex items-center gap-2">
                <Volume2 className="w-3.5 h-3.5 text-[#9AA3B5]" />
                <label htmlFor="master-vol" className="text-xs text-[#9AA3B5] whitespace-nowrap">
                  Maestro
                </label>
                <input
                  id="master-vol"
                  type="range"
                  min={0}
                  max={1.25}
                  step={0.01}
                  value={masterVol}
                  onChange={(e) => setMasterVol(parseFloat(e.target.value))}
                  className="studio-slider w-24"
                />
                <span className="font-mono text-xs tabular-nums text-[#E6E9EF] w-9 text-right">
                  {Math.round(masterVol * 100)}%
                </span>
              </div>

              <div className="flex items-center gap-1.5">
                <input
                  type="text"
                  placeholder="Guardar preset..."
                  value={presetNameInput}
                  onChange={(e) => setPresetNameInput(e.target.value)}
                  onKeyDown={(e) => {
                    if (e.key === 'Enter') handleSavePreset();
                  }}
                  aria-label="Nombre del preset"
                  className="w-36 px-2.5 py-1 rounded bg-[#0B0D11] border border-white/[0.1] text-xs text-[#E6E9EF] placeholder:text-[#5F6778] focus:outline-none focus:border-amber-500"
                />
                <button
                  type="button"
                  onClick={handleSavePreset}
                  className="px-2.5 py-1 rounded border border-white/[0.12] bg-[#161A23] hover:bg-[#1E2330] text-xs text-[#E6E9EF] inline-flex items-center gap-1 whitespace-nowrap"
                >
                  <Bookmark className="w-3 h-3 text-amber-400" />
                  Guardar
                </button>
                {savedPresets.length > 0 && (
                  <select
                    aria-label="Cargar preset guardado"
                    defaultValue=""
                    onChange={(e) => {
                      const found = savedPresets.find((p) => p.name === e.target.value);
                      if (found) handleLoadPreset(found);
                      e.target.value = '';
                    }}
                    className="px-2 py-1 rounded bg-[#0B0D11] border border-white/[0.1] text-xs text-[#C5CBD6] max-w-[130px]"
                  >
                    <option value="" disabled>
                      Cargar ({savedPresets.length})
                    </option>
                    {savedPresets.map((p) => (
                      <option key={p.name} value={p.name}>
                        {p.name}
                      </option>
                    ))}
                  </select>
                )}
                <button
                  type="button"
                  onClick={() => setTransferModalOpen(true)}
                  className="px-2.5 py-1 rounded border border-amber-500/40 bg-amber-500/10 hover:bg-amber-500/20 text-xs text-amber-300 inline-flex items-center gap-1 whitespace-nowrap transition-colors"
                  title="Exportar o importar todos los ajustes, frecuencias y presets"
                >
                  <SlidersHorizontal className="w-3 h-3" />
                  Exportar / Importar
                </button>
              </div>
            </div>
          </div>

          {/* Isolated seek progress bar so playback ticks never re-render App */}
          {sourceMode === 'file' && (
            <SongSeekBar
              activeTrackId={activeTrackId}
              knownDuration={trackDuration}
              initialTime={seekInitialTime}
              musicPlaying={musicPlaying}
              onSeekCommit={(sec) => {
                lastKnownTimeRef.current = sec;
              }}
            />
          )}

          {/* Collapsible persistent song library drawer */}
          {playlistOpen && playlist.length > 0 && (
            <div className="mt-1 rounded-md border border-white/[0.08] bg-[#0B0D11] overflow-hidden">
              <div className="px-3 py-1.5 border-b border-white/[0.06] flex items-center justify-between text-[11px] text-[#9AA3B5]">
                <span>Canciones guardadas en este navegador</span>
                <button
                  type="button"
                  onClick={handleUploadClick}
                  className="text-amber-400 hover:text-amber-300 font-medium"
                >
                  + Agregar más
                </button>
              </div>
              <ul className="max-h-48 overflow-y-auto studio-scroll divide-y divide-white/[0.05]">
                {playlist.map((song, idx) => {
                  const isCurrent = sourceMode === 'file' && song.id === activeTrackId;
                  return (
                    <li
                      key={song.id}
                      className={`px-3 py-2 flex items-center justify-between gap-3 text-xs transition-colors ${
                        isCurrent ? 'bg-amber-500/10 text-amber-300' : 'text-[#C5CBD6] hover:bg-white/[0.03]'
                      }`}
                    >
                      <button
                        type="button"
                        onClick={() => void playTrackById(song.id, 0, true)}
                        className="flex-1 min-w-0 flex items-center gap-2 text-left"
                      >
                        <span className="font-mono text-[10px] text-[#7B8498] w-5 shrink-0">
                          {String(idx + 1).padStart(2, '0')}
                        </span>
                        <span className="truncate font-medium">{song.name}</span>
                      </button>
                      <div className="flex items-center gap-3 shrink-0">
                        <span className="hidden sm:inline font-mono text-[10px] text-[#7B8498] tabular-nums">
                          {song.duration > 0 ? formatSongTime(song.duration) : '--:--'} · {formatBytes(song.size)}
                        </span>
                        <button
                          type="button"
                          onClick={() => void handleDeleteSong(song.id)}
                          className="p-1 rounded text-[#7B8498] hover:text-rose-400 transition-colors"
                          title="Eliminar canción"
                          aria-label={`Eliminar ${song.name}`}
                        >
                          <Trash2 className="w-3.5 h-3.5" />
                        </button>
                      </div>
                    </li>
                  );
                })}
              </ul>
            </div>
          )}
        </div>
      </section>

      {/* Main Workspace Viewport */}
      <main className="flex-1 max-w-[1440px] w-full mx-auto px-4 lg:px-6 py-6">
        {activeTab === 'woofer' && (
          <WooferPanel
            selectedEffectId={selectedEffectId}
            wooferActive={wooferActive}
            wooferFreqHz={wooferFreqHz}
            wooferGainDb={wooferGainDb}
            wooferHarmonics={wooferHarmonics}
            wooferDrive={wooferDrive}
            wooferPulseHz={wooferPulseHz}
            onSelectEffect={handleSelectWooferEffect}
            onToggleWooferActive={setWooferActive}
            onWooferOverrideChange={(patch) => {
              if (patch.freqHz !== undefined) setWooferFreqHz(patch.freqHz);
              if (patch.gainDb !== undefined) setWooferGainDb(patch.gainDb);
              if (patch.harmonics !== undefined) setWooferHarmonics(patch.harmonics);
              if (patch.drive !== undefined) setWooferDrive(patch.drive);
              if (patch.pulseHz !== undefined) setWooferPulseHz(patch.pulseHz);
            }}
            toneGen={toneGen}
            onChangeToneGen={(patch) => setToneGen((prev) => ({ ...prev, ...patch }))}
            bass={bass}
            onChangeBass={(patch) => setBass((prev) => ({ ...prev, ...patch }))}
            tremor={tremor}
            onChangeTremor={(patch) => setTremor((prev) => ({ ...prev, ...patch }))}
            cabinet={cabinet}
            onChangeCabinet={(patch) => setCabinet((prev) => ({ ...prev, ...patch }))}
          />
        )}

        {activeTab === 'surround' && (
          <SurroundPanel
            surround={surround}
            onChangeSurround={(patch) => setSurround((prev) => ({ ...prev, ...patch }))}
          />
        )}

        {activeTab === 'drums' && (
          <DrumsPanel
            drums={drums}
            cymbals={cymbals}
            onUpdateDrum={(id, patch) =>
              setDrums((prev) => prev.map((d) => (d.id === id ? { ...d, ...patch } : d)))
            }
            onUpdateCymbal={(id, patch) =>
              setCymbals((prev) => prev.map((c) => (c.id === id ? { ...c, ...patch } : c)))
            }
            onResetDrums={() => setDrums(DEFAULT_DRUMS)}
            onResetCymbals={() => setCymbals(DEFAULT_CYMBALS)}
          />
        )}

        {activeTab === 'voices' && (
          <VoicesPanel
            vocal={vocal}
            onChangeVocal={(id: VocalControlId, val: number) =>
              setVocal((prev) => ({ ...prev, [id]: val }))
            }
            onReplaceVocal={setVocal}
          />
        )}

        {activeTab === 'eq' && (
          <CompressorEqPanel
            masterComp={masterComp}
            onChangeMasterComp={(patch) => setMasterComp((prev) => ({ ...prev, ...patch }))}
            onReplaceMasterComp={setMasterComp}
            eq32Enabled={eq32Enabled}
            onToggleEq32Enabled={setEq32Enabled}
            eq32Bands={eq32Bands}
            onUpdateEq32Band={(index, patch) =>
              setEq32Bands((prev) => prev.map((b) => (b.index === index ? { ...b, ...patch } : b)))
            }
            onReplaceEq32Bands={(next, enabled) => {
              setEq32Bands(next);
              setEq32Enabled(enabled);
            }}
          />
        )}

        {activeTab === 'guide' && (
          <GuidePanel
            routingMode={bass.routingMode}
            onTestSurfaceFrequency={handleApplySurfaceFrequency}
            onToggleRouting={handleToggleRouting}
          />
        )}
      </main>

      <footer className="border-t border-white/[0.06] py-4 text-center text-xs text-[#7B8498]">
        VibraLab · Procesador paralelo de audio para canciones
      </footer>

      <SettingsTransferModal
        open={transferModalOpen}
        onClose={() => setTransferModalOpen(false)}
        currentSettings={getCurrentFullSettings()}
        savedPresets={savedPresets}
        onApplyImported={handleApplyImportedSettings}
      />
    </div>
  );
}
