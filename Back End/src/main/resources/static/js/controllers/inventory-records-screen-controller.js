/** Feature screen module: inventory records screen controller. */
(() => {
  'use strict';

  function createScreen(context) {
    const { HRG_API, esc, num, dateTimeFmt, statusBadge, showLoading, showError } = context;
    const inventoryRecordsState = { page: 0, size: 25, worker: "", item: "", type: "", from: "", to: "", search: "", data: null, workers: null };

    async function renderRegistroInventario(container) {
        const filtros = inventoryRecordsState;
        showLoading(container, "Cargando movimientos de inventario…");
        try {
          if (!Array.isArray(filtros.workers))
            filtros.workers = await HRG_API.trabajadores.listar("", true);
        } catch (err) {
          showError(
            container,
            "No se pudo cargar la lista de operarios: " + err.message,
            () => renderRegistroInventario(container),
          );
          return;
        }
    
        const cargar = async () => {
          const params = {
            idTrabajador: filtros.worker,
            idInventario: filtros.item,
            tipo: filtros.type,
            desde: filtros.from,
            hasta: filtros.to,
            buscar: filtros.search,
            pagina: filtros.page,
            tamanio: filtros.size,
          };
          try {
            filtros.data = await HRG_API.inventario.registros(params);
            dibujar();
          } catch (err) {
            showError(container, err.message, cargar);
          }
        };
    
        const dibujar = () => {
          const data = filtros.data || {
            elementos: [],
            pagina: 0,
            totalPaginas: 1,
            totalElementos: 0,
          };
          const workers = (filtros.workers || []).filter((w) => w.activo !== false);
          container.innerHTML = HRGRegistroInventarioView.render({
            data,
            filtros,
            trabajadores: workers,
            esc,
            fechaHora: dateTimeFmt,
            numero: num,
            badge: statusBadge,
          });
    
    
          container.querySelector("#recordWorker").onchange = (e) => {
            filtros.worker = e.target.value;
            filtros.page = 0;
            cargar();
          };
          container.querySelector("#recordType").onchange = (e) => {
            filtros.type = e.target.value;
            filtros.page = 0;
            cargar();
          };
          container.querySelector("#recordFrom").onchange = (e) => {
            filtros.from = e.target.value;
            filtros.page = 0;
            cargar();
          };
          container.querySelector("#recordTo").onchange = (e) => {
            filtros.to = e.target.value;
            filtros.page = 0;
            cargar();
          };
          const search = container.querySelector("#recordSearch");
          let searchTimer;
          search.oninput = () => {
            clearTimeout(searchTimer);
            const cursor = search.selectionStart;
            searchTimer = setTimeout(() => {
              filtros.search = search.value.trim();
              filtros.page = 0;
              cargar().then(() => {
                const refreshed = container.querySelector("#recordSearch");
                refreshed?.focus();
                refreshed?.setSelectionRange(cursor, cursor);
              });
            }, 250);
          };
          container.querySelector("#recordPrev").onclick = () => {
            if (filtros.page > 0) {
              filtros.page--;
              cargar();
            }
          };
          container.querySelector("#recordNext").onclick = () => {
            if (filtros.page + 1 < data.totalPaginas) {
              filtros.page++;
              cargar();
            }
          };
          container.querySelector("#resetInventoryRecordFilters").onclick = () => {
            Object.assign(filtros, {
              page: 0,
              worker: "",
              item: "",
              type: "",
              from: "",
              to: "",
              search: "",
            });
            cargar();
          };
        };
    
        await cargar();
      }
    
      // =========================================================
      // VISTA 4: COMPRAS Y RECEPCIONES
      // =========================================================

    return {
      render: renderRegistroInventario
    };
  }

  window.HRG_INVENTORY_RECORDS_SCREEN = { create: createScreen };
})();
