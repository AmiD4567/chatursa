import React, { useEffect, useRef } from 'react';
import './SnowOverlay.css';

const SPRITE_SIZE = 64;
const VARIANTS = 12;
const GLINT_VARIANTS = 4;

const rand = (a, b) => a + Math.random() * (b - a);

function makeSprite(variant) {
  const s = SPRITE_SIZE;
  const c = document.createElement('canvas');
  c.width = s;
  c.height = s;
  const ctx = c.getContext('2d');
  const cx = s / 2;
  const cy = s / 2;
  const maxR = s / 2 - s * 0.06;
  const arms = 6;

  const armLen = maxR * rand(0.82, 0.98);
  const branchAt = rand(0.5, 0.66);
  const branchLen = armLen * rand(0.18, 0.3);
  const startGap = s * rand(0.04, 0.09);
  const hasHex = variant % 3 === 0;
  const hasTips = variant % 4 !== 0;

  ctx.translate(cx, cy);

  const halo = ctx.createRadialGradient(0, 0, 0, 0, 0, armLen * 0.95);
  halo.addColorStop(0, 'rgba(176, 214, 255, 0.55)');
  halo.addColorStop(0.45, 'rgba(150, 196, 250, 0.24)');
  halo.addColorStop(1, 'rgba(150, 196, 250, 0)');
  ctx.globalCompositeOperation = 'lighter';
  ctx.fillStyle = halo;
  ctx.beginPath();
  ctx.arc(0, 0, armLen * 0.95, 0, Math.PI * 2);
  ctx.fill();
  ctx.globalCompositeOperation = 'source-over';

  const paint = (lineWidth, color) => {
    ctx.strokeStyle = color;
    ctx.lineWidth = lineWidth;
    ctx.lineCap = 'round';
    for (let i = 0; i < arms; i++) {
      const a = (Math.PI * 2 / arms) * i;
      const dx = Math.cos(a);
      const dy = Math.sin(a);

      ctx.beginPath();
      ctx.moveTo(dx * startGap, dy * startGap);
      ctx.lineTo(dx * armLen, dy * armLen);
      ctx.stroke();

      for (const side of [-1, 1]) {
        const ba = a + side * Math.PI / 3.4;
        const bx = dx * armLen * branchAt;
        const by = dy * armLen * branchAt;
        ctx.beginPath();
        ctx.moveTo(bx, by);
        ctx.lineTo(bx + Math.cos(ba) * branchLen, by + Math.sin(ba) * branchLen);
        ctx.stroke();
      }
    }
  };

  paint(s * 0.072, 'rgba(206, 230, 255, 0.22)');
  paint(s * 0.042, 'rgba(238, 247, 255, 0.5)');
  paint(s * 0.026, 'rgba(255, 255, 255, 0.97)');

  ctx.globalCompositeOperation = 'lighter';
  ctx.strokeStyle = 'rgba(255, 255, 255, 0.8)';
  ctx.lineWidth = s * 0.016;
  for (let i = 0; i < arms; i++) {
    const a = (Math.PI * 2 / arms) * i;
    const dx = Math.cos(a);
    const dy = Math.sin(a);
    const ox = -dy * 1.5;
    const oy = dx * 1.5;
    ctx.beginPath();
    ctx.moveTo(dx * armLen * 0.26 + ox, dy * armLen * 0.26 + oy);
    ctx.lineTo(dx * armLen * 0.84 + ox, dy * armLen * 0.84 + oy);
    ctx.stroke();
  }

  if (hasTips) {
    const tipR = s * 0.055;
    for (let i = 0; i < arms; i++) {
      const a = (Math.PI * 2 / arms) * i;
      const tx = Math.cos(a) * armLen;
      const ty = Math.sin(a) * armLen;
      const tip = ctx.createRadialGradient(tx, ty, 0, tx, ty, tipR);
      tip.addColorStop(0, 'rgba(255, 255, 255, 0.95)');
      tip.addColorStop(1, 'rgba(255, 255, 255, 0)');
      ctx.fillStyle = tip;
      ctx.beginPath();
      ctx.arc(tx, ty, tipR, 0, Math.PI * 2);
      ctx.fill();
    }
  }

  const core = ctx.createRadialGradient(0, 0, 0, 0, 0, s * 0.21);
  core.addColorStop(0, 'rgba(255, 255, 255, 1)');
  core.addColorStop(0.35, 'rgba(225, 240, 255, 0.6)');
  core.addColorStop(1, 'rgba(200, 226, 255, 0)');
  ctx.fillStyle = core;
  ctx.beginPath();
  ctx.arc(0, 0, s * 0.21, 0, Math.PI * 2);
  ctx.fill();
  ctx.globalCompositeOperation = 'source-over';

  if (hasHex) {
    const r = s * 0.1;
    ctx.beginPath();
    for (let i = 0; i < 6; i++) {
      const a = (Math.PI / 3) * i + Math.PI / 6;
      const px = Math.cos(a) * r;
      const py = Math.sin(a) * r;
      if (i === 0) ctx.moveTo(px, py);
      else ctx.lineTo(px, py);
    }
    ctx.closePath();
    ctx.fillStyle = 'rgba(255, 255, 255, 0.9)';
    ctx.fill();
  } else {
    ctx.beginPath();
    ctx.arc(0, 0, s * 0.05, 0, Math.PI * 2);
    ctx.fillStyle = 'rgba(255, 255, 255, 0.95)';
    ctx.fill();
  }

  return c;
}

function makeGlint(variant) {
  const s = SPRITE_SIZE;
  const c = document.createElement('canvas');
  c.width = s;
  c.height = s;
  const ctx = c.getContext('2d');
  ctx.translate(s / 2, s / 2);
  ctx.rotate((variant * Math.PI) / 8);
  ctx.globalCompositeOperation = 'lighter';

  const halo = ctx.createRadialGradient(0, 0, 0, 0, 0, s * 0.3);
  halo.addColorStop(0, 'rgba(255, 255, 255, 0.5)');
  halo.addColorStop(0.35, 'rgba(220, 238, 255, 0.2)');
  halo.addColorStop(1, 'rgba(200, 226, 255, 0)');
  ctx.fillStyle = halo;
  ctx.beginPath();
  ctx.arc(0, 0, s * 0.3, 0, Math.PI * 2);
  ctx.fill();

  const len = s * (0.32 + variant * 0.045);
  const wid = s * (0.032 + variant * 0.005);

  const star = (horizontal) => {
    const grad = horizontal
      ? ctx.createLinearGradient(-len, 0, len, 0)
      : ctx.createLinearGradient(0, -len, 0, len);
    grad.addColorStop(0, 'rgba(255, 255, 255, 0)');
    grad.addColorStop(0.5, 'rgba(255, 255, 255, 1)');
    grad.addColorStop(1, 'rgba(255, 255, 255, 0)');
    ctx.fillStyle = grad;
    ctx.beginPath();
    if (horizontal) {
      ctx.moveTo(-len, 0);
      ctx.quadraticCurveTo(0, wid, len, 0);
      ctx.quadraticCurveTo(0, -wid, -len, 0);
    } else {
      ctx.moveTo(0, -len);
      ctx.quadraticCurveTo(wid, 0, 0, len);
      ctx.quadraticCurveTo(-wid, 0, 0, -len);
    }
    ctx.closePath();
    ctx.fill();
  };

  star(false);
  star(true);
  return c;
}

const LAYERS = [
  { share: 0.48, size: [4, 6], vy: [22, 40], alpha: [0.4, 0.6], sway: [4, 9], spin: 0.15, depth: 0.5, glint: 0.35 },
  { share: 0.32, size: [7, 12], vy: [40, 62], alpha: [0.6, 0.85], sway: [8, 16], spin: 0.35, depth: 0.75, glint: 0.55 },
  { share: 0.2, size: [14, 22], vy: [65, 95], alpha: [0.85, 1], sway: [14, 24], spin: 0.6, depth: 1, glint: 0.7 },
];

function denseCount(w, h) {
  return Math.min(420, Math.max(110, Math.round((w * h) / 7500)));
}

function spawnFlake(layer, sprites, glints, w, h) {
  return {
    x: rand(-10, w + 10),
    y: rand(-h, h),
    vy: rand(layer.vy[0], layer.vy[1]),
    alpha: rand(layer.alpha[0], layer.alpha[1]),
    size: rand(layer.size[0], layer.size[1]),
    sway: rand(layer.sway[0], layer.sway[1]),
    freq: rand(0.4, 1.4),
    phase: rand(0, Math.PI * 2),
    rot: rand(0, Math.PI * 2),
    vrot: rand(-layer.spin, layer.spin),
    twinkle: rand(0.5, 1.4),
    depth: layer.depth,
    sprite: sprites[Math.floor(Math.random() * sprites.length)],
    glint: Math.random() < layer.glint ? glints[Math.floor(Math.random() * glints.length)] : null,
    glowSpeed: rand(1.1, 2.4),
    glowPhase: rand(0, Math.PI * 2),
  };
}

export default function SnowOverlay({ force }) {
  const canvasRef = useRef(null);

  useEffect(() => {
    if (!force && window.matchMedia('(prefers-reduced-motion: reduce)').matches) return undefined;
    const canvas = canvasRef.current;
    if (!canvas) return undefined;
    const ctx = canvas.getContext('2d');
    const sprites = Array.from({ length: VARIANTS }, (_, i) => makeSprite(i));
    const glints = Array.from({ length: GLINT_VARIANTS }, (_, i) => makeGlint(i));
    let raf = 0;
    let last = performance.now();
    let resizeTimer = 0;
    let w = 0;
    let h = 0;
    let flakes = [];

    function syncSize() {
      w = window.innerWidth;
      h = window.innerHeight;
      const dpr = Math.min(window.devicePixelRatio || 1, 1.75);
      canvas.width = Math.round(w * dpr);
      canvas.height = Math.round(h * dpr);
      ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
    }

    function syncFlakes() {
      const target = denseCount(w, h);
      while (flakes.length < target) {
        const layer = LAYERS[Math.floor(Math.random() * LAYERS.length)];
        flakes.push(spawnFlake(layer, sprites, glints, w, h));
      }
      if (flakes.length > target) flakes = flakes.slice(0, target);
    }

    function onResize() {
      clearTimeout(resizeTimer);
      resizeTimer = setTimeout(() => {
        syncSize();
        flakes.forEach(f => {
          if (f.x > w + 10) f.x = rand(-10, w + 10);
          if (f.y > h + 10) f.y = -10;
        });
        syncFlakes();
      }, 150);
    }

    function frame(now) {
      const dt = Math.min((now - last) / 1000, 0.05);
      last = now;
      const t = now / 1000;
      const wind = Math.sin(t / 11) * 22;

      ctx.clearRect(0, 0, w, h);

      for (let i = 0; i < flakes.length; i++) {
        const f = flakes[i];
        f.y += f.vy * dt;
        f.x += (Math.sin(t * f.freq + f.phase) * f.sway + wind * f.depth) * dt;
        f.rot += f.vrot * dt;

        if (f.y > h + 10) { f.y = -10; f.x = rand(-10, w + 10); }
        if (f.x < -12) f.x = w + 12;
        else if (f.x > w + 12) f.x = -12;

        const a = f.alpha * (0.72 + 0.34 * (0.5 + 0.5 * Math.sin(t * f.twinkle + f.phase)));
        ctx.globalAlpha = a > 1 ? 1 : a;
        ctx.save();
        ctx.translate(f.x, f.y);
        ctx.rotate(f.rot);
        ctx.drawImage(f.sprite, -f.size / 2, -f.size / 2, f.size, f.size);

        if (f.glint) {
          const g = Math.pow(Math.max(0, Math.sin(t * f.glowSpeed + f.glowPhase)), 5);
          if (g > 0.03) {
            const ga = (0.35 + 1.25 * g) * (0.6 + 0.4 * f.alpha);
            ctx.globalAlpha = ga > 1 ? 1 : ga;
            const gs = f.size * 1.6;
            ctx.drawImage(f.glint, -gs / 2, -gs / 2, gs, gs);
          }
        }
        ctx.restore();
      }
      ctx.globalAlpha = 1;

      raf = requestAnimationFrame(frame);
    }

    function onVisibility() {
      if (document.hidden) {
        cancelAnimationFrame(raf);
        raf = 0;
      } else if (!raf) {
        last = performance.now();
        raf = requestAnimationFrame(frame);
      }
    }

    syncSize();
    flakes = [];
    syncFlakes();
    window.addEventListener('resize', onResize);
    document.addEventListener('visibilitychange', onVisibility);
    raf = requestAnimationFrame(frame);

    return () => {
      cancelAnimationFrame(raf);
      clearTimeout(resizeTimer);
      window.removeEventListener('resize', onResize);
      document.removeEventListener('visibilitychange', onVisibility);
    };
  }, [force]);

  return <canvas ref={canvasRef} className={`snow-overlay${force ? ' force' : ''}`} aria-hidden="true" />;
}
