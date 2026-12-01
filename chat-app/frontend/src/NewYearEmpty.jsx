import React from 'react';

const GARLAND_BULBS = [
  { x: 29.2, y: 21.9, color: '#ffd27a' },
  { x: 58, y: 28.8, color: '#bfe4ff' },
  { x: 86.8, y: 33.4, color: '#ff9a8a' },
  { x: 115.6, y: 35.7, color: '#ffd27a' },
  { x: 144.4, y: 35.7, color: '#bfe4ff' },
  { x: 173.2, y: 33.4, color: '#ff9a8a' },
  { x: 202, y: 28.8, color: '#ffd27a' },
  { x: 230.8, y: 21.9, color: '#bfe4ff' },
];

const SNOW_DOTS = [
  [36, 72, 2], [52, 132, 1.6], [80, 168, 1.4], [215, 70, 1.8],
  [228, 118, 1.4], [200, 150, 2], [24, 110, 1.5], [244, 150, 1.4],
  [70, 60, 1.4], [190, 92, 1.5], [60, 40, 1.2], [206, 44, 1.2],
];

export default function NewYearEmpty() {
  return (
    <svg className="ny-empty-art" viewBox="0 0 260 190" aria-hidden="true">
      <defs>
        <radialGradient id="nyGlow" cx="50%" cy="52%" r="52%">
          <stop offset="0%" stopColor="rgba(255, 208, 130, 0.22)" />
          <stop offset="100%" stopColor="rgba(255, 208, 130, 0)" />
        </radialGradient>
        <linearGradient id="nyTree" x1="0" y1="0" x2="0" y2="1">
          <stop offset="0%" stopColor="#3f8d6b" />
          <stop offset="100%" stopColor="#1f4f3d" />
        </linearGradient>
        <linearGradient id="nySnow" x1="0" y1="0" x2="0" y2="1">
          <stop offset="0%" stopColor="rgba(240, 248, 255, 0.95)" />
          <stop offset="100%" stopColor="rgba(205, 226, 248, 0.5)" />
        </linearGradient>
      </defs>

      <ellipse cx="130" cy="100" rx="118" ry="82" fill="url(#nyGlow)" />

      <path d="M10,16 Q130,56 250,16" fill="none" stroke="rgba(150, 180, 215, 0.5)" strokeWidth="1" />
      {GARLAND_BULBS.map((bulb, i) => (
        <circle key={i} cx={bulb.x} cy={bulb.y} r="3" fill={bulb.color} opacity="0.95" />
      ))}

      {SNOW_DOTS.map(([cx, cy, r], i) => (
        <circle key={i} cx={cx} cy={cy} r={r} fill="rgba(225, 240, 255, 0.55)" />
      ))}

      <rect x="125" y="156" width="10" height="16" rx="2" fill="#6b4a2f" />
      <polygon points="130,46 148,92 112,92" fill="url(#nyTree)" />
      <polygon points="130,74 160,122 100,122" fill="url(#nyTree)" />
      <polygon points="130,100 174,158 86,158" fill="url(#nyTree)" />

      <path d="M130,47 L113,91 M130,47 L147,91" stroke="url(#nySnow)" strokeWidth="2.2" strokeLinecap="round" fill="none" />
      <path d="M130,75 L101,121 M130,75 L159,121" stroke="url(#nySnow)" strokeWidth="2.2" strokeLinecap="round" fill="none" />
      <path d="M130,101 L87,157 M130,101 L173,157" stroke="url(#nySnow)" strokeWidth="2.2" strokeLinecap="round" fill="none" />

      <path d="M130,28 L132.5,34.5 L139,37 L132.5,39.5 L130,46 L127.5,39.5 L121,37 L127.5,34.5 Z" fill="#ffd27a" />

      <rect x="92" y="150" width="17" height="13" rx="2" fill="#b23a48" />
      <rect x="99" y="150" width="3" height="13" fill="#ffd27a" opacity="0.85" />
      <rect x="152" y="152" width="15" height="11" rx="2" fill="#2f6b8a" />
      <rect x="158" y="152" width="3" height="11" fill="#ffd27a" opacity="0.85" />
    </svg>
  );
}
