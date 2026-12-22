// The parts every app on this family's phones is made of: cards, rows, switches, charts, the glass tab bar.
export const ic = (d, s = 24, st = '') => `<svg class="ic" viewBox="0 0 24 24" width="${s}" height="${s}" style="${st}" aria-hidden="true"><path fill-rule="evenodd" d="${d}"/></svg>`;
export const card = (h, cls = '', attr = '') => `<div class="card ${cls}" ${attr}>${h}</div>`;
export const btn = (act, h, cls = '', label = '', attr = '') => `<button type="button" class="${cls}" data-act="${act}"${label ? ` aria-label="${label}"` : ''} ${attr}>${h}</button>`;
export const cap = (t, cls = '') => `<p class="cap ${cls}">${t}</p>`, lab = t => `<p class="lab">${t}</p>`, label = t => `<p class="lab sec">${t}</p>`;
export const head = (t, r = '', act = '') => `<div class="ct"><b>${t}</b>${r ? act ? btn(act, r, 'link') : `<span>${r}</span>` : ''}</div>`;
export const seg = (act, o, sel) => `<div class="seg" style="--n:${o.length};--p:${sel}"><i></i>${o.map((x, i) => `<button type="button" data-act="${act}:${i}" aria-pressed="${i === sel}">${x}</button>`).join('')}</div>`;
export const sw = (act, on, l) => `<button type="button" class="sw" role="switch" aria-checked="${!!on}" aria-label="${l}" data-act="${act}"><i></i></button>`;
export const swRow = (act, t, sub, on) => `<div class="row"><div><p>${t}</p>${sub ? cap(sub) : ''}</div>${sw(act, on, t)}</div>`;
export const row = (l, v) => `<div class="row"><div><p>${l}</p></div><span class="sub">${v}</span></div>`;
export const grid = items => card(`<div class="grid">${items.map(([l, v]) => `<div>${cap(l)}<p class="gv">${v}</p></div>`).join('')}</div>`);
export const chips = (act, l, on, cls = '') => `<div class="chips ${cls}">${l.map((t, i) => btn(`${act}:${i}`, t, 'chip' + (i === on ? ' on' : ''))).join('')}</div>`;
export const gap = h => `<div style="height:${h}px"></div>`;
export const slider = (id, v, a, b, step, l, col = 'var(--acc)') => `<input type="range" data-in="${id}" min="${a}" max="${b}" step="${step}" value="${v}" aria-label="${l}" style="--v:${(v - a) / (b - a)};--sl:${col}">`;
export const ring = (f, size, w, col = 'var(--acc)', track = 'var(--fill)') => { const r = (size - w) / 2, c = 2 * Math.PI * r, o = `cx="${size / 2}" cy="${size / 2}" r="${r}" fill="none" stroke-width="${w}"`; return `<svg class="ring" width="${size}" height="${size}" aria-hidden="true"><circle ${o} stroke="${track}" opacity=".6"/><circle ${o} stroke="${col}" stroke-linecap="round" stroke-dasharray="${c * f} ${c}" transform="rotate(-90 ${size / 2} ${size / 2})"/></svg>`; };
export const title = (t, s, r = '') => `<div class="title"><div><h3>${t}</h3>${s ? `<p class="sub">${s}</p>` : ''}</div>${r}</div>`;
export const glassBtn = (act, icon, l, cls = '') => btn(act, ic(icon, 20), 'round ' + cls, l);
const BACK = 'M15.41,7.41L14,6l-6,6 6,6 1.41,-1.41L10.83,12z';
export const sheetTop = (t, s = '') => `<div class="stop">${glassBtn('back', BACK, 'Back')}<div>${s ? cap(s) : ''}<h4>${t}</h4></div></div>`;
export const path = pts => pts.map(([x, y], i) => `${i ? 'L' : 'M'}${x.toFixed(1)} ${y.toFixed(1)}`).join('');
/** A smooth line through points. */
export const curve = p => p.map(([x, y], i) => { if (!i) return `M${x.toFixed(1)} ${y.toFixed(1)}`; const [a, b] = p[i - 1], m = (a + x) / 2; return `C${m.toFixed(1)} ${b.toFixed(1)} ${m.toFixed(1)} ${y.toFixed(1)} ${x.toFixed(1)} ${y.toFixed(1)}`; }).join('');

/**
 * The phone and its input. st is the app's state: { tab, stack, home, stand }.
 * pages: one function per tab, sheets: by name, home(): home-screen widgets, full(): a full-screen page such as Standby.
 */
export function createShell({ st, tabs, side, pages, sheets, home, full, act, input = () => {}, look, after = () => {}, tick = () => {}, go, clock = () => '9:41' }) {
  const el = document.createElement('div'); el.className = 'phone';
  el.innerHTML = `<div class="glass"><div class="screen" data-theme="dark"><div class="sbar"><span class="clk"></span><i></i>
      <svg viewBox="0 0 24 24" width="17" height="17"><path d="M1,9l2,2c4.97,-4.97 13.03,-4.97 18,0l2,-2C16.93,2.93 7.08,2.93 1,9zM9,17l3,3 3,-3c-1.65,-1.66 -4.34,-1.66 -6,0zM5,13l2,2c2.76,-2.76 7.24,-2.76 10,0l2,-2C15.14,9.14 8.87,9.14 5,13z"/></svg><svg viewBox="0 0 24 24" width="16" height="16"><path d="M2 22h20V2z"/></svg><svg viewBox="0 0 12 20" width="10" height="17"><path d="M4 0h4v2h2.500A1.500 1.500 0 0 1 12 3.500v15a1.500 1.500 0 0 1-1.500 1.500h-9A1.500 1.500 0 0 1 0 18.500v-15A1.500 1.500 0 0 1 1.500 2H4z"/></svg></div>
    <div class="app"><div class="glow"></div><div class="page" tabindex="-1"></div><div class="tabs"></div></div><div class="over"></div><div class="home"></div><div class="full"></div><div class="nav"></div></div><div class="off"></div><div class="cam"></div></div><i class="k1"></i><i class="k2"></i>`;
  const $ = q => el.querySelector(q), screen = $('.screen'), page = $('.page'), bar = $('.tabs'), over = $('.over'), hm = $('.home'), fl = $('.full');
  function draw(keep = true) {
    const y = page.scrollTop, top = st.stack[st.stack.length - 1], oy = over.scrollTop, xs = [...el.querySelectorAll('[data-x]')].map(e => [e.dataset.x, e.scrollLeft]);
    page.innerHTML = pages[st.tab](); page.scrollTop = keep ? y : 0;
    bar.innerHTML = `<div class="bar" style="--p:${st.tab}"><i></i>${tabs.map(([l, i], n) => btn('tab:' + n, ic(i, 22) + `<span>${l}</span>`, n === st.tab ? 'on' : '')).join('')}</div>${btn(side[0], ic(side[1], 24), 'side', side[2])}`;
    if (top) { over.innerHTML = sheets[top[0]](top[1]); over.scrollTop = keep ? oy : 0; }
    over.classList.toggle('in', !!top); page.inert = bar.inert = !!(top || st.home || st.stand); over.inert = !top || !!(st.home || st.stand);
    hm.classList.toggle('in', !!st.home); hm.inert = !st.home; if (st.home) hm.innerHTML = home();
    fl.classList.toggle('in', !!st.stand); fl.inert = !st.stand; if (st.stand) fl.innerHTML = full();
    if (keep) for (const [k, v] of xs) { const e = el.querySelector(`[data-x="${k}"]`); if (e) e.scrollLeft = v; }
    el.classList.toggle('standing', !!st.stand); look(screen, st.home || st.stand); $('.clk').textContent = clock(); after(el);
  }
  const all = { tab: v => { if (+v !== st.tab) { st.tab = +v; draw(false); } }, back: () => { st.stack.pop(); draw(); }, open: () => { st.home = false; draw(); }, nop: () => {}, ...act(draw, (n, v) => { st.stack.push([n, v]); draw(); over.scrollTop = 0; }) };
  el.addEventListener('click', e => {
    const b = e.target.closest('[data-act]'); if (!b) return; const id = b.dataset.act, [k, ...v] = id.split(':'); all[k](...v);
    const again = el.querySelector(`[data-act="${CSS.escape(id)}"]`); if (again && document.activeElement !== again && !again.closest('[inert]')) again.focus({ preventScroll: true });
  });
  el.addEventListener('input', e => { const i = e.target; if (i.type !== 'range') return; i.style.setProperty('--v', (i.value - i.min) / (i.max - i.min)); input(i.dataset.in, +i.value, i, draw); });
  el.addEventListener('change', e => { if (e.target.type === 'range') draw(); });
  let timer = 0, on = -1;
  const phone = {
    el, state: st, draw,
    /** Shows one feature, by its id. */
    go(id) { st.stack = []; st.home = st.stand = false; go(id, st); draw(false); const at = el.querySelector(`[data-at="${id}"]`); if (at) { const box = at.closest('.page,.over'); box.scrollTop = at.offsetTop - 64; } },
    /** Screen brightness, 0 (off) to 1. The live numbers only run while it is on. */
    light(v) { if (v === on) return; on = v; $('.off').style.opacity = 1 - v; const run = v > .5; el.classList.toggle('run', run); if (run && !timer) timer = setInterval(() => tick(el, draw), 1000); if (!run && timer) { clearInterval(timer); timer = 0; } },
  };
  draw(false); phone.light(1); return phone;
}
