import { createGate, mix, smooth } from './gate.js';

const $ = query => document.querySelector(query);
const still = matchMedia('(prefers-reduced-motion: reduce)').matches;
const hero = $('.hero'), text = $('.hero__text'), label = $('.hero__label'), words = $('.hero__label span'), down = $('.hero__down');

// how far the camera has gone, from 0 (beside the gate) to 1 (through it)
let way = 0;
const mouse = { x: 0, y: 0, sx: 0, sy: 0 };

function pose(time, aspect) {
  const narrow = aspect < 0.85;
  mouse.sx += (mouse.x - mouse.sx) * 0.05;
  mouse.sy += (mouse.y - mouse.sy) * 0.05;
  const turn = smooth(0, 0.55, way), go = Math.max(way - 0.42, 0) / 0.58;
  const angle = mix(narrow ? 0.62 : 0.5, Math.PI / 2, turn) + mouse.sx * 0.12 * (1 - turn);
  const distance = mix(narrow ? 8.6 : 5.6, narrow ? 7 : 5, turn);
  const forward = go * go * (narrow ? 7.9 : 5.9);
  return {
    eye: [-Math.sin(angle) * distance + forward, mix(0.45, 0, turn) - mouse.sy * 0.3 * (1 - turn), Math.cos(angle) * distance],
    target: [forward * 1.1 + go * 0.5, 0, 0], fov: mix(0.74, 0.95, turn),
    shift: narrow ? [0, mix(0.5, 0, turn)] : [mix(Math.min(0.22 * aspect, 0.42), 0, turn), 0],
    yaw: mix(-0.12, -1.2, turn), hide: narrow ? -4.2 : mix(-1.5, -5, smooth(0.1, 0.35, way)), files: 1 - smooth(0.52, 0.68, way),
    flash: smooth(0.72, 0.93, way) * 0.5, fade: smooth(0.86, 1, way),
  };
}

function place(info) {
  label.style.opacity = info ? info.show * (1 - smooth(0.02, 0.16, way)) : 0;
  if (!info) return;
  label.style.transform = `translate(${info.x * label.parentNode.clientWidth}px, ${info.y * label.parentNode.clientHeight}px)`;
  words.textContent = info.fixed ? 'Fixed, it may pass' : info.text;
  label.classList.toggle('fixed', info.fixed);
}

function start(canvas, options) {
  try {
    return createGate(canvas, { still, ...options });
  } catch (error) {
    console.warn('The gate can not be drawn here.', error);
    return null;
  }
}

function showPicture() {
  $('.hero__gate').hidden = true;
  $('.hero__still').hidden = false;
  hero.style.height = 'auto';
}
if (!start($('.hero__gate'), { pose, label: place })) showPicture();
$('.hero__gate').addEventListener('gate-lost', showPicture);

// the second gate, at the end of the page, is only made when somebody gets there
new IntersectionObserver(([entry], watch) => {
  if (!entry.isIntersecting) return;
  watch.disconnect();
  start(entry.target, {
    files: false,
    pose: (time, aspect) => ({
      eye: [-Math.max(5.4, 4.3 / Math.min(aspect, 1)), Math.sin(time * 0.35) * 0.3, Math.cos(time * 0.27) * 0.5 + mouse.sx * 0.4],
      target: [0, 0, 0], fov: 0.74, shift: [0, 0], hide: -4,
    }),
  });
}, { rootMargin: '700px' }).observe($('.last__gate'));

addEventListener('pointermove', event => {
  mouse.x = event.clientX / innerWidth * 2 - 1;
  mouse.y = event.clientY / innerHeight * 2 - 1;
  const group = event.target.closest?.('.group');
  if (!group) return;
  const box = group.getBoundingClientRect();
  group.style.setProperty('--mx', `${event.clientX - box.left}px`);
  group.style.setProperty('--my', `${event.clientY - box.top}px`);
}, { passive: true });

const steps = $('.way ol'), points = [...steps.children];
function scrolled() {
  if (!still) {
    way = Math.min(Math.max(-hero.getBoundingClientRect().top / Math.max(hero.offsetHeight - innerHeight, 1), 0), 1);
    text.style.opacity = down.style.opacity = 1 - smooth(0.06, 0.3, way);
    text.style.translate = `0 ${-way * 160}px`;
    text.style.visibility = way > 0.3 ? 'hidden' : '';
  }
  const box = steps.getBoundingClientRect();
  const done = still ? 1 : Math.min(Math.max((innerHeight * 0.82 - box.top) / (innerHeight * 0.45), 0), 1);
  steps.style.setProperty('--done', done);
  points.forEach((point, i) => point.classList.toggle('on', done >= (i + 0.12) / points.length));
}
addEventListener('scroll', scrolled, { passive: true });
addEventListener('resize', scrolled);
scrolled();

// the gate over the three files moves once by itself, and then belongs to the visitor
const scan = $('.scan'), slider = $('.scan input');
let touched = false;
const set = value => { slider.value = value; scan.style.setProperty('--x', `${value}%`); };
const rest = innerWidth > 860 ? 50 : 96;
slider.addEventListener('input', () => { touched = true; set(slider.value); });
let held = false;
const drag = event => {
  const box = scan.getBoundingClientRect();
  touched = true;
  set(Math.min(Math.max((event.clientX - box.left) / box.width * 100, 0), 100));
};
scan.addEventListener('pointerdown', event => { if (!event.target.closest('a')) { held = true; drag(event); } });
addEventListener('pointermove', event => { if (held) drag(event); }, { passive: true });
for (const end of ['pointerup', 'pointercancel']) addEventListener(end, () => { held = false; });
function show() {
  if (still) return set(rest);
  const begin = performance.now();
  requestAnimationFrame(function step(now) {
    if (touched) return;
    const t = Math.min((now - begin) / 3600, 1);
    set(t < 0.62 ? mix(4, 97, smooth(0, 0.62, t)) : mix(97, rest, smooth(0.62, 1, t)));
    if (t < 1) requestAnimationFrame(step);
  });
}

if (!still) document.documentElement.classList.add('moves');
const watch = new IntersectionObserver(entries => {
  for (const { isIntersecting, target } of entries) {
    if (!isIntersecting) continue;
    target.classList.add('on');
    if (target === scan) setTimeout(show, 500);
    watch.unobserve(target);
  }
}, { threshold: 0.18 });
document.querySelectorAll('.rise').forEach(element => watch.observe(element));
