const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');

const root = path.resolve(__dirname, '../../..');
const modelPath = path.join(root, 'src/main/resources/static/js/models/production-lot-model.js');
const appPath = path.join(root, 'src/main/resources/static/js/controllers/production-screen-controller.js');

test('new OP starts with one lot preserving order assignments and stock total', () => {
  const window = {};
  vm.runInNewContext(fs.readFileSync(modelPath, 'utf8'), { window });
  const lots = window.HRG_LOTE_PRODUCCION_MODEL.distribuir({
    sku: 'SKU-1', cantidades: [10], asignaciones: [{ idDetalle: 11, cantidad: 6 }], cantidadStock: 4
  });
  assert.equal(lots.length, 1);
  assert.deepEqual(JSON.parse(JSON.stringify(lots[0].asignaciones)), [{ idDetalle: 11, cantidad: 6 }]);
  assert.equal(lots[0].cantidadStock, 4);
});

test('plan creation has product search and leaves lot splitting to the main screen', () => {
  const app = fs.readFileSync(appPath, 'utf8');
  assert.match(app, /placeholder="C(?:\u00f3|\u00c3\u00b3)digo o nombre\.\.\."/);
  assert.match(app, /Cada OP se crea con un (?:\u00fanico|\u00c3\u00b3nico) lote inicial/);
  assert.match(app, /lotes:\s*\[\s*\{/);
  assert.match(app, /asignaciones:\s*asignaciones\.map\(\(a\)\s*=>\s*\(\{\s*idDetalle:\s*a\.idDetalle,\s*cantidad:\s*a\.cantidad,?\s*\}\)\)/);
  assert.doesNotMatch(app, /omp-lote-cantidad|HRG_PRODUCTION_LOT_EDITOR_VIEW/);
});

test('PMP production quantities are whole units and stock product selector is searchable', () => {
  const app = fs.readFileSync(appPath, 'utf8');
  const service = fs.readFileSync(path.join(root, 'src/main/java/pe/hrg/construmet/servicio/PlanProduccionV4Servicio.java'), 'utf8');
  assert.match(app, /id="pmp-stock-producto-buscar" type="search"/);
  assert.match(app, /pmp-cantidad" type="number" min="1"[^>]*step="1"/);
  assert.match(app, /!Number\.isInteger\(cantidad\)/);
  assert.match(service, /d\.cantidad\(\)\.stripTrailingZeros\(\)\.scale\(\)>0/);
  assert.match(service, /m\.cantidad\(\)\.stripTrailingZeros\(\)\.scale\(\)>0/);
  assert.match(service, /nueva\.stripTrailingZeros\(\)\.scale\(\)>0/);
});

test('production lots store a direct product FK and are backfilled with a safe-update-compatible key', () => {
  const service = fs.readFileSync(path.join(root, 'src/main/java/pe/hrg/construmet/servicio/PlanProduccionV4Servicio.java'), 'utf8');
  const migration = fs.readFileSync(path.resolve(root, '../Base de Datos Mysql/2026-10-20-lote-producto-directo.sql'), 'utf8');
  assert.match(service, /lote_produccion\(id_op,id_producto,id_op_modelo/);
  assert.match(service, /lote\[4\],lote\[3\],codigo,seq,nueva/);
  assert.match(migration, /FOREIGN KEY \(id_producto\) REFERENCES producto\(id_producto\)/);
  assert.match(migration, /WHERE l\.id_producto IS NULL AND l\.id_lote>0/);
  assert.doesNotMatch(migration, /CREATE\s+(?:TRIGGER|PROCEDURE)/i);
});

test('advance form always uses the fresh lot list returned for the OP', () => {
  const screen = fs.readFileSync(appPath, 'utf8');
  assert.match(screen, /const detalle = await HRG_API\.produccion\.obtenerOrden\(idOP\)/);
  assert.match(screen, /const lotesActivos=\(detalle\.lotes\|\|\[\]\)/);
  assert.doesNotMatch(screen, /lotes\|\|detalle\.lotes/);
});
