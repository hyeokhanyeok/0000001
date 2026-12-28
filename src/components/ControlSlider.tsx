import React from 'react';

interface ControlSliderProps {
  id: string;
  label: string;
  value: number;
  min: number;
  max: number;
  step?: number;
  unit?: string;
  hint?: string;
  variant?: 'amber' | 'vocal';
  numberBadge?: number;
  defaultValue?: number;
  formatValue?: (val: number) => string;
  onChange: (value: number) => void;
}

export const ControlSlider: React.FC<ControlSliderProps> = ({
  id,
  label,
  value,
  min,
  max,
  step = 1,
  unit = '',
  hint,
  variant = 'amber',
  numberBadge,
  defaultValue,
  formatValue,
  onChange,
}) => {
  const displayValue = formatValue
    ? formatValue(value)
    : Number.isInteger(step)
      ? `${Math.round(value)}`
      : value.toFixed(1);

  return (
    <div className="flex flex-col gap-1.5 min-w-0">
      <div className="flex items-baseline justify-between gap-2 min-w-0">
        <label
          htmlFor={id}
          className="text-xs font-medium text-[#C5CBD6] truncate flex items-center gap-1.5"
          title={hint ?? label}
        >
          {numberBadge !== undefined && (
            <span className="font-mono text-[10px] text-[#7B8498] tabular-nums shrink-0">
              {String(numberBadge).padStart(2, '0')}.
            </span>
          )}
          <span className="truncate">{label}</span>
        </label>
        <span className="font-mono text-xs tabular-nums text-[#E6E9EF] shrink-0">
          {displayValue}
          {unit && <span className="text-[10px] text-[#7B8498] ml-0.5">{unit}</span>}
        </span>
      </div>
      <input
        id={id}
        type="range"
        min={min}
        max={max}
        step={step}
        value={value}
        onChange={(e) => onChange(parseFloat(e.target.value))}
        onDoubleClick={() => {
          if (defaultValue !== undefined) onChange(defaultValue);
        }}
        className={`studio-slider ${variant === 'vocal' ? 'vocal-slider' : ''}`}
        aria-label={`${label} (${displayValue}${unit})`}
      />
      {hint && (
        <p className="text-[11px] leading-snug text-[#7B8498] line-clamp-1">{hint}</p>
      )}
    </div>
  );
};
