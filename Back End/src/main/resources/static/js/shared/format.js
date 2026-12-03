/** Formatos compartidos por las vistas del dashboard. No accede a API ni al DOM. */
(() => {
  'use strict';

  const escapeHtml = value => {
    if (value === null || value === undefined) return '';
    return String(value)
      .replace(/&/g, '&amp;')
      .replace(/</g, '&lt;')
      .replace(/>/g, '&gt;')
      .replace(/"/g, '&quot;')
      .replace(/'/g, '&#39;');
  };

  const money = value => 'S/ ' + Number(value || 0).toLocaleString('es-PE', {
    minimumFractionDigits: 2,
    maximumFractionDigits: 2
  });

  const number = (value, maxDecimals = 2) => Number(value || 0)
    .toLocaleString('es-PE', { maximumFractionDigits: maxDecimals });

  const date = value => {
    if (!value) return '—';
    const parts = String(value).split('T')[0].split('-');
    return parts.length === 3 ? `${parts[2]}/${parts[1]}/${parts[0]}` : String(value);
  };

  const dateTime = value => {
    if (!value) return '—';
    const parsed = new Date(value);
    return Number.isNaN(parsed.getTime())
      ? String(value).replace('T', ' ')
      : `${parsed.toLocaleDateString('es-PE')} ${parsed.toLocaleTimeString('es-PE', { hour: '2-digit', minute: '2-digit' })}`;
  };

  window.HRG_FORMAT = Object.freeze({ escapeHtml, money, number, date, dateTime });
})();
