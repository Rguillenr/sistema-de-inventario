const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');

const root = path.resolve(__dirname, '../../..');
const apiFile = path.join(root, 'src/main/resources/static/js/api.js');
const controllersRoot = path.join(root, 'src/main/java/pe/hrg/construmet/controlador');

function collectJavaFiles(directory) {
  return fs.readdirSync(directory, { withFileTypes: true }).flatMap(entry => {
    const target = path.join(directory, entry.name);
    return entry.isDirectory() ? collectJavaFiles(target) : target.endsWith('.java') ? [target] : [];
  });
}

function normalizeClientPath(raw) {
  return raw.replace(/\$\{q\}/g, '').replace(/\$\{[^}]*\}/g, ':param').split('?')[0];
}

function routeMatches(pattern, actual) {
  const expression = '^' + pattern.split('/').map(segment =>
    segment.startsWith('{') && segment.endsWith('}') ? '[^/]+' : segment.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')
  ).join('/') + '$';
  return new RegExp(expression).test(actual);
}

function clientCalls() {
  const source = fs.readFileSync(apiFile, 'utf8');
  const calls = [];
  const pattern = /\b(get|post|put|del|request)\(\s*(['"`])([^'"`]+)\2([\s\S]{0,220}?)(?=\n\s{4,}[\w$]+\s*[:=]|\n\s{4,}\},|\n\s{2,}\w|$)/g;
  for (const match of source.matchAll(pattern)) {
    if (!match[3].startsWith('/api/')) continue;
    let method = ({ get: 'GET', post: 'POST', put: 'PUT', del: 'DELETE', request: 'GET' })[match[1]];
    if (match[1] === 'request') {
      const explicit = source.slice(match.index, match.index + 500).match(/method:\s*['"](GET|POST|PUT|DELETE)['"]/i);
      if (explicit) method = explicit[1].toUpperCase();
    }
    calls.push({ method, path: normalizeClientPath(match[3]) });
  }
  return calls;
}

function serverRoutes() {
  const routes = [];
  for (const file of collectJavaFiles(controllersRoot)) {
    const source = fs.readFileSync(file, 'utf8');
    const classBodyAt = source.indexOf('{', source.indexOf('class '));
    const head = source.slice(0, classBodyAt);
    const body = source.slice(classBodyAt + 1);
    const base = head.match(/@RequestMapping\s*\(\s*"([^"]*)"\s*\)/)?.[1] || '';
    const mapping = /@(GetMapping|PostMapping|PutMapping|DeleteMapping|PatchMapping|RequestMapping)\s*(?:\(([^)]*)\))?/g;
    for (const match of body.matchAll(mapping)) {
      const type = match[1];
      const method = ({ GetMapping: 'GET', PostMapping: 'POST', PutMapping: 'PUT', DeleteMapping: 'DELETE', PatchMapping: 'PATCH' })[type];
      if (!method) continue;
      const suffix = match[2]?.match(/"([^"]*)"/)?.[1] || '';
      routes.push({ method, path: `${base}${suffix}` });
    }
  }
  return routes;
}

test('every frontend API request has a matching Spring controller route and HTTP method', () => {
  const calls = clientCalls();
  const routes = serverRoutes();
  const missing = calls.filter(call => !routes.some(route => route.method === call.method && routeMatches(route.path, call.path)));
  assert.ok(calls.length > 0, 'No frontend API requests were found');
  assert.deepEqual(missing, [], `Unmatched frontend API calls: ${JSON.stringify(missing)}`);
});
