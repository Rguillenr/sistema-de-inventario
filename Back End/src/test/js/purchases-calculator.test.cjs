const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');

const root = path.resolve(__dirname, '../../..');
const staticRoot = path.join(root, 'src/main/resources/static');
const service = fs.readFileSync(path.join(root, 'src/main/java/pe/hrg/construmet/servicio/CalculadoraComprasV4Servicio.java'), 'utf8');
const controller = fs.readFileSync(path.join(root, 'src/main/java/pe/hrg/construmet/controlador/PlanProduccionControlador.java'), 'utf8');
const api = fs.readFileSync(path.join(staticRoot, 'js/api.js'), 'utf8');
const view = fs.readFileSync(path.join(staticRoot, 'js/controllers/purchases-screen-controller.js'), 'utf8');

test('PMP purchase calculator is read-only and consumes production STOCK before computing raw material shortages', () => {
  assert.match(controller, /@PostMapping\("\/calcular-compras"\)/);
  assert.match(api, /calcularCompras: \(idsPmp\) => post\('\/api\/produccion\/maestras\/calcular-compras', idsPmp\)/);
  assert.match(service, /i\.clasificacion='STOCK'/);
  assert.match(service, /d\.id_modelo IS NULL OR \(d\.id_modelo=\? AND d\.area='ENSAMBLAJE'\)/);
  assert.match(service, /costoTotalFaltante/);
  assert.doesNotMatch(service, /db\.ejecutar\(|db\.insertar\(/);
  assert.match(view, /Calcular compras por PMP/);
  assert.match(view, /Resumen por producto y modelo/);
  assert.match(view, /Resumen por tipo de inventario/);
  assert.match(view, /Guardar como PDF/);
});
