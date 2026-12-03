/** Feature screen module: inventory screen controller. */
(() => {
  'use strict';

  function createScreen(context) {
    const { HRG_API, esc, money, num, dateTimeFmt, toast, statusBadge, showLoading, showError, showConfirm, openFormModal, openDetailDrawer, renderActiveView } = context;
    const inventoryState = { page: 0, size: 20, search: "", type: "TODOS", family: "", category: "", subcategory: "", facets: { familias: [], categorias: [], subcategorias: [] }, allItems: null, data: null, loading: false };

    async function renderAlmacen(container) {
        inventoryState.loading = true;
        showLoading(container, "Consultando existencias de inventario en almacén…");
    
        const cargar = async () => {
          try {
            if (!Array.isArray(inventoryState.allItems)) {
              inventoryState.allItems = await HRG_API.inventario.todos();
            }
            const resultado = HRGInventarioModel.consultar(
              inventoryState.allItems,
              {
                buscar: inventoryState.search,
                tipo: inventoryState.type,
                familia: inventoryState.family,
                categoria: inventoryState.category,
                subcategoria: inventoryState.subcategory,
              },
              inventoryState.page,
              inventoryState.size,
            );
            inventoryState.facets = resultado.facets;
            inventoryState.data = resultado.data;
            inventoryState.page = resultado.data.pagina;
            inventoryState.loading = false;
            dibujarTabla();
          } catch (err) {
            showError(container, err.message, cargar);
          }
        };
    
        const dibujarTabla = () => {
          const data = inventoryState.data || {
            elementos: [],
            pagina: 0,
            totalPaginas: 1,
            totalElementos: 0,
          };
          const items = data.elementos || [];
          const options = (values, selected, allLabel) =>
            `<option value="">${allLabel}</option>${(values || [])
              .map(
                (value) =>
                  `<option value="${esc(value)}" ${value === selected ? "selected" : ""}>${esc(value)}</option>`,
              )
              .join("")}`;
    
          container.innerHTML = `
            <div class="view-head">
              <div class="heading">
                <div class="view-icon">
                  <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M21 16V8a2 2 0 0 0-1-1.73l-7-4a2 2 0 0 0-2 0l-7 4A2 2 0 0 0 3 8v8a2 2 0 0 0 1 1.73l7 4a2 2 0 0 0 2 0l7-4A2 2 0 0 0 21 16z"></path><polyline points="3.27 6.96 12 12.01 20.73 6.96"></polyline><line x1="12" y1="22.08" x2="12" y2="12"></line></svg>
                </div>
                <div>
                  <h2>Almacén e Inventario General</h2>
                  <p>Control oficial de existencias, clasificación por familia y kardex transaccional.</p>
                </div>
              </div>
              <button class="btn btn-primary" style="width: auto;" id="btnNuevoArticuloAlmacen">+ Nuevo artículo</button>
            </div>
    
            <div class="toolbar" style="margin-bottom: 16px;">
              <button class="filter-chip ${inventoryState.type === "TODOS" ? "active" : ""}" data-type="TODOS">Todos</button>
              <button class="filter-chip ${inventoryState.type === "MATERIA_PRIMA" ? "active" : ""}" data-type="MATERIA_PRIMA">Materia Prima</button>
              <button class="filter-chip ${inventoryState.type === "PINTURA" ? "active" : ""}" data-type="PINTURA">Pintura</button>
              <button class="filter-chip ${inventoryState.type === "ENSAMBLAJE" ? "active" : ""}" data-type="ENSAMBLAJE">Ensamblaje</button>
              <select class="select-plain inventory-filter" id="invFamilyFilter" aria-label="Filtrar por familia">${options(inventoryState.facets.familias, inventoryState.family, "Todas las familias")}</select>
              <select class="select-plain inventory-filter" id="invCategoryFilter" aria-label="Filtrar por categoría">${options(inventoryState.facets.categorias, inventoryState.category, "Todas las categorías")}</select>
              <select class="select-plain inventory-filter" id="invSubcategoryFilter" aria-label="Filtrar por subcategoría">${options(inventoryState.facets.subcategorias, inventoryState.subcategory, "Todas las subcategorías")}</select>
              <button class="filter-chip ${inventoryState.type === "ALMACEN" ? "active" : ""}" data-type="ALMACEN">Almacén General</button>
              <span style="flex:1;"></span>
              <input type="search" id="inputBuscarInv" placeholder="Buscar por código, nombre o categoría…" value="${esc(inventoryState.search)}" style="padding: 7px 12px; font-size: 13px; min-width: 280px;" />
            </div>
    
            <section class="panel">
              <div class="panel-head">
                <h3>Existencias en almacén (${num(data.totalElementos, 0)} artículos totales)</h3>
              </div>
              <div class="table-wrap">
                <table class="data">
                  <thead>
                    <tr>
                      <th>Código</th>
                      <th>Artículo</th>
                      <th>Tipo</th>
                      <th>Familia / Categoria / Subcategoria</th>
                      <th style="text-align: right;">Stock Actual</th>
                      <th style="text-align: right;">Mínimo</th>
                      <th>Estado Stock</th>
                      <th style="text-align: right;">Costo Unitario</th>
                      <th style="text-align: right;">Acciones</th>
                    </tr>
                  </thead>
                  <tbody>
                    ${
                      items
                        .map((i) => {
                          const stock = Number(i.stockActual || 0);
                          const minimo = Number(i.stockMinimo || 0);
                          const sinStock = stock <= 0;
                          const bajo = !sinStock && minimo > 0 && stock <= minimo;
                          return `
                        <tr>
                          <td><strong>${esc(i.codigo)}</strong></td>
                          <td>
                            <button class="text-action btn-kardex-art" data-id="${i.id}" data-codigo="${esc(i.codigo)}" data-nombre="${esc(i.nombre)}" data-unidad="${esc(i.unidad)}" style="text-align:left; font-weight:600;">
                              ${esc(i.nombre)}
                            </button>
                          </td>
                          <td><span class="cell-sub">${esc(i.tipo)}</span></td>
                          <td>${esc(i.familia || "—")}<small class="cell-sub">${esc(i.categoria || "—")}</small><small class="cell-sub">${esc(i.subcategoria || "—")}</small></td>
                          <td class="num" style="text-align: right;"><strong>${num(i.stockActual)}</strong> ${esc(i.unidad)}</td>
                          <td class="num" style="text-align: right;">${num(i.stockMinimo)} ${esc(i.unidad)}</td>
                          <td>${sinStock ? '<span class="badge danger">Sin stock</span>' : bajo ? '<span class="badge warn">Stock bajo</span>' : '<span class="badge ok">Normal</span>'}</td>
                          <td class="num" style="text-align: right;">${money(i.precioUnitario)}</td>
                          <td class="row-actions" style="text-align: right;">
                            <button class="icon-action btn-mov-art" data-id="${i.id}" data-nombre="${esc(i.nombre)}" data-unidad="${esc(i.unidad)}" data-stock="${i.stockActual}" title="Ajuste manual de stock">Movimiento</button>
                            <button class="icon-action btn-entrega-consumible" data-id="${i.id}" data-nombre="${esc(i.nombre)}" data-unidad="${esc(i.unidad)}" data-stock="${i.stockActual}" title="Registrar entrega a trabajador">Entrega EPP / consumible</button>
                            <button class="icon-action btn-kardex-art" data-id="${i.id}" data-codigo="${esc(i.codigo)}" data-nombre="${esc(i.nombre)}" data-unidad="${esc(i.unidad)}" title="Historial kardex">Kardex</button>
                            <button class="icon-action btn-edit-art" data-id="${i.id}" title="Editar ficha del artículo">Editar</button>
                            <button class="icon-action danger-text btn-del-art" data-id="${i.id}" data-nombre="${esc(i.nombre)}" title="Eliminar artículo">Eliminar</button>
                          </td>
                        </tr>
                      `;
                        })
                        .join("") ||
                      `<tr><td colspan="9"><div class="empty-state">No se encontraron artículos con los criterios seleccionados.</div></td></tr>`
                    }
                  </tbody>
                </table>
              </div>
    
              <div class="pagination-bar">
                <div>Mostrando página <strong>${data.pagina + 1}</strong> de <strong>${Math.max(1, data.totalPaginas)}</strong> (${data.totalElementos} artículos)</div>
                <div class="pagination-controls">
                  <label for="invPageSize">Filas por página:</label>
                  <select id="invPageSize" class="page-size-select">
                    <option value="10" ${inventoryState.size === 10 ? "selected" : ""}>10</option>
                    <option value="20" ${inventoryState.size === 20 ? "selected" : ""}>20</option>
                    <option value="50" ${inventoryState.size === 50 ? "selected" : ""}>50</option>
                  </select>
                  <button class="page-btn" id="btnInvPrev" ${data.pagina === 0 ? "disabled" : ""}>Anterior</button>
                  <span class="page-info">${data.pagina + 1} / ${Math.max(1, data.totalPaginas)}</span>
                  <button class="page-btn" id="btnInvNext" ${data.pagina >= data.totalPaginas - 1 ? "disabled" : ""}>Siguiente</button>
                </div>
              </div>
            </section>
          `;
    
          // Eventos
          container.querySelectorAll(".filter-chip[data-type]").forEach((btn) => {
            btn.onclick = () => {
              inventoryState.type = btn.dataset.type;
              inventoryState.family = "";
              inventoryState.category = "";
              inventoryState.subcategory = "";
              inventoryState.page = 0;
              cargar();
            };
          });
    
          container.querySelector("#invFamilyFilter").onchange = (e) => {
            inventoryState.family = e.target.value;
            inventoryState.category = "";
            inventoryState.subcategory = "";
            inventoryState.page = 0;
            cargar();
          };
          container.querySelector("#invCategoryFilter").onchange = (e) => {
            inventoryState.category = e.target.value;
            inventoryState.subcategory = "";
            inventoryState.page = 0;
            cargar();
          };
          container.querySelector("#invSubcategoryFilter").onchange = (e) => {
            inventoryState.subcategory = e.target.value;
            inventoryState.page = 0;
            cargar();
          };
    
          const searchInput = container.querySelector("#inputBuscarInv");
          let searchTimeout;
          searchInput.oninput = (e) => {
            const valor = e.target.value;
            const cursor = e.target.selectionStart;
            clearTimeout(searchTimeout);
            searchTimeout = setTimeout(async () => {
              inventoryState.search = valor.trim();
              inventoryState.page = 0;
              await cargar();
              const actualizado = container.querySelector("#inputBuscarInv");
              actualizado?.focus();
              actualizado?.setSelectionRange(cursor, cursor);
            }, 80);
          };
    
          container.querySelector("#invPageSize").onchange = (e) => {
            inventoryState.size = Number(e.target.value);
            inventoryState.page = 0;
            cargar();
          };
          container.querySelector("#btnInvPrev").onclick = () => {
            if (inventoryState.page > 0) {
              inventoryState.page--;
              cargar();
            }
          };
          container.querySelector("#btnInvNext").onclick = () => {
            if (
              inventoryState.page <
              (inventoryState.data?.totalPaginas || 1) - 1
            ) {
              inventoryState.page++;
              cargar();
            }
          };
    
          container.querySelector("#btnNuevoArticuloAlmacen").onclick = () =>
            abrirModalArticulo();
          container.querySelectorAll(".btn-edit-art").forEach((b) => {
            b.onclick = () => abrirModalArticulo(b.dataset.id);
          });
          container.querySelectorAll(".btn-mov-art").forEach((b) => {
            b.onclick = () =>
              abrirModalMovimientoArticulo(
                b.dataset.id,
                b.dataset.nombre,
                b.dataset.unidad,
                Number(b.dataset.stock),
              );
          });
          container.querySelectorAll(".btn-entrega-consumible").forEach((b) => {
            b.onclick = () =>
              abrirModalEntregaConsumible(
                b.dataset.id,
                b.dataset.nombre,
                b.dataset.unidad,
                Number(b.dataset.stock),
              );
          });
          container.querySelectorAll(".btn-kardex-art").forEach((b) => {
            b.onclick = () =>
              abrirDrawerKardex(
                b.dataset.id,
                b.dataset.codigo,
                b.dataset.nombre,
                b.dataset.unidad,
              );
          });
          container.querySelectorAll(".btn-del-art").forEach((b) => {
            b.onclick = () => desactivarArticulo(b.dataset.id, b.dataset.nombre);
          });
        };
    
        await cargar();
      }
    
      async function abrirModalArticulo(id = null) {
        let item = null;
        if (id) {
          try {
            item = await HRG_API.inventario.obtener(id);
          } catch (err) {
            toast("Error al obtener artículo: " + err.message, true);
            return;
          }
        }
    
        const tiposInventario = [
          "MATERIA_PRIMA",
          "ALMACEN",
          "PINTURA",
          "ENSAMBLAJE",
        ];
        const tipoPorDefecto = tiposInventario.includes(inventoryState.type)
          ? inventoryState.type
          : "MATERIA_PRIMA";
        const tipoInicial = item?.tipo || tipoPorDefecto;
        const tipoCatalogo = tiposInventario.includes(tipoInicial)
          ? tipoInicial
          : "";
        if (!Array.isArray(inventoryState.allItems)) {
          try {
            inventoryState.allItems = await HRG_API.inventario.todos();
          } catch (err) {
            toast("No se pudo cargar el inventario: " + err.message, true);
            return;
          }
        }
        let catalogosIniciales;
        try {
          catalogosIniciales = HRGInventarioModel.catalogos(
            inventoryState.allItems,
            tipoCatalogo,
            item?.familia || "",
            item?.categoria || "",
          );
        } catch (err) {
          toast(
            "No se pudieron cargar las familias y categorías: " + err.message,
            true,
          );
          return;
        }
    
        const sentinels = {
          familia: "__CREAR_FAMILIA__",
          categoria: "__CREAR_CATEGORIA__",
          subcategoria: "__CREAR_SUBCATEGORIA__",
        };
        const crearOpciones = (
          values,
          selected,
          placeholder,
          sentinel,
          createLabel,
          optional = false,
        ) => {
          const options = [
            `<option value="" ${selected ? "" : "selected"} ${optional ? "" : "disabled"}>${placeholder}</option>`,
          ];
          const uniqueValues = [
            ...new Set([...(values || []), ...(selected ? [selected] : [])]),
          ];
          uniqueValues.forEach((value) =>
            options.push(
              `<option value="${esc(value)}" ${value === selected ? "selected" : ""}>${esc(value)}</option>`,
            ),
          );
          options.push(`<option value="${sentinel}">${createLabel}</option>`);
          return options.join("");
        };
        const tipoInicialSeguro = tiposInventario.includes(tipoInicial)
          ? tipoInicial
          : "";
    
        const html = `
          <div class="form-grid">
            <div class="field">
              <label for="inv-codigo">Código de Artículo *</label>
              <input type="text" id="inv-codigo" name="codigo" value="${esc(item?.codigo || "")}" required />
            </div>
            <div class="field">
              <label for="inv-nombre">Nombre / Descripción *</label>
              <input type="text" id="inv-nombre" name="nombre" value="${esc(item?.nombre || "")}" required />
            </div>
            <div class="field">
              <label for="inv-tipo">Tipo de Inventario *</label>
              <select id="inv-tipo" name="tipo" required>
                <option value="" disabled ${tipoInicialSeguro ? "" : "selected"}>Selecciona el tipo</option>
                <option value="MATERIA_PRIMA" ${tipoInicialSeguro === "MATERIA_PRIMA" ? "selected" : ""}>Materia Prima</option>
                <option value="ALMACEN" ${tipoInicialSeguro === "ALMACEN" ? "selected" : ""}>Almacén General</option>
                <option value="PINTURA" ${tipoInicialSeguro === "PINTURA" ? "selected" : ""}>Pintura</option>
                <option value="ENSAMBLAJE" ${tipoInicialSeguro === "ENSAMBLAJE" ? "selected" : ""}>Ensamblaje</option>
              </select>
            </div>
            <div class="field">
              <label for="inv-familia">Familia *</label>
              <select id="inv-familia" name="familia" required>
                ${crearOpciones(catalogosIniciales.familias, item?.familia || "", "Selecciona una familia", sentinels.familia, "+ Crear nueva familia")}
              </select>
              <div class="taxonomy-add-row" id="invFamilyAddRow" hidden>
                <input id="invFamilyNewValue" type="text" maxlength="100" placeholder="Nombre de la nueva familia" aria-label="Nueva familia" />
                <button class="btn-secondary" type="button" id="invFamilyAdd">Agregar</button>
                <button class="btn-secondary" type="button" id="invFamilyCancel">Cancelar</button>
              </div>
            </div>
            <div class="field">
              <label for="inv-categoria">Categoría *</label>
              <select id="inv-categoria" name="categoria" required>
                ${crearOpciones(catalogosIniciales.categorias, item?.categoria || "", "Selecciona una categoría", sentinels.categoria, "+ Crear nueva categoría")}
              </select>
              <div class="taxonomy-add-row" id="invCategoryAddRow" hidden>
                <input id="invCategoryNewValue" type="text" maxlength="100" placeholder="Nombre de la nueva categoría" aria-label="Nueva categoría" />
                <button class="btn-secondary" type="button" id="invCategoryAdd">Agregar</button>
                <button class="btn-secondary" type="button" id="invCategoryCancel">Cancelar</button>
              </div>
            </div>
            <div class="field">
              <label for="inv-subcategoria">Subcategoría</label>
              <select id="inv-subcategoria" name="subcategoria">
                ${crearOpciones(catalogosIniciales.subcategorias, item?.subcategoria || "", "Sin subcategoría", sentinels.subcategoria, "+ Crear nueva subcategoría", true)}
              </select>
              <div class="taxonomy-add-row" id="invSubcategoryAddRow" hidden>
                <input id="invSubcategoryNewValue" type="text" maxlength="100" placeholder="Nombre de la nueva subcategoría" aria-label="Nueva subcategoría" />
                <button class="btn-secondary" type="button" id="invSubcategoryAdd">Agregar</button>
                <button class="btn-secondary" type="button" id="invSubcategoryCancel">Cancelar</button>
              </div>
            </div>
            <div class="field field-full taxonomy-preview">
              <span class="cell-sub">Clasificación seleccionada</span>
              <strong id="invTaxonomyPreview"></strong>
            </div>
            <div class="field">
              <label for="inv-unidad">Unidad de Medida *</label>
              <input type="text" id="inv-unidad" name="unidad" value="${esc(item?.unidad || "UND")}" required />
            </div>
            <div class="field">
              <label for="inv-min">Stock Mínimo de Alerta *</label>
              <input type="number" step="0.01" min="0" id="inv-min" name="stockMinimo" value="${item?.stockMinimo ?? 0}" required />
            </div>
            <div class="field">
              <label for="inv-precio">Costo Unitario de Referencia (S/) *</label>
              <input type="number" step="0.0001" min="0" id="inv-precio" name="precioUnitario" value="${item?.precioUnitario ?? 0}" required />
            </div>
          </div>
          <p class="cell-sub" style="margin-top: 14px;">
            Nota: crear o editar la ficha no altera el stock. Las variaciones de saldo se registran mediante movimientos de kardex.
          </p>
        `;
    
        openFormModal(
          id ? "Editar Ficha de Artículo" : "Nuevo Artículo en Inventario",
          html,
          async (fd) => {
            const payload = {
              codigo: fd.get("codigo")?.trim(),
              nombre: fd.get("nombre")?.trim(),
              tipo: fd.get("tipo")?.trim(),
              familia: fd.get("familia")?.trim(),
              categoria: fd.get("categoria")?.trim(),
              subcategoria: fd.get("subcategoria")?.trim() || null,
              unidad: fd.get("unidad")?.trim() || "UND",
              metrosPorUnidad: 1,
              stockMinimo: Number(fd.get("stockMinimo") || 0),
              precioUnitario: Number(fd.get("precioUnitario") || 0),
            };
    
            if (id) {
              await HRG_API.inventario.actualizar(id, payload);
              toast("Ficha de artículo actualizada");
            } else {
              await HRG_API.inventario.crear(payload);
              toast(
                "Artículo registrado correctamente. Puedes ingresar su saldo mediante un movimiento.",
              );
            }
            renderActiveView();
          },
        );
    
        const form = document.getElementById("entityForm");
        const familySelect = form.querySelector("#inv-familia");
        const categorySelect = form.querySelector("#inv-categoria");
        const subcategorySelect = form.querySelector("#inv-subcategoria");
        const typeSelect = form.querySelector("#inv-tipo");
        const taxonomyPreview = form.querySelector("#invTaxonomyPreview");
    
        const repopulate = (
          select,
          values,
          selected,
          placeholder,
          sentinel,
          createLabel,
          optional = false,
        ) => {
          select.innerHTML = crearOpciones(
            values,
            selected,
            placeholder,
            sentinel,
            createLabel,
            optional,
          );
          select.dataset.lastValue = selected || "";
        };
        const updateTaxonomyPreview = () => {
          taxonomyPreview.textContent = [
            familySelect.value || "Sin familia",
            categorySelect.value || "Sin categoría",
            subcategorySelect.value || "Sin subcategoría",
          ].join("  ›  ");
        };
    
        const setupCreateControl = (
          select,
          sentinel,
          rowId,
          inputId,
          addId,
          cancelId,
          label,
        ) => {
          const row = form.querySelector(`#${rowId}`);
          const input = form.querySelector(`#${inputId}`);
          const addButton = form.querySelector(`#${addId}`);
          const cancelButton = form.querySelector(`#${cancelId}`);
          select.dataset.lastValue = select.value;
          select.addEventListener("change", () => {
            if (select.value === sentinel) {
              select.value = select.dataset.lastValue || "";
              row.hidden = false;
              input.focus();
              return;
            }
            select.dataset.lastValue = select.value;
          });
          const addValue = () => {
            const value = input.value.trim();
            if (!value) {
              toast(`Escribe el nombre de la nueva ${label}.`, true);
              input.focus();
              return;
            }
            const existing = [...select.options].find(
              (option) =>
                option.value !== sentinel &&
                option.value.trim().toLocaleLowerCase() ===
                  value.toLocaleLowerCase(),
            );
            if (existing) {
              select.value = existing.value;
              toast(`Ya existe esa ${label}; se seleccionó el valor existente.`);
            } else {
              const option = document.createElement("option");
              option.value = value;
              option.textContent = value;
              select.insertBefore(
                option,
                [...select.options].find((option) => option.value === sentinel),
              );
              select.value = value;
            }
            select.dataset.lastValue = select.value;
            input.value = "";
            row.hidden = true;
            select.dispatchEvent(new Event("change", { bubbles: true }));
          };
          addButton.onclick = addValue;
          input.onkeydown = (event) => {
            if (event.key === "Enter") {
              event.preventDefault();
              addValue();
            }
          };
          cancelButton.onclick = () => {
            input.value = "";
            row.hidden = true;
            select.value = select.dataset.lastValue || "";
          };
        };
    
        setupCreateControl(
          familySelect,
          sentinels.familia,
          "invFamilyAddRow",
          "invFamilyNewValue",
          "invFamilyAdd",
          "invFamilyCancel",
          "familia",
        );
        setupCreateControl(
          categorySelect,
          sentinels.categoria,
          "invCategoryAddRow",
          "invCategoryNewValue",
          "invCategoryAdd",
          "invCategoryCancel",
          "categoría",
        );
        setupCreateControl(
          subcategorySelect,
          sentinels.subcategoria,
          "invSubcategoryAddRow",
          "invSubcategoryNewValue",
          "invSubcategoryAdd",
          "invSubcategoryCancel",
          "subcategoría",
        );
    
        familySelect.addEventListener("change", () => {
          updateTaxonomyPreview();
        });
    
        categorySelect.addEventListener("change", () => {
          updateTaxonomyPreview();
        });
        subcategorySelect.addEventListener("change", updateTaxonomyPreview);
    
        typeSelect.addEventListener("change", () => {
          familySelect.disabled = false;
          repopulate(
            familySelect,
            [],
            "",
            "Selecciona una familia",
            sentinels.familia,
            "+ Crear nueva familia",
          );
          repopulate(
            categorySelect,
            [],
            "",
            "Selecciona una categoría",
            sentinels.categoria,
            "+ Crear nueva categoría",
          );
          repopulate(
            subcategorySelect,
            [],
            "",
            "Sin subcategoría",
            sentinels.subcategoria,
            "+ Crear nueva subcategoría",
            true,
          );
          const facets = HRGInventarioModel.catalogos(
            inventoryState.allItems,
            typeSelect.value,
            "",
            "",
          );
          repopulate(
            familySelect,
            facets.familias,
            "",
            "Selecciona una familia",
            sentinels.familia,
            "+ Crear nueva familia",
          );
          repopulate(
            categorySelect,
            facets.categorias,
            "",
            "Selecciona una categoría",
            sentinels.categoria,
            "+ Crear nueva categoría",
          );
          repopulate(
            subcategorySelect,
            facets.subcategorias,
            "",
            "Sin subcategoría",
            sentinels.subcategoria,
            "+ Crear nueva subcategoría",
            true,
          );
          updateTaxonomyPreview();
        });
    
        updateTaxonomyPreview();
      }
      function abrirModalMovimientoArticulo(id, nombre, unidad, stockActual) {
        const html = `
          <div class="info-card" style="margin-top:0;">
            <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><circle cx="12" cy="12" r="10"></circle><line x1="12" y1="16" x2="12" y2="12"></line><line x1="12" y1="8" x2="12.01" y2="8"></line></svg>
            <div>
              <strong>Artículo: ${esc(nombre)}</strong>
              <div>Stock oficial actual: <strong>${num(stockActual)} ${esc(unidad)}</strong></div>
            </div>
          </div>
    
          <div class="form-grid">
            <div class="field">
              <label for="mov-tipo">Tipo de Movimiento Manual *</label>
              <select id="mov-tipo" name="tipo" required>
                <option value="AJUSTE_ENTRADA">AJUSTE_ENTRADA (Aumentar stock)</option>
                <option value="AJUSTE_SALIDA">AJUSTE_SALIDA (Disminuir stock por merma/ajuste)</option>
                <option value="DEVOLUCION">DEVOLUCION (Reingreso de material)</option>
              </select>
            </div>
            <div class="field">
              <label for="mov-cantidad">Cantidad a aplicar (${esc(unidad)}) *</label>
              <input type="number" step="0.0001" min="0.0001" id="mov-cantidad" name="cantidad" required />
            </div>
            <div class="field field-full">
              <label for="mov-ref">Referencia / N° Documento</label>
              <input type="text" id="mov-ref" name="referencia" placeholder="Ej. Acta de inventario, vale de almacén…" />
            </div>
            <div class="field field-full">
              <label for="mov-obs">Observación y Motivo</label>
              <textarea id="mov-obs" name="observacion" rows="2" placeholder="Detalle la justificación del movimiento…"></textarea>
            </div>
          </div>
        `;
    
        openFormModal(`Registrar Movimiento · ${esc(nombre)}`, html, async (fd) => {
          const tipo = fd.get("tipo");
          const cantidad = Number(fd.get("cantidad"));
          if (tipo === "AJUSTE_SALIDA" && cantidad > stockActual) {
            throw new Error(
              `No hay stock suficiente para realizar una salida de ${num(cantidad)} ${unidad}. Stock disponible: ${num(stockActual)}.`,
            );
          }
    
          const payload = {
            tipo,
            cantidad,
            claveIdempotencia: crypto.randomUUID(),
            referencia: fd.get("referencia")?.trim() || null,
            observacion: fd.get("observacion")?.trim() || null,
          };
    
          await HRG_API.inventario.registrarMovimiento(id, payload);
          toast("Movimiento registrado en kardex y saldo actualizado");
          renderActiveView();
        });
      }
    
      async function abrirModalEntregaConsumible(id, nombre, unidad, stockActual) {
        let trabajadores;
        try {
          trabajadores = await HRG_API.trabajadores.listar("", true);
        } catch (err) {
          toast(
            "No se pudo cargar el padrón de trabajadores: " + err.message,
            true,
          );
          return;
        }
    
        const activos = (trabajadores || []).filter(
          (trabajador) => trabajador.activo !== false,
        );
        if (!activos.length) {
          toast("No hay trabajadores activos para registrar la entrega.", true);
          return;
        }
        const html = `
          <div class="info-card" style="margin-top:0;">
            <div><strong>Artículo: ${esc(nombre)}</strong><div>Disponible: <strong>${num(stockActual)} ${esc(unidad)}</strong></div></div>
          </div>
          <div class="form-grid">
            <div class="field field-full">
              <label for="cons-trabajador">Trabajador que recibe *</label>
              <select id="cons-trabajador" name="idTrabajador" required>
                <option value="" disabled selected>Selecciona un trabajador</option>
                ${activos.map((t) => `<option value="${t.id}">${esc(t.nombres)} ${esc(t.apellidos)} · ${esc(t.codigo)}</option>`).join("")}
              </select>
            </div>
            <div class="field">
              <label for="cons-cantidad">Cantidad entregada (${esc(unidad)}) *</label>
              <input type="number" id="cons-cantidad" name="cantidad" min="0.0001" step="0.0001" max="${Math.max(stockActual, 0)}" required />
            </div>
            <div class="field field-full">
              <label for="cons-descripcion">Descripción / motivo *</label>
              <textarea id="cons-descripcion" name="descripcion" maxlength="500" rows="3" placeholder="Ej. entrega de discos de corte, EPP o consumibles para el turno…" required></textarea>
            </div>
          </div>
          <p class="cell-sub" style="margin-top:12px;">La entrega descuenta existencias y queda en el kardex como salida asociada al trabajador y su descripción.</p>
        `;
    
        openFormModal("Registrar entrega de EPP / consumible", html, async (fd) => {
          const cantidad = Number(fd.get("cantidad"));
          if (cantidad > stockActual)
            throw new Error(
              `Stock insuficiente. Disponible: ${num(stockActual)} ${unidad}.`,
            );
          await HRG_API.inventario.registrarEntregaConsumible(id, {
            idTrabajador: Number(fd.get("idTrabajador")),
            cantidad,
            claveIdempotencia: crypto.randomUUID(),
            descripcion: fd.get("descripcion")?.trim(),
          });
          toast("Entrega registrada y stock descontado.");
          renderActiveView();
        });
      }
    
      async function abrirDrawerKardex(id, codigo, nombre, unidad, page = 0) {
        try {
          const [res, trabajadores] = await Promise.all([
            HRG_API.inventario.movimientos(id, page, 30),
            HRG_API.trabajadores.listar("", true).catch(() => []),
          ]);
          const nombresTrabajadores = new Map(
            (trabajadores || []).map((t) => [
              Number(t.id),
              `${t.nombres} ${t.apellidos}`.trim(),
            ]),
          );
          const rows = (res.elementos || [])
            .map(
              (m) => `
            <tr>
              <td data-label="Fecha y hora">${dateTimeFmt(m.fechaMovimiento)}</td>
              <td data-label="Movimiento">${statusBadge(m.tipo)}</td>
              <td data-label="Cantidad aplicada" class="num"><strong>${num(m.cantidadAplicada)}</strong> ${esc(unidad)}</td>
              <td data-label="Saldo resultante" class="num"><strong>${num(m.stockResultante)}</strong> ${esc(unidad)}</td>
              <td data-label="Referencia">${esc(m.referencia || "—")}</td>
              <td data-label="Entregado a">${esc(m.idTrabajador ? nombresTrabajadores.get(Number(m.idTrabajador)) || `Trabajador #${m.idTrabajador}` : "—")}</td>
              <td data-label="Observaciones"><small class="cell-sub">${esc(m.observacion || "—")}</small></td>
              <td data-label="Historial"><small class="cell-sub">Inmutable</small></td>
            </tr>
          `,
            )
            .join("");
    
          openDetailDrawer(
            `Kardex de Movimientos · ${codigo} (${nombre})`,
            `
            <div class="table-wrap">
              <table class="data">
                <thead>
                  <tr>
                    <th>Fecha y Hora</th>
                    <th>Tipo de Movimiento</th>
                    <th>Cantidad Aplicada</th>
                    <th>Saldo Resultante</th>
                    <th>Referencia</th>
                    <th>Entregado a</th>
                    <th>Observaciones</th>
                    <th>Historial</th>
                  </tr>
                </thead>
                <tbody>
                  ${rows || '<tr><td colspan="8"><div class="empty-state">Este artículo aún no tiene movimientos de kardex registrados.</div></td></tr>'}
                </tbody>
              </table>
            </div>
            ${
              res.totalPaginas > 1
                ? `
              <div class="pagination-bar" style="border:none; padding-left:0; padding-right:0;">
                <div>Página ${res.pagina + 1} de ${res.totalPaginas} (${res.totalElementos} movimientos)</div>
                <div class="pagination-controls">
                  <button class="page-btn" ${res.pagina === 0 ? "disabled" : ""} onclick="HRG_APP.drawerKardex(${id},'${esc(codigo)}','${esc(nombre)}','${esc(unidad)}',${res.pagina - 1})">Anterior</button>
                  <button class="page-btn" ${res.pagina >= res.totalPaginas - 1 ? "disabled" : ""} onclick="HRG_APP.drawerKardex(${id},'${esc(codigo)}','${esc(nombre)}','${esc(unidad)}',${res.pagina + 1})">Siguiente</button>
                </div>
              </div>
            `
                : ""
            }
            `,
          );
        } catch (err) {
          toast("Error al consultar kardex: " + err.message, true);
        }
      }
    
      function desactivarArticulo(id, nombre) {
        showConfirm(
          "Eliminar artículo y relacionados",
          `Se eliminará permanentemente "${nombre}" y sus registros dependientes, incluidos movimientos de inventario, recepciones y referencias de producción. Esta acción no se puede deshacer. ¿Continuar?`,
          async () => {
            try {
              await HRG_API.inventario.desactivar(id);
              toast("Artículo y registros relacionados eliminados");
              renderActiveView();
            } catch (err) {
              toast("Error al desactivar: " + err.message, true);
            }
          },
        );
      }
    
      // =========================================================
      // VISTA: REGISTRO GLOBAL DE INVENTARIO
      // =========================================================

    return {
      render: renderAlmacen,
      invalidateCache: () => { inventoryState.allItems = null; },
      abrirModalArticulo: abrirModalArticulo,
      abrirMovimiento: abrirModalMovimientoArticulo,
      entregarConsumible: abrirModalEntregaConsumible,
      abrirKardex: abrirDrawerKardex,
      desactivar: desactivarArticulo
    };
  }

  window.HRG_INVENTORY_SCREEN = { create: createScreen };
})();
