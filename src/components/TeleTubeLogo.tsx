import React from 'react';

interface TeleTubeLogoProps {
  size?: number;
  className?: string;
  variant?: 'brand' | 'obsidian';
}

/**
 * Unmistakable TeleTube hybrid emblem: crisp white rounded-square YouTube badge
 * centered with a right-pointing YouTube-red Telegram paper airplane shaped like a Play button.
 */
export function TeleTubeLogo({ size = 28, className = '' }: TeleTubeLogoProps) {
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
        <linearGradient id="tt_white_box" x1="16" y1="8" x2="92" y2="100" gradientUnits="userSpaceOnUse">
          <stop offset="0%" stopColor="#FFFFFF" />
          <stop offset="100%" stopColor="#F4F4F7" />
        </linearGradient>
        <linearGradient id="tt_red_plane" x1="28" y1="30" x2="82" y2="76" gradientUnits="userSpaceOnUse">
          <stop offset="0%" stopColor="#FF1A40" />
          <stop offset="100%" stopColor="#D90429" />
        </linearGradient>
      </defs>

      {/* Crisp white rounded-square YouTube-style badge */}
      <rect
        x="3"
        y="3"
        width="102"
        height="102"
        rx="24"
        fill="url(#tt_white_box)"
        stroke="#E2E2E8"
        strokeWidth="2.5"
      />

      {/* Right-pointing YouTube-red Telegram paper airplane styled like a Play button */}
      {/* Upper bright crimson wing */}
      <path
        d="M31.5 29.8 C28.8 28.3 26.0 30.8 27.0 33.7 L34.8 52.8 L83.5 54.0 L31.5 29.8 Z"
        fill="url(#tt_red_plane)"
      />

      {/* Inner origami channel fold */}
      <path
        d="M34.8 52.8 L83.5 54.0 L42.5 59.0 L39.2 72.8 Z"
        fill="#A8001D"
      />

      {/* Deep under-wing crease */}
      <path
        d="M42.5 59.0 L49.0 63.2 L39.2 72.8 Z"
        fill="#7F0015"
      />

      {/* Lower vivid red wing forming the Play triangle silhouette */}
      <path
        d="M42.5 59.0 L83.5 54.0 L32.2 78.2 C29.4 79.5 26.8 77.0 27.8 74.1 L39.2 72.8 L49.0 63.2 Z"
        fill="#E6002E"
      />

      {/* Highlight ridge */}
      <path
        d="M34.8 52.8 L83.5 54.0 L42.5 59.0 L33.8 54.2 Z"
        fill="#FF5C77"
      />
    </svg>
  );
}
