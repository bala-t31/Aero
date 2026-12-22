import { $, clamp, smooth, write, choices, createStory } from './story.js';
import { buildShapes, REST, hx, hy } from './shapes.js';
import { createPhone, FEATURES } from './phone.js';
import { HOURS, hour, nameOf, band } from './data.js';
import { hex } from './lights.js';

// The sky: what falls from the cloud. The words are what Aero itself would say.
const SAY = ['Sunscreen · UV 8', 'Umbrella — rain within the hour', 'Thunderstorm around 5 PM', 'Wrap up warm']; const w = [0, 1, 0, 0]; let kind = 1; choices($('#kinds'), ['Clear', 'Rain', 'Storm', 'Snow'], i => { kind = i; $('#say').textContent = SAY[i]; }, 1);
// The hours: drag to move through the day
const range = $('#hour'), info = $('#hinfo'); let hr = 0; const tell = () => { const h = HOURS[+range.value]; info.innerHTML = `<b>${h.t}°</b><span>${h.i ? hour(h.h) : 'Now'} · ${nameOf(h.code)}${h.pop >= 20 ? ` · ${h.pop}% rain` : ''}</span>`; range.setAttribute('aria-valuetext', `${hour(h.h)}, ${h.t} degrees, ${nameOf(h.code)}`); }; let touched = false; range.oninput = () => { touched = true; tell(); }; tell();
// The radar: the last hour, playing on its own until someone takes over
const past = $('#past'), ago = $('#ago'); let rt = 1, taken = false; const when = () => { const m = Math.round((60 - past.value) / 10) * 10; ago.textContent = m ? `${m} min ago` : 'Now'; }; past.oninput = () => { taken = true; when(); }; when();
// The air: how much is in it
const AIR = [42, 128, 176], col = [.2, .78, .35]; let a = AIR[1], shown = AIR[1]; choices($('#airs'), AIR, i => { a = AIR[i]; const b = band(a); if (!document.documentElement.classList.contains('live')) return; $('#airname').textContent = b[1]; $('#airsay').textContent = b[3]; }, 1);

createStory({
  scenes: [['hero', 1], ['sky', 1.5], ['hours', 1.6], ['radar', 1.6], ['air', 1.4], ['phone', 3.6], ['get', .6]], tab: {},
  rest: REST, build: buildShapes, phone: createPhone(), features: FEATURES,
  frame(c) {
    const x = c.x, e = k => 1 - Math.exp(-k * c.dt); w.forEach((v, i) => { w[i] = v + ((i === kind ? 1 : 0) - v) * e(4); x[i] = w[i]; });
    if (!touched && c.now === 'hours') { const v = Math.round(smooth(.05, 1.15, c.local('hours')) * 23); if (+range.value !== v) { range.value = v; tell(); } } hr += (range.value - hr) * e(9); x[4] = hr; x[5] = hx(hr); x[6] = hy(hr) + .3; c.quiet = c.now === 'hours';
    if (c.on('hours')) { const [X, Y] = c.spot('hours', [hx(hr), hy(hr) + .3, 1.1]), half = info.offsetWidth / 2 + 12; info.style.transform = `translate(${clamp(X, half, c.W - half).toFixed(1)}px,${Math.max(c.tall ? 142 : 150, Y - 26).toFixed(1)}px) translate(-50%,-100%)`; }
    if (!taken && c.now === 'radar') { past.value = Math.min(60, c.t * 11 % 78); when(); } rt += (past.value / 60 - rt) * e(taken ? 8 : 5); x[7] = rt; past.style.setProperty('--v', past.value / 60);
    shown += (a - shown) * e(6); if (c.on('air')) write($('#airn'), String(Math.round(shown))); x[8] = clamp((shown - 20) / 165, .06, 1); hex(band(a)[2]).forEach((v, i) => { col[i] += (v - col[i]) * e(5); x[9 + i] = col[i]; });
    if (c.on('air')) { const [X, Y] = c.spot('air', [0, 0, 0]); $('#airbig').style.transform = `translate(${X.toFixed(1)}px,${Y.toFixed(1)}px) translate(-50%,-50%)`; }
  },
});
