/** Modelo de distribución de una OP en lotes. No accede al DOM ni a la API. */
(() => {
  'use strict';

  const ESCALA = 10_000;
  const aUnidades = valor => {
    const numero = Number(valor);
    if (!Number.isFinite(numero)) throw new Error('La cantidad del lote debe ser numérica.');
    return Math.round(numero * ESCALA);
  };
  const aCantidad = unidades => unidades / ESCALA;
  const codigoSeguro = sku => String(sku || 'PRODUCTO').replace(/[^A-Za-z0-9-]/g, '').slice(0, 36) || 'PRODUCTO';

  function distribuir({ sku, cantidades, asignaciones, cantidadStock }) {
    const cantidadesEscaladas = cantidades.map(aUnidades);
    const demanda = asignaciones.map(a => ({ idDetalle: Number(a.idDetalle), unidades: aUnidades(a.cantidad) }));
    const stock = aUnidades(cantidadStock || 0);
    const total = cantidadesEscaladas.reduce((suma, valor) => suma + valor, 0);
    const totalEsperado = demanda.reduce((suma, fila) => suma + fila.unidades, 0) + stock;
    if (cantidadesEscaladas.length === 0 || cantidadesEscaladas.some(c => c <= 0))
      throw new Error('Cada lote debe tener una cantidad mayor que cero.');
    if (cantidadesEscaladas.length > Math.max(1, Math.ceil(totalEsperado / ESCALA)))
      throw new Error('No puedes crear más lotes que las unidades enteras programadas para este producto.');
    if (total !== totalEsperado)
      throw new Error(`La suma de lotes (${aCantidad(total)}) debe coincidir con la cantidad programada (${aCantidad(totalEsperado)}).`);

    const lotes = cantidadesEscaladas.map((unidades, indice) => ({
      codigo: `L-${codigoSeguro(sku)}-${String(indice + 1).padStart(2, '0')}`,
      observacion: null,
      cantidadStock: 0,
      asignaciones: [],
      restante: unidades
    }));
    let indiceLote = 0;
    for (const fila of demanda) {
      let pendiente = fila.unidades;
      while (pendiente > 0) {
        while (indiceLote < lotes.length && lotes[indiceLote].restante === 0) indiceLote++;
        if (indiceLote >= lotes.length) throw new Error('Las cantidades de lote no alcanzan para cubrir los pedidos seleccionados.');
        const lote = lotes[indiceLote];
        const asignado = Math.min(pendiente, lote.restante);
        lote.asignaciones.push({ idDetalle: fila.idDetalle, cantidad: aCantidad(asignado) });
        lote.restante -= asignado;
        pendiente -= asignado;
      }
    }
    let stockPendiente = stock;
    indiceLote = 0;
    while (stockPendiente > 0) {
      while (indiceLote < lotes.length && lotes[indiceLote].restante === 0) indiceLote++;
      if (indiceLote >= lotes.length) throw new Error('Las cantidades de lote no alcanzan para cubrir el stock programado.');
      const lote = lotes[indiceLote];
      const asignado = Math.min(stockPendiente, lote.restante);
      lote.cantidadStock = aCantidad(asignado);
      lote.restante -= asignado;
      stockPendiente -= asignado;
    }
    return lotes.map(({ restante, ...lote }) => lote);
  }

  window.HRG_LOTE_PRODUCCION_MODEL = Object.freeze({ distribuir });
})();
