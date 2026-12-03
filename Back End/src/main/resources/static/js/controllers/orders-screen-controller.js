/** Pantalla de pedidos. Los cálculos de estado y las reglas de pedidos viven en la API Java. */
(() => {
  'use strict';

  function createOrdersScreen(context) {
    const { HRG_API, esc, num, dateFmt, dateTimeFmt, toast, statusBadge, showLoading, showError, showConfirm, openFormModal, openDetailDrawer, renderActiveView, downloadCsv } = context;
  async function renderPedidos(container) {
    showLoading(container, "Cargando pedidos de clientes…");
    try {
      // El ingreso al módulo fuerza consulta a Spring/MySQL para reflejar cambios
      // hechos también fuera de esta pantalla (por ejemplo desde Workbench).
      const pedidos = await HRG_API.pedidos.listar();

      container.innerHTML = `
        <div class="view-head">
          <div class="heading">
            <div class="view-icon">
              <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z"></path><polyline points="14 2 14 8 20 8"></polyline><line x1="16" y1="13" x2="8" y2="13"></line><line x1="16" y1="17" x2="8" y2="17"></line><polyline points="10 9 9 9 8 9"></polyline></svg>
            </div>
            <div>
              <h2>Pedidos de Clientes</h2>
              <p>Demanda comercial, detalle de productos requeridos y estado de atención.</p>
            </div>
          </div>
          <div class="view-actions">
            <button class="btn btn-secondary" style="width:auto;" id="btnRefrescarPedidos" type="button">Actualizar</button>
            <button class="btn btn-secondary" style="width:auto;" id="btnImportarPedidos" type="button">Importar Excel o CSV</button>
            <button class="btn btn-secondary" style="width:auto;" id="btnPlantillaPedidos" type="button">Plantilla</button>
            <button class="btn btn-primary" style="width: auto;" id="btnNuevoPedido" type="button">+ Nuevo pedido</button>
            <input id="archivoPedidos" type="file" accept=".xlsx,.csv,application/vnd.openxmlformats-officedocument.spreadsheetml.sheet,text/csv" hidden />
          </div>
        </div>

        <section class="panel">
          <div class="panel-head">
            <h3>Pedidos registrados (${pedidos.length})</h3>
          </div>
          <div class="table-wrap">
            <table class="data">
              <thead>
                <tr>
                  <th>Código</th>
                  <th>Cliente</th>
                  <th>Fecha Emisión</th>
                  <th>Fecha Requerida</th>
                  <th>Líneas</th>
                  <th>Estado</th>
                  <th style="text-align: right;">Acciones</th>
                </tr>
              </thead>
              <tbody>
                ${
                  pedidos
                    .map(
                      (p) => `
                  <tr>
                    <td><strong>${esc(p.codigo)}</strong></td>
                    <td><strong>${esc(p.cliente || "Cliente #" + p.idCliente)}</strong></td>
                    <td>${dateFmt(p.fechaEmision)}</td>
                    <td>${dateFmt(p.fechaRequerimiento)}</td>
                    <td>${p.detalles?.length || 0} producto(s)</td>
                    <td>${statusBadge(p.estado)}</td>
                    <td class="row-actions" style="text-align: right;">
                      <button class="icon-action btn-detail-ped" data-id="${p.id}">Ver detalle</button>
                      <button class="icon-action btn-edit-ped" data-id="${p.id}" type="button" ${String(p.estado || "").toUpperCase() === "REGISTRADO" ? "" : 'disabled title="Solo se editan pedidos registrados sin avance"'}>Editar</button>
                      <button class="icon-action danger-text btn-delete-ped" data-id="${p.id}" data-codigo="${esc(p.codigo)}" type="button">Eliminar</button>
                    </td>
                  </tr>
                `,
                    )
                    .join("") ||
                  `<tr><td colspan="7"><div class="empty-state">No hay pedidos registrados en el sistema.</div></td></tr>`
                }
              </tbody>
            </table>
          </div>
        </section>
      `;

      container.querySelector("#btnNuevoPedido").onclick = () =>
        abrirModalNuevoPedido();
      container.querySelector("#btnRefrescarPedidos").onclick = () =>
        renderPedidos(container);
      container.querySelector("#btnImportarPedidos").onclick = () => container.querySelector("#archivoPedidos").click();
      container.querySelector("#btnPlantillaPedidos").onclick = () => downloadCsv("plantilla-pedidos.csv",
        ["codigo_pedido", "cliente_ruc", "fecha_emision", "fecha_requerimiento", "sku", "codigo_modelo", "cantidad", "observacion"],
        [["PED-2026-0001", "20123456789", "2026-10-20", "2026-11-20", "SKU-001", "SKU-001", 10, "Ejemplo"]]);
      container.querySelector("#archivoPedidos").onchange = async (event) => {
        const file = event.target.files?.[0];
        event.target.value = "";
        if (file) await importarPedidosCsv(file);
      };
      container.querySelectorAll(".btn-detail-ped").forEach((b) => {
        b.onclick = () => verDetallePedido(b.dataset.id);
      });
      container.querySelectorAll(".btn-edit-ped").forEach((b) => {
        b.onclick = () => abrirModalNuevoPedido(b.dataset.id);
      });
      container.querySelectorAll(".btn-delete-ped").forEach((b) => {
        b.onclick = () =>
          showConfirm(
            "Eliminar pedido y registros relacionados",
            `Se eliminará permanentemente el pedido ${b.dataset.codigo} y los registros que dependan de él según las claves foráneas: líneas, asignaciones y, si están vinculadas, órdenes de compra/producción y sus historiales. Esta acción no se puede deshacer. ¿Deseas continuar?`,
            async () => {
              try {
                await HRG_API.pedidos.eliminar(b.dataset.id);
                toast(`Pedido ${b.dataset.codigo} y dependencias eliminados.`);
                await renderPedidos(container);
              } catch (err) {
                toast("No se pudo eliminar el pedido: " + err.message, true);
              }
            },
          );
      });
    } catch (err) {
      showError(container, err.message, () => renderPedidos(container));
    }
  }

  async function importarPedidosCsv(file) {
    try {
      const nombre = file.name.toLocaleLowerCase("es-PE");
      if (!nombre.endsWith(".csv") && !nombre.endsWith(".xlsx")) throw new Error("Selecciona un archivo .xlsx o .csv.");
      const result = nombre.endsWith(".xlsx")
        ? await HRG_API.pedidos.importarExcel(file)
        : await HRG_API.pedidos.importarCsv(file);
      toast(`Importación completada: ${result.pedidosImportados} pedido(s) creado(s).`);
      renderActiveView();
    } catch (error) {
      toast(`No se importaron pedidos: ${error.message}`, true);
    }
  }

  async function verDetallePedido(id) {
    try {
      const p = await HRG_API.pedidos.obtener(id);
      const porProducto = new Map();
      (p.detalles || []).forEach((d) => {
        const key = String(d.idProducto ?? d.codigoSku ?? d.producto);
        if (!porProducto.has(key))
          porProducto.set(key, {
            ...d,
            cantidad: 0,
            cantidadAtendida: 0,
            modelos: new Map(),
          });
        const linea = porProducto.get(key);
        linea.cantidad += Number(d.cantidad || 0);
        linea.cantidadAtendida += Number(d.cantidadAtendida || 0);
        if (d.llevaComponentesEnsamblaje && d.descripcionConfiguracion) {
          const codigo = String(d.descripcionConfiguracion)
            .split(" · ")[0]
            .trim();
          linea.modelos.set(
            codigo,
            (linea.modelos.get(codigo) || 0) + Number(d.cantidad || 0),
          );
        }
      });
      const lines = [...porProducto.values()]
        .map(
          (d) => `
        <tr>
          <td><strong>${esc(d.producto || "#" + d.idProducto)}</strong><small class="cell-sub">${esc(d.codigoSku || "")}</small>${[...d.modelos].map(([codigo, cantidad]) => `<small class="cell-sub">Modelo ${esc(codigo)}: ${num(cantidad)} unidad(es)</small>`).join("")}</td>
          <td class="num"><strong>${num(d.cantidad)}</strong></td>
          <td class="num">${num(d.cantidadAtendida)}</td>
          <td class="num"><strong style="color:var(--danger);">${num(d.cantidad - (d.cantidadAtendida || 0))}</strong></td>
        </tr>
      `,
        )
        .join("");

      openDetailDrawer(
        `Pedido · ${p.codigo}`,
        `
        <div class="detail-grid">
          <div><small>Código</small><strong>${esc(p.codigo)}</strong></div>
          <div><small>Cliente</small><strong>${esc(p.cliente || "#" + p.idCliente)}</strong></div>
          <div><small>Fecha Emisión</small><strong>${dateFmt(p.fechaEmision)}</strong></div>
          <div><small>Fecha Requerida</small><strong>${dateFmt(p.fechaRequerimiento)}</strong></div>
          <div><small>Estado</small><strong>${statusBadge(p.estado)}</strong></div>
        </div>
        ${p.observacion ? `<p style="margin:14px 0; font-size:13.5px; color:var(--text-muted);">${esc(p.observacion)}</p>` : ""}
        <h4 style="margin:20px 0 10px;">Productos solicitados</h4>
        <div class="table-wrap">
          <table class="data">
            <thead><tr><th>Producto</th><th>Solicitado</th><th>Atendido</th><th>Pendiente</th></tr></thead>
            <tbody>${lines || '<tr><td colspan="4"><div class="empty-state">Sin partidas registradas.</div></td></tr>'}</tbody>
          </table>
        </div>
      `,
      );
    } catch (err) {
      toast("Error al consultar pedido: " + err.message, true);
    }
  }

  function abrirModalEdicionMovimiento(movimiento, unidad, alGuardar) {
    const html = `
      <div class="form-grid">
        <div class="field"><label>Tipo de movimiento</label><input value="${esc(movimiento.tipo)}" readonly /></div>
        <div class="field"><label>Fecha</label><input value="${esc(dateTimeFmt(movimiento.fechaMovimiento))}" readonly /></div>
        <div class="field"><label for="mov-edit-cantidad">Cantidad (${esc(unidad)}) *</label>
          <input type="number" id="mov-edit-cantidad" name="cantidad" min="0.0001" step="0.0001" value="${esc(movimiento.cantidadAplicada)}" required /></div>
        <div class="field"><label for="mov-edit-referencia">Referencia</label>
          <input type="text" id="mov-edit-referencia" name="referencia" maxlength="80" value="${esc(movimiento.referencia || "")}" /></div>
        <div class="field field-full"><label for="mov-edit-observacion">Observación</label>
          <textarea id="mov-edit-observacion" name="observacion" maxlength="500" rows="3">${esc(movimiento.observacion || "")}</textarea></div>
      </div>
      <p class="cell-sub">El sistema recalculará este movimiento, el stock actual y los saldos de los movimientos posteriores.</p>`;
    openFormModal("Editar movimiento de kardex", html, async (form) => {
      await HRG_API.inventario.editarMovimiento(movimiento.id, {
        cantidad: Number(form.get("cantidad")),
        referencia: form.get("referencia")?.trim() || null,
        observacion: form.get("observacion")?.trim() || null,
      });
      toast("Movimiento actualizado y saldos recalculados");
      await alGuardar();
    });
  }

  async function abrirModalNuevoPedido(pedidoId = null) {
    let clientes = [];
    let productos = [];
    let pedidoExistente = null;
    try {
      const [cRes, pRes, detallePedido] = await Promise.all([
        HRG_API.clientes.listar(),
        HRG_API.productos.listar(),
        pedidoId ? HRG_API.pedidos.obtener(pedidoId) : Promise.resolve(null),
      ]);
      clientes = cRes.filter((c) => c.activo !== false);
      productos = pRes.filter((p) => p.activo !== false);
      pedidoExistente = detallePedido;
    } catch (err) {
      toast("Error: " + err.message, true);
      return;
    }

    const hoy = new Date();
    const fechaLocal = `${hoy.getFullYear()}-${String(hoy.getMonth() + 1).padStart(2, "0")}-${String(hoy.getDate()).padStart(2, "0")}`;
    const html = `
      <div class="pedido-form-intro">
        <strong>Datos del pedido</strong>
        <span>Completa la información del cliente y agrega los productos solicitados.</span>
      </div>
      <div class="form-grid">
        <div class="field">
          <label for="ped-cod">Código de Pedido *</label>
          <input type="text" id="ped-cod" name="codigo" value="${esc(pedidoExistente?.codigo || `PED-${hoy.getFullYear()}-${Date.now().toString().slice(-4)}`)}" maxlength="50" required />
        </div>
        <div class="field">
          <label for="ped-cli">Cliente *</label>
          <select id="ped-cli" name="idCliente" required>
            <option value="">Selecciona un cliente...</option>
            ${clientes.map((c) => `<option value="${c.id}" ${Number(pedidoExistente?.idCliente) === Number(c.id) ? "selected" : ""}>${esc(c.razonSocial)} · RUC ${esc(c.ruc || "—")}</option>`).join("")}
          </select>
        </div>
        <div class="field">
          <label for="ped-emi">Fecha de emisión *</label>
          <input type="date" id="ped-emi" name="fechaEmision" value="${pedidoExistente?.fechaEmision || fechaLocal}" required />
        </div>
        <div class="field">
          <label for="ped-req">Fecha requerida de entrega</label>
          <input type="date" id="ped-req" name="fechaRequerimiento" value="${pedidoExistente?.fechaRequerimiento || ""}" />
        </div>
        <div class="field field-full">
          <label for="ped-obs">Observaciones y condiciones</label>
          <textarea id="ped-obs" name="observacion" rows="2" placeholder="Indicaciones adicionales para este pedido...">${esc(pedidoExistente?.observacion || "")}</textarea>
        </div>
      </div>

      <div class="dynamic-lines-header">
        <div><h4>Productos solicitados</h4><small>Busca por codigo o nombre y asigna unidades a uno o varios modelos guardados.</small></div>
      </div>
      <div id="pedLinesContainer" class="pedido-lines-container"></div>
      <div class="pedido-lines-footer"><button type="button" class="btn-add-line" id="btnAddPedLine">+ Agregar producto</button></div>
    `;

    openFormModal(
      pedidoExistente
        ? `Editar Pedido · ${pedidoExistente.codigo}`
        : "Nuevo Pedido de Cliente",
      html,
      async (fd) => {
        const rows = document
          .getElementById("pedLinesContainer")
          .querySelectorAll(".dynamic-line-item");
        if (!rows.length)
          throw new Error("Agrega al menos un producto al pedido.");
        const detalles = [];
        rows.forEach((row) => {
          const idProducto = Number(row.querySelector(".sel-prod-id").value);
          const cantidad = Number(row.querySelector(".inp-cant").value);
          if (!idProducto)
            throw new Error("Busca y selecciona un producto en cada línea.");
          if (!Number.isFinite(cantidad) || cantidad <= 0)
            throw new Error("Cada cantidad debe ser mayor que cero.");
          const idsModelo = new Set();
          let unidadesAsignadas = 0;
          for (const item of row.querySelectorAll(".pedido-modelo-row")) {
            const idModelo = item.querySelector(".pedido-modelo-opcion").value;
            if (!idModelo) continue;
            const modelo = (row._modelosProducto || []).find(
              (m) => String(m.id) === String(idModelo),
            );
            const unidades = Number(
              item.querySelector(".pedido-modelo-cantidad").value,
            );
            if (!modelo)
              throw new Error("Selecciona un modelo de ensamblaje válido.");
            if (idsModelo.has(String(idModelo)))
              throw new Error(
                "Cada modelo puede agregarse una sola vez por producto.",
              );
            if (!Number.isFinite(unidades) || unidades <= 0)
              throw new Error(
                "Las unidades de cada modelo deben ser mayores que cero.",
              );
            idsModelo.add(String(idModelo));
            unidadesAsignadas += unidades;
            const componentesModelo = item._componentesSnapshot?.length
              ? item._componentesSnapshot
              : (modelo.componentes || []).map((c) => ({
                  idInventarioEnsamblaje: Number(c.idInventario),
                  cantidadPorUnidad: Number(c.cantidadPorUnidad),
                }));
            detalles.push({
              idProducto,
              idModelo: Number(idModelo),
              cantidad: unidades,
              descripcionConfiguracion: modelo.codigo,
              llevaComponentesEnsamblaje: true,
              componentesEnsamblaje: componentesModelo,
            });
          }
          const legados = row._configuracionesLegadas || [];
          const unidadesLegadas = legados.reduce(
            (total, item) => total + Number(item.cantidad || 0),
            0,
          );
          if (idsModelo.size > cantidad)
            throw new Error(
              "No puedes asignar más modelos distintos que unidades del producto.",
            );
          if (unidadesAsignadas + unidadesLegadas > cantidad + 1e-9)
            throw new Error(
              "La suma asignada a modelos no puede superar la cantidad del producto.",
            );
          legados.forEach((item) =>
            detalles.push({
              idProducto,
              idModelo: Number(item.idModelo),
              cantidad: Number(item.cantidad),
              descripcionConfiguracion: item.descripcionConfiguracion || null,
              llevaComponentesEnsamblaje: true,
              componentesEnsamblaje: (item.componentesEnsamblaje || []).map(
                (c) => ({
                  idInventarioEnsamblaje: Number(c.idInventarioEnsamblaje),
                  cantidadPorUnidad: Number(c.cantidadPorUnidad),
                }),
              ),
            }),
          );
          const restantes = cantidad - unidadesAsignadas - unidadesLegadas;
          if (restantes > 1e-9)
            throw new Error(
              "Asigna todas las unidades del producto a un modelo antes de guardar el pedido.",
            );
        });

        const payload = {
          codigo: fd.get("codigo")?.trim(),
          idCliente: Number(fd.get("idCliente")),
          fechaEmision: fd.get("fechaEmision"),
          fechaRequerimiento: fd.get("fechaRequerimiento") || null,
          observacion: fd.get("observacion")?.trim() || null,
          detalles,
        };
        if (pedidoExistente) {
          await HRG_API.pedidos.actualizar(pedidoExistente.id, payload);
          toast("Pedido actualizado correctamente.");
        } else {
          await HRG_API.pedidos.crear(payload);
          toast("Pedido registrado exitosamente en el sistema");
        }
        renderActiveView();
      },
    );

    const containerEl = document.getElementById("pedLinesContainer");
    const addLine = async (detalle = null) => {
      const row = document.createElement("div");
      row.className = "dynamic-line-item pedido-line-item";
      row.innerHTML = `
        <div class="pedido-product-picker">
          <label class="pedido-field-label">Producto *</label>
          <input type="search" class="pedido-product-search" autocomplete="off" placeholder="Buscar por código o nombre..." aria-label="Buscar producto por código o nombre" />
          <input type="hidden" class="sel-prod-id" />
          <div class="pedido-product-results" hidden></div>
          <div class="pedido-selected-product" hidden></div>
        </div>
        <div class="pedido-quantity-field">
          <label class="pedido-field-label">Cantidad *</label>
          <input type="number" step="any" min="0.01" class="inp-cant" value="1" required inputmode="decimal" />
        </div>
        <div class="pedido-modelos-config" hidden style="grid-column:1/-1;width:100%;padding:12px;border:1px solid var(--border);border-radius:8px;background:var(--surface-muted,#f8fafc)">
          <strong>Modelos de ensamblaje</strong>
          <p class="cell-sub" style="margin:6px 0 10px">Asigna cuantas unidades corresponden a cada modelo. La suma no puede superar la cantidad del producto.</p>
          <div class="pedido-modelos-list"></div>
          <p class="pedido-modelos-resumen cell-sub" style="margin:8px 0"></p>
          <div class="pedido-modelos-estado cell-sub" role="status" aria-live="polite" hidden></div>
          <div class="pedido-modelos-sin-catalogo cell-sub" hidden>Este producto no tiene modelos de ensamblaje activos.</div>
          <button type="button" class="btn btn-secondary pedido-agregar-modelo" style="width:auto">+ Agregar modelo</button>
          <div class="pedido-modelos-legados"></div>
        </div>
        <button type="button" class="btn-del-line" title="Quitar producto" aria-label="Quitar producto">×</button>
      `;

      const search = row.querySelector(".pedido-product-search");
      const selectedId = row.querySelector(".sel-prod-id");
      const results = row.querySelector(".pedido-product-results");
      const selectedLabel = row.querySelector(".pedido-selected-product");
      const config = row.querySelector(".pedido-modelos-config");
      const modelosList = row.querySelector(".pedido-modelos-list");
      const modelosResumen = row.querySelector(".pedido-modelos-resumen");
      const modelosEstado = row.querySelector(".pedido-modelos-estado");
      const modelosSinCatalogo = row.querySelector(
        ".pedido-modelos-sin-catalogo",
      );
      const modelosAgregar = row.querySelector(".pedido-agregar-modelo");
      const modelosLegados = row.querySelector(".pedido-modelos-legados");
      let modelosProducto = [];
      let secuenciaCargaModelos = 0;
      let configuracionesLegadas = [...(detalle?.configuracionesLegadas || [])];
      row._configuracionesLegadas = configuracionesLegadas;

      const sumaModelos = (excluir = null) =>
        [...modelosList.querySelectorAll(".pedido-modelo-row")]
          .filter(
            (item) =>
              item !== excluir &&
              item.querySelector(".pedido-modelo-opcion").value,
          )
          .reduce(
            (suma, item) =>
              suma +
              Number(item.querySelector(".pedido-modelo-cantidad").value || 0),
            0,
          );
      const dibujarLegados = () => {
        modelosLegados.innerHTML = configuracionesLegadas
          .map(
            (item) =>
              `<div class="cell-sub" style="margin-top:8px">Configuracion anterior conservada: <strong>${esc(item.descripcionConfiguracion || "Componentes anteriores")}</strong> · ${num(item.cantidad)} unidad(es)</div>`,
          )
          .join("");
      };
      const actualizarModelos = () => {
        const total = Number(row.querySelector(".inp-cant").value || 0);
        const asignado = sumaModelos();
        const filasModelo =
          modelosList.querySelectorAll(".pedido-modelo-row").length;
        const legado = configuracionesLegadas.reduce(
          (suma, item) => suma + Number(item.cantidad || 0),
          0,
        );
        const acumulado = asignado + legado;
        modelosResumen.textContent = `Asignadas a modelos: ${num(acumulado)} de ${num(total)}. Sin modelo: ${num(Math.max(0, total - acumulado))}.`;
        modelosResumen.style.color = acumulado > total ? "var(--danger)" : "";
        modelosList.querySelectorAll(".pedido-modelo-row").forEach((item) => {
          const input = item.querySelector(".pedido-modelo-cantidad");
          input.max = Math.max(0, total - sumaModelos(item) - legado);
        });
        modelosAgregar.disabled =
          !modelosProducto.length ||
          acumulado >= total ||
          filasModelo >= Math.floor(total);
        modelosList
          .querySelectorAll(".pedido-modelo-opcion")
          .forEach((select) => {
            const usados = new Set(
              [...modelosList.querySelectorAll(".pedido-modelo-row")]
                .filter((item) => item !== select.closest(".pedido-modelo-row"))
                .map(
                  (item) => item.querySelector(".pedido-modelo-opcion").value,
                )
                .filter(Boolean),
            );
            [...select.options].forEach((option) => {
              if (option.value) option.disabled = usados.has(option.value);
            });
          });
      };
      const agregarFilaModelo = (
        idModelo = "",
        cantidad = 1,
        componentesSnapshot = null,
      ) => {
        const opciones = `<option value="">Seleccionar modelo...</option>${modelosProducto.map((m) => `<option value="${m.id}" ${String(m.id) === String(idModelo) ? "selected" : ""}>${esc(m.codigo)} \u00B7 ${esc(m.nombre)}</option>`).join("")}`;
        modelosList.insertAdjacentHTML(
          "beforeend",
          `<div class="pedido-modelo-row" style="display:grid;grid-template-columns:minmax(0,1fr) 150px auto;gap:8px;align-items:end;margin:8px 0;padding:8px;background:#fff;border:1px solid var(--border);border-radius:8px"><label class="field" style="margin:0">Modelo<select class="pedido-modelo-opcion" style="width:100%">${opciones}</select></label><label class="field" style="margin:0">Unidades<input class="pedido-modelo-cantidad" type="number" min="0.01" step="any" value="${esc(cantidad)}" style="width:100%"></label><button type="button" class="icon-action danger-text pedido-modelo-quitar">Quitar</button></div>`,
        );
        const item = modelosList.lastElementChild;
        item._componentesSnapshot = componentesSnapshot;
        item.querySelector(".pedido-modelo-opcion").onchange = () => {
          item._componentesSnapshot = null;
          actualizarModelos();
        };
        item.querySelector(".pedido-modelo-cantidad").oninput =
          actualizarModelos;
        item.querySelector(".pedido-modelo-quitar").onclick = () => {
          item.remove();
          actualizarModelos();
        };
        actualizarModelos();
      };
      const cargarModelosProducto = async (
        idProducto,
        asignacionesGuardadas = [],
      ) => {
        const secuencia = ++secuenciaCargaModelos;
        config.hidden = false;
        modelosList.innerHTML = "";
        modelosProducto = [];
        modelosSinCatalogo.hidden = true;
        modelosEstado.hidden = false;
        modelosEstado.textContent = "Cargando modelos de ensamblaje…";
        modelosEstado.style.color = "";
        modelosAgregar.hidden = true;
        configuracionesLegadas = [...(detalle?.configuracionesLegadas || [])];
        let errorCarga = null;
        try {
          modelosProducto =
            (await HRG_API.ensamblaje.modelosPorProducto(idProducto)) || [];
        } catch (err) {
          errorCarga = err;
          modelosProducto = [];
        }
        if (
          secuencia !== secuenciaCargaModelos ||
          String(selectedId.value) !== String(idProducto)
        )
          return;
        row._modelosProducto = modelosProducto;
        modelosEstado.hidden = !errorCarga;
        if (errorCarga) {
          modelosEstado.style.color = "var(--danger)";
          modelosEstado.innerHTML = `No se pudieron cargar los modelos: ${esc(errorCarga.message || "Error del servidor")}. <button type="button" class="icon-action pedido-reintentar-modelos">Reintentar</button>`;
          modelosEstado.querySelector(".pedido-reintentar-modelos").onclick =
            () => cargarModelosProducto(idProducto, asignacionesGuardadas);
        } else {
          modelosEstado.textContent = "";
        }
        modelosSinCatalogo.hidden =
          Boolean(errorCarga) || modelosProducto.length > 0;
        modelosAgregar.hidden =
          Boolean(errorCarga) || modelosProducto.length === 0;
        for (const asignacion of asignacionesGuardadas) {
          const codigo = String(asignacion.descripcionConfiguracion || "")
            .split(" · ")[0]
            .trim();
          const modelo = modelosProducto.find((m) => m.codigo === codigo);
          if (modelo)
            agregarFilaModelo(
              modelo.id,
              asignacion.cantidad,
              (asignacion.componentesEnsamblaje || []).map((c) => ({
                idInventarioEnsamblaje: Number(c.idInventarioEnsamblaje),
                cantidadPorUnidad: Number(c.cantidadPorUnidad),
              })),
            );
          else configuracionesLegadas.push(asignacion);
        }
        dibujarLegados();
        row._configuracionesLegadas = configuracionesLegadas;
        actualizarModelos();
      };
      modelosAgregar.onclick = async () => {
        const idProducto = selectedId.value;
        if (!idProducto) return;
        if (
          modelosList.querySelectorAll(".pedido-modelo-row").length >=
          Math.floor(Number(row.querySelector(".inp-cant").value || 0))
        )
          return;
        modelosAgregar.disabled = true;
        try {
          modelosProducto =
            (await HRG_API.ensamblaje.modelosPorProducto(idProducto)) || [];
          row._modelosProducto = modelosProducto;
          modelosList
            .querySelectorAll(".pedido-modelo-opcion")
            .forEach((select) => {
              const seleccionado = select.value;
              select.innerHTML = `<option value="">Seleccionar modelo...</option>${modelosProducto.map((m) => `<option value="${m.id}">${esc(m.codigo)} \u00B7 ${esc(m.nombre)}</option>`).join("")}`;
              if (modelosProducto.some((m) => String(m.id) === seleccionado))
                select.value = seleccionado;
            });
          modelosSinCatalogo.hidden = modelosProducto.length > 0;
          modelosAgregar.hidden = modelosProducto.length === 0;
          if (modelosProducto.length) agregarFilaModelo();
          else actualizarModelos();
        } catch (err) {
          modelosEstado.hidden = false;
          modelosEstado.style.color = "var(--danger)";
          modelosEstado.textContent = `No se pudieron cargar los modelos: ${esc(err.message || "Error del servidor")}.`;
        } finally {
          modelosAgregar.disabled = false;
        }
      };
      row
        .querySelector(".inp-cant")
        .addEventListener("input", actualizarModelos);
      const mostrarResultados = () => {
        const termino = search.value.trim().toLocaleLowerCase("es-PE");
        const encontrados = productos
          .filter((p) =>
            `${p.sku || ""} — ${p.nombre || ""} ${p.sku || ""} ${p.nombre || ""}`
              .toLocaleLowerCase("es-PE")
              .includes(termino),
          )
          .slice(0, 10);
        results.innerHTML = encontrados.length
          ? encontrados
              .map(
                (p) =>
                  `<button type="button" class="pedido-product-option" data-product-id="${p.id}"><strong>${esc(p.sku)}</strong><span>${esc(p.nombre)}</span></button>`,
              )
              .join("")
          : '<div class="pedido-product-empty">No se encontraron productos.</div>';
        results.hidden = false;
        results.querySelectorAll(".pedido-product-option").forEach((option) => {
          option.onmousedown = (event) => event.preventDefault();
          option.onclick = async () => {
            const producto = productos.find(
              (p) => String(p.id) === option.dataset.productId,
            );
            if (!producto) return;
            selectedId.value = producto.id;
            search.value = `${producto.sku} — ${producto.nombre}`;
            selectedLabel.textContent = `Producto seleccionado: ${producto.sku}`;
            selectedLabel.hidden = false;
            results.hidden = true;
            detalle = null;
            configuracionesLegadas = [];
            row._configuracionesLegadas = configuracionesLegadas;
            await cargarModelosProducto(producto.id);
          };
        });
      };
      search.addEventListener("focus", mostrarResultados);
      search.addEventListener("input", () => {
        secuenciaCargaModelos++;
        selectedId.value = "";
        selectedLabel.hidden = true;
        config.hidden = true;
        modelosList.innerHTML = "";
        mostrarResultados();
        requestAnimationFrame(() =>
          results.scrollIntoView({ behavior: "smooth", block: "nearest" }),
        );
      });
      search.addEventListener("keydown", (event) => {
        if (event.key === "Escape") results.hidden = true;
      });
      row.querySelector(".btn-del-line").onclick = () => row.remove();
      containerEl.appendChild(row);
      if (detalle) {
        const producto = productos.find(
          (p) => String(p.id) === String(detalle.idProducto),
        );
        if (producto) {
          selectedId.value = producto.id;
          search.value = `${producto.sku} — ${producto.nombre}`;
          selectedLabel.textContent = `Producto seleccionado: ${producto.sku}`;
          selectedLabel.hidden = false;
          row.querySelector(".inp-cant").value = detalle.cantidad;
          await cargarModelosProducto(
            producto.id,
            detalle.modelosAsignados || [],
          );
        }
      }
      requestAnimationFrame(() => {
        row.scrollIntoView({ behavior: "smooth", block: "end" });
        if (!detalle) search.focus({ preventScroll: true });
      });
    };

    document.getElementById("btnAddPedLine").onclick = () => addLine();
    if (pedidoExistente?.detalles?.length) {
      const agrupadas = new Map();
      pedidoExistente.detalles.forEach((d) => {
        const key = String(d.idProducto);
        if (!agrupadas.has(key))
          agrupadas.set(key, {
            ...d,
            cantidad: 0,
            modelosAsignados: [],
            configuracionesLegadas: [],
          });
        const grupo = agrupadas.get(key);
        grupo.cantidad += Number(d.cantidad || 0);
        if (d.llevaComponentesEnsamblaje && d.descripcionConfiguracion) {
          grupo.modelosAsignados.push({
            idModelo: d.idModelo,
            descripcionConfiguracion: d.descripcionConfiguracion,
            cantidad: Number(d.cantidad),
            componentesEnsamblaje: d.componentesEnsamblaje || [],
          });
        } else if (
          d.llevaComponentesEnsamblaje ||
          (d.componentesEnsamblaje || []).length
        ) {
          grupo.configuracionesLegadas.push({
            descripcionConfiguracion: d.descripcionConfiguracion,
            cantidad: Number(d.cantidad),
            componentesEnsamblaje: d.componentesEnsamblaje || [],
          });
        }
      });
      await Promise.all([...agrupadas.values()].map(addLine));
    } else await addLine();
  }
  // =========================================================
  // VISTA 10: PROVEEDORES
  // =========================================================
  // VISTA 11: CLIENTES
  // =========================================================
    return Object.freeze({ render: renderPedidos });
  }

  window.HRG_ORDERS_SCREEN = Object.freeze({ create: createOrdersScreen });
})();
