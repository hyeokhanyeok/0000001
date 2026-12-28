import type {
  AppTab,
  BassBusParams,
  CabinetParams,
  CymbalParams,
  DrumParams,
  Eq32Band,
  MasterCompressorParams,
  SourceMode,
  SurroundParams,
  ToneGeneratorParams,
  TremorParams,
  VocalParams,
} from './types';

export interface StoredSongRecord {
  id: string;
  name: string;
  mimeType: string;
  size: number;
  duration: number;
  addedAt: number;
  blob: Blob;
}

export interface StoredSongMeta {
  id: string;
  name: string;
  mimeType: string;
  size: number;
  duration: number;
  addedAt: number;
}

export interface PersistedSessionState {
  version: 2;
  activeTab: AppTab;
  masterVol: number;
  bypassed: boolean;
  sourceMode: SourceMode;
  activeTrackId: string | null;
  lastTrackTime: number;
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

const DB_NAME = 'vibralab_song_library_v1';
const DB_VERSION = 1;
const STORE_NAME = 'songs';
export const SESSION_STORAGE_KEY = 'vibralab_session_v2';

export function createTrackId(name: string): string {
  const safe = name.slice(0, 12).replace(/[^a-zA-Z0-9]/g, '').toLowerCase() || 'track';
  const rand = Math.random().toString(36).slice(2, 8);
  return `${safe}-${Date.now()}-${rand}`;
}

export function getNextTrackId(ids: string[], currentId: string | null): string | null {
  if (ids.length === 0) return null;
  if (!currentId) return ids[0];
  const idx = ids.indexOf(currentId);
  if (idx === -1) return ids[0];
  return ids[(idx + 1) % ids.length];
}

export function getPrevTrackId(ids: string[], currentId: string | null): string | null {
  if (ids.length === 0) return null;
  if (!currentId) return ids[ids.length - 1];
  const idx = ids.indexOf(currentId);
  if (idx === -1) return ids[0];
  return ids[(idx - 1 + ids.length) % ids.length];
}

export function isValidSessionState(raw: unknown): raw is PersistedSessionState {
  if (!raw || typeof raw !== 'object') return false;
  const obj = raw as Record<string, unknown>;
  return (
    obj.version === 2 &&
    typeof obj.activeTab === 'string' &&
    typeof obj.masterVol === 'number' &&
    Number.isFinite(obj.masterVol) &&
    typeof obj.woofer === 'object' &&
    obj.woofer !== null &&
    typeof obj.bass === 'object' &&
    obj.bass !== null &&
    typeof obj.vocal === 'object' &&
    obj.vocal !== null &&
    Array.isArray(obj.drums) &&
    Array.isArray(obj.cymbals) &&
    Array.isArray(obj.eq32Bands) &&
    obj.eq32Bands.length === 32
  );
}

export function loadSessionState(): PersistedSessionState | null {
  try {
    const raw = localStorage.getItem(SESSION_STORAGE_KEY);
    if (!raw) return null;
    const parsed = JSON.parse(raw);
    return isValidSessionState(parsed) ? parsed : null;
  } catch {
    return null;
  }
}

export function saveSessionState(state: PersistedSessionState): void {
  try {
    localStorage.setItem(SESSION_STORAGE_KEY, JSON.stringify(state));
  } catch {
    // Ignore quota / private browsing errors
  }
}

let cachedDbPromise: Promise<IDBDatabase> | null = null;

function openDb(): Promise<IDBDatabase> {
  if (cachedDbPromise) return cachedDbPromise;
  cachedDbPromise = new Promise((resolve, reject) => {
    if (typeof indexedDB === 'undefined') {
      cachedDbPromise = null;
      reject(new Error('IndexedDB unavailable'));
      return;
    }
    const req = indexedDB.open(DB_NAME, DB_VERSION);
    req.onupgradeneeded = () => {
      const db = req.result;
      if (!db.objectStoreNames.contains(STORE_NAME)) {
        const store = db.createObjectStore(STORE_NAME, { keyPath: 'id' });
        store.createIndex('addedAt', 'addedAt', { unique: false });
      }
    };
    req.onsuccess = () => {
      const db = req.result;
      db.onclose = () => {
        cachedDbPromise = null;
      };
      resolve(db);
    };
    req.onerror = () => {
      cachedDbPromise = null;
      reject(req.error ?? new Error('Failed to open IndexedDB'));
    };
  });
  return cachedDbPromise;
}

export async function saveSongToLibrary(record: StoredSongRecord): Promise<void> {
  const db = await openDb();
  return new Promise((resolve, reject) => {
    const tx = db.transaction(STORE_NAME, 'readwrite');
    tx.objectStore(STORE_NAME).put(record);
    tx.oncomplete = () => resolve();
    tx.onerror = () => reject(tx.error ?? new Error('Failed to save song'));
  });
}

export async function listSongsMeta(): Promise<StoredSongMeta[]> {
  try {
    const db = await openDb();
    return await new Promise((resolve, reject) => {
      const tx = db.transaction(STORE_NAME, 'readonly');
      const req = tx.objectStore(STORE_NAME).getAll();
      req.onsuccess = () => {
        const rows = (req.result as StoredSongRecord[]) || [];
        rows.sort((a, b) => a.addedAt - b.addedAt);
        resolve(
          rows.map(({ id, name, mimeType, size, duration, addedAt }) => ({
            id,
            name,
            mimeType,
            size,
            duration,
            addedAt,
          }))
        );
      };
      req.onerror = () => reject(req.error ?? new Error('Failed to list songs'));
    });
  } catch {
    return [];
  }
}

export async function getSongFromLibrary(id: string): Promise<StoredSongRecord | null> {
  try {
    const db = await openDb();
    return await new Promise((resolve, reject) => {
      const tx = db.transaction(STORE_NAME, 'readonly');
      const req = tx.objectStore(STORE_NAME).get(id);
      req.onsuccess = () => resolve((req.result as StoredSongRecord) ?? null);
      req.onerror = () => reject(req.error ?? new Error('Failed to read song'));
    });
  } catch {
    return null;
  }
}

export async function deleteSongFromLibrary(id: string): Promise<void> {
  const db = await openDb();
  return new Promise((resolve, reject) => {
    const tx = db.transaction(STORE_NAME, 'readwrite');
    tx.objectStore(STORE_NAME).delete(id);
    tx.oncomplete = () => resolve();
    tx.onerror = () => reject(tx.error ?? new Error('Failed to delete song'));
  });
}

export function updateSongDuration(id: string, duration: number): void {
  if (!Number.isFinite(duration) || duration <= 0) return;
  void getSongFromLibrary(id).then((rec) => {
    if (!rec) return;
    if (Math.abs(rec.duration - duration) < 0.2) return;
    return saveSongToLibrary({ ...rec, duration });
  });
}

/**
 * Probes an audio File/Blob duration using a lightweight detached <audio> metadata load
 * (never decodes full PCM into RAM!).
 */
export function probeAudioDuration(blob: Blob): Promise<number> {
  return new Promise((resolve) => {
    const url = URL.createObjectURL(blob);
    const audio = document.createElement('audio');
    audio.preload = 'metadata';
    const done = (dur: number) => {
      URL.revokeObjectURL(url);
      audio.src = '';
      resolve(Number.isFinite(dur) && dur > 0 ? dur : 0);
    };
    const timer = window.setTimeout(() => done(0), 3500);
    audio.onloadedmetadata = () => {
      window.clearTimeout(timer);
      done(audio.duration);
    };
    audio.onerror = () => {
      window.clearTimeout(timer);
      done(0);
    };
    audio.src = url;
  });
}

export function formatBytes(bytes: number): string {
  if (bytes < 1024 * 1024) return `${Math.max(1, Math.round(bytes / 1024))} KB`;
  return `${(bytes / (1024 * 1024)).toFixed(1)} MB`;
}
