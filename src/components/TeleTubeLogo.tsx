import React from 'react';

interface TeleTubeLogoProps {
  size?: number;
  className?: string;
  variant?: 'brand' | 'obsidian';
}

/**
 * TeleTube v3.0.0 brand emblem: 3D gradient Telegram-blue rounded square
 * centered with a crisp red paper airplane.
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
        <linearGradient id="tt_tg_blue" x1="10" y1="4" x2="98" y2="104" gradientUnits="userSpaceOnUse">
          <stop offset="0%" stopColor="#4CC9FF" />
          <stop offset="48%" stopColor="#229ED9" />
          <stop offset="100%" stopColor="#0F6EA8" />
        </linearGradient>
        <linearGradient id="tt_tg_gloss" x1="54" y1="3" x2="54" y2="56" gradientUnits="userSpaceOnUse">
          <stop offset="0%" stopColor="#FFFFFF" stopOpacity="0.34" />
          <stop offset="100%" stopColor="#FFFFFF" stopOpacity="0" />
        </linearGradient>
        <linearGradient id="tt_tg_bevel" x1="12" y1="6" x2="96" y2="102" gradientUnits="userSpaceOnUse">
          <stop offset="0%" stopColor="#FFFFFF" stopOpacity="0.5" />
          <stop offset="50%" stopColor="#FFFFFF" stopOpacity="0.06" />
          <stop offset="100%" stopColor="#083B5E" stopOpacity="0.55" />
        </linearGradient>
        <linearGradient id="tt_tg_bottom_shade" x1="54" y1="74" x2="54" y2="105" gradientUnits="userSpaceOnUse">
          <stop offset="0%" stopColor="#09456E" stopOpacity="0" />
          <stop offset="100%" stopColor="#09456E" stopOpacity="0.42" />
        </linearGradient>
        <linearGradient id="tt_red_plane_main" x1="26" y1="30" x2="82" y2="78" gradientUnits="userSpaceOnUse">
          <stop offset="0%" stopColor="#FF2E4D" />
          <stop offset="100%" stopColor="#E1062C" />
        </linearGradient>
        <clipPath id="tt_badge_clip">
          <rect x="3" y="3" width="102" height="102" rx="24" />
        </clipPath>
      </defs>

      {/* 3D Telegram-blue rounded square */}
      <rect
        x="3"
        y="3"
        width="102"
        height="102"
        rx="24"
        fill="url(#tt_tg_blue)"
      />

      {/* Top gloss sheen + bottom bevel shade clipped to rounded badge */}
      <g clipPath="url(#tt_badge_clip)">
        <path d="M3 3 H105 V44 C82 32 30 32 3 52 Z" fill="url(#tt_tg_gloss)" />
        <rect x="3" y="72" width="102" height="33" fill="url(#tt_tg_bottom_shade)" />
      </g>

      {/* Soft 3D inner rim highlight */}
      <rect
        x="4"
        y="4"
        width="100"
        height="100"
        rx="23"
        stroke="url(#tt_tg_bevel)"
        strokeWidth="2"
      />

      {/* Subtle soft glow shadow under paper airplane for depth */}
      <path
        d="M23.5 55.6 L80.5 32.8 C83.2 31.8 85.4 33.8 84.6 36.8 L74.6 77.6 C73.9 80.5 71.1 81.8 68.7 80.1 L53.5 68.8 L45.6 76.2 C44.2 77.4 42.1 76.8 41.7 74.9 L39.2 61.8 L23.9 57.1 C21.8 56.5 21.7 56.3 23.5 55.6 Z"
        fill="#073A5C"
        fillOpacity="0.36"
        transform="translate(0, 2.8)"
      />

      {/* Outer crisp red paper airplane wings */}
      <path
        d="M23.2 53.0 L80.8 30.2 C83.5 29.2 85.8 31.2 85.0 34.2 L74.9 75.2 C74.2 78.1 71.3 79.4 68.9 77.6 L53.2 66.0 L45.2 73.6 C43.9 74.8 41.7 74.2 41.3 72.3 L38.6 59.0 L23.6 54.5 C21.4 53.9 21.3 53.7 23.2 53.0 Z"
        fill="url(#tt_red_plane_main)"
        stroke="#FFFFFF"
        strokeWidth="1.2"
        strokeOpacity="0.24"
        strokeLinejoin="round"
      />

      {/* Inner shaded fold channel */}
      <path
        d="M38.6 59.0 L77.2 35.4 L47.2 62.6 L44.9 73.4 C44.2 74.2 42.5 74.0 41.8 72.6 Z"
        fill="#B50522"
      />

      {/* Lower deep fold triangle */}
      <path
        d="M47.2 62.6 L53.2 66.0 L45.2 73.6 C44.6 74.1 44.3 73.8 44.9 73.4 Z"
        fill="#820317"
      />

      {/* Subtle bright top highlight along the nose */}
      <path
        d="M23.2 53.0 L80.8 30.2 C82.5 29.5 84.0 30.2 84.6 31.4 L38.6 59.0 L23.6 54.5 C21.8 54.0 21.6 53.6 23.2 53.0 Z"
        fill="#FF5C77"
        fillOpacity="0.55"
      />
    </svg>
  );
}
