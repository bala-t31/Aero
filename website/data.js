// Made-up weather for one place, shared by the phone and the lights so both always agree. Seasons follow a warm coastal city.
import { hex, lerp } from './lights.js';
const HI = [26, 29, 34, 36, 36, 34, 33, 33, 33, 32, 30, 27], LO = [14, 17, 22, 25, 26, 27, 26, 26, 26, 24, 19, 15], WET = [.04, .07, .1, .13, .25, .55, .7, .68, .5, .22, .05, .03];
const STOPS = [[-10, '#5e9bff'], [0, '#6fc3ff'], [10, '#63ddc0'], [18, '#9be06a'], [24, '#ffd54a'], [30, '#ffa043'], [36, '#ff5e57'], [44, '#d9387f']].map(([t, c]) => [t, hex(c)]);
/** Aero's own temperature colours. */
export const tempRGB = t => { t = Math.max(-10, Math.min(44, t)); const i = Math.max(1, STOPS.findIndex(s => s[0] >= t)), [a, ca] = STOPS[i - 1], [b, cb] = STOPS[i]; return lerp(ca, cb, (t - a) / (b - a)); };
export const tempColor = t => `rgb(${tempRGB(t).map(v => Math.round(v * 255))})`;
const now = new Date(); export const TODAY = new Date(now.getFullYear(), now.getMonth(), now.getDate()), dayAt = n => new Date(TODAY.getFullYear(), TODAY.getMonth(), TODAY.getDate() + n);
const rnd = (n, k) => { const x = Math.sin(n * 12.9898 + k * 78.233) * 43758.5453; return x - Math.floor(x); };
const season = (a, d) => { const m = d.getMonth(), f = (d.getDate() - 15) / 30, o = (m + Math.sign(f) + 12) % 12; return a[m] + (a[o] - a[m]) * Math.abs(f); };
/** One day in the diary: the past is fixed, so it never changes between visits. */
export function dayOf(n) { const d = dayAt(n), id = Math.round(d / 864e5), wet = rnd(id, 1) < season(WET, d), heavy = rnd(id, 2), hi = season(HI, d) + (rnd(id, 3) - .5) * 5 - (wet ? 2 : 0), lo = season(LO, d) + (rnd(id, 4) - .5) * 3, rain = wet ? 1 + heavy * heavy * 42 : 0; return { d, hi: Math.round(hi), lo: Math.round(Math.min(lo, hi - 4)), rain: Math.round(rain * 10) / 10, code: wet ? heavy > .8 ? 95 : heavy > .5 ? 63 : 61 : rnd(id, 5) < .55 ? 0 : 2, aqi: Math.round(70 + rnd(id, 6) * 90) }; }
export const NOW = 14, MIN = 10, HIGH = Math.round(season(HI, TODAY)) + 1, LOW = Math.round(season(LO, TODAY));
const CODE = [2, 63, 63, 61, 3, 2, 2, 0, 0, 0, 0, 0, 0, 0, 2, 2, 0, 0, 0, 0, 2, 2, 2, 2], POP = [35, 80, 85, 55, 20, 10, 5, 0, 0, 0, 0, 0, 0, 0, 5, 5, 0, 0, 0, 5, 10, 10, 15, 20];
/** The next 24 hours from now. */
export const HOURS = CODE.map((code, i) => { const h = (NOW + i) % 24, warm = Math.cos((h - 14.5) / 24 * 6.283) * .5 + .5; const t = LOW + (HIGH - LOW) * warm - (i > 0 && i < 4 ? 2.5 : 0); return { i, h, t: Math.round(t), code, pop: POP[i], day: h >= 6 && h < 18 }; });
export const DAYS = [{ hi: HIGH, lo: LOW, code: 63, pop: 85, mm: 9.4 }, { hi: -1, lo: 0, code: 2, pop: 20, mm: 0 }, { hi: 0, lo: 0, code: 0, pop: 5, mm: 0 }, { hi: 1, lo: 1, code: 0, pop: 0, mm: 0 }, { hi: 2, lo: 1, code: 2, pop: 10, mm: 0 }, { hi: 0, lo: 2, code: 61, pop: 60, mm: 3.1 }, { hi: -3, lo: 1, code: 95, pop: 75, mm: 18.2 }, { hi: -2, lo: 0, code: 61, pop: 45, mm: 2.2 }, { hi: -1, lo: -1, code: 2, pop: 15, mm: 0 }, { hi: 0, lo: -1, code: 0, pop: 5, mm: 0 }].map((x, i) => i ? { ...x, i, hi: HIGH + x.hi, lo: LOW + x.lo } : { ...x, i });
export const AQI = 128, BANDS = [[50, 'Good', '#34c759', 'Air is clean. Enjoy being outside.'], [100, 'Moderate', '#ffcc00', 'Fine for most people. Very sensitive people may want to take it easy outdoors.'], [150, 'Unhealthy for sensitive groups', '#ff9500', 'Children, older adults and people with asthma should cut down long outdoor activity.'], [200, 'Unhealthy', '#ff3b30', 'Wear a mask outside and keep long outdoor exercise short.'], [300, 'Very unhealthy', '#af52de', 'Stay indoors if you can. Wear a good mask (N95) outside.'], [500, 'Hazardous', '#8e1b3a', 'Avoid going outside. Keep windows closed.']];
export const band = a => BANDS.find(b => a <= b[0]) || BANDS[5];
const NAMES = { 0: 'Clear', 1: 'Mostly clear', 2: 'Partly cloudy', 3: 'Cloudy', 61: 'Light rain', 63: 'Rain', 73: 'Snow', 95: 'Thunderstorm' }; export const nameOf = c => NAMES[c];
export const hour = h => `${(h + 11) % 12 + 1} ${h % 24 < 12 ? 'AM' : 'PM'}`, wd = (n, o = 'long') => n === 0 ? 'Today' : n === 1 && o === 'long' ? 'Tomorrow' : dayAt(n).toLocaleDateString('en-GB', { weekday: o });
