/** Aritmética decimal del BOM, con precisión exacta y sin dependencia del DOM. */
(() => {
  'use strict';

  function toScaledInteger(value, scale) {
    let text = String(value ?? '0').trim().replace(',', '.');
    if (!text || text === '.') return 0n;
    if (text.startsWith('.')) text = `0${text}`;
    if (text.startsWith('-.')) text = text.replace('-.', '-0.');
    if (text.startsWith('+.')) text = text.replace('+.', '+0.');

    const exponent = text.match(/^([+-]?)(\d+)(?:\.(\d*))?[eE]([+-]?\d+)$/);
    if (exponent) {
      const digits = exponent[2] + (exponent[3] || '');
      const point = exponent[2].length + Number(exponent[4]);
      text = `${exponent[1]}${point <= 0 ? `0.${'0'.repeat(-point)}${digits}` : point >= digits.length ? `${digits}${'0'.repeat(point - digits.length)}` : `${digits.slice(0, point)}.${digits.slice(point)}`}`;
    }

    const match = text.match(/^([+-]?)(\d+)(?:\.(\d*))?$/);
    if (!match) return 0n;
    const factor = 10n ** BigInt(scale);
    const fraction = match[3] || '';
    let scaled = BigInt(match[2]) * factor + BigInt(fraction.slice(0, scale).padEnd(scale, '0') || '0');
    if (fraction.length > scale && fraction[scale] >= '5') scaled += 1n;
    return match[1] === '-' ? -scaled : scaled;
  }

  // Cantidad DECIMAL(...,4) × costo unitario DECIMAL(...,6), redondeado a 4.
  function subtotal(cantidad, costoUnitario) {
    const producto = toScaledInteger(cantidad, 4) * toScaledInteger(costoUnitario, 6);
    return (producto + 500_000n) / 1_000_000n;
  }

  function total(lineas) {
    return lineas.reduce((suma, linea) => suma + subtotal(linea.cantidad, linea.costoUnitario), 0n);
  }

  function money(scaledAmount) {
    const negativo = scaledAmount < 0n;
    const absoluto = negativo ? -scaledAmount : scaledAmount;
    const entero = absoluto / 10_000n;
    const fraccion = String(absoluto % 10_000n).padStart(4, '0').replace(/0+$/, '').padEnd(2, '0');
    const enteroFormateado = new Intl.NumberFormat('es-PE', { maximumFractionDigits: 0 }).format(entero);
    return `S/ ${negativo ? '-' : ''}${enteroFormateado}.${fraccion}`;
  }

  function toDecimal(scaledAmount) {
    const negativo = scaledAmount < 0n;
    const absoluto = negativo ? -scaledAmount : scaledAmount;
    return `${negativo ? '-' : ''}${absoluto / 10_000n}.${String(absoluto % 10_000n).padStart(4, '0')}`;
  }

  window.HRGBomCost = Object.freeze({ toScaledInteger, subtotal, total, money, toDecimal });
})();
