/** Feature screen module: products screen controller. */
(() => {
  'use strict';

  function createScreen(context) {
    const { ETAPAS, HRG_API, esc, money, num, toast, showLoading, showError, showConfirm, openFormModal, closeFormModal, openDetailDrawer, closeDetailDrawer, renderActiveView } = context;

    async function renderProductos(container) {
        showLoading(container, "Cargando catálogo de productos…");
        try {
          const productos = await HRG_API.productos.listar();
          const activos = productos.filter((p) => p.activo !== false);
    
          container.innerHTML = `
            <div class="view-head">
              <div class="heading">
                <div class="view-icon">
                  <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><rect x="3" y="3" width="7" height="7"></rect><rect x="14" y="3" width="7" height="7"></rect><rect x="14" y="14" width="7" height="7"></rect><rect x="3" y="14" width="7" height="7"></rect></svg>
                </div>
                <div>
                  <h2>Catálogo de Productos Fabricados</h2>
                  <p>Estructuras metalmecánicas, lista de materiales (BOM) y tiempos de fabricación.</p>
                </div>
              </div>
              <button class="btn btn-primary" style="width: auto;" id="btnNuevoProducto">+ Nuevo producto</button>
            </div>
    
            <section class="panel">
              <div class="panel-head">
                <h3>Productos registrados (${activos.length})</h3>
                <div class="toolbar" style="margin: 0;">
                  <input type="search" id="searchProductos" placeholder="Buscar por SKU, nombre o rubro…" style="padding: 7px 12px; font-size: 13px;" />
                </div>
              </div>
              <div class="table-wrap">
                <table class="data" id="tableProductos">
                  <thead>
                    <tr>
                      <th>SKU</th>
                      <th>Producto</th>
                      <th>Rubro / Tipo</th>
                      <th>BOM / Plano</th>
                      <th class="num">Costo producción</th>
                      <th style="text-align: right;">Acciones</th>
                    </tr>
                  </thead>
                  <tbody>
                    ${
                      activos
                        .map(
                          (p) => `
                      <tr data-search="${esc((p.sku + " " + p.nombre + " " + (p.rubro || "") + " " + (p.tipo || "")).toLowerCase())}">
                        <td><strong>${esc(p.sku)}</strong></td>
                        <td>
                          <button class="text-action btn-detail-prod" data-id="${p.id}" style="font-weight:600; text-align:left;">
                            ${esc(p.nombre)}
                          </button>
                        </td>
                        <td>${esc(p.rubro || "—")}<small class="cell-sub">${esc(p.tipo || "—")}</small></td>
                        <td>
                          <small class="cell-sub">BOM: ${esc(p.codigoBom || "—")}</small>
                          <small class="cell-sub">Plano: ${esc(p.codigoPlano || "—")}</small>
                        </td>
                        <td class="num product-cost-cell">${(p.costosProduccion || []).map((c) => `<div><strong>${esc(c.codigoModelo)}</strong><small class="cell-sub">${money(c.costoProduccion)}</small></div>`).join("") || "—"}</td>
                        <td class="row-actions" style="text-align: right;">
                          <button class="icon-action btn-detail-prod" data-id="${p.id}" title="Ver detalle y BOM">Detalle</button>
                          <button class="icon-action btn-tiempos-prod" data-id="${p.id}" data-sku="${esc(p.sku)}" data-nombre="${esc(p.nombre)}" title="Editar tiempos estándar">Tiempos</button>
                          <button class="icon-action btn-edit-prod" data-id="${p.id}" title="Editar ficha">Editar</button>
                          <button class="icon-action danger-text btn-del-prod" data-id="${p.id}" data-nombre="${esc(p.nombre)}" title="Desactivar producto">Baja</button>
                        </td>
                      </tr>
                  `,
                        )
                        .join("") ||
                      `<tr><td colspan="6"><div class="empty-state">No hay productos registrados en el sistema.</div></td></tr>`
                    }
                  </tbody>
                </table>
              </div>
            </section>
          `;
    
          // Eventos
          container.querySelector("#btnNuevoProducto").onclick = () =>
            abrirModalProducto();
          container.querySelector("#searchProductos").oninput = (e) => {
            const q = e.target.value.toLowerCase().trim();
            container
              .querySelectorAll("#tableProductos tbody tr[data-search]")
              .forEach((r) => {
                r.hidden = q.length > 0 && !r.dataset.search.includes(q);
              });
          };
    
          container.querySelectorAll(".btn-detail-prod").forEach((b) => {
            b.onclick = () => verDetalleProducto(b.dataset.id);
          });
          container.querySelectorAll(".btn-tiempos-prod").forEach((b) => {
            b.onclick = () =>
              editarTiemposProducto(b.dataset.id, b.dataset.sku, b.dataset.nombre);
          });
          container.querySelectorAll(".btn-edit-prod").forEach((b) => {
            b.onclick = () => abrirModalProducto(b.dataset.id);
          });
          container.querySelectorAll(".btn-del-prod").forEach((b) => {
            b.onclick = () => desactivarProducto(b.dataset.id, b.dataset.nombre);
          });
        } catch (err) {
          showError(container, err.message, () => renderProductos(container));
        }
      }
    
      async function verDetalleProducto(id) {
        try {
          const respuesta = await HRG_API.productos.obtener(id);
          const prod = respuesta.producto || respuesta;
          prod.componentes = respuesta.componentes || [];
          let tiempos = {};
          try {
            tiempos = await HRG_API.productos.tiempos(id);
          } catch (err) {
            if (err.status !== 404) throw err;
          }
          let modelosEnsamblaje = [];
          let errorModelosEnsamblaje = null;
          try {
            modelosEnsamblaje = await HRG_API.ensamblaje.modelosPorProducto(id);
          } catch (err) {
            errorModelosEnsamblaje = err;
          }
    
          const modeloRows = modelosEnsamblaje
            .map((m) => {
              const componentes = (m.componentes || []).map((c) => `<p class="model-component-line"><span class="bom-area-tag">${esc(c.area || "Sin área")}</span><strong>${esc(c.codigo)}</strong><span>${esc(c.nombre)}</span><small>${num(c.cantidadPorUnidad)} ${esc(c.unidad || "")}</small></p>`).join("") || '<p class="cell-sub">Sin componentes registrados</p>';
              return `<div class="product-model-card"><div class="model-card-head"><div class="model-heading"><strong class="model-code">${esc(m.codigo)}</strong><span class="model-name">${esc(m.nombre)}</span></div><div class="model-cost"><small>Costo producción / unidad</small><strong>${money(m.costoBomUnidad || 0)}</strong></div></div>${m.descripcion ? `<p class="cell-sub">${esc(m.descripcion)}</p>` : ""}<div class="model-component-list">${componentes}</div><div class="model-card-actions"><button type="button" class="icon-action btn-editar-modelo-ensamblaje" data-id="${m.id}">Editar</button><button type="button" class="icon-action danger-text btn-quitar-modelo-ensamblaje" data-id="${m.id}">Quitar</button></div></div>`;
            })
            .join("");
          if (errorModelosEnsamblaje)
            toast(
              "No se pudieron cargar los modelos de ensamblaje: " +
                errorModelosEnsamblaje.message,
              true,
            );
          openDetailDrawer(
            `${prod.sku} — ${prod.nombre}`,
            `
            <div class="detail-grid">
              <div><small>SKU</small><strong>${esc(prod.sku)}</strong></div>
              <div><small>Rubro</small><strong>${esc(prod.rubro || "—")}</strong></div>
              <div><small>Tipo</small><strong>${esc(prod.tipo || "—")}</strong></div>
              <div><small>Código BOM</small><strong>${esc(prod.codigoBom || "—")}</strong></div>
              <div><small>Código Plano</small><strong>${esc(prod.codigoPlano || "—")}</strong></div>
            </div>
    
            ${prod.observaciones ? `<p style="margin: 14px 0 20px; font-size: 13.5px; color: var(--text-muted);">${esc(prod.observaciones)}</p>` : ""}
    
            <div style="display:flex;justify-content:flex-end;margin:14px 0;"><button type="button" class="btn btn-primary" id="btnEditarProductoDetalle">Editar producto y materiales</button></div>
            <h4 style="margin: 20px 0 10px;">Tiempos Estándar de Fabricación (Horas-Hombre / Unidad)</h4>
            <div class="stage-summary">
              ${ETAPAS.map(
                (e) => `
                <span>${esc(e.label)} <b>${num(tiempos[e.dto] ?? 0)} h</b></span>
              `,
              ).join("")}
            </div>
    
            <div class="product-bom-heading"><div><h4>BOM del modelo</h4><p>El costo se calcula con las cantidades del BOM y el costo actual de cada material.</p></div><label for="detalleModeloSelect">Modelo<select id="detalleModeloSelect" ${modelosEnsamblaje.length ? "" : "disabled"}>${modelosEnsamblaje.map((m) => `<option value="${m.id}">${esc(m.codigo)} · ${esc(m.nombre)}</option>`).join("")}</select></label></div>
            <div id="detalleBomModelo"></div>
            <div class="product-models-heading"><h4>Modelos y componentes incluidos</h4><button type="button" class="btn btn-primary" id="btnNuevoModeloEnsamblaje">+ Nuevo modelo</button></div>
            <div class="product-model-list">${modeloRows || '<div class="empty-state">No hay modelos definidos para este producto.</div>'}</div>
          `,
          );
          document
            .getElementById("btnEditarProductoDetalle")
            ?.addEventListener("click", () => {
              closeDetailDrawer();
              abrirModalProducto(id);
            });
          const selectorModeloBom = document.getElementById("detalleModeloSelect");
          const contenedorBomModelo = document.getElementById("detalleBomModelo");
          const renderBomSeleccionado = () => {
            const modelo = modelosEnsamblaje.find((m) => String(m.id) === selectorModeloBom?.value);
            if (!modelo) {
              contenedorBomModelo.innerHTML = '<div class="empty-state">No hay modelos con BOM para mostrar.</div>';
              return;
            }
            const filas = (modelo.componentes || []).map((c) => `<tr><td><strong>${esc(c.codigo)}</strong></td><td>${esc(c.nombre)}</td><td>${esc(c.area || "—")}</td><td class="num">${num(c.cantidadPorUnidad)} ${esc(c.unidad || "")}</td><td class="num">${money(c.costoUnitario)}</td><td class="num"><strong>${money(c.costoSubtotal)}</strong></td></tr>`).join("");
            contenedorBomModelo.innerHTML = `<div class="table-wrap"><table class="data product-bom-table"><thead><tr><th>Código material</th><th>Material / insumo</th><th>Área</th><th>Cantidad por unidad</th><th class="num">Costo unitario</th><th class="num">Subtotal</th></tr></thead><tbody>${filas || '<tr><td colspan="6"><div class="empty-state">Este modelo no tiene componentes en el BOM.</div></td></tr>'}</tbody><tfoot><tr><th colspan="5">Costo de producción por unidad · ${esc(modelo.codigo)}</th><th class="num">${money(modelo.costoBomUnidad || 0)}</th></tr></tfoot></table></div>`;
          };
          selectorModeloBom?.addEventListener("change", renderBomSeleccionado);
          renderBomSeleccionado();
          document
            .getElementById("btnNuevoModeloEnsamblaje")
            ?.addEventListener("click", () => editarModeloEnsamblaje(id));
          document.querySelectorAll(".btn-editar-modelo-ensamblaje").forEach(
            (b) =>
              (b.onclick = () =>
                editarModeloEnsamblaje(
                  id,
                  modelosEnsamblaje.find((m) => String(m.id) === b.dataset.id),
                )),
          );
          document.querySelectorAll(".btn-quitar-modelo-ensamblaje").forEach(
            (b) =>
              (b.onclick = () =>
                showConfirm(
                  "Quitar modelo",
                  "El modelo dejará de aparecer en pedidos nuevos. Los pedidos existentes conservarán su configuración.",
                  async () => {
                    await HRG_API.ensamblaje.eliminarModelo(id, b.dataset.id);
                    toast("Modelo desactivado.");
                    await verDetalleProducto(id);
                  },
                )),
          );
        } catch (err) {
          toast("Error al consultar producto: " + err.message, true);
        }
      }
    
      async function editarModeloEnsamblaje(idProducto, modelo = null) {
        let items;
        try {
          items = (await HRG_API.ensamblaje.listar("", true)).filter(
            (i) => i.activo !== false,
          );
        } catch (err) {
          toast(
            "No se pudo cargar el inventario de ensamblaje: " + err.message,
            true,
          );
          return;
        }
        const fila = (c) => {
          const seleccionado = items.find(
            (i) => Number(i.id) === Number(c?.idInventario),
          );
          const etiqueta = seleccionado
            ? `${seleccionado.codigo} \u00b7 ${seleccionado.nombre}`
            : "";
          return `<tr class="modelo-ens-row"><td><div class="modelo-ens-picker"><input class="modelo-ens-search" type="search" autocomplete="off" placeholder="Buscar por c\u00f3digo o nombre..." value="${esc(etiqueta)}" aria-label="Buscar art\u00edculo de ensamblaje" required><input class="modelo-ens-item" type="hidden" value="${esc(seleccionado?.id || "")}"><div class="modelo-ens-results pedido-product-results" hidden></div></div></td><td><input class="modelo-ens-cantidad" type="number" min="0.0001" step="0.0001" value="${esc(c?.cantidadPorUnidad ?? 1)}" required></td><td><input class="modelo-ens-obs" maxlength="250" value="${esc(c?.observacion || "")}"></td><td><button type="button" class="icon-action danger-text modelo-ens-quitar">Quitar</button></td></tr>`;
        };
        const html =
          '<div class="form-grid"><div class="field"><label for="modelo-codigo">C\u00f3digo del modelo *</label><input id="modelo-codigo" name="codigo" maxlength="60" value="' +
          esc(modelo?.codigo || "") +
          '" placeholder="Ej. WIN-4-5HP" required></div><div class="field"><label for="modelo-nombre">Nombre *</label><input id="modelo-nombre" name="nombre" maxlength="160" value="' +
          esc(modelo?.nombre || "") +
          '" placeholder="Winche con motor y reductor" required></div><div class="field field-full"><label for="modelo-descripcion">Descripci\u00f3n</label><input id="modelo-descripcion" name="descripcion" maxlength="500" value="' +
          esc(modelo?.descripcion || "") +
          '"></div></div><div style="display:flex;justify-content:space-between;align-items:center;margin:16px 0 8px"><strong>Componentes que forman el modelo</strong><button type="button" class="btn btn-secondary" id="modelo-ens-agregar">+ Agregar componente</button></div><div class="table-wrap"><table class="data"><thead><tr><th>Art\u00edculo de ensamblaje</th><th>Cantidad por unidad</th><th>Observaci\u00f3n</th><th></th></tr></thead><tbody id="modelo-ens-body">' +
          (modelo?.componentes?.length
            ? modelo.componentes.map(fila)
            : [fila()]
          ).join("") +
          "</tbody></table></div>";
        openFormModal(
          modelo ? "Editar modelo de ensamblaje" : "Crear modelo de ensamblaje",
          html,
          async (fd) => {
            const componentes = [
              ...document.querySelectorAll("#modalOverlay .modelo-ens-row"),
            ].map((tr) => ({
              idInventario: Number(tr.querySelector(".modelo-ens-item").value),
              cantidadPorUnidad: Number(
                tr.querySelector(".modelo-ens-cantidad").value,
              ),
              observacion: tr.querySelector(".modelo-ens-obs").value.trim() || null,
            }));
            if (
              componentes.some(
                (c) =>
                  !c.idInventario ||
                  !Number.isFinite(c.cantidadPorUnidad) ||
                  c.cantidadPorUnidad <= 0,
              )
            )
              throw new Error("Completa cada componente y su cantidad por unidad.");
            if (
              new Set(componentes.map((c) => c.idInventario)).size !==
              componentes.length
            )
              throw new Error("No repitas artículos dentro de un mismo modelo.");
            const data = {
              codigo: fd.get("codigo")?.trim(),
              nombre: fd.get("nombre")?.trim(),
              descripcion: fd.get("descripcion")?.trim() || null,
              componentes,
            };
            if (modelo)
              await HRG_API.ensamblaje.actualizarModelo(
                idProducto,
                modelo.id,
                data,
              );
            else await HRG_API.ensamblaje.crearModelo(idProducto, data);
            toast(modelo ? "Modelo actualizado." : "Modelo creado.");
            await verDetalleProducto(idProducto);
          },
        );
        document
          .querySelector("#modalOverlay .modal-box")
          ?.classList.add("modal-assembly-model");
        const modal = document.getElementById("modalBody");
        const body = modal.querySelector("#modelo-ens-body");
        const enlazarFilas = () => {
          modal.querySelectorAll(".modelo-ens-row").forEach((row) => {
            const input = row.querySelector(".modelo-ens-search");
            const selected = row.querySelector(".modelo-ens-item");
            const results = row.querySelector(".modelo-ens-results");
            const mostrarResultados = (consulta = input.value) => {
              const termino = consulta.trim().toLocaleLowerCase("es-PE");
              const encontrados = items
                .filter((i) =>
                  `${i.codigo || ""} ${i.nombre || ""} ${i.tipoComponente || ""}`
                    .toLocaleLowerCase("es-PE")
                    .includes(termino),
                )
                .slice(0, 12);
              results.innerHTML = encontrados.length
                ? encontrados
                    .map(
                      (i) =>
                        `<button type="button" class="pedido-product-option" data-item-id="${i.id}"><strong>${esc(i.codigo)}</strong><span>${esc(i.nombre)} \u00b7 ${esc(i.tipoComponente || "Componente")}</span></button>`,
                    )
                    .join("")
                : '<div class="pedido-product-empty">No se encontraron art\u00edculos.</div>';
              results.hidden = false;
              const rect = input.getBoundingClientRect();
              const anchoDisponible = Math.max(
                220,
                window.innerWidth - rect.left - 16,
              );
              results.style.position = "fixed";
              results.style.left = `${Math.max(8, rect.left)}px`;
              results.style.top = `${Math.min(rect.bottom + 5, window.innerHeight - 180)}px`;
              results.style.width = `${Math.min(Math.max(rect.width, 420), anchoDisponible)}px`;
              results.style.maxHeight = `${Math.min(360, Math.max(160, window.innerHeight - rect.bottom - 24))}px`;
              results
                .querySelectorAll(".pedido-product-option")
                .forEach((option) => {
                  option.onmousedown = (event) => event.preventDefault();
                  option.onclick = () => {
                    const item = items.find(
                      (i) => String(i.id) === option.dataset.itemId,
                    );
                    if (!item) return;
                    selected.value = item.id;
                    input.value = `${item.codigo} \u00b7 ${item.nombre}`;
                    results.hidden = true;
                  };
                });
            };
            input.onfocus = () => {
              if (selected.value) input.select();
              mostrarResultados(selected.value ? "" : undefined);
            };
            input.oninput = () => {
              selected.value = "";
              mostrarResultados();
            };
            input.onkeydown = (event) => {
              if (event.key === "Escape") results.hidden = true;
            };
            input.onblur = () =>
              setTimeout(() => {
                results.hidden = true;
              }, 150);
          });
          modal.querySelectorAll(".modelo-ens-quitar").forEach(
            (button) =>
              (button.onclick = () => {
                if (body.querySelectorAll(".modelo-ens-row").length > 1)
                  button.closest("tr").remove();
                else
                  button
                    .closest("tr")
                    .replaceWith(
                      Object.assign(document.createElement("tbody"), {
                        innerHTML: fila(),
                      }).firstElementChild,
                    );
                enlazarFilas();
              }),
          );
        };
        modal.querySelector("#modelo-ens-agregar").onclick = () => {
          body.insertAdjacentHTML("beforeend", fila());
          enlazarFilas();
        };
        enlazarFilas();
      }
    
      async function abrirModalProducto(id = null) {
        let prod = null;
        let detalle = null;
        let invItems = [];
        let modelosProducto = [];
        try {
          if (id) {
            detalle = await HRG_API.productos.obtener(id);
            prod = detalle.producto || detalle;
            modelosProducto = await HRG_API.ensamblaje.modelosPorProducto(id);
          }
          invItems = await HRG_API.inventario.todos();
        } catch (err) {
          toast("Error al preparar formulario: " + err.message, true);
          return;
        }
    
        const componentes = detalle?.componentes || [];
        const bomCost = window.HRGBomCost;
        const precioInventarioTexto = (item) =>
          String(
            item?.precioUnitarioExacto ??
              item?.precioUnitarioInventario ??
              item?.precioUnitario ??
              "0",
          );
        const subtotalEscalado = (cantidad, costo) =>
          bomCost.subtotal(cantidad, costo);
        const costoComponente = (componente) => {
          const inventarioItem = invItems.find(
            (item) => Number(item.id) === Number(componente.idInventario),
          );
          return precioInventarioTexto(inventarioItem ?? componente);
        };
        const filaMaterial = (c = {}) => {
          const cantidad = c.cantidadUsada ?? "";
          const seleccionado = invItems.find(
            (i) => Number(i.id) === Number(c.idInventario),
          );
          const costoUnidad = precioInventarioTexto(
            seleccionado ?? {
              precioUnitarioInventario:
                c.precioUnitarioInventario ??
                c.costUnidad ??
                c.costoUnitario ??
                "0",
            },
          );
          const etiquetaMaterial = seleccionado
            ? `${seleccionado.codigo} — ${seleccionado.nombre}`
            : [c.codigoInventario, c.inventario].filter(Boolean).join(" — ");
          const modeloFila = c.idModelo ?? modelosProducto[0]?.id ?? "";
          return `<tr class="producto-material-row" data-modelo="${esc(modeloFila)}" data-original="${encodeURIComponent(JSON.stringify(c))}">
            <td><select class="bom-area" required><option value="" ${c.area ? "" : "selected"}>Seleccionar área...</option>${["HABILITACION","MECANIZADO","SOLDADURA","PINTURA","ENSAMBLAJE"].map((a) => `<option value="${a}" ${a === String(c.area || "") ? "selected" : ""}>${a}</option>`).join("")}</select></td>
            <td><div class="bom-material-cell">
              <input type="hidden" class="bom-material" value="${esc(c.idInventario || "")}" />
              <div class="bom-material-selected${seleccionado ? " is-selected" : ""}">${etiquetaMaterial ? `<strong>${esc(seleccionado?.codigo || c.codigoInventario || "")}</strong><span>${esc(seleccionado?.nombre || c.inventario || "")}</span>` : '<span class="cell-sub">Selecciona un material</span>'}</div>
              <button type="button" class="btn bom-material-open">${seleccionado ? "Cambiar material" : "Elegir material"}</button>
            </div></td>
            <td><input class="bom-cantidad" type="number" min="0.0001" step="0.0001" value="${esc(cantidad)}" required></td>
            <td><input class="bom-dimension" type="text" maxlength="100" value="${esc(c.dimension || "")}"></td>
            <td><input class="bom-m2" type="text" maxlength="50" value="${esc(c.m2 || "")}" aria-label="m2"></td>
            <td><input class="bom-mt-lineal" type="text" maxlength="50" value="${esc(c.mtLineal || "")}" aria-label="MtLineal"></td>
            <td><input class="bom-m2-plancha" type="text" maxlength="50" value="${esc(c.m2Plancha || "")}" aria-label="M2Plancha"></td>
            <td><input class="bom-undxmat" type="number" min="0" step="0.0001" value="${esc(c.undxMat ?? "")}" aria-label="UNDXMAT"></td>
            <td><div class="bom-costo-wrapper"><span>S/</span><input class="bom-costo" type="text" value="${esc(costoUnidad)}" readonly aria-readonly="true" tabindex="-1" title="Precio unitario tomado del inventario" /></div></td>
            <td class="num bom-subtotal">${bomCost.money(c.costoCalculado != null ? bomCost.toScaledInteger(c.costoCalculado, 4) : subtotalEscalado(c.cantidadUsada || "0", costoUnidad))}</td>
            <td><button type="button" class="btn-quitar-material">Quitar</button></td>
          </tr>`;
        };
    
        const html = `
          <div class="form-grid">
            <div class="field">
              <label for="f-sku">Código SKU *</label>
              <input type="text" id="f-sku" name="sku" value="${esc(prod?.sku || "")}" required />
            </div>
            <div class="field">
              <label for="f-nombre">Nombre del Producto *</label>
              <input type="text" id="f-nombre" name="nombre" value="${esc(prod?.nombre || "")}" required />
            </div>
            <div class="field">
              <label for="f-rubro">Rubro *</label>
              <input type="text" id="f-rubro" name="rubro" value="${esc(prod?.rubro || "")}" required />
            </div>
            <div class="field">
              <label for="f-tipo">Tipo *</label>
              <input type="text" id="f-tipo" name="tipo" value="${esc(prod?.tipo || "FABRICADO")}" required />
            </div>
            <div class="field">
              <label for="f-bom">Código BOM</label>
              <input type="text" id="f-bom" name="codigoBom" value="${esc(prod?.codigoBom || "")}" />
            </div>
            <div class="field">
              <label for="f-plano">Código Plano</label>
              <input type="text" id="f-plano" name="codigoPlano" value="${esc(prod?.codigoPlano || "")}" />
            </div>
            <div class="field field-full">
              <label for="f-obs">Observaciones</label>
              <textarea id="f-obs" name="observaciones" rows="2">${esc(prod?.observaciones || "")}</textarea>
            </div>
          </div>
          <div class="product-bom-editor-heading">
            <div><h4>Lista de materiales por modelo</h4><p>Selecciona un modelo para ver o editar su BOM.</p></div>
            <label for="productoBomModelo">Modelo<select id="productoBomModelo" ${modelosProducto.length ? "" : "disabled"}>${modelosProducto.map((m, index) => `<option value="${m.id}" ${index === 0 ? "selected" : ""}>${esc(m.codigo)} · ${esc(m.nombre)}</option>`).join("")}</select></label>
            <button type="button" class="btn" id="btnAgregarMaterialProducto">Agregar material</button>
          </div>
          <p class="cell-sub">El costo unitario se lee del inventario y se calcula por modelo con la cantidad de cada fila de producto_detalle.</p>
          <div class="table-wrap product-bom-editor-wrap"><table class="data product-bom-editor"><thead><tr><th>Área</th><th>Material</th><th>Cantidad usada</th><th>Dimensión</th><th>m2</th><th>MtLineal</th><th>M2Plancha</th><th>UNDXMAT</th><th>Cost_Unidad (inventario)</th><th>Costo calculado</th><th></th></tr></thead>
            <tbody id="productoMaterialesBody">${componentes.map(filaMaterial).join("")}</tbody></table></div>
          <div id="totalMaterialesProducto" style="margin-top:12px;font-size:14px;"></div>
        `;
    
        openFormModal(
          id
            ? "Editar Producto"
            : "Nuevo Producto Fabricado",
          html,
          async (fd) => {
            const filas = [
              ...document.querySelectorAll(
                "#modalOverlay #productoMaterialesBody .producto-material-row",
              ),
            ];
            const materiales = filas.map((fila) => {
              const original = JSON.parse(
                decodeURIComponent(fila.dataset.original || "%7B%7D"),
              );
              const idInventario = Number(
                fila.querySelector(".bom-material").value,
              );
              if (!idInventario)
                throw new Error("Busca y selecciona un material en cada fila.");
              const cantidadUsada =
                fila.querySelector(".bom-cantidad").value || "0";
              return {
                idModelo: Number(fila.dataset.modelo) || null,
                area: fila.querySelector(".bom-area").value,
                idInventario,
                cantidadUsada,
                dimension:
                  fila.querySelector(".bom-dimension").value.trim() || null,
                m2: fila.querySelector(".bom-m2").value.trim() || null,
                mtLineal: fila.querySelector(".bom-mt-lineal").value.trim() || null,
                m2Plancha:
                  fila.querySelector(".bom-m2-plancha").value.trim() || null,
                undxMat: fila.querySelector(".bom-undxmat").value || "0",
              };
            });
            const payload = {
              sku: fd.get("sku")?.trim(),
              nombre: fd.get("nombre")?.trim(),
              rubro: fd.get("rubro")?.trim(),
              tipo: fd.get("tipo")?.trim(),
              idInventario: prod?.idInventario ?? null,
              codigoBom: fd.get("codigoBom")?.trim() || null,
              codigoPlano: fd.get("codigoPlano")?.trim() || null,
              observaciones: fd.get("observaciones")?.trim() || null,
              componentes: materiales,
            };
    
            if (id) {
              await HRG_API.productos.actualizar(id, payload);
              toast("Producto actualizado correctamente en el servidor");
            } else {
              await HRG_API.productos.crear(payload);
              toast("Producto creado exitosamente");
            }
            renderActiveView();
          },
        );
    
        // Los controles del BOM pertenecen al editor de producto, no al formulario
        // de entrega de consumibles. Mantenerlos ligados al modal actual evita
        // referencias nulas al abrir otros formularios.
        const modalBox = document.querySelector("#modalOverlay .modal-box");
        modalBox?.classList.add("modal-product-editor");
        const body = document.querySelector(
          "#modalOverlay #productoMaterialesBody",
        );
        const addButton = document.querySelector(
          "#modalOverlay #btnAgregarMaterialProducto",
        );
        const total = document.querySelector(
          "#modalOverlay #totalMaterialesProducto",
        );
        if (!body || !addButton || !total) {
          closeFormModal();
          toast("No se pudo preparar la tabla de materiales del producto.", true);
          return;
        }
        const recalcular = () => {
          const totales = new Map();
          body.querySelectorAll(".producto-material-row").forEach((fila) => {
            const subtotal = subtotalEscalado(
              fila.querySelector(".bom-cantidad")?.value || "0",
              fila.querySelector(".bom-costo")?.value || "0",
            );
            fila.querySelector(".bom-subtotal").textContent = bomCost.money(subtotal);
            const idModelo = fila.dataset.modelo || "base";
            const nombreModelo = modelosProducto.find((m) => String(m.id) === String(idModelo))?.codigo || "Modelo base";
            const actual = totales.get(idModelo) || { nombre: nombreModelo, costo: 0n };
            actual.costo += subtotal;
            totales.set(idModelo, actual);
          });
          total.innerHTML = `<strong>Costo calculado por modelo</strong><div class="stage-summary">${[...totales.values()].map((x) => `<span>${esc(x.nombre)} <b>${bomCost.money(x.costo)}</b></span>`).join("") || "Sin componentes BOM"}</div>`;
        };    body.addEventListener("input", (event) => {
          if (event.target.matches(".bom-cantidad")) recalcular();
        });
        body.addEventListener("click", (event) => {
          const abrirSelector = event.target.closest(".bom-material-open");
          if (abrirSelector) {
            const fila = abrirSelector.closest(".producto-material-row");
            HRGMaterialPicker.open({
              items: invItems,
              selectedId: fila.querySelector(".bom-material").value,
              onSelect: (item) => {
                fila.querySelector(".bom-material").value = item.id;
                fila.querySelector(".bom-material-selected").innerHTML =
                  `<strong>${esc(item.codigo || "")}</strong><span>${esc(item.nombre || "")}</span>`;
                fila
                  .querySelector(".bom-material-selected")
                  .classList.add("is-selected");
                fila.querySelector(".bom-material-open").textContent =
                  "Cambiar material";
                fila.querySelector(".bom-costo").value =
                  precioInventarioTexto(item);
                recalcular();
              },
            });
            return;
          }
          if (event.target.closest(".btn-quitar-material")) {
            event.target.closest(".producto-material-row").remove();
            recalcular();
          }
        });
        const selectorModeloBom = document.querySelector("#modalOverlay #productoBomModelo");
        const filtrarFilasModelo = () => {
          const idModelo = selectorModeloBom?.value || "";
          body.querySelectorAll(".producto-material-row").forEach((fila) => {
            const oculta = Boolean(id && idModelo && fila.dataset.modelo !== idModelo);
            fila.hidden = oculta;
            fila.querySelectorAll("input,select,textarea,button").forEach((control) => {
              control.disabled = oculta;
            });
          });
        };
        selectorModeloBom?.addEventListener("change", filtrarFilasModelo);
        addButton.onclick = () => {
          const idModelo = selectorModeloBom?.value || null;
          body.insertAdjacentHTML("beforeend", filaMaterial({ idModelo }));
          const nuevaFila = body.lastElementChild;
          if (id && idModelo) nuevaFila.dataset.modelo = idModelo;
          filtrarFilasModelo();
          recalcular();
          nuevaFila?.querySelector(".bom-material-open")?.click();
        };
        filtrarFilasModelo();
        recalcular();
      }
    
      async function editarTiemposProducto(id, sku, nombre) {
        try {
          let tiempos = {};
          try {
            tiempos = await HRG_API.productos.tiempos(id);
          } catch (err) {
            if (err.status !== 404) throw err;
          }
    
          const html = `
            <p style="margin-top:0; font-size:13.5px; color:var(--text-muted);">
              Establece la duración estándar requerida en horas-hombre por cada unidad fabricada.
            </p>
            <div class="form-grid">
              ${ETAPAS.map(
                (e) => `
                <div class="field">
                  <label for="t-${e.col}">${esc(e.label)} (horas/unidad) *</label>
                  <input type="number" step="0.0001" min="0" id="t-${e.col}" name="${e.col}" value="${tiempos[e.dto] ?? 0}" required />
                </div>
              `,
              ).join("")}
            </div>
          `;
    
          openFormModal(
            `Tiempos Estándar · ${sku} (${nombre})`,
            html,
            async (fd) => {
              const payload = {
                teh: Number(fd.get("teh") || 0),
                tem: Number(fd.get("tem") || 0),
                tes: Number(fd.get("tes") || 0),
                tep: Number(fd.get("tep") || 0),
                tee: Number(fd.get("tee") || 0),
                ted: Number(fd.get("ted") || 0),
              };
              await HRG_API.productos.guardarTiempos(id, payload);
              toast("Tiempos estándar actualizados con éxito");
              renderActiveView();
            },
          );
        } catch (err) {
          toast("Error al cargar tiempos: " + err.message, true);
        }
      }
    
      function desactivarProducto(id, nombre) {
        showConfirm(
          "Eliminar producto y relacionados",
          `Se eliminará permanentemente "${nombre}" y sus líneas de pedido, órdenes de producción e historial dependiente. Los pedidos que tengan otras líneas se conservarán. Esta acción no se puede deshacer. ¿Continuar?`,
          async () => {
            try {
              await HRG_API.productos.desactivar(id);
              toast("Producto y registros relacionados eliminados");
              renderActiveView();
            } catch (err) {
              toast("Error al desactivar: " + err.message, true);
            }
          },
        );
      }
    
      // =========================================================
      // VISTA 3: ALMACÉN E INVENTARIO GENERAL
      // =========================================================

    return {
      render: renderProductos,
      verDetalle: verDetalleProducto,
      editarModelo: editarModeloEnsamblaje,
      abrirModal: abrirModalProducto,
      editarTiempos: editarTiemposProducto,
      desactivar: desactivarProducto
    };
  }

  window.HRG_PRODUCTS_SCREEN = { create: createScreen };
})();
