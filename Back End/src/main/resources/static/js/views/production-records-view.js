/** Historial inmutable de producción con filtros y paginación. */
(() => {
  "use strict";

  const state = { search: "", stage: "", type: "", from: "", to: "", page: 0, size: 25 };
  const stages = ["HABILITACION", "MECANIZADO", "SOLDADURA", "PINTURA", "ENSAMBLAJE", "DESPACHO"];
  const movementLabels = {
    AVANCE_AREA: "Avance de área",
    TRASLADO_FASE: "Cambio de fase",
    DESPACHO: "Despacho",
  };
  const esc = (value) => String(value ?? "").replace(/[&<>"']/g, (char) => ({
    "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;",
  })[char]);
  const number = (value) => new Intl.NumberFormat("es-PE", { maximumFractionDigits: 4 }).format(Number(value ?? 0));
  const dateTime = (value) => value ? new Date(value).toLocaleString("es-PE") : "—";

  async function render(container, navigate) {
    container.innerHTML = '<div class="loading-box"><div class="spinner"></div><span>Cargando registros de producción…</span></div>';
    try {
      const result = await window.HRG_API.registrosProduccion.listar({
        buscar: state.search,
        desde: state.from,
        hasta: state.to,
        etapa: state.stage,
        tipo: state.type,
        pagina: state.page,
        tamanio: state.size,
      });
      state.page = Number(result.pagina ?? state.page);
      draw(container, navigate, result);
    } catch (error) {
      container.innerHTML = `
        <div class="view-head"><div class="heading"><div class="view-icon">RP</div><div><h2>Registro de Producción</h2><p>Historial de avances, cambios de fase y despachos.</p></div></div></div>
        <section class="panel"><div class="panel-body"><div class="error-box"><div><h4>No se pudieron cargar los registros</h4><p>${esc(error.message)}</p><button class="btn-secondary" id="retryProductionRecords" type="button">Reintentar</button></div></div></div></section>`;
      container.querySelector("#retryProductionRecords")?.addEventListener("click", () => render(container, navigate));
    }
  }

  function draw(container, navigate, result) {
    const rows = result.elementos || [];
    const page = Number(result.pagina ?? 0);
    const pages = Math.max(1, Number(result.totalPaginas ?? 1));
    container.innerHTML = `
      <div class="view-head">
        <div class="heading"><div class="view-icon">RP</div><div><h2>Registro de Producción</h2><p>Historial inmutable de avances, cambios de fase y despachos de planta.</p></div></div>
        <button class="btn-secondary" id="refreshProductionRecords" type="button">Actualizar</button>
      </div>
      <section class="panel">
        <div class="toolbar inventory-record-filters">
          <label class="field"><span>Tipo de movimiento</span><select id="productionRecordsType">
            <option value="">Todos los movimientos</option>
            ${Object.entries(movementLabels).map(([value, label]) => `<option value="${value}" ${state.type === value ? "selected" : ""}>${label}</option>`).join("")}
          </select></label>
          <label class="field"><span>Área</span><select id="productionRecordsArea"><option value="">Todas las áreas</option>${stages.map((area) => `<option value="${area}" ${state.stage === area ? "selected" : ""}>${area}</option>`).join("")}</select></label>
          <label class="field"><span>Desde</span><input id="productionRecordsFrom" type="date" value="${esc(state.from)}" /></label>
          <label class="field"><span>Hasta</span><input id="productionRecordsTo" type="date" value="${esc(state.to)}" /></label>
          <label class="field field-full"><span>Buscar producto, PMP, OP, lote u observación</span><input id="productionRecordsSearch" type="search" value="${esc(state.search)}" placeholder="SKU, nombre, código o texto…" /></label>
          <button class="btn-secondary" id="resetProductionRecordsFilters" type="button">Limpiar filtros</button>
        </div>
        <div class="panel-head"><h3>${number(result.totalElementos)} movimientos encontrados</h3><span class="cell-sub">Los registros son de solo lectura para conservar la trazabilidad.</span></div>
        <div class="table-wrap"><table class="data"><thead><tr>
          <th>Fecha y hora</th><th>Producto</th><th>Referencia</th><th>Área</th><th>Movimiento</th><th>Fase</th><th>Clasificación</th><th class="num">Cantidad</th><th>Descripción</th><th>Estado</th>
        </tr></thead><tbody>${rows.length ? rows.map((row) => `
          <tr>
            <td data-label="Fecha y hora">${esc(dateTime(row.fecha))}</td>
            <td data-label="Producto"><strong>${esc(row.codigoProducto)}</strong><small class="cell-sub">${esc(row.producto)}</small></td>
            <td data-label="Referencia"><button type="button" class="text-action production-record-open-op" data-open-op="${esc(row.idOrden)}">${esc(row.codigoMaestra || `PMP-${row.idOrden}`)}<small class="cell-sub">${esc(row.codigoOrden || `OP-${row.idOrden}`)} · ${esc(row.codigoLote || `Lote #${row.idLote}`)}${row.codigoModelo ? ` · ${esc(row.codigoModelo)}` : ""}</small></button></td>
            <td data-label="Área">${esc(row.area || "—")}</td>
            <td data-label="Movimiento">${esc(movementLabels[row.tipo] || row.tipo)}${row.estado === "PRUEBA" ? ' <span class="badge neutral">Prueba</span>' : ""}</td>
            <td data-label="Fase">${esc(row.etapaOrigen || "—")}${row.etapaDestino ? ` → ${esc(row.etapaDestino)}` : ""}</td>
            <td data-label="Clasificación">${esc(row.clasificacion || "—")}</td>
            <td data-label="Cantidad" class="num">${number(row.cantidadAplicada)} und</td>
            <td data-label="Descripción"><small class="cell-sub">${esc(row.observacion || "—")}</small></td>
            <td data-label="Estado"><span class="badge neutral">${row.estado === "PRUEBA" ? "Prueba" : "Registrado"}</span></td>
          </tr>`).join("") : '<tr><td colspan="10"><div class="empty-state">No hay movimientos para los filtros seleccionados.</div></td></tr>'}</tbody></table></div>
        <div class="pagination-bar"><div>Página <strong>${page + 1}</strong> de <strong>${pages}</strong> (${number(result.totalElementos)} movimientos)</div><div class="pagination-controls">
          <label for="productionRecordsSize">Filas por página:</label><select id="productionRecordsSize" class="page-size-select">${[10, 25, 50].map((size) => `<option value="${size}" ${state.size === size ? "selected" : ""}>${size}</option>`).join("")}</select>
          <button class="page-btn" id="productionRecordsPrev" ${page <= 0 ? "disabled" : ""}>Anterior</button><span class="page-info">${page + 1} / ${pages}</span><button class="page-btn" id="productionRecordsNext" ${page >= pages - 1 ? "disabled" : ""}>Siguiente</button>
        </div></div>
      </section>`;

    container.querySelector("#refreshProductionRecords").onclick = () => render(container, navigate);
    container.querySelector("#productionRecordsType").onchange = (event) => updateFilter("type", event.target.value, container, navigate);
    container.querySelector("#productionRecordsArea").onchange = (event) => updateFilter("stage", event.target.value, container, navigate);
    container.querySelector("#productionRecordsFrom").onchange = (event) => updateFilter("from", event.target.value, container, navigate);
    container.querySelector("#productionRecordsTo").onchange = (event) => updateFilter("to", event.target.value, container, navigate);
    bindSearch(container, navigate);
    container.querySelector("#resetProductionRecordsFilters").onclick = () => {
      Object.assign(state, { search: "", stage: "", type: "", from: "", to: "", page: 0 });
      render(container, navigate);
    };
    container.querySelector("#productionRecordsSize").onchange = (event) => {
      state.size = Number(event.target.value);
      state.page = 0;
      render(container, navigate);
    };
    container.querySelector("#productionRecordsPrev").onclick = () => changePage(container, navigate, page - 1);
    container.querySelector("#productionRecordsNext").onclick = () => changePage(container, navigate, page + 1);
    container.querySelectorAll("[data-open-op]").forEach((button) => button.addEventListener("click", () => {
      const idOrden = Number(button.dataset.openOp);
      if (!Number.isSafeInteger(idOrden) || idOrden <= 0) return;

      // The app injects the router, but use its public entry point if this view
      // was rendered by an older/stale caller that omitted the callback.
      const goTo = typeof navigate === "function" ? navigate : window.HRG_APP?.navigate;
      if (typeof goTo !== "function") {
        console.error("No está disponible la navegación hacia Producción.");
        return;
      }
      goTo("produccion", { idOrden });
    }));
  }

  function updateFilter(key, value, container, navigate) {
    state[key] = value;
    state.page = 0;
    render(container, navigate);
  }

  function bindSearch(container, navigate) {
    let timer;
    const input = container.querySelector("#productionRecordsSearch");
    input.oninput = () => {
      clearTimeout(timer);
      const cursor = input.selectionStart;
      timer = setTimeout(() => {
        state.search = input.value.trim();
        state.page = 0;
        render(container, navigate).then(() => {
          const updated = container.querySelector("#productionRecordsSearch");
          updated?.focus();
          updated?.setSelectionRange(cursor, cursor);
        });
      }, 250);
    };
  }

  function changePage(container, navigate, page) {
    state.page = Math.max(0, page);
    render(container, navigate);
  }

  window.HRGProductionRecordsView = Object.freeze({ render });
})();
