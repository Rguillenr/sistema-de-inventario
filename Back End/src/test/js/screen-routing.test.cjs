const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');

const root = path.resolve(__dirname, '../../..');
const staticRoot = path.join(root, 'src/main/resources/static');
const dashboardPath = path.join(staticRoot, 'dashboard.html');
const appPath = path.join(staticRoot, 'js/app.js');
  const controllerByOwner = new Map([
    ['productScreen.', ['controllers/products-screen-controller.js', 'renderProductos']],
    ['purchasesScreen.', ['controllers/purchases-screen-controller.js', 'renderCompras']],
    ['inventoryScreen.', ['controllers/inventory-screen-controller.js', 'renderAlmacen']],
    ['inventoryRecordsScreen.', ['controllers/inventory-records-screen-controller.js', 'renderRegistroInventario']],
    ['clientsScreen.', ['controllers/clients-screen-controller.js', 'renderClientes']],
    ['workersScreen.', ['controllers/workers-screen-controller.js', 'renderPersonal']],
    ['userAdminScreen.', ['controllers/user-admin-screen-controller.js', 'renderUsuarios']],
    ['reportsScreen.', ['controllers/reports-screen-controller.js', 'renderReportes']],
    ['productionScreen.', ['controllers/production-screen-controller.js', 'renderProduccion']],
    ['orderScreen.', ['controllers/orders-screen-controller.js', 'renderPedidos']],
    ['supplierScreen.', ['controllers/suppliers-screen-controller.js', 'renderProveedores']]
  ]);

test('every visible sidebar screen has a router case and an implemented renderer', () => {
  const dashboard = fs.readFileSync(dashboardPath, 'utf8');
  const app = fs.readFileSync(appPath, 'utf8');
  const menuViews = [...dashboard.matchAll(/data-view="([^"]+)"/g)].map(match => match[1]);
  const lazyRoutes = app.match(/const lazyScreens = Object\.freeze\(\{([\s\S]*?)\n  \}\);/)?.[1] || '';
  const lazyViews = [...lazyRoutes.matchAll(/^\s*(\w+):\s*\{/gm)].map(match => match[1]);
  const routes = [...lazyRoutes.matchAll(/^\s*(\w+):\s*\{/gm)];
  const routeByView = new Set([...lazyViews, 'inicio', 'inventarioProduccion', 'registrosProduccion']);

  assert.ok(menuViews.length > 0, 'No sidebar views were found');
  const missingRoutes = menuViews.filter(view => !routeByView.has(view));
  assert.deepEqual(missingRoutes, [], `Sidebar views without router cases: ${JSON.stringify(missingRoutes)}`);
  assert.ok(routes.length >= 11, 'Every feature screen should have a lazy-load definition');
  for (const [, view] of routes) assert.match(lazyRoutes, new RegExp(`${view}:\\s*\\{\\s*src:`));
});

test('navigation exports a callable create factory and the application can bootstrap', () => {
  const window = { HRG_FORMAT: {}, HRG_UI_FEEDBACK: {}, HRG_MODAL_MANAGER: {} };
  const context = vm.createContext({ window, document: {}, console, Map, Promise, Set, Object, Array, String, Number, Date, Math, JSON });
  const navigation = fs.readFileSync(path.join(staticRoot, 'js/app-navigation.js'), 'utf8');
  const app = fs.readFileSync(appPath, 'utf8');

  vm.runInContext(navigation, context, { filename: 'app-navigation.js' });
  assert.equal(typeof window.HRG_NAVIGATION?.create, 'function');
  vm.runInContext(app, context, { filename: 'app.js' });
  assert.equal(typeof window.HRG_APP?.initialize, 'function');
  assert.equal(typeof window.HRG_APP?.navigate, 'function');
});

test('every lazy route points to an existing controller that exports its configured factory', () => {
  const app = fs.readFileSync(appPath, 'utf8');
  const lazyRoutes = app.match(/const lazyScreens = Object\.freeze\(\{([\s\S]*?)\n  \}\);/)?.[1] || '';
  const entries = [...lazyRoutes.matchAll(/^\s*\w+:\s*\{\s*src:\s*"([^"]+)",\s*global:\s*"([^"]+)"/gm)];
  assert.ok(entries.length >= 11, 'Expected all feature controllers in the lazy router');
  for (const [, sourcePath, globalName] of entries) {
    const controllerPath = path.join(staticRoot, sourcePath);
    assert.ok(fs.existsSync(controllerPath), `Missing lazy controller: ${sourcePath}`);
    const source = fs.readFileSync(controllerPath, 'utf8');
    assert.match(source, new RegExp(`window\\.${globalName}\\s*=\\s*(?:Object\\.freeze\\()?\\s*\\{\\s*create\\s*:`),
      `${sourcePath} must publish ${globalName}.create`);
  }
});

test('lazy feature controllers declare all extracted helper dependencies', () => {
  const app = fs.readFileSync(appPath, 'utf8');
  const dependencies = [
    ['productos', 'js/models/bom-cost-model.js', 'HRGBomCost'],
    ['productos', 'js/views/material-picker-view.js', 'HRGMaterialPicker'],
    ['almacen', 'js/inventario-model.js', 'HRGInventarioModel'],
    ['registroInv', 'js/views/registro-inventario-view.js', 'HRGRegistroInventarioView'],
  ];
  for (const [route, sourcePath, globalName] of dependencies) {
    const routeConfig = lazyRoutesFor(app, route);
    assert.ok(routeConfig.includes(sourcePath), `${route} must lazy-load ${sourcePath}`);
    const source = fs.readFileSync(path.join(staticRoot, sourcePath), 'utf8');
    assert.match(source, new RegExp(`window\\.${globalName}\\s*=`), `${sourcePath} must define ${globalName}`);
  }
});

function lazyRoutesFor(app, route) {
  const routes = app.match(/const lazyScreens = Object\.freeze\(\{([\s\S]*?)\n  \}\);/)?.[1] || '';
  return routes.match(new RegExp(`^\\s*${route}:\\s*\\{([^}]+)\\}`, 'm'))?.[1] || '';
}

test('app.js composes screen modules without embedding their feature renderers', () => {
  const app = fs.readFileSync(appPath, 'utf8');
  assert.ok(Buffer.byteLength(app) < 25000, 'app.js should remain a small application composer');
  for (const name of ['renderProductos', 'renderAlmacen', 'renderCompras', 'renderEnsamblaje', 'renderClientes', 'renderUsuarios', 'renderPersonal']) {
    assert.doesNotMatch(app, new RegExp(`function ${name}\\s*\\(`), `${name} belongs to its feature module`);
  }
});

test('inventory filters stay owned by their screens, not the global application state', () => {
  const app = fs.readFileSync(appPath, 'utf8');
  const inventory = fs.readFileSync(path.join(staticRoot, 'js/controllers/inventory-screen-controller.js'), 'utf8');
  const records = fs.readFileSync(path.join(staticRoot, 'js/controllers/inventory-records-screen-controller.js'), 'utf8');
  assert.doesNotMatch(app, /state\.inventory(?:Records)?/);
  assert.match(inventory, /const inventoryState\s*=/);
  assert.match(records, /const inventoryRecordsState\s*=/);
  assert.match(inventory, /invalidateCache:/);
});

test('standalone times screen is removed while product-level time editing remains available', () => {
  const dashboard = fs.readFileSync(dashboardPath, 'utf8');
  const app = fs.readFileSync(appPath, 'utf8');
  const api = fs.readFileSync(path.join(staticRoot, 'js/api.js'), 'utf8');
  const controller = fs.readFileSync(path.join(root, 'src/main/java/pe/hrg/construmet/controlador/CatalogoMaestroControlador.java'), 'utf8');
  assert.doesNotMatch(dashboard, /data-view="tiempos"/);
  assert.doesNotMatch(app, /renderTiempos|case\s+["']tiempos["']/);
  assert.doesNotMatch(api, /tiemposTodos|\/api\/productos\/tiempos['"`]/);
  assert.match(api, /tiempos:\s*\(id\)\s*=>\s*get\(`\/api\/productos\/\$\{id\}\/tiempos`\)/);
  assert.match(controller, /@GetMapping\("\/api\/productos\/\{id\}\/tiempos"\)/);
});

test('local scripts and styles referenced by the dashboard exist in the same static tree', () => {
  const dashboard = fs.readFileSync(dashboardPath, 'utf8');
  const references = [
    ...[...dashboard.matchAll(/<script\b[^>]*\bsrc="([^"]+)"/g)].map(match => match[1]),
    ...[...dashboard.matchAll(/<link\b[^>]*\bhref="([^"]+\.css(?:\?[^\"]*)?)"/g)].map(match => match[1])
  ].filter(reference => !/^(?:https?:)?\/\//.test(reference));
  const missing = references.filter(reference => {
    const localPath = decodeURIComponent(reference.split('?')[0]);
    return !fs.existsSync(path.join(staticRoot, localPath));
  });
  assert.deepEqual(missing, [], `Dashboard references missing local assets: ${JSON.stringify(missing)}`);
  const appScriptPosition = dashboard.indexOf('src="js/app.js');
  assert.ok(appScriptPosition >= 0, 'Dashboard should load the app composer');
  assert.doesNotMatch(dashboard, /controllers\//, 'Feature controllers must load on demand');
  assert.doesNotMatch(dashboard, /production-(?:inventory|records)-view\.js/, 'Production views must load on demand');
  const app = fs.readFileSync(appPath, 'utf8');
  for (const file of ['products-screen-controller.js', 'inventory-screen-controller.js', 'production-screen-controller.js', 'orders-screen-controller.js']) {
    assert.ok(app.includes(file), `${file} should be registered with the lazy router`);
  }
});
