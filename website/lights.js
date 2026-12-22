// Small helpers for making shapes out of lights. A light is eight numbers: x, y, z, size, red, green, blue, and its number in the shape.
export const R = Math.random, hex = c => [1, 3, 5].map(i => parseInt(c.slice(i, i + 2), 16) / 255), mul = (c, k) => c.map(v => v * k), lerp = (a, b, t) => a.map((v, i) => v + (b[i] - v) * t);
export const make = (n, f) => { const d = new Float32Array(n * 8); for (let i = 0; i < n; i++) d.set(f(i, i / n), i * 8); return d; };
export const gauss = () => (R() + R() + R() - 1.5) / 1.5;
export const dust = (asp, c, id = 0) => [gauss() * asp * 9, gauss() * 8, -7 + R() * 14, .02 + R() * .03, ...mul(c, .32), id];
export const ball = (r = 1) => { const z = 1 - 2 * R(), t = R() * 6.283, q = Math.sqrt(1 - z * z); return [r * q * Math.cos(t), r * z, r * q * Math.sin(t)]; };
/** Points of a drawing. paint(ctx) draws in a w x h box; returns { on, edge } picks giving x, y in that box. */
export function trace(w, h, paint, k = 240 / Math.max(w, h)) {
  const c = document.createElement('canvas'), Wd = c.width = Math.ceil(w * k), Hd = c.height = Math.ceil(h * k), x = c.getContext('2d', { willReadFrequently: true }); x.scale(k, k); x.fillStyle = x.strokeStyle = '#fff'; paint(x);
  const px = x.getImageData(0, 0, Wd, Hd).data, a = i => px[i * 4 + 3] || 0, on = [], edge = []; for (let i = 0; i < Wd * Hd; i++) if (a(i) > 120) { on.push(i); if ([2, -2, Wd * 2, -Wd * 2].some(d => a(i + d) < 120)) edge.push(i); }
  const pick = l => () => { const i = l[Math.floor(R() * l.length)]; return [(i % Wd + R()) / k, (Math.floor(i / Wd) + R()) / k]; }; return { on: pick(on), edge: pick(edge.length ? edge : on), size: on.length / k / k };
}
/** A solid sign cut from an SVG path on a 24 x 24 grid: bright rim, softer inside. */
export const sign = (d, more) => trace(24, 24, x => { x.fill(new Path2D(d), 'evenodd'); more?.(x); });
export function solid(t, c, { rim = .36, deep = .32, size = 1 } = {}) { const r = R() < rim, [x, y] = r ? t.edge() : t.on(); return [(x - 12) * .4, (12 - y) * .4, r ? (R() < .5 ? -deep : deep) : gauss() * deep * 1.1, (r ? .055 : .05 + R() * .05) * size, ...mul(c, r ? 1 : .7)]; }
/** Where each scene's picture sits: beside the words on wide screens, in the band above them on tall ones. */
export function frames(W, H, room) { const asp = W / H, tall = W < H * .95, half = 5 * asp; return { asp, tall, half, side: tall ? 0 : half * .45, mid: id => 5 - (room[id][0] + room[id][1]) / 2 * 10 / H, high: id => (room[id][1] - room[id][0]) * 10 / H, fit(id, w, h, share = .94, top = 8) { return tall ? Math.min(half * 1.84 / w, this.high(id) / h) : Math.min(half * share / w, top / h); } }; }
