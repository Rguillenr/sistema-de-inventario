const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');

const root = path.resolve(__dirname, '../../..');
const appSource = [
  fs.readFileSync(path.join(root, 'src/main/resources/static/js/app.js'), 'utf8'),
  fs.readFileSync(path.join(root, 'src/main/resources/static/js/controllers/products-screen-controller.js'), 'utf8'),
  fs.readFileSync(path.join(root, 'src/main/resources/static/js/controllers/orders-screen-controller.js'), 'utf8')
].join('\n');

test('product detail manages assembly inventory through models, not a separate assigned-components panel', () => {
  assert.doesNotMatch(appSource, /Componentes de Ensamblaje Asignados|btnAgregarComponenteAsignado/);
  assert.match(appSource, /id="btnNuevoModeloEnsamblaje"/);
  assert.match(appSource, /Componentes que forman el modelo/);
});

test('product BOM cost comes pre-calculated by Java from live material costs', () => {
  const service = fs.readFileSync(path.join(root, 'src/main/java/pe/hrg/construmet/servicio/CatalogoV4Servicio.java'), 'utf8');
  assert.match(service, /i\.costo_unitario/);
  assert.match(service, /subtotal\(r\.getBigDecimal\("cantidad_por_unidad"\),r\.getBigDecimal\("costo_unitario"\)\)/);
  assert.match(service, /costoBomUnidad/);
  assert.match(appSource, /money\(c\.costoSubtotal\)/);
  assert.match(appSource, /money\(m\.costoBomUnidad \|\| 0\)/);
  assert.match(service, /new CostoProduccionModelo\(e\.getKey\(\),e\.getValue\(\)\.setScale\(4/);
  assert.match(appSource, /Costo producci[oó]n/);
  assert.match(appSource, /costosProduccion/);
});

test('product editor and detail filter BOM by a single selected model', () => {
  assert.match(appSource, /id="productoBomModelo"/);
  assert.match(appSource, /id="detalleModeloSelect"/);
  assert.match(appSource, /fila\.dataset\.modelo !== idModelo/);
  assert.match(appSource, /Rubro \/ Tipo/);
  assert.doesNotMatch(appSource, /btn-spec-prod|Especificaciones<\/button>/);
});

test('each product model uses one rounded div card with compact component rows', () => {
  assert.match(appSource, /<div class="product-model-card">/);
  assert.match(appSource, /<p class="model-component-line">/);
  assert.doesNotMatch(appSource, /<article class="product-model-card">|<ul class="model-component-list">|model-component-item/);
});

test('orders assign quantities to saved product models and save each model snapshot', () => {
  assert.match(appSource, /HRG_API\.ensamblaje\.modelosPorProducto\(idProducto\)/);
  assert.match(appSource, /unidadesAsignadas \+ unidadesLegadas > cantidad/);
  assert.match(appSource, /descripcionConfiguracion: modelo\.codigo/);
  assert.match(appSource, /const componentesModelo\s*=\s*item\._componentesSnapshot\?\.length\s*\?\s*item\._componentesSnapshot/);
  assert.doesNotMatch(appSource, /pedido-lleva-componentes|pedido-componente-seleccionado|pedido-config-descripcion/);
  assert.match(appSource, /await Promise\.all\(\[\.\.\.agrupadas\.values\(\)\]\.map\(addLine\)\)/);
  assert.match(appSource, /Modelo \$\{esc\(codigo\)\}: \$\{num\(cantidad\)\} unidad\(es\)/);
});

test('order model lookup shows load failures separately from products with no models and ignores stale responses', () => {
  assert.match(appSource, /let secuenciaCargaModelos = 0/);
  assert.match(appSource, /secuencia\s*!==\s*secuenciaCargaModelos\s*\|\|\s*String\(selectedId\.value\)\s*!==\s*String\(idProducto\)/);
  assert.match(appSource, /No se pudieron cargar los modelos:/);
  assert.match(appSource, /pedido-reintentar-modelos/);
  assert.match(appSource, /modelosSinCatalogo\.hidden\s*=\s*Boolean\(errorCarga\)\s*\|\|\s*modelosProducto\.length\s*>\s*0/);
});

test('adding an order model reloads its catalog and refreshes any already-rendered selectors', () => {
  assert.match(appSource, /modelosAgregar\.onclick = async \(\) => \{/);
  assert.match(appSource, /await HRG_API\.ensamblaje\.modelosPorProducto\(idProducto\)/);
  assert.match(appSource, /modelosList\s*\.querySelectorAll\(["']\.pedido-modelo-opcion["']\)/);
});

test('model count cannot exceed whole product units in the order', () => {
  assert.match(appSource, /filasModelo >= Math\.floor\(total\)/);
  assert.match(appSource, /idsModelo\.size > cantidad/);
});

test('saving or deleting an assembly model awaits product detail refresh', () => {
  assert.match(appSource, /await HRG_API\.ensamblaje\.eliminarModelo\(id, b\.dataset\.id\);[\s\S]{0,100}await verDetalleProducto\(id\);/);
  assert.match(appSource, /await HRG_API\.ensamblaje\.actualizarModelo\([\s\S]{0,80}idProducto,[\s\S]{0,80}modelo\.id,[\s\S]{0,80}data,[\s\S]{0,80}\);[\s\S]{0,160}HRG_API\.ensamblaje\.crearModelo\(idProducto, data\);[\s\S]{0,160}await verDetalleProducto\(idProducto\);/);
});

test('model component picker searches assembly items by code, name, or type', () => {
  assert.match(appSource, /class="modelo-ens-search" type="search"/);
  assert.match(appSource, /i\.codigo \|\| ["']{2}\} \$\{i\.nombre \|\| ["']{2}\} \$\{i\.tipoComponente \|\| ["']{2}/);
  assert.match(appSource, /selected\.value = item\.id/);
  assert.match(appSource, /results\.style\.position\s*=\s*["']fixed["']/);
  assert.match(appSource, /classList\.add\(["']modal-assembly-model["']\)/);
});
