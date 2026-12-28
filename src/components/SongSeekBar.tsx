import React, { useEffect, useState } from 'react';
import { acousticEngine } from '../audio/engine';

interface SongSeekBarProps {
  activeTrackId: string | null;
  knownDuration: number;
  initialTime: number;
  musicPlaying: boolean;
  onSeekCommit?: (seconds: number) => void;
}

export function formatSongTime(sec: number): string {
  if (!Number.isFinite(sec) || sec < 0) return '0:00';
  const m = Math.floor(sec / 60);
  const s = Math.floor(sec % 60);
  return `${m}:${String(s).padStart(2, '0')}`;
}

/**
 * Isolated seek bar so playback time ticks never re-render the entire App
 * (32 EQ sliders, 24 vocal controls, 18 woofer cards stay completely untouched).
 */
export const SongSeekBar: React.FC<SongSeekBarProps> = ({
  activeTrackId,
  knownDuration,
  initialTime,
  musicPlaying,
  onSeekCommit,
}) => {
  const [current, setCurrent] = useState(initialTime);
  const [duration, setDuration] = useState(knownDuration);

  useEffect(() => {
    setCurrent(initialTime);
  }, [activeTrackId, initialTime]);

  useEffect(() => {
    if (knownDuration > 0) setDuration(knownDuration);
  }, [knownDuration, activeTrackId]);

  useEffect(() => {
    const syncNow = () => {
      const p = acousticEngine.getMusicProgress();
      setCurrent(p.current);
      if (p.duration > 0) setDuration(p.duration);
    };

    syncNow();
    if (!musicPlaying) return;

    const tick = () => {
      if (!document.hidden) syncNow();
    };
    const id = window.setInterval(tick, 450);
    const onVis = () => {
      if (!document.hidden) syncNow();
    };
    document.addEventListener('visibilitychange', onVis);
    return () => {
      window.clearInterval(id);
      document.removeEventListener('visibilitychange', onVis);
    };
  }, [musicPlaying, activeTrackId]);

  if (duration <= 0) return null;

  return (
    <div className="flex items-center gap-3 pt-1">
      <span className="font-mono text-[11px] tabular-nums text-[#9AA3B5] w-10">
        {formatSongTime(current)}
      </span>
      <input
        type="range"
        min={0}
        max={duration}
        step={0.1}
        value={Math.min(current, duration)}
        onChange={(e) => {
          const next = parseFloat(e.target.value);
          setCurrent(next);
          acousticEngine.seekMusic(next);
          onSeekCommit?.(next);
        }}
        aria-label="Posición de la canción"
        className="studio-slider flex-1"
      />
      <span className="font-mono text-[11px] tabular-nums text-[#9AA3B5] w-10 text-right">
        {formatSongTime(duration)}
      </span>
    </div>
  );
};
