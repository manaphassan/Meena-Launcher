// Run with node scripts/test-map-pulse.js. Exercise the actual embedded WebView script with a fake clock.
const assert = require('node:assert/strict');
const fs = require('node:fs');
const vm = require('node:vm');
const source = fs.readFileSync('app/src/main/java/my/hana/meena/ui/components/OpenMapsRadarWidget.kt', 'utf8');
function section(start, end) {
  const a = source.indexOf(start), b = source.indexOf(end, a);
  assert.ok(a >= 0 && b > a);
  return source.slice(a, b);
}
const pulseStart = source.includes('function syncPulse()') ? 'function syncPulse()' : 'window.setRings =';
const script = section('function tick()', '// Overlay drawing') + section(pulseStart, 'window.recenter =');
for (const detailed of [false, true]) {
  let callbacks = new Map(), id = 0, visibilityChange, draws = 0;
  const document = {
    hidden: false,
    getElementById: () => ({clientHeight: 0}),
    addEventListener: (type, fn) => { if (type === 'visibilitychange') visibilityChange = fn; }
  };
  const page = {
    document, window: {}, DETAILED: detailed, INTERACTIVE: detailed,
    timer: null, pulseOn: false, ringsOn: false, RING_KM: [3,5], PULSE_MS: 3000, WAVE_OPACITY: [],
    map: {removeLayer() {}}, ring3: {addTo() {}}, drawOverlay() {},
    waves: [0,1].map(() => ({addTo() {}, setRadius() { draws++; }, setStyle() {}})),
    setInterval(fn, ms) { callbacks.set(++id, {fn,ms}); return id; },
    clearInterval(handle) { callbacks.delete(handle); }
  };
  vm.runInNewContext(script, page);
  const set = page.window.setRings;
  set(true, true);
  for (const {fn,ms} of callbacks.values()) for (let t = ms; t <= 5000; t += ms) fn();
  console.log(detailed ? 'detail' : 'preview', 'wave radius updates in 5s including start:', draws);
  assert.equal(callbacks.size, Number(detailed), 'only the detailed map may pulse');
  assert.equal(draws > 0, detailed);
  document.hidden = true;
  visibilityChange();
  assert.equal(callbacks.size, 0, 'hidden page must release the timer');
  set(true, true);
  assert.equal(callbacks.size, 0);
  document.hidden = false;
  visibilityChange(); visibilityChange();
  assert.equal(callbacks.size, Number(detailed), 'at most one timer on resume');
  set(true, false);
  assert.equal(callbacks.size, 0, 'reduced motion');
  set(false, true);
  assert.equal(callbacks.size, 0, 'rings switched off');
}
