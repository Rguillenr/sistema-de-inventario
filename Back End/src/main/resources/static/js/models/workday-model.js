(() => {
  'use strict';

  function inclusiveWeekdays(start, end) {
    if (!start || !end) return 1;
    const from = new Date(`${start}T12:00:00`);
    const through = new Date(`${end}T12:00:00`);
    if (Number.isNaN(from.getTime()) || Number.isNaN(through.getTime()) || through < from) return 1;
    let days = 0;
    for (const date = new Date(from); date <= through; date.setDate(date.getDate() + 1)) {
      if (date.getDay() !== 0 && date.getDay() !== 6) days++;
    }
    return Math.max(1, days);
  }

  if (typeof module !== 'undefined' && module.exports) module.exports = { inclusiveWeekdays };
  if (typeof window !== 'undefined') window.HRGWorkdayModel = { inclusiveWeekdays };
})();
