// The story: scrolling moves one swarm of lights from shape to shape, and the words along with it.
import { createField } from './field.js';
export const $ = s => document.querySelector(s), clamp = (x, a = 0, b = 1) => Math.min(b, Math.max(a, x)), smooth = (a, b, x) => { x = clamp((x - a) / (b - a)); return x * x * (3 - 2 * x); };
export const el = (tag, html, to) => { const e = document.createElement(tag); e.innerHTML = html; if (tag === 'button') e.type = 'button'; to.append(e); return e; };
const memo = new Map(); export const write = (e, v) => { if (memo.get(e) !== v) { memo.set(e, v); e.textContent = v; } };
const root = document.documentElement;

/** A row of buttons where one is chosen. */
export function choices(to, names, pick, start = 0) { const b = names.map((n, i) => { const x = el('button', n, to); x.onclick = () => set(i); return x; }); const set = i => { b.forEach((x, j) => x.setAttribute('aria-pressed', i === j)); pick(i); }; set(start); return set; }

/**
 * scenes [[id, screens of scrolling]], rest GLSL, build(n, W, H, room) -> { S: shapes by id, tall, ... },
 * frame(c) once per frame with c.x (16 numbers for the lights), laid(c) after every new layout, phone + features for the try-it scene.
 */
export function createStory({ scenes: list, rest, build, frame, laid = () => {}, stops = {}, tab = {}, phone = null, features = [], many = 30000 }) {
  const device = $('#device'), names = $('#list'), line = $('#line'); let feature = -1, jump = null, tabs = [];
  if (phone) {
    device.append(phone.el); device.addEventListener('click', () => device.classList.add('using')); // it scrolls inside only once it has been tapped
    tabs = features.map(([id, name], i) => { const b = el('button', name, names); b.setAttribute('role', 'tab'); b.id = 'f-' + id; b.setAttribute('aria-controls', 'device'); b.onclick = () => jump ? jump(i) : show(i); return b; });
    names.addEventListener('keydown', e => { const d = { ArrowRight: 1, ArrowDown: 1, ArrowLeft: -1, ArrowUp: -1 }[e.key]; if (!d) return; e.preventDefault(); const b = tabs[(feature + d + tabs.length) % tabs.length]; b.focus({ preventScroll: true }); b.click(); });
  }
  function show(i) { if (!phone || i === feature) return; feature = i; device.classList.remove('using'); phone.go(features[i][0]); line.textContent = features[i][2]; device.setAttribute('aria-labelledby', tabs[i].id); tabs.forEach((b, j) => { b.setAttribute('aria-selected', i === j); b.tabIndex = i === j ? 0 : -1; }); const b = tabs[i]; names.scrollTo({ left: b.offsetLeft + b.offsetWidth / 2 - names.clientWidth / 2, behavior: 'smooth' }); }
  const scale = (s, h) => { phone.el.style.setProperty('--s', s); phone.el.style.setProperty('--h', Math.round(h)); };
  function plain() { root.classList.remove('live', 'wide'); if (!phone) return; jump = null; device.style.cssText = ''; device.inert = false; phone.light(1); scale(Math.min(.86, (root.clientWidth - 40) / 438), 892); show(Math.max(0, feature)); }
  if (root.classList.contains('live')) try { return start(); } catch (e) { console.error(e); plain(); } else plain();

  function start() {
    const small = Math.min(innerWidth, innerHeight) < 760, field = createField($('#gl'), small ? many / 2 : many, rest);
    const scenes = list.map(([id, len]) => ({ id, len, el: $('#' + id) })); let end = 0; for (const s of scenes) { s.at = end; end += s.len; } const END = end, by = Object.fromEntries(scenes.map(s => [s.id, s]));
    let W, H, tall, quality = 1, world, shapeAt = '', S = scrollY, last = 0, slow = 0, frames = 0, lit = ''; const mouse = { x: 0, y: 0, sx: 0, sy: 0, px: 9, py: 9 };
    const F0 = .35, F1 = by.phone ? by.phone.len - .45 : 1, featureY = i => by.phone.at + F0 + (i + .5) / features.length * (F1 - F0); if (phone) jump = i => scrollTo({ top: featureY(i) * H });
    const c = { x: new Float32Array(16), t: 0, dt: 0, now: scenes[0].id, by, field, mouse, quiet: false, on: id => memo.get(by[id]) || 0, local: id => c.g - by[id].at, spot: (id, p) => field.place(world.S[id], p, [mouse.sx * .07, -mouse.sy * .05], W, H), swap: (id, data) => field.update(scenes.findIndex(s => s.id === id), data) };

    const under = () => line.closest('.words').offsetTop + line.offsetTop + line.offsetHeight + 12; // where the words above the phone end
    function resize(force) {
      const w = root.clientWidth, h = innerHeight; if (!force && w === W && Math.abs(h - H) < 130 && matchMedia('(pointer: coarse)').matches) return; // the address bar hiding is not a new size
      const keep = H ? scrollY / H : 0; W = w; H = h; root.style.setProperty('--vh', H + 'px'); $('#run').style.height = (END + 1) * H + 'px'; if (keep && force !== 'quality') scrollTo(0, keep * H);
      field.size(W, H, Math.min(devicePixelRatio, small ? 2 : 1.75) * quality);
      if (shapeAt !== W + ',' + H || force === true) {
        shapeAt = W + ',' + H; const room = {}; // on tall screens, the free band each scene's words leave for the picture
        for (const s of scenes) { const w = s.el.querySelector('.words'), p = s.el.querySelector('.panel'); if (p) s.el.style.setProperty('--panel', p.offsetHeight + Math.max(20, H * .03) + 22 + 'px'); room[s.id] = [80, Math.max(210, H - (parseFloat(getComputedStyle(w).bottom) || 0) - w.offsetHeight - 14)]; }
        if (phone) { show(Math.max(0, feature)); room.phone = [under(), H - 12]; }
        world = build(field.count, W, H, room); tall = world.tall; root.classList.toggle('wide', !tall); field.set(scenes.map(s => world.S[s.id])); Object.assign(c, { W, H, tall, world }); laid(c);
      }
      if (!phone) return;
      const top = tall ? under() : 84, room = H - top - (tall ? 12 : 26); let h1 = 892, s = Math.min(room / 918, 1);
      if (tall) { s = Math.min((W - 24) / 438, 1.05); h1 = clamp(room / s - 26, 860, 892); s = Math.min(s, room / (h1 + 26)); } // always a real phone's proportions
      scale(s, h1); device.style.left = (tall ? (W - 438 * s) / 2 : W * .71 - 219 * s) + 'px'; device.style.top = top + 'px';
    }
    addEventListener('pointermove', e => { mouse.cx = e.clientX; mouse.cy = e.clientY; mouse.x = e.clientX / W * 2 - 1; mouse.y = 1 - e.clientY / H * 2; if (e.pointerType === 'mouse') { mouse.px = mouse.x; mouse.py = mouse.y; } });
    document.addEventListener('pointerleave', () => { mouse.px = mouse.py = 9; });

    function step(dt) {
      c.dt = dt; c.t += dt; S += (scrollY - S) * (1 - Math.exp(-11 * dt)); if (Math.abs(scrollY - S) < .3) S = scrollY; const g = c.g = Math.min(S / H, END), k = 1 - Math.exp(-4 * dt); mouse.sx += (mouse.x - mouse.sx) * k; mouse.sy += (mouse.y - mouse.sy) * k;
      let mix = 0; scenes.forEach((s, i) => { if (i) mix += smooth(s.at - .5, s.at + .12, g); }); c.now = scenes[Math.round(mix)].id; c.mix = mix;
      scenes.forEach((s, i) => { const end = s.at + s.len, a = i ? smooth(s.at - .12, s.at + .16, g) : 1, b = i < scenes.length - 1 ? smooth(end - .52, end - .24, g) : 0, o = Math.round(a * (1 - b) * 100) / 100; if (memo.get(s) === o) return; memo.set(s, o); s.el.classList.toggle('on', o > 0); s.el.inert = o < .5; s.el.style.setProperty('--o', o); s.el.style.setProperty('--y', ((1 - a) * 40 - b * 40).toFixed(1) + 'px'); });
      if (phone) { const p = g - by.phone.at, up = smooth(-.3, .22, p) * (1 - smooth(by.phone.len - .48, by.phone.len - .15, p)); if (p > -.4) show(clamp(Math.floor((p - F0) / (F1 - F0) * features.length), 0, features.length - 1)); if (memo.get(device) !== up) { memo.set(device, up); phone.light(smooth(.6, 1, up)); device.inert = up < .9; } device.style.transform = `perspective(1600px) translate3d(0,${((1 - up) * H * .5).toFixed(1)}px,0) rotateX(${((1 - up) * 24).toFixed(2)}deg) rotateY(${(tall ? 0 : mouse.sx * 5 - 5 * (1 - up)).toFixed(2)}deg)`; }
      c.quiet = false; frame(c);
      field.draw(mix, { t: c.t, x: c.x, shift: [mouse.sx * .07, -mouse.sy * .05], push: c.quiet ? [9, 9] : [mouse.px, mouse.py] });
      if (lit !== c.now) { lit = c.now; root.classList.toggle('tuck', c.now === 'phone'); const k = tab[c.now] || c.now; document.querySelectorAll('.top nav a').forEach(a => a.classList.toggle('on', a.hash === '#' + k)); }
    }
    const rests = Object.fromEntries(scenes.map((s, i) => [s.id, i ? s.id === 'phone' ? featureY(0) : i === scenes.length - 1 ? END : s.at + (stops[s.id] ?? .45) : 0]));
    document.querySelectorAll('a[href^="#"], [data-to]').forEach(a => a.addEventListener('click', e => { const to = rests[a.dataset.to || a.hash.slice(1)]; if (to !== undefined) { e.preventDefault(); scrollTo({ top: to * H, behavior: 'smooth' }); } }));
    const tick = ms => {
      requestAnimationFrame(tick); if (document.hidden || scrollY > (END + 1.05) * H || window.__story.lock) { last = ms; return; } const dt = Math.min(.05, (ms - last) / 1000); last = ms;
      if (++frames > 40) { slow = slow * .95 + (dt > .024 ? .05 : 0); if (slow > .6 && quality > .5) { quality *= .8; slow = frames = 0; resize('quality'); } } // a phone that struggles gets fewer pixels
      step(dt);
    };
    window.__story = { step, by, END, rests, featureY, c };
    resize(true); addEventListener('resize', () => resize()); document.fonts?.ready.then(() => resize(true)); requestAnimationFrame(tick); return c;
  }
}
