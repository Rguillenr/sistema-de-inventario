/** Vista del historial global. No realiza consultas ni modifica el estado. */
(() => {
  'use strict';

  const typeLabels = {
    ENTRADA_COMPRA: 'Entrada por compra', ENTRADA_PRODUCCION: 'Entrada de producción',
    SALIDA_PRODUCCION: 'Salida a producción', CONSUMO_PINTURA: 'Consumo en pintura',
    SALIDA_ENSAMBLE: 'Consumo en ensamblaje', SALIDA_EPP: 'Entrega / consumo',
    AJUSTE_ENTRADA: 'Ajuste de entrada', AJUSTE_SALIDA: 'Ajuste de salida', DEVOLUCION: 'Devolución'
  };
  const manualTypes = new Set(['AJUSTE_ENTRADA', 'AJUSTE_SALIDA', 'DEVOLUCION', 'SALIDA_EPP']);

  function render({ data, filtros, trabajadores, esc, fechaHora, numero, badge }) {
    const workerOptions = [`<option value="">Todos los operarios</option>`, ...trabajadores.map(w =>
      `<option value="${w.id}" ${String(w.id) === String(filtros.worker) ? 'selected' : ''}>${esc(`${w.nombres} ${w.apellidos}`.trim())}</option>`
    )].join('');
    const rows = (data.elementos || []).map(row => {
      const editable = row.estado === 'REGISTRADO' && manualTypes.has(row.tipo);
      return `
      <tr>
        <td data-label="Fecha y hora">${fechaHora(row.fechaMovimiento)}</td>
        <td data-label="Artículo"><strong>${esc(row.codigoArticulo)}</strong><small class="cell-sub">${esc(row.nombreArticulo)}</small></td>
        <td data-label="Movimiento">${badge(row.tipo)}</td>
        <td data-label="Operario">${esc(row.nombreTrabajador || '—')}</td>
        <td data-label="Cantidad" class="num">${numero(row.cantidadAplicada)} ${esc(row.unidad)}</td>
        <td data-label="Saldo" class="num">${numero(row.stockResultante)} ${esc(row.unidad)}</td>
        <td data-label="Referencia">${row.idOrdenProduccion ? `
          <button type="button" class="record-open-production" style="display:flex;flex-direction:column;align-items:flex-start;padding:0;border:0;background:none;color:var(--primary,#2563eb);text-align:left;cursor:pointer;text-decoration:underline;" data-id-orden="${esc(row.idOrdenProduccion)}" aria-label="Abrir OP ${esc(row.idOrdenProduccion)}">
            ${row.codigoPedido ? `<span>Pedido ${esc(row.codigoPedido)}</span>` : ''}
            ${row.codigoPmp ? `<span>${esc(row.codigoPmp)}</span>` : ''}
            <strong>OP-${esc(row.idOrdenProduccion)}</strong>
          </button>` : esc(row.referencia || '—')}</td>
        <td data-label="Descripción"><small class="cell-sub">${esc(row.observacion || '—')}</small></td>
        <td data-label="Estado">${badge(row.estado)}</td>
        <td data-label="Acciones" class="row-actions">${editable ? `
          <small class="cell-sub">Historial inmutable</small>
        ` : `<small class="cell-sub">${row.estado === 'ANULADO' ? 'Anulado' : 'Automático'}</small>`}</td>
      </tr>`;
    }).join('');

    return `
      <div class="view-head">
        <div class="heading"><div class="view-icon"><svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M4 4h16v16H4z"/><path d="M8 8h8M8 12h8M8 16h5"/></svg></div>
          <div><h2>Registro de Inventario</h2><p>Kardex global de entradas, salidas y consumos asociados a operarios.</p></div></div>
        <button class="btn-secondary" id="resetInventoryRecordFilters" type="button">Limpiar filtros</button>
      </div>
      <section class="panel">
        <div class="toolbar inventory-record-filters">
          <label class="field"><span>Operario</span><select id="recordWorker">${workerOptions}</select></label>
          <label class="field"><span>Tipo de movimiento</span><select id="recordType">
            <option value="">Todos los movimientos</option>
            ${Object.entries(typeLabels).map(([value, label]) => `<option value="${value}" ${filtros.type === value ? 'selected' : ''}>${label}</option>`).join('')}
          </select></label>
          <label class="field"><span>Desde</span><input id="recordFrom" type="date" value="${esc(filtros.from)}" /></label>
          <label class="field"><span>Hasta</span><input id="recordTo" type="date" value="${esc(filtros.to)}" /></label>
          <label class="field field-full"><span>Buscar artículo, referencia u observación</span><input id="recordSearch" type="search" value="${esc(filtros.search)}" placeholder="Código, nombre, operario o detalle…" /></label>
        </div>
        <div class="panel-head"><h3>${numero(data.totalElementos, 0)} movimientos encontrados</h3><span class="cell-sub">Se muestran hasta ${filtros.size} registros por página.</span></div>
        <div class="table-wrap"><table class="data"><thead><tr>
          <th>Fecha y hora</th><th>Artículo</th><th>Movimiento</th><th>Operario</th><th>Cantidad</th><th>Saldo</th><th>Referencia</th><th>Descripción</th><th>Estado</th><th>Acciones</th>
        </tr></thead><tbody>${rows || '<tr><td colspan="10"><div class="empty-state">No hay movimientos para los filtros seleccionados.</div></td></tr>'}</tbody></table></div>
        <div class="pagination-bar"><div>Página ${data.pagina + 1} de ${Math.max(1, data.totalPaginas)}</div><div class="pagination-controls">
          <button class="page-btn" id="recordPrev" ${data.pagina <= 0 ? 'disabled' : ''}>Anterior</button>
          <button class="page-btn" id="recordNext" ${data.pagina >= data.totalPaginas - 1 ? 'disabled' : ''}>Siguiente</button>
        </div></div>
      </section>`;
  }

  window.HRGRegistroInventarioView = Object.freeze({ render });
})();
