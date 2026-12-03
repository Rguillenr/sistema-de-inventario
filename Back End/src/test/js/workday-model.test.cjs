const test = require('node:test');
const assert = require('node:assert/strict');
const { inclusiveWeekdays } = require('../../main/resources/static/js/models/workday-model.js');

test('counts both weekdays at the edges of the plan', () => {
  assert.equal(inclusiveWeekdays('2026-10-13', '2026-10-15'), 3);
});

test('counts a same-day weekday as one workday', () => {
  assert.equal(inclusiveWeekdays('2026-10-13', '2026-10-13'), 1);
});

test('excludes weekend days', () => {
  assert.equal(inclusiveWeekdays('2026-10-16', '2026-10-19'), 2);
});

test('uses a one-day minimum for missing or reversed dates', () => {
  assert.equal(inclusiveWeekdays(null, null), 1);
  assert.equal(inclusiveWeekdays('2026-10-15', '2026-10-13'), 1);
});
