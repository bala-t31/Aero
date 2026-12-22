// The shapes Aero's lights take. The day and the hours come from the same made-up weather as the phone.
import { R, hex, mul, lerp, make, gauss, dust, ball, trace, frames } from './lights.js';
import { HOURS, HIGH, LOW, tempRGB } from './data.js';
const SKY = hex('#4fa3ff'), SUN = hex('#ffc93c'), WHITE = [.86, .93, 1], ICE = hex('#8fd0ff'), CLOUD = 'M6.5,18.5h11a4,4 0 0,0 0.5,-7.97a6,6 0 0,0 -11.6,-1.4a4.7,4.7 0 0,0 0.1,9.37z';
const FAR = d => { d[7] = -9; return d; };

/** What the lights do while a shape rests. uX: 0 clear, 1 rain, 2 storm, 3 snow, 4 hour, 5-6 the marker, 7 radar time, 8 how thick the air is, 9-11 its colour */
export const REST = `float flash(){ float c = mod(uT, 3.4); return c < .07 ? 1. : c < .16 ? .15 : c < .5 ? .8 * (1. - (c - .16) / .34) : 0.; }
void rest(inout vec4 p, inout vec4 c, int m, float big, inout float l){
  float n = c.a; if (n < -8.) return;
  if (m == 1) { if (n < .5) { vec2 q = p.xy - vec2(-1.36, 1.44); float a = uT * .16; p.xy = vec2(-1.36, 1.44) + mat2(cos(a), sin(a), -sin(a), cos(a)) * q; l = .95 + .18 * sin(uT * 1.4 - length(q) * 3.); } else { p.x += .12 * sin(uT * .5); p.y += .04 * sin(uT * .8 + p.x); l = .9; } }
  if (m == 2) {
    if (n < -1.5) { l = 2.2 * flash() * uX[2]; }
    else if (n < .5) { vec2 q = p.xy - vec2(0., 2.); float a = uT * .14; p.xy = vec2(0., mix(3.3, .1, uX[0])) + mat2(cos(a), sin(a), -sin(a), cos(a)) * q * mix(.6, 1.08, uX[0]); l = uX[0] * (.95 + .15 * sin(uT * 1.4)); }
    else if (n < 1.5) { p.x += .14 * sin(uT * .45) + uX[0] * .8 * sign(p.x); p.y += uX[0] * .3; c.rgb = mix(c.rgb, vec3(.42, .48, .68) * c.g, uX[2] * .75); l = mix(1., .1, uX[0]) + uX[2] * flash() * 1.6 * smoothstep(3.4, 1., p.y); }
    else if (n < 3.) { float s = n - 2., wet = uX[1] + uX[2], v = mix(.16, 1.15 + .35 * uX[2], clamp(wet, 0., 1.)), y = fract(s * 7.31 + uX[3] * aS.w + uT * v * (.8 + .4 * fract(s * 91.7))); float dx = uX[3] * .35 * sin(uT * .9 + s * 60.);
      p.x += dx - .35 * y * wet + uX[3] * (aS.z - .5) * 1.6; p.y = 1.35 - y * 5.4 + p.y * mix(.12, 1., clamp(wet, 0., 1.)); c.rgb = mix(c.rgb, vec3(.8, .9, 1.) * .8, uX[3]); p.w *= 1. + uX[3] * .55; l = (1. - uX[0]) * smoothstep(0., .08, y) * smoothstep(1., .93, y) * (.75 + .4 * uX[2]) * step(s, .62 + .38 * (uX[2] + uX[3])); }
    else { float s = n - 4., y = fract(s * 7.31 + uT * (1.15 + .35 * uX[2]) * (.8 + .4 * fract(s * 91.7)) + .02); p.x += -.35; p.xz += vec2(cos(aS.w * 6.283), sin(aS.w * 6.283)) * y * .42; p.y = -4.05; l = (uX[1] + uX[2]) * (1. - y) * .8; } }
  if (m == 3) { if (n < -1.5) { p.xy += vec2(uX[5], uX[6]); l = 1.5 + .2 * sin(uT * 3.); }
    else if (n > 40.) { float y = fract(aS.w + uT * .5 * (.7 + aS.x * .6)); p.y = mix(p.y + 2.6, -2.4, y); l = smoothstep(0., .1, y) * (1. - y) * 1.1; }
    else { float d = n - uX[4]; p.y += .07 * sin(p.x * 1.4 + p.z * 2. + uT * 1.1) * step(-2.3, p.y); l = .5 + 1.5 * exp(-d * d * .7); } }
  if (m == 4) { if (n < -.5) { float a = atan(p.z, p.x), s = mod(-uT * .8 - a, 6.283); l = .55 + 1.6 * exp(-s * 2.2); if (n < -5.) l = 1.3 + .7 * sin(uT * 3.); }
    else { vec2 o = vec2((uX[7] - 1.) * 5.4, (1. - uX[7]) * 2.6); p.xz += o; float r = length(p.xz), a = atan(p.z, p.x), s = mod(-uT * .8 - a, 6.283); p.y += .05 * sin(uT * 1.6 + n * 30.); l = (.62 + 1.1 * exp(-s * 2.2)) * smoothstep(5.2, 4.7, r); } }
  if (m == 5) { if (n < 1.5) { float a = uT * (.07 + .1 * aS.x), on = smoothstep(.03, -.03, n - uX[8]); p.xz = mat2(cos(a), sin(a), -sin(a), cos(a)) * p.xz; p.y += .16 * sin(uT * .6 + aS.w * 6.); c.rgb = vec3(uX[9], uX[10], uX[11]) * c.r; p.w *= .75 + .9 * uX[8]; l = on * mix(1.25, .62, uX[8]) * (.1 + .9 * smoothstep(1., 2.1, length(p.xy * vec2(.8, 1.35)))); } }
}`;

/** Aero's sign: a sun with its rays, half behind a cloud. */
function sign(n, asp) {
  const sun = trace(24, 24, x => { x.beginPath(); x.arc(8.6, 8.4, 3.6, 0, 7); x.fill(); }), rays = trace(24, 24, x => { x.lineWidth = 1.25; x.lineCap = 'round'; x.stroke(new Path2D('M13.70,8.40L15.20,8.40M12.21,12.01L13.27,13.07M8.60,13.50L8.60,15.00M4.99,12.01L3.93,13.07M3.50,8.40L2.00,8.40M4.99,4.79L3.93,3.73M8.60,3.30L8.60,1.80M12.21,4.79L13.27,3.73')); }), cloud = trace(24, 24, x => { x.translate(5, 5.6); x.scale(.8, .8); x.fill(new Path2D(CLOUD)); });
  return make(n, (i, f) => {
    if (f > .92) return FAR(dust(asp, SKY)); const at = ([x, y]) => [(x - 12) * .4, (12 - y) * .4];
    if (f < .27) { const e = R() < .4, [x, y] = at(e ? sun.edge() : sun.on()); return [x, y, gauss() * .5 - .7, .05 + R() * .045, ...mul(SUN, e ? .95 : .6), 0]; } if (f < .38) { const [x, y] = at(rays.on()); return [x, y, gauss() * .2 - .7, .05 + R() * .03, ...mul(SUN, .85), 0]; }
    const e = R() < .42, [x, y] = at(e ? cloud.edge() : cloud.on()), hi = Math.min(1, Math.max(0, (y + 3) / 4)); return [x, y, (e ? (R() < .5 ? -.5 : .5) : gauss() * .75) + .35, .045 + R() * .05, ...mul(lerp(SKY, WHITE, hi), e ? .95 : .62), 1];
  });
}
/** A cloud and everything that can come out of it. */
function weather(n, asp) {
  const puffs = [[-2.3, 1.7, 1.05], [-1.1, 2.3, 1.35], [.4, 2.65, 1.6], [1.8, 2.05, 1.25], [2.7, 1.65, .9], [0, 1.65, 1.2]], sum = puffs.reduce((a, p) => a + p[2] ** 2, 0), bolt = [[.3, 1.2], [-.5, -.5], [.25, -.6], [-.55, -2.3], [.1, -2.35], [-.7, -4]];
  let s = 0; return make(n, (i, f) => {
    if (f > .95) return FAR(dust(asp, SKY));
    if (f < .3) { let k = R() * sum, q = puffs.find(p => (k -= p[2] ** 2) < 0) || puffs[2], [x, y, z] = ball(q[2] * (R() < .7 ? 1 : Math.cbrt(R()))); y = Math.max(y, 1.15 - q[1] + R() * .12); const hi = Math.min(1, (q[1] + y - .9) / 3); return [q[0] + x, q[1] + y, z * .8, .05 + R() * .05, ...mul(lerp(SKY, WHITE, hi), .5 + .2 * hi), 1]; }
    if (f < .42) { const ray = R() < .35, a = R() * 6.283, k = Math.floor(R() * 12) / 12 * 6.283, r = ray ? 2.25 + R() * .75 : Math.sqrt(R()) * 1.75, b = ray ? k + gauss() * .035 : a; return [Math.cos(b) * r, 2 + Math.sin(b) * r, gauss() * .35, .055 + R() * .05, ...mul(SUN, .62), 0]; }
    if (f < .455) { const k = Math.min(4, Math.floor(R() * 5)), t = R(), [a, b] = [bolt[k], bolt[k + 1]]; return [a[0] + (b[0] - a[0]) * t + gauss() * .05, a[1] + (b[1] - a[1]) * t, .4 + gauss() * .1, .08 + R() * .06, 1, .93, .7, -2]; }
    if (f < .9) { if (i % 6 === 0) s = R(); const k = i % 6, x = (((s * 977.7) % 1) - .5) * 6.2, z = (((s * 331.3) % 1) - .5) * 2.4; return [x + .012 * k, k * .085, z, .055 - k * .005, ...mul(ICE, .95 - k * .1), 2 + s]; }
    if (i % 5 === 0) s = R(); return [(((s * 977.7) % 1) - .5) * 6.2, 0, (((s * 331.3) % 1) - .5) * 2.4, .035 + R() * .02, ...mul(SKY, .8), 4 + s];
  });
}
/** The next 24 hours as a hillside: as high as it is warm. */
let tallness = 1; export const SPAN = 11.6, hx = h => (h / 23 - .5) * SPAN, hy = h => { const i = Math.min(22, Math.floor(h)), f = h - i, k = f * f * (3 - 2 * f), t = HOURS[i].t + (HOURS[i + 1].t - HOURS[i].t) * k; return (t - LOW) / (HIGH - LOW) * 3.6 * tallness - 1.5 * tallness; }, ht = h => { const i = Math.min(22, Math.floor(h)); return HOURS[i].t + (HOURS[i + 1].t - HOURS[i].t) * (h - i); };
const wet = HOURS.filter(h => h.pop >= 50).map(h => h.i);
const hill = (n, asp) => make(n, (i, f) => {
  if (f > .96) return FAR(dust(asp, SKY)); if (f > .925) { const [x, y, z] = ball(.26); return [x, y, z + 1.1, .06 + R() * .04, 1, .98, .9, -2]; } if (f > .86) { const h = wet[Math.floor(R() * wet.length)] + R() - .5; return [hx(h), hy(Math.max(0, h)), (R() - .5) * 2, .04 + R() * .03, ...mul(SKY, .95), 50]; }
  const h = R() * 23, z = R() * 2 - 1, top = hy(h) - z * z * .25, c = tempRGB(ht(h)); if (R() < .52) return [hx(h), top + gauss() * .04, z * 1.2, .04 + R() * .045, ...mul(c, .62), h]; const d = Math.pow(R(), 1.7); return [hx(h), top + (-2.5 - top) * d, 1.2, .035 + R() * .03, ...mul(c, .5 * (1 - d) + .05), h];
});
/** Rain on a radar screen. */
const RAMP = ['#9be7f5', '#1fa0d8', '#2b6fe0', '#ffe14d', '#ff6a2b', '#e0204f'].map(hex);
const rain = (x, z) => { let v = 0; for (const [a, b, r, k] of [[-.7, .3, 1.9, .9], [.9, -.5, 1.25, .75], [-2.5, 1.4, 1.6, .85], [-1.5, -1.5, 1.2, .55], [2.3, -1.6, .9, .5], [-4, 2.2, 1.7, .8], [.4, 1.6, .9, .45], [3.6, -2.4, 1.2, .55]]) v += k * Math.exp(-((x - a) ** 2 + (z - b) ** 2) / (r * r) * 1.6); return v * (1 + .22 * Math.sin(x * 3.1 + z * 2.3) * Math.sin(z * 4.1 - x)); };
const radar = (n, asp) => make(n, (i, f) => {
  if (f > .97) return FAR(dust(asp, SKY)); if (f > .95) { const t = R(), a = R() * 6.283, r = t < .5 ? Math.sqrt(R()) * .16 : .34; return [Math.cos(a) * r, .1, Math.sin(a) * r, .06, 1, 1, 1, -6]; }
  if (f > .72) { const a = R() * 6.283, k = R(), r = k < .7 ? [1.55, 3.1, 4.7][Math.floor(R() * 3)] : R() * 4.7, b = k < .7 ? a : Math.floor(R() * 4) * 1.5708; return [Math.cos(b) * r, 0, Math.sin(b) * r, .035 + R() * .015, ...mul(SKY, .42), -1]; }
  for (let t = 0; t < 60; t++) { const x = R() * 13 - 7.5, z = R() * 10 - 5, v = rain(x, z); if (v > .16 && R() < .25 + v) { const q = Math.min(4.99, (v - .16) * 5.2), k = Math.floor(q); return [x, .08 + v * .85 * R(), z, .045 + R() * .04, ...mul(lerp(RAMP[k], RAMP[k + 1], q - k), .66), R()]; } } return FAR(dust(asp, SKY));
});
const air = (n, asp) => make(n, (i, f) => { if (f > .95) return FAR(dust(asp, SKY)); const [x, y, z] = ball(1.5 + 2.6 * Math.cbrt(R())); return [x, y * .92, z, .045 + R() * R() * .1, .55 + R() * .35, 0, 0, R()]; });
const ring = (n, asp) => make(n, (i, f) => { if (f > .88) return FAR(dust(asp, SKY)); const out = f < .6, r = (out ? 4.9 : 4.05) + gauss() * .16, a = R() * 6.283, on = out ? a > 4.4 || a < 1.2 : true; return [Math.sin(a) * r, Math.cos(a) * r, gauss() * .22, .035 + R() * .035, ...mul(out ? SUN : SKY, on ? .62 : .1), 0]; });

export function buildShapes(n, W, H, room) {
  const f = frames(W, H, room); tallness = f.tall ? Math.max(1, Math.min(2.1, f.high('hours') / (f.half * 1.8) * 1.35)) : 1; const { asp, tall, half, side } = f, y = (id, d = 0) => tall ? f.mid(id) : d;
  return { tall, asp, S: {
    hero: { mode: 1, data: sign(n, asp), rot: [0, -.22], sway: .16, off: [side * 1.02, y('hero', .1), 0, tall ? f.fit('hero', 8.6, 8) : f.fit('hero', 8.6, 8, .92, 7.8)] },
    sky: { mode: 2, data: weather(n, asp), rot: [.06, -.16], sway: .12, off: [side, y('sky'), 0, tall ? f.fit('sky', 7.6, 8.8) : .92] },
    hours: { mode: 3, data: hill(n, asp), rot: [.2, 0], sway: .05, off: [0, y('hours', 1.25), 0, tall ? Math.min(half * 1.8 / 12.2, f.high('hours') / (6 * tallness)) : half * 1.66 / 12] },
    radar: { mode: 4, data: radar(n, asp), rot: [.78, 0], off: [side * 1.02, y('radar', .1), 0, tall ? f.fit('radar', 10, 8.2) : f.fit('radar', 10.6, 8.6, .96, 8)] },
    air: { mode: 5, data: air(n, asp), rot: [.1, 0], off: [side, y('air'), 0, tall ? f.fit('air', 8.4, 8.2) : f.fit('air', 8.8, 8.4)] },
    phone: { mode: 0, data: ring(n, asp), rot: [0, 0], sway: .3, off: [tall ? 0 : half * .42, y('phone'), tall ? 0 : -1.5, tall ? Math.min(half * .195, .9) : 1.04] },
    get: { mode: 1, data: sign(n, asp), rot: [0, 0], sway: .4, off: [0, y('get', 2.1), 0, tall ? f.fit('get', 8.6, 8) : .56] },
  } };
}
