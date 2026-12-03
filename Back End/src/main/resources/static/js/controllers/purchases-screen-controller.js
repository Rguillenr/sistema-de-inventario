/** Feature screen module: purchases screen controller. */
(() => {
  'use strict';

  function createScreen(context) {
    const { HRG_API, esc, money, num, dateFmt, toast, statusBadge, showLoading, showError, showConfirm, openFormModal, openDetailDrawer, closeDetailDrawer, renderActiveView, downloadCsv } = context;

    const fechaActualLocalISO = () => {
      const ahora = new Date();
      return new Date(ahora.getTime() - ahora.getTimezoneOffset() * 60000)
        .toISOString()
        .slice(0, 10);
    };


    async function renderCompras(container) {
        showLoading(container, "Cargando órdenes de compra registradas…");
        try {
          const ordenes = await HRG_API.compras.listar();
    
          container.innerHTML = `
            <div class="view-head">
              <div class="heading">
                <div class="view-icon">
                  <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><circle cx="9" cy="21" r="1"></circle><circle cx="20" cy="21" r="1"></circle><path d="M1 1h4l2.68 13.39a2 2 0 0 0 2 1.61h9.72a2 2 0 0 0 2-1.61L23 6H6"></path></svg>
                </div>
                <div>
                  <h2>Órdenes de Compra y Recepción</h2>
                  <p>Abastecimiento de materiales para el inventario general, con control estricto de recepciones parciales.</p>
                </div>
              </div>
              <div class="view-actions">
                <button class="btn btn-secondary" style="width:auto;" id="btnCalcularComprasPmp">Calcular compras por PMP</button>
                <button class="btn btn-primary" style="width: auto;" id="btnNuevaOC">+ Nueva orden de compra</button>
              </div>
            </div>
    
            <section class="panel">
              <div class="panel-head">
                <h3>Órdenes de compra registradas (${ordenes.length})</h3>
              </div>
              <div class="table-wrap">
                <table class="data">
                  <thead>
                    <tr>
                      <th>Código OC</th>
                      <th>Proveedor</th>
                      <th>Destino / Origen</th>
                      <th>Fecha Emisión</th>
                      <th>Estado</th>
                      <th>Partidas</th>
                      <th>Progreso Recepción</th>
                      <th style="text-align: right;">Acciones</th>
                    </tr>
                  </thead>
                  <tbody>
                    ${
                      ordenes
                        .map((oc) => {
                          const totalSol = (oc.detalles || []).reduce(
                            (s, d) => s + Number(d.cantidadSolicitada || 0),
                            0,
                          );
                          const totalRec = (oc.detalles || []).reduce(
                            (s, d) => s + Number(d.cantidadRecibida || 0),
                            0,
                          );
                          return `
                        <tr>
                          <td><strong>${esc(oc.codigo)}</strong></td>
                          <td>${esc(oc.proveedor || "Proveedor #" + oc.idProveedor)}</td>
                          <td><span class="badge neutral">Inventario general</span></td>
                          <td>${dateFmt(oc.fecha)}</td>
                          <td>${statusBadge(oc.estado)}</td>
                          <td>${oc.detalles?.length || 0} artículo(s)</td>
                          <td class="num"><strong>${num(totalRec)}</strong> / ${num(totalSol)}</td>
                          <td class="row-actions" style="text-align: right;">
                            <button class="icon-action btn-export-oc" data-id="${oc.id}">Exportar Excel</button>
                            <button class="icon-action btn-detail-oc" data-id="${oc.id}">Ver detalle</button>
                            ${oc.estado === "BORRADOR" ? `<button class="icon-action btn-send-oc" data-id="${oc.id}" data-codigo="${esc(oc.codigo)}">Enviar</button>` : ""}
                          </td>
                        </tr>
                      `;
                        })
                        .join("") ||
                      `<tr><td colspan="8"><div class="empty-state">No se registran órdenes de compra.</div></td></tr>`
                    }
                  </tbody>
                </table>
              </div>
            </section>
          `;
    
          // Eventos
          container.querySelector("#btnNuevaOC").onclick = () =>
            abrirModalNuevaOC();
          container.querySelector("#btnCalcularComprasPmp").onclick = () => abrirCalculadoraCompras();
          container.querySelectorAll(".btn-detail-oc").forEach((b) => {
            b.onclick = () => verDetalleOC(b.dataset.id);
          });
          container.querySelectorAll(".btn-export-oc").forEach((b) => {
            b.onclick = () => exportarOrdenCompra(b.dataset.id);
          });
          container.querySelectorAll(".btn-send-oc").forEach((b) => {
            b.onclick = () => enviarOrdenCompra(b.dataset.id, b.dataset.codigo);
          });
        } catch (err) {
          showError(container, err.message, () => renderCompras(container));
        }
      }

      async function exportarOrdenCompra(id) {
        try {
          const [oc, almacen, ensamblaje] = await Promise.all([
            HRG_API.compras.obtener(id),
            HRG_API.inventario.todos().catch(() => []),
            HRG_API.ensamblaje.listar("", true).catch(() => []),
          ]);
          const almacenPorId = new Map((almacen || []).map((x) => [Number(x.id), x]));
          const ensamblajePorId = new Map((ensamblaje || []).map((x) => [Number(x.id), x]));
          const filas = (oc.detalles || []).map((d) => {
            const articulo = d.idInventarioEnsamblaje
              ? ensamblajePorId.get(Number(d.idInventarioEnsamblaje))
              : almacenPorId.get(Number(d.idInventario));
            return [oc.codigo, oc.proveedor, oc.fecha, oc.estado,
              d.idInventarioEnsamblaje ? "ENSAMBLAJE" : "ALMACEN",
              articulo?.codigo || d.idInventarioEnsamblaje || d.idInventario,
              articulo?.nombre || "Artículo no disponible en catálogo",
              d.cantidadSolicitada, d.cantidadRecibida, d.pendiente,
              d.comprado ? "Sí" : "No", d.precioUnitarioEstimado,
              d.recepciones?.map((r) => `${r.fecha}: ${r.cantidad} (${r.numeroDocumento || "s/n"})`).join(" | ") || "" ];
          });
          if (!filas.length) throw new Error("La orden no contiene partidas para exportar.");
          downloadCsv(`orden-compra-${oc.codigo || id}.csv`, ["Orden", "Proveedor", "Fecha", "Estado", "Tipo de inventario", "Código artículo", "Artículo", "Cantidad solicitada", "Cantidad recibida", "Pendiente", "Comprado", "Precio unitario estimado", "Recepciones"], filas);
          toast("Orden de compra exportada para abrir en Excel.");
        } catch (error) {
          toast(`No se pudo exportar la orden de compra: ${error.message}`, true);
        }
      }

      async function abrirCalculadoraCompras() {
        try {
          const planes = await HRG_API.produccion.maestras();
          const elegibles = planes.filter((p) => !["CANCELADA", "CANCELADO", "COMPLETADA"].includes(String(p.estado || "").toUpperCase()));
          if (!elegibles.length) throw new Error("No hay PMP activos para calcular.");
          const html = `<p class="cell-sub">Selecciona uno o más PMP. El cálculo usa los saldos STOCK disponibles de producción y luego compara el BOM restante con el inventario general. No reserva ni modifica saldos.</p><div class="form-grid">${elegibles.map((p) => `<label class="field field-full"><span><input type="checkbox" name="idsPmp" value="${p.id}"> <strong>${esc(p.codigo)}</strong> · ${esc(p.descripcion || "Sin descripción")} · ${esc(p.estado)}</span></label>`).join("")}</div>`;
          openFormModal("Calcular necesidades de compra", html, async (form) => {
            const ids = [...new Set(form.getAll("idsPmp").map(Number).filter(Number.isInteger))];
            if (!ids.length) throw new Error("Selecciona al menos un PMP.");
            const resultado = await HRG_API.produccion.calcularCompras(ids);
            mostrarResultadoCompras(resultado);
          });
        } catch (error) {
          toast(`No se pudo preparar el cálculo: ${error.message}`, true);
        }
      }

      function mostrarResultadoCompras(resultado) {
        const lineas = resultado.lineas || [];
        const costo = (x) => money(x || 0);
        const tabla = lineas.map((x) => `<tr><td>${esc(x.sku)}</td><td>${esc(x.codigoModelo)}</td><td>${esc(x.codigo)}</td><td>${esc(x.material)}</td><td>${esc(x.tipoInventario || "—")}</td><td>${esc(x.areas || "—")}</td><td class="num">${num(x.requerido)} ${esc(x.unidad || "")}</td><td class="num">${num(x.disponible)} ${esc(x.unidad || "")}</td><td class="num"><strong>${num(x.faltante)} ${esc(x.unidad || "")}</strong></td><td class="num">${costo(x.costoFaltante)}</td></tr>`).join("");
        const grupos = new Map();
        lineas.forEach((x) => {
          const key = x.tipoInventario || "SIN TIPO";
          const row = grupos.get(key) || { subtotal: 0, materiales: 0, faltantes: 0 };
          row.subtotal += Number(x.costoFaltante || 0); row.materiales++; if (Number(x.faltante) > 0) row.faltantes++;
          grupos.set(key, row);
        });
        const resumenTipos = [...grupos.entries()].map(([tipo, x]) => `<tr><td>${esc(tipo)}</td><td>${x.materiales} materiales · ${x.faltantes} con faltante</td><td class="num"><strong>${costo(x.subtotal)}</strong></td></tr>`).join("");
        const porProducto = new Map();
        lineas.forEach((x) => { const key = `${x.sku} · ${x.codigoModelo}`; const row = porProducto.get(key) || { producto: x.producto, partidas: 0, costo: 0 }; if (Number(x.faltante) > 0) row.partidas++; row.costo += Number(x.costoFaltante || 0); porProducto.set(key, row); });
        const resumenProductos = [...porProducto.entries()].map(([codigo, x]) => `<tr><td>${esc(codigo)}</td><td>${esc(x.producto || "")}</td><td>${x.partidas} materiales con faltante</td><td class="num"><strong>${costo(x.costo)}</strong></td></tr>`).join("");
        const body = `<div class="detail-grid"><div><small>PMP seleccionados</small><strong>${(resultado.idsPmp || []).length}</strong></div><div><small>Materiales con faltante</small><strong>${lineas.filter((x) => Number(x.faltante) > 0).length}</strong></div><div><small>Costo estimado faltante</small><strong>${costo(resultado.costoTotalFaltante)}</strong></div></div><div class="production-navigation-actions" style="margin:12px 0"><button type="button" class="btn-secondary" id="exportarCalculoCsv">Exportar Excel/CSV</button><button type="button" class="btn-secondary" id="imprimirCalculoCompras">Guardar como PDF</button></div><h4>Resumen por producto y modelo</h4><div class="table-wrap"><table class="data"><thead><tr><th>SKU · modelo</th><th>Producto</th><th>Faltantes</th><th class="num">Costo</th></tr></thead><tbody>${resumenProductos || '<tr><td colspan="4">No hay materiales requeridos.</td></tr>'}</tbody></table></div><h4 style="margin-top:16px">Resumen por tipo de inventario</h4><div class="table-wrap"><table class="data"><thead><tr><th>Tipo</th><th>Partidas</th><th class="num">Costo faltante</th></tr></thead><tbody>${resumenTipos || '<tr><td colspan="3">No hay materiales requeridos.</td></tr>'}</tbody></table></div><h4 style="margin-top:16px">Detalle por material y producto</h4><div class="table-wrap"><table class="data"><thead><tr><th>SKU</th><th>Modelo</th><th>Código</th><th>Material</th><th>Tipo</th><th>Áreas BOM</th><th>Requerido</th><th>Disponible aplicado</th><th>Faltante</th><th>Costo faltante</th></tr></thead><tbody>${tabla || '<tr><td colspan="10">No hay materiales requeridos.</td></tr>'}</tbody></table></div>`;
        openDetailDrawer("Necesidades de compra · PMP", body);
        document.getElementById("exportarCalculoCsv")?.addEventListener("click", () => downloadCsv("calculo-necesidades-compra.csv", ["SKU", "Producto", "Modelo", "Código", "Material", "Tipo inventario", "Áreas", "Requerido", "Disponible aplicado", "Faltante", "Unidad", "Costo unitario", "Costo faltante"], lineas.map((x) => [x.sku,x.producto,x.codigoModelo,x.codigo,x.material,x.tipoInventario,x.areas,x.requerido,x.disponible,x.faltante,x.unidad,x.costoUnitario,x.costoFaltante])));
        document.getElementById("imprimirCalculoCompras")?.addEventListener("click", () => imprimirResultadoCompras(resultado));
      }

      function imprimirResultadoCompras(resultado) {
        const popup = window.open("", "_blank");
        if (!popup) { toast("Permite ventanas emergentes para guardar este reporte como PDF.", true); return; }
        const resumenTipo = new Map(), resumenProducto = new Map();
        for (const x of resultado.lineas || []) {
          const tipo = x.tipoInventario || "SIN TIPO";
          const t = resumenTipo.get(tipo) || { partidas: 0, costo: 0 };
          t.partidas++; t.costo += Number(x.costoFaltante || 0); resumenTipo.set(tipo, t);
          const key = `${x.sku} · ${x.codigoModelo}`;
          const p = resumenProducto.get(key) || { nombre: x.producto, partidas: 0, costo: 0 };
          if (Number(x.faltante) > 0) p.partidas++;
          p.costo += Number(x.costoFaltante || 0); resumenProducto.set(key, p);
        }
        const resumenProductosHtml = [...resumenProducto].map(([skuModelo, data]) => `<tr><td>${esc(skuModelo)}</td><td>${esc(data.nombre || "")}</td><td>${data.partidas} material(es) con faltante</td><td>${money(data.costo)}</td></tr>`).join("");
        const resumenTiposHtml = [...resumenTipo].map(([tipo, data]) => `<tr><td>${esc(tipo)}</td><td>${data.partidas} material(es)</td><td>${money(data.costo)}</td></tr>`).join("");
        const filas = (resultado.lineas || []).map((x) => `<tr><td>${esc(x.sku)} · ${esc(x.codigoModelo)}</td><td>${esc(x.codigo)}</td><td>${esc(x.material)}</td><td>${esc(x.tipoInventario || "—")}</td><td>${esc(x.areas || "—")}</td><td>${num(x.requerido)} ${esc(x.unidad || "")}</td><td>${num(x.disponible)} ${esc(x.unidad || "")}</td><td>${num(x.faltante)} ${esc(x.unidad || "")}</td><td>${money(x.costoFaltante || 0)}</td></tr>`).join("");
        popup.document.write(`<!doctype html><html><head><meta charset="utf-8"><title>Necesidades de compra</title><style>body{font:12px Arial,sans-serif;color:#17202a;padding:24px}h1{font-size:20px}h2{font-size:15px;margin:22px 0 6px}table{width:100%;border-collapse:collapse;margin-top:8px}th,td{border:1px solid #ccd2d8;padding:7px;text-align:left}th{background:#edf1f4}tfoot{font-weight:bold}@media print{button{display:none}}</style></head><body><h1>Necesidades de compra por PMP</h1><p>PMP: ${(resultado.idsPmp || []).map(esc).join(", ")}</p><p>Costo estimado total faltante: <strong>${money(resultado.costoTotalFaltante || 0)}</strong></p><h2>Resumen por producto y modelo</h2><table><thead><tr><th>SKU / modelo</th><th>Producto</th><th>Materiales faltantes</th><th>Costo faltante</th></tr></thead><tbody>${resumenProductosHtml}</tbody></table><h2>Resumen por tipo de inventario</h2><table><thead><tr><th>Tipo de almacén</th><th>Partidas</th><th>Costo faltante</th></tr></thead><tbody>${resumenTiposHtml}</tbody></table><h2>Detalle por material</h2><table><thead><tr><th>SKU / modelo</th><th>Código</th><th>Material</th><th>Tipo</th><th>Áreas</th><th>Requerido</th><th>Disponible</th><th>Faltante</th><th>Costo faltante</th></tr></thead><tbody>${filas}</tbody></table><script>window.onload=()=>window.print()</script></body></html>`);
        popup.document.close();
      }
    
      async function verDetalleOC(id) {
        try {
          const oc = await HRG_API.compras.obtener(id);
    
          const itemsHtml = (oc.detalles || [])
            .map((d) => {
              const receiptsHtml = (d.recepciones || [])
                .map(
                  (r) => `
              <tr>
                <td>${dateFmt(r.fecha)}</td>
                <td><strong>${esc(r.numeroDocumento || "Guía s/n")}</strong></td>
                <td class="num"><strong>${num(r.cantidad)}</strong></td>
                <td class="num">${money(r.precioUnitario)}</td>
                <td class="num"><strong>${money(r.subtotal)}</strong></td>
                <td><small class="cell-sub">${esc(r.observacion || "—")}</small></td>
              </tr>
            `,
                )
                .join("");
    
              const canReceive =
                (oc.estado === "ENVIADA" || oc.estado === "PARCIAL") &&
                Number(d.pendiente) > 0;
    
              return `
              <div class="receipt-box">
                <div style="display:flex; justify-content:space-between; align-items:center; flex-wrap:wrap; gap:8px;">
                  <div>
                    <strong style="font-size:14px;">${d.idInventarioEnsamblaje ? `Componente Ensamblaje #${d.idInventarioEnsamblaje}` : `Artículo de Almacén #${d.idInventario}`}</strong>
                    <div class="cell-sub">
                      Solicitado: <strong>${num(d.cantidadSolicitada)}</strong> | Recibido: <strong>${num(d.cantidadRecibida)}</strong> | Pendiente: <strong style="color:var(--danger);">${num(d.pendiente)}</strong> | Est.: ${money(d.precioUnitarioEstimado)}
                    </div>
                  </div>
                  <label class="purchase-check"><input type="checkbox" ${d.comprado ? "checked" : ""} ${d.comprado || !canReceive ? "disabled" : ""} onchange="HRG_APP.confirmarCompraLinea(${oc.id}, ${d.id}, ${d.pendiente}, ${d.precioUnitarioEstimado || 0}, this)"> Compra registrada</label>
                  ${
                    canReceive
                      ? `
                    <button class="btn btn-primary" style="width:auto; padding:6px 14px; font-size:12px;" onclick="HRG_APP.recibirLineaOC(${oc.id}, ${d.id}, ${d.pendiente}, ${d.precioUnitarioEstimado || 0})">
                      + Registrar Recepción
                    </button>
                  `
                      : ""
                  }
                </div>
    
                ${
                  d.recepciones?.length
                    ? `
                  <h5 style="margin:10px 0 6px;">Recepciones físicas confirmadas:</h5>
                  <div class="table-wrap">
                    <table class="data">
                      <thead><tr><th>Fecha</th><th>Documento</th><th>Cant. Recibida</th><th>Precio Real</th><th>Subtotal</th><th>Obs.</th></tr></thead>
                      <tbody>${receiptsHtml}</tbody>
                    </table>
                  </div>
                `
                    : '<div class="cell-sub" style="margin-top:8px;">Aún no cuenta con recepciones físicas registradas para esta partida.</div>'
                }
              </div>
            `;
            })
            .join("");
    
          openDetailDrawer(
            `Orden de Compra · ${oc.codigo}`,
            `
            <div class="detail-grid">
              <div><small>Código</small><strong>${esc(oc.codigo)}</strong></div>
              <div><small>Proveedor</small><strong>${esc(oc.proveedor || "#" + oc.idProveedor)}</strong></div>
              <div><small>Destino</small><strong>Inventario general</strong></div>
              <div><small>Fecha</small><strong>${dateFmt(oc.fecha)}</strong></div>
              <div><small>Estado</small><strong>${statusBadge(oc.estado)}</strong></div>
            </div>
    
            ${oc.observacion ? `<p style="margin:12px 0; font-size:13px; color:var(--text-muted);">${esc(oc.observacion)}</p>` : ""}
            ${oc.estado === "RECIBIDA" ? '<div class="info-card" style="margin:12px 0;"><strong>Orden recibida</strong><p>Todas las partidas han sido recibidas en su totalidad. La orden queda cerrada a modificaciones.</p></div>' : ""}
    
            <h4 style="margin:20px 0 10px;">Partidas de la Orden</h4>
            ${itemsHtml || '<div class="empty-state">No contiene detalles.</div>'}
          `,
          );
        } catch (err) {
          toast("Error al consultar detalle de compra: " + err.message, true);
        }
      }
    
      function enviarOrdenCompra(id, codigo) {
        showConfirm(
          "Enviar Orden de Compra",
          `¿Deseas pasar la orden ${codigo} de BORRADOR a ENVIADA para habilitar recepciones de materiales?`,
          async () => {
            try {
              await HRG_API.compras.enviar(id);
              toast(`Orden de compra ${codigo} enviada al proveedor`);
              renderActiveView();
            } catch (err) {
              toast("Error al enviar: " + err.message, true);
            }
          },
        );
      }
    
      function abrirModalRecepcionLinea(idOC, idDetalle, pendiente, precioEst) {
        const html = `
          <div class="info-card" style="margin-top:0;">
            <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><circle cx="12" cy="12" r="10"></circle><line x1="12" y1="16" x2="12" y2="12"></line><line x1="12" y1="8" x2="12.01" y2="8"></line></svg>
            <div>
              <strong>Recepción de Material</strong>
              <div>Saldo pendiente de entrega: <strong>${num(pendiente)}</strong></div>
            </div>
          </div>
    
          <div class="form-grid">
            <div class="field">
              <label for="rec-fecha">Fecha de Recepción *</label>
              <input type="date" id="rec-fecha" name="fecha" value="${fechaActualLocalISO()}" required />
            </div>
            <div class="field">
              <label for="rec-cant">Cantidad Recibida Real *</label>
              <input type="number" step="0.0001" min="0.0001" max="${pendiente}" id="rec-cant" name="cantidad" value="${pendiente}" required />
            </div>
            <div class="field">
              <label for="rec-precio">Precio Unitario Real (S/) *</label>
              <input type="number" step="0.0001" min="0" id="rec-precio" name="precioUnitario" value="${precioEst || 0}" required />
            </div>
            <div class="field">
              <label for="rec-doc">Número de Documento (Guía / Factura)</label>
              <input type="text" id="rec-doc" name="numeroDocumento" placeholder="Ej. GR-001-9481" />
            </div>
            <div class="field field-full">
              <label for="rec-obs">Observaciones</label>
              <textarea id="rec-obs" name="observacion" rows="2"></textarea>
            </div>
          </div>
        `;
    
        openFormModal("Registrar Recepción de Compra", html, async (fd) => {
          const cant = Number(fd.get("cantidad"));
          if (cant <= 0 || cant > pendiente) {
            throw new Error(
              `La cantidad recibida (${cant}) no puede ser mayor que lo pendiente (${pendiente}).`,
            );
          }
    
          const payload = {
            fecha: fd.get("fecha"),
            cantidad: cant,
            precioUnitario: Number(fd.get("precioUnitario") || 0),
            numeroDocumento: fd.get("numeroDocumento")?.trim() || null,
            claveIdempotencia: crypto.randomUUID(),
            observacion: fd.get("observacion")?.trim() || null,
          };
    
          await HRG_API.compras.registrarRecepcion(idOC, idDetalle, payload);
          toast("Recepción guardada. Stock e historial de kardex actualizados.");
          closeDetailDrawer();
          renderActiveView();
        });
      }
    
      function confirmarCompraLinea(idOC, idDetalle, pendiente, precioEst, checkbox) {
        if (!checkbox?.checked) return;
        checkbox.checked = false;
        abrirModalRecepcionLinea(idOC, idDetalle, pendiente, precioEst);
      }
    
      async function abrirModalNuevaOC() {
        let proveedores = [];
        let inventarioItems = [];
    
        try {
          const [provRes, inventario] = await Promise.all([
            HRG_API.proveedores.listar(),
            HRG_API.inventario.todos(),
          ]);
          proveedores = provRes.filter((p) => p.activo !== false);
          inventarioItems = inventario;
        } catch (err) {
          toast("Error al preparar formulario de compra: " + err.message, true);
          return;
        }
    
        const html = `
          <div class="form-grid">
            <div class="field">
              <label for="oc-codigo">Código de Orden *</label>
              <input type="text" id="oc-codigo" name="codigo" value="OC-${new Date().getFullYear()}-${Date.now().toString().slice(-4)}" required />
            </div>
            <div class="field">
              <label for="oc-prov">Proveedor *</label>
              <select id="oc-prov" name="idProveedor" required>
                <option value="">Selecciona un proveedor…</option>
                ${proveedores.map((p) => `<option value="${p.id}">${esc(p.razonSocial)} (RUC: ${esc(p.ruc)})</option>`).join("")}
              </select>
            </div>
            <div class="field">
              <label for="oc-fecha">Fecha de Emisión *</label>
              <input type="date" id="oc-fecha" name="fecha" value="${fechaActualLocalISO()}" required />
            </div>
            <div class="field field-full">
              <label for="oc-obs">Observaciones</label>
              <textarea id="oc-obs" name="observacion" rows="2"></textarea>
            </div>
          </div>
    
          <div class="dynamic-lines-header">
            <h4>Partidas a solicitar</h4>
            <button type="button" class="btn-add-line" id="btnAddOCLine">+ Agregar partida</button>
          </div>
    
          <div id="ocLinesContainer">
            <!-- Líneas dinámicas -->
          </div>
        `;
    
        openFormModal("Nueva Orden de Compra", html, async (fd) => {
          const container = document.getElementById("ocLinesContainer");
          const lineRows = container.querySelectorAll(".dynamic-line-item");
          if (lineRows.length === 0) {
            throw new Error(
              "Debe agregar al menos una partida a la orden de compra.",
            );
          }
    
          const detalles = [];
          lineRows.forEach((row) => {
            const itemId = Number(row.querySelector(".sel-item-id").value);
            const cant = Number(row.querySelector(".inp-cant").value);
            const precio = Number(row.querySelector(".inp-precio").value);
    
            if (!itemId || itemId <= 0)
              throw new Error("Selecciona un artículo para cada partida.");
            if (!cant || cant <= 0)
              throw new Error("La cantidad debe ser mayor a cero.");
    
            detalles.push({
              idInventario: itemId,
              idInventarioEnsamblaje: null,
              cantidad: cant,
              precioEstimado: precio >= 0 ? precio : 0,
              observacion: null,
            });
          });
    
          const payload = {
            codigo: fd.get("codigo")?.trim(),
            idProveedor: Number(fd.get("idProveedor")),
            fecha: fd.get("fecha"),
            observacion: fd.get("observacion")?.trim() || null,
            detalles,
          };
    
          await HRG_API.compras.crear(payload);
          toast("Orden de compra creada exitosamente en borrador");
          renderActiveView();
        });
    
        // Helper para agregar línea
        const containerEl = document.getElementById("ocLinesContainer");
        const addLine = () => {
          const row = document.createElement("div");
          row.className = "dynamic-line-item";
          row.innerHTML = `
            <div>
              <label style="font-size:11.5px; font-weight:600; display:block; margin-bottom:4px;">Artículo del inventario *</label>
              <select class="sel-item-id" style="width:100%; font-size:12px;" required>
                ${inventarioItems.map((i) => `<option value="${i.id}">${esc(i.codigo)} — ${esc(i.nombre)} (${esc(i.tipo || "Inventario")})</option>`).join("")}
              </select>
            </div>
            <div>
              <label style="font-size:11.5px; font-weight:600; display:block; margin-bottom:4px;">Cantidad *</label>
              <input type="number" step="0.0001" min="0.0001" class="inp-cant" value="1" required style="font-size:12px;" />
            </div>
            <div>
              <label style="font-size:11.5px; font-weight:600; display:block; margin-bottom:4px;">Precio Est. (S/)</label>
              <input type="number" step="0.01" min="0" class="inp-precio" value="0" style="font-size:12px;" />
            </div>
            <div>
              <button type="button" class="btn-del-line" title="Quitar partida">✕</button>
            </div>
          `;
    
          row.querySelector(".btn-del-line").onclick = () => row.remove();
          containerEl.appendChild(row);
        };
    
        document.getElementById("btnAddOCLine").onclick = addLine;
        addLine(); // Agregar al menos una por defecto
      }
    
      // =========================================================
      // VISTA 5: INVENTARIO DE ENSAMBLAJE
      // =========================================================

    return {
      render: renderCompras,
      verDetalle: verDetalleOC,
      enviar: enviarOrdenCompra,
      recibirLinea: abrirModalRecepcionLinea,
      confirmarLinea: confirmarCompraLinea,
      nuevaOrden: abrirModalNuevaOC
    };
  }

  window.HRG_PURCHASES_SCREEN = { create: createScreen };
})();
