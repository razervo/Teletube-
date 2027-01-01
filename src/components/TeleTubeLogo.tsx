import React from 'react';

interface TeleTubeLogoProps {
  size?: number;
  className?: string;
  variant?: 'brand' | 'obsidian';
}

/**
 * TeleTube v3.0.0 brand emblem: clean, standard blue-and-white rounded square
 * framing a crisp centered ruby-red paper airplane.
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
        <linearGradient id="tt_tg_blue" x1="12" y1="8" x2="96" y2="100" gradientUnits="userSpaceOnUse">
          <stop offset="0%" stopColor="#38BDF8" />
          <stop offset="52%" stopColor="#1E88E5" />
          <stop offset="100%" stopColor="#125EB5" />
        </linearGradient>
        <linearGradient id="tt_white_disc" x1="54" y1="18" x2="54" y2="90" gradientUnits="userSpaceOnUse">
          <stop offset="0%" stopColor="#FFFFFF" />
          <stop offset="100%" stopColor="#EFF6FF" />
        </linearGradient>
        <linearGradient id="tt_bevel_rim" x1="12" y1="6" x2="96" y2="102" gradientUnits="userSpaceOnUse">
          <stop offset="0%" stopColor="#FFFFFF" stopOpacity="0.45" />
          <stop offset="55%" stopColor="#FFFFFF" stopOpacity="0.06" />
          <stop offset="100%" stopColor="#083B5E" stopOpacity="0.38" />
        </linearGradient>
        <linearGradient id="tt_red_plane_main" x1="30" y1="36" x2="76" y2="72" gradientUnits="userSpaceOnUse">
          <stop offset="0%" stopColor="#FF3554" />
          <stop offset="100%" stopColor="#D90429" />
        </linearGradient>
      </defs>

      {/* Studio Telegram-blue rounded badge */}
      <rect x="3" y="3" width="102" height="102" rx="24" fill="url(#tt_tg_blue)" />

      {/* Subtle rim highlight */}
      <rect
        x="4"
        y="4"
        width="100"
        height="100"
        rx="23"
        stroke="url(#tt_bevel_rim)"
        strokeWidth="1.5"
      />

      {/* Soft grounded shadow under centered white disc */}
      <circle cx="54" cy="56" r="35.5" fill="#0B3E7A" fillOpacity="0.22" />

      {/* Crisp pure white inner emblem disc (Blue & White standard finish) */}
      <circle cx="54" cy="54" r="35" fill="url(#tt_white_disc)" />

      {/* Subtle soft shadow beneath paper airplane */}
      <path
        d="M28.6 56.2 L74.4 37.6 C76.6 36.7 78.6 38.4 77.9 40.8 L69.6 72.4 C69.0 74.6 66.8 75.6 64.9 74.2 L52.6 65.1 L46.2 71.1 C45.2 72.0 43.5 71.5 43.1 70.0 L41.0 59.5 L29.0 57.1 C27.3 56.7 27.2 56.5 28.6 56.2 Z"
        fill="#0F4C81"
        fillOpacity="0.16"
      />

      {/* Centered ruby-red origami paper airplane */}
      <path
        d="M28.6 53.8 L74.4 35.2 C76.6 34.3 78.6 36.0 77.9 38.4 L69.6 70.0 C69.0 72.2 66.8 73.2 64.9 71.8 L52.6 62.7 L46.2 68.7 C45.2 69.6 43.5 69.1 43.1 67.6 L41.0 57.1 L29.0 54.7 C27.3 54.3 27.2 54.1 28.6 53.8 Z"
        fill="url(#tt_red_plane_main)"
      />

      {/* Inner origami shaded fold */}
      <path
        d="M41.0 57.1 L71.5 39.2 L47.8 60.2 L46.0 68.5 C45.3 69.2 43.9 69.0 43.4 67.8 Z"
        fill="#B00622"
      />

      {/* Lower deep crease triangle */}
      <path
        d="M47.8 60.2 L52.6 62.7 L46.2 68.7 C45.7 69.1 45.5 68.9 46.0 68.5 Z"
        fill="#7D0318"
      />

      {/* Crisp upper wing highlight */}
      <path
        d="M28.6 53.8 L74.4 35.2 C75.8 34.6 77.0 35.2 77.5 36.2 L41.0 57.1 L29.0 54.7 C27.6 54.4 27.5 54.1 28.6 53.8 Z"
        fill="#FF6B84"
        fillOpacity="0.45"
      />
    </svg>
  );
}
