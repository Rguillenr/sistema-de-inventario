const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');

const root = path.resolve(__dirname, '../../..');
const staticRoot = path.join(root, 'src/main/resources/static');

test('production inventory matches the shared inventory screen patterns', () => {
  const view = fs.readFileSync(path.join(staticRoot, 'js/views/production-inventory-view.js'), 'utf8');
  const controller = fs.readFileSync(path.join(root, 'src/main/java/pe/hrg/construmet/controlador/InventarioProduccionControlador.java'), 'utf8');
  for (const selector of ['#productionInventorySearch', '#productionInventoryClassification', '#productionInventoryOrder', '#productionInventorySize', '#productionInventoryPrev', '#productionInventoryNext', '#resetProductionInventoryFilters']) {
    assert.ok(view.includes(selector), `Missing inventory control ${selector}`);
  }
  for (const pattern of [/class="view-head"/, /class="toolbar inventory-record-filters"/, /class="panel-head"/, /class="data"/, /class="pagination-bar"/, /data-stage=/]) {
    assert.match(view, pattern);
  }
  for (const parameter of ['buscar', 'etapa', 'clasificacion', 'idOrden', 'pagina', 'tamanio']) {
    assert.ok(view.includes(`${parameter}: state.`), `Inventory should send ${parameter} to the API`);
    assert.ok(controller.includes(`String ${parameter}`) || controller.includes(`Long ${parameter}`) || controller.includes(`int ${parameter}`), `Controller should accept ${parameter}`);
  }
  assert.doesNotMatch(view, /HRG_API\.[\s\S]{0,80}\.(?:crear|actualizar|eliminar|registrar)/, 'Production balances stay read-only');
});

test('production records mirror global inventory history filters and keep movements read-only', () => {
  const view = fs.readFileSync(path.join(staticRoot, 'js/views/production-records-view.js'), 'utf8');
  const controller = fs.readFileSync(path.join(root, 'src/main/java/pe/hrg/construmet/controlador/RegistroProduccionControlador.java'), 'utf8');
  for (const selector of ['#productionRecordsType', '#productionRecordsArea', '#productionRecordsFrom', '#productionRecordsTo', '#productionRecordsSearch', '#productionRecordsSize', '#productionRecordsPrev', '#productionRecordsNext', '#resetProductionRecordsFilters']) {
    assert.ok(view.includes(selector), `Missing history control ${selector}`);
  }
  for (const pattern of [/class="view-head"/, /class="toolbar inventory-record-filters"/, /class="panel-head"/, /class="data"/, /class="pagination-bar"/, /AVANCE_AREA/, /TRASLADO_FASE/, /DESPACHO/]) {
    assert.match(view, pattern);
  }
  for (const parameter of ['buscar', 'desde', 'hasta', 'etapa', 'tipo', 'pagina', 'tamanio']) {
    assert.ok(view.includes(`${parameter}: state.`), `History should send ${parameter} to the API`);
    assert.ok(controller.includes(parameter), `Controller should accept ${parameter}`);
  }
  assert.doesNotMatch(view, /HRG_API\.[\s\S]{0,80}\.(?:crear|actualizar|eliminar|registrar)/, 'Production history stays read-only');
});

test('production record references navigate to the selected OP and purchase forms have a local date helper', () => {
  const app = fs.readFileSync(path.join(staticRoot, 'js/app.js'), 'utf8');
  const records = fs.readFileSync(path.join(staticRoot, 'js/views/production-records-view.js'), 'utf8');
  const inventory = fs.readFileSync(path.join(staticRoot, 'js/views/production-inventory-view.js'), 'utf8');
  const purchases = fs.readFileSync(path.join(staticRoot, 'js/controllers/purchases-screen-controller.js'), 'utf8');
  assert.match(app, /HRGProductionRecordsView\.render\(root, navigate\)/);
  assert.match(records, /typeof navigate === "function" \? navigate : window\.HRG_APP\?\.navigate/);
  assert.match(records, /goTo\("produccion", \{ idOrden \}\)/);
  assert.match(records, /Number\.isSafeInteger\(idOrden\)/);
  assert.match(inventory, /navigate\("produccion",\s*\{\s*idOrden:\s*Number\(button\.dataset\.openOp\)\s*\}\)/);
  assert.match(purchases, /const fechaActualLocalISO\s*=\s*\(\)\s*=>/);
});

test('production and purchase orders offer safe Excel-compatible exports', () => {
  const production = fs.readFileSync(path.join(staticRoot, 'js/controllers/production-screen-controller.js'), 'utf8');
  const purchases = fs.readFileSync(path.join(staticRoot, 'js/controllers/purchases-screen-controller.js'), 'utf8');
  const orders = fs.readFileSync(path.join(staticRoot, 'js/controllers/orders-screen-controller.js'), 'utf8');
  const api = fs.readFileSync(path.join(staticRoot, 'js/api.js'), 'utf8');
  const dashboard = fs.readFileSync(path.join(staticRoot, 'dashboard.html'), 'utf8');
  const helper = fs.readFileSync(path.join(staticRoot, 'js/shared/file-download.js'), 'utf8');
  assert.match(production, /btn-exportar-entrega/);
  assert.match(production, /tipoInventario[\s\S]*?includes\("ALMACEN"\)/);
  assert.match(production, /downloadCsv\(`orden-entrega-/);
  assert.match(purchases, /btn-export-oc/);
  assert.match(purchases, /downloadCsv\(`orden-compra-/);
  assert.match(dashboard, /js\/shared\/file-download\.js/);
  assert.match(helper, /text\.replace\(\/"\/g, '\"\"'\)/);
  assert.match(helper, /\\uFEFF/);
  assert.match(orders, /btnImportarPedidos/);
  assert.match(orders, /HRG_API\.pedidos\.importarCsv\(file\)/);
  assert.match(orders, /HRG_API\.pedidos\.importarExcel\(file\)/);
  assert.match(api, /importarCsv: \(archivo\) =>/);
  assert.match(api, /importarExcel: \(archivo\) =>/);
  assert.match(api, /form\.append\('archivo', archivo\)/);
});
