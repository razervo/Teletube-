import React from 'react';

interface TeleTubeLogoProps {
  size?: number;
  className?: string;
  variant?: 'brand' | 'obsidian';
}

/**
 * Unmistakable TeleTube hybrid emblem: rounded YouTube play triangle
 * layered cleanly beneath a soaring folded Telegram paper airplane.
 */
export function TeleTubeLogo({ size = 28, className = '', variant = 'obsidian' }: TeleTubeLogoProps) {
  const isObsidian = variant === 'obsidian';

  return (
    <svg
      width={size}
      height={size}
      viewBox="0 0 108 108"
      fill="none"
      aria-hidden="true"
      className={className}
    >
      <defs>
        <linearGradient id={`tt_bg_${variant}`} x1="16" y1="8" x2="92" y2="100" gradientUnits="userSpaceOnUse">
          <stop offset="0%" stopColor={isObsidian ? '#25252B' : '#FF244D'} />
          <stop offset="100%" stopColor={isObsidian ? '#0D0D10' : '#B80025'} />
        </linearGradient>
      </defs>

      {/* Rounded anodized squircle badge */}
      <rect
        x="2"
        y="2"
        width="104"
        height="104"
        rx="26"
        fill={`url(#tt_bg_${variant})`}
        stroke={isObsidian ? 'rgba(255,255,255,0.16)' : 'rgba(255,255,255,0.2)'}
        strokeWidth="2"
      />

      {/* Base rounded YouTube play triangle silhouette */}
      <path
        d="M32.5 29.5 C32.5 24.4 38.1 21.2 42.5 23.8 L76.5 43.9 C80.8 46.5 80.8 52.8 76.5 55.4 L42.5 75.5 C38.1 78.1 32.5 74.9 32.5 69.8 Z"
        fill={isObsidian ? '#F5F5F7' : '#FFFFFF'}
        transform="translate(0, 4)"
      />

      {/* Subtle obsidian cutout shadow separating plane from play triangle */}
      <path
        d="M19 56.5 L83.5 31 L63.5 81 L49.5 67.5 L41.5 77.5 L38 61.5 Z"
        fill={isObsidian ? '#0D0D10' : '#8F001D'}
        fillOpacity={isObsidian ? '0.94' : '0.45'}
      />

      {/* Telegram paper plane soaring through the play button */}
      {/* Upper crisp alabaster wing */}
      <path
        d="M22.5 56 L80.5 33.5 L43.5 59.5 Z"
        fill="#FFFFFF"
      />
      {/* Cool ice-blue inner folded valley */}
      <path
        d="M43.5 59.5 L80.5 33.5 L47.2 71.5 L43.5 59.5 Z"
        fill="#7DD3FC"
      />
      {/* Lower right wing with subtle rose trailing fold edge */}
      <path
        d="M47.2 71.5 L80.5 33.5 L61.5 77.5 L50.5 67.5 Z"
        fill={isObsidian ? '#F5F5F7' : '#FFFFFF'}
      />
      {/* Crisp subtle signal-rose lower edge accent */}
      <path
        d="M47.2 71.5 L50.5 67.5 L61.5 77.5 L80.5 33.5 L63.2 79.4 L49.2 68.8 Z"
        fill="#E11D48"
        fillOpacity={isObsidian ? '0.92' : '0.85'}
      />
      {/* Deep inner fold line for origami depth */}
      <path
        d="M43.5 59.5 L47.2 71.5 L51.4 66.2 Z"
        fill="#1D4E68"
        fillOpacity="0.65"
      />
    </svg>
  );
}
