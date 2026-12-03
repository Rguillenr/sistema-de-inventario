const test = require('node:test');
const assert = require('node:assert/strict');
const { bindSequenceControls } = require('../../main/resources/static/js/controllers/production-controller.js');

function button(dataset) { return { dataset, disabled: false, onclick: null }; }

test('persists OP ordering through the API and redraws its plan', async () => {
  const move = button({ plan: '8', indice: '0', delta: '1' });
  const calls = [];
  const rendered = [];
  const container = { querySelectorAll: selector => selector === '.btn-mover-op' ? [move] : [] };
  const plans = [{ resumen: { id: 8 }, detalle: { ordenes: [{ id: 20 }, { id: 21 }] } }];
  const api = { produccion: { ordenarOPs: async (...args) => calls.push(args) } };
  bindSequenceControls(container, plans, api, async (...args) => rendered.push(args), () => {});

  await move.onclick();

  assert.deepEqual(calls, [[8, [21, 20]]]);
  assert.deepEqual(rendered, [[container, 8]]);
  assert.equal(move.disabled, true);
});

test('does not persist a sequence move beyond the final lot', async () => {
  const move = button({ plan: '8', orden: '20', indice: '0', delta: '1' });
  let called = false;
  const container = { querySelectorAll: selector => selector === '.btn-mover-lote' ? [move] : [] };
  const plans = [{ resumen: { id: 8 }, detalle: { ordenes: [{ id: 20, lotes: [{ id: 30 }] }] } }];
  const api = { produccion: { ordenarLotes: async () => { called = true; } } };
  bindSequenceControls(container, plans, api, async () => {}, () => {});

  await move.onclick();

  assert.equal(called, false);
  assert.equal(move.disabled, false);
});
