import React from 'react';

const BULBS = 14;

const COLORS = [
  { color: '#ffd27a', glow: 'rgba(255, 205, 110, 0.85)' },
  { color: '#bfe4ff', glow: 'rgba(170, 215, 255, 0.8)' },
  { color: '#ff9a8a', glow: 'rgba(255, 140, 120, 0.8)' },
];

export default function Garland() {
  const bulbs = Array.from({ length: BULBS }, (_, i) => {
    const t = i / (BULBS - 1);
    const tone = COLORS[i % COLORS.length];
    return {
      left: 2 + t * 96,
      top: 5 + Math.sin(Math.PI * t) * 10,
      color: tone.color,
      glow: tone.glow,
      delay: (i * 0.37) % 3.2,
    };
  });

  return (
    <div className="chat-garland" aria-hidden="true">
      <svg className="chat-garland-wire" viewBox="0 0 100 26" preserveAspectRatio="none">
        <path
          d="M0,3 Q50,26 100,3"
          fill="none"
          stroke="rgba(150, 180, 215, 0.5)"
          strokeWidth="1"
          vectorEffect="non-scaling-stroke"
        />
      </svg>
      {bulbs.map((bulb, i) => (
        <span
          key={i}
          className="chat-garland-bulb"
          style={{
            left: `${bulb.left}%`,
            top: `${bulb.top}px`,
            '--bulb-color': bulb.color,
            '--bulb-glow': bulb.glow,
            '--bulb-delay': `${bulb.delay}s`,
          }}
        />
      ))}
    </div>
  );
}
