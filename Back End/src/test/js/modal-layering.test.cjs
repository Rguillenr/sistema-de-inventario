const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');

const root = path.resolve(__dirname, '../../..');
const modalSource = fs.readFileSync(path.join(root, 'src/main/resources/static/js/shared/modal-manager.js'), 'utf8');
const feedbackSource = fs.readFileSync(path.join(root, 'src/main/resources/static/js/shared/ui-feedback.js'), 'utf8');
const styleSource = fs.readFileSync(path.join(root, 'src/main/resources/static/css/responsive.css'), 'utf8');

test('form modal opened from product details is raised above the detail window and resets on close', () => {
  assert.match(modalSource, /overlay\.classList\.toggle\([\s\S]{0,40}modal-nested[\s\S]{0,160}detailOverlay/);
  assert.match(modalSource, /overlay\.classList\.remove\("open",\s*"modal-nested"\)/);
  assert.match(styleSource, /\.modal-overlay\.modal-nested\s*\{\s*z-index:\s*500\s*!important;/);
});

test('confirmation opened from product details is raised above both windows', () => {
  assert.match(feedbackSource, /overlay\.classList\.toggle\(['"]modal-nested['"]/);
  assert.match(feedbackSource, /overlay\.classList\.remove\(['"]open['"],\s*['"]modal-nested['"]\)/);
});
