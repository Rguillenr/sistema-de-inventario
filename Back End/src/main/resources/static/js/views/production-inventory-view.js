/** Inventario de producción: consulta de saldos, filtros y paginación. */
(() => {
  "use strict";

  const state = { search: "", stage: "", classification: "", order: "", page: 0, size: 20 };
  const stages = [
    ["HABILITADO", "Habilitado"],
    ["PINTADO", "Pintado"],
    ["ENSAMBLADO", "Ensamblado"],
  ];
  const esc = (value) => String(value ?? "").replace(/[&<>"']/g, (char) => ({
    "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;",
  })[char]);
  const number = (value) => new Intl.NumberFormat("es-PE", { maximumFractionDigits: 4 }).format(Number(value ?? 0));
  const dateTime = (value) => value ? new Date(value).toLocaleString("es-PE") : "—";

  async function render(container, navigate) {
    showLoading(container);
    try {
      const result = await window.HRG_API.inventarioProduccion.listar({
        buscar: state.search,
        etapa: state.stage,
        clasificacion: state.classification,
        idOrden: state.order,
        pagina: state.page,
        tamanio: state.size,
      });
      state.page = Number(result.pagina ?? state.page);
      draw(container, navigate, result);
    } catch (error) {
      container.innerHTML = `
        <div class="view-head"><div class="heading"><div class="view-icon">IP</div><div><h2>Inventario de producción</h2><p>Saldos disponibles por fase, orden y lote.</p></div></div></div>
        <section class="panel"><div class="panel-body"><div class="error-box"><div><h4>No se pudo cargar el inventario de producción</h4><p>${esc(error.message)}</p><button class="btn-secondary" id="retryProductionInventory" type="button">Reintentar</button></div></div></div></section>`;
      container.querySelector("#retryProductionInventory")?.addEventListener("click", () => render(container, navigate));
    }
  }

  function showLoading(container) {
    container.innerHTML = '<div class="loading-box"><div class="spinner"></div><span>Cargando inventario de producción…</span></div>';
  }

  function draw(container, navigate, result) {
    const rows = result.elementos || [];
    const page = Number(result.pagina ?? 0);
    const pages = Math.max(1, Number(result.totalPaginas ?? 1));
    container.innerHTML = `
      <div class="view-head">
        <div class="heading"><div class="view-icon">IP</div><div><h2>Inventario de producción</h2><p>Saldos habilitados, pintados y ensamblados disponibles por OP y lote.</p></div></div>
        <button class="btn-secondary" id="refreshProductionInventory" type="button">Actualizar</button>
      </div>
      <section class="panel">
        <div class="toolbar inventory-record-filters">
          <div class="field field-full"><span>Fase</span><div class="toolbar">
            <button class="filter-chip ${state.stage === "" ? "active" : ""}" type="button" data-stage="" aria-pressed="${state.stage === ""}">Todas</button>
            ${stages.map(([value, label]) => `<button class="filter-chip ${state.stage === value ? "active" : ""}" type="button" data-stage="${value}" aria-pressed="${state.stage === value}">${label}</button>`).join("")}
          </div></div>
          <label class="field"><span>Clasificación</span><select id="productionInventoryClassification">
            <option value="">Stock y pedidos</option>
            <option value="STOCK" ${state.classification === "STOCK" ? "selected" : ""}>Stock</option>
            <option value="PENDIENTE_PEDIDO" ${state.classification === "PENDIENTE_PEDIDO" ? "selected" : ""}>Pendiente de pedido</option>
          </select></label>
          <label class="field"><span>Orden de producción</span><input id="productionInventoryOrder" type="number" min="1" step="1" inputmode="numeric" value="${esc(state.order)}" placeholder="N.º de OP" /></label>
          <label class="field field-full"><span>Buscar producto, PMP, OP o lote</span><input id="productionInventorySearch" type="search" value="${esc(state.search)}" placeholder="SKU, nombre, código o lote…" /></label>
          <button class="btn-secondary" id="resetProductionInventoryFilters" type="button">Limpiar filtros</button>
        </div>
        <div class="panel-head"><h3>${number(result.totalElementos)} saldos encontrados</h3><span class="cell-sub">Los saldos se consultan del inventario de producción.</span></div>
        <div class="table-wrap"><table class="data"><thead><tr>
          <th>SKU</th><th>Producto</th><th>Fase</th><th>OP / PMP</th><th>Lote</th><th>Clasificación</th><th class="num">Cantidad</th><th>Actualizado</th><th>Acciones</th>
        </tr></thead><tbody>${rows.length ? rows.map((row) => `
          <tr>
            <td data-label="SKU"><strong>${esc(row.codigoProducto)}</strong></td>
            <td data-label="Producto">${esc(row.producto)}</td>
            <td data-label="Fase">${esc(row.etapa)}</td>
            <td data-label="OP / PMP"><small class="cell-sub">${esc(row.codigoMaestra)}</small><strong>OP-${esc(row.idOrden)}</strong></td>
            <td data-label="Lote">${esc(row.codigoLote)}</td>
            <td data-label="Clasificación"><span class="badge ${row.clasificacion === "STOCK" ? "ok" : "warn"}">${row.clasificacion === "STOCK" ? "Stock" : "Pendiente de pedido"}</span></td>
            <td data-label="Cantidad" class="num">${number(row.cantidad)} und</td>
            <td data-label="Actualizado">${esc(dateTime(row.actualizadoEn))}</td>
            <td data-label="Acciones" class="row-actions"><button type="button" class="icon-action" data-open-op="${esc(row.idOrden)}">Ver OP</button></td>
          </tr>`).join("") : '<tr><td colspan="9"><div class="empty-state">No hay saldos con los filtros seleccionados.</div></td></tr>'}</tbody></table></div>
        <div class="pagination-bar"><div>Página <strong>${page + 1}</strong> de <strong>${pages}</strong> (${number(result.totalElementos)} saldos)</div><div class="pagination-controls">
          <label for="productionInventorySize">Filas por página:</label><select id="productionInventorySize" class="page-size-select">${[10, 20, 50].map((size) => `<option value="${size}" ${state.size === size ? "selected" : ""}>${size}</option>`).join("")}</select>
          <button class="page-btn" id="productionInventoryPrev" ${page <= 0 ? "disabled" : ""}>Anterior</button><span class="page-info">${page + 1} / ${pages}</span><button class="page-btn" id="productionInventoryNext" ${page >= pages - 1 ? "disabled" : ""}>Siguiente</button>
        </div></div>
      </section>`;

    container.querySelector("#refreshProductionInventory").onclick = () => render(container, navigate);
    container.querySelectorAll("[data-stage]").forEach((button) => button.addEventListener("click", () => {
      state.stage = button.dataset.stage;
      state.page = 0;
      render(container, navigate);
    }));
    container.querySelector("#productionInventoryClassification").onchange = (event) => {
      state.classification = event.target.value;
      state.page = 0;
      render(container, navigate);
    };
    container.querySelector("#productionInventoryOrder").onchange = (event) => {
      state.order = event.target.value.trim();
      state.page = 0;
      render(container, navigate);
    };
    bindSearch(container, navigate);
    container.querySelector("#resetProductionInventoryFilters").onclick = () => {
      Object.assign(state, { search: "", stage: "", classification: "", order: "", page: 0 });
      render(container, navigate);
    };
    container.querySelector("#productionInventorySize").onchange = (event) => {
      state.size = Number(event.target.value);
      state.page = 0;
      render(container, navigate);
    };
    container.querySelector("#productionInventoryPrev").onclick = () => changePage(container, navigate, page - 1);
    container.querySelector("#productionInventoryNext").onclick = () => changePage(container, navigate, page + 1);
    container.querySelectorAll("[data-open-op]").forEach((button) => button.addEventListener("click", () => navigate("produccion", { idOrden: Number(button.dataset.openOp) })));
  }

  function bindSearch(container, navigate) {
    let timer;
    const input = container.querySelector("#productionInventorySearch");
    input.oninput = () => {
      clearTimeout(timer);
      const cursor = input.selectionStart;
      timer = setTimeout(() => {
        state.search = input.value.trim();
        state.page = 0;
        render(container, navigate).then(() => {
          const updated = container.querySelector("#productionInventorySearch");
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

  window.HRGProductionInventoryView = Object.freeze({ render });
})();
