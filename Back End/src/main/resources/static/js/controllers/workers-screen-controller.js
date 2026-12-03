/** Feature screen module: workers screen controller. */
(() => {
  'use strict';

  function createScreen(context) {
    const { HRG_API, esc, dateFmt, toast, statusBadge, showLoading, showError, showConfirm, openFormModal, renderActiveView } = context;

    async function renderPersonal(container) {
        showLoading(container, "Cargando padrón de trabajadores…");
        try {
          const trabajadores = await HRG_API.trabajadores.listar("", true);
    
          container.innerHTML = `
            <div class="view-head">
              <div class="heading">
                <div class="view-icon">
                  <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M20 21v-2a4 4 0 0 0-4-4H8a4 4 0 0 0-4 4v2"></path><circle cx="12" cy="7" r="4"></circle></svg>
                </div>
                <div>
                  <h2>Ficha de Personal y Trabajadores</h2>
                  <p>Padrón de operarios, jefatura y áreas asignadas. Sin gestión salarial ni EPP.</p>
                </div>
              </div>
              <button class="btn btn-primary" style="width: auto;" id="btnNuevoTrabajador">+ Nuevo trabajador</button>
            </div>
    
            <section class="panel">
              <div class="panel-head">
                <h3>Trabajadores registrados (${trabajadores.length})</h3>
                <input type="search" id="searchTrab" placeholder="Buscar por código, DNI o nombres…" style="padding: 7px 12px; font-size: 13px;" />
              </div>
              <div class="table-wrap">
                <table class="data" id="tableTrab">
                  <thead>
                    <tr>
                      <th>Código</th>
                      <th>DNI</th>
                      <th>Nombres y Apellidos</th>
                      <th>Cargo</th>
                      <th>Área Operativa</th>
                      <th>Contacto</th>
                      <th>Ingreso</th>
                      <th>Estado</th>
                      <th style="text-align: right;">Acciones</th>
                    </tr>
                  </thead>
                  <tbody>
                    ${
                      trabajadores
                        .map(
                          (t) => `
                      <tr data-search="${esc((t.codigo + " " + t.dni + " " + t.nombres + " " + t.apellidos + " " + (t.area || "")).toLowerCase())}">
                        <td><strong>${esc(t.codigo)}</strong></td>
                        <td>${esc(t.dni)}</td>
                        <td><strong>${esc(t.nombres)} ${esc(t.apellidos)}</strong></td>
                        <td>${esc(t.cargo)}</td>
                        <td><span class="badge neutral">${esc(t.area || "PLANTA")}</span></td>
                        <td>
                          ${t.correo ? `<small class="cell-sub"><a href="mailto:${esc(t.correo)}">${esc(t.correo)}</a></small>` : ""}
                          ${t.telefono ? `<small class="cell-sub">${esc(t.telefono)}</small>` : ""}
                        </td>
                        <td>${dateFmt(t.fechaIngreso)}</td>
                        <td>${statusBadge(t.activo ? "ACTIVO" : "INACTIVO")}</td>
                        <td class="row-actions" style="text-align: right;">
                          <button class="icon-action btn-edit-trab" data-id="${t.id}">Editar</button>
                          <button class="icon-action danger-text btn-del-trab" data-id="${t.id}" data-nombre="${esc(t.nombres + " " + t.apellidos)}">Baja</button>
                        </td>
                      </tr>
                    `,
                        )
                        .join("") ||
                      `<tr><td colspan="9"><div class="empty-state">No hay trabajadores registrados.</div></td></tr>`
                    }
                  </tbody>
                </table>
              </div>
            </section>
          `;
    
          container.querySelector("#btnNuevoTrabajador").onclick = () =>
            abrirModalTrabajador();
          container.querySelector("#searchTrab").oninput = (e) => {
            const q = e.target.value.toLowerCase().trim();
            container
              .querySelectorAll("#tableTrab tbody tr[data-search]")
              .forEach((r) => {
                r.hidden = q.length > 0 && !r.dataset.search.includes(q);
              });
          };
          container.querySelectorAll(".btn-edit-trab").forEach((b) => {
            b.onclick = () => abrirModalTrabajador(b.dataset.id);
          });
          container.querySelectorAll(".btn-del-trab").forEach((b) => {
            b.onclick = () => desactivarTrabajador(b.dataset.id, b.dataset.nombre);
          });
        } catch (err) {
          showError(container, err.message, () => renderPersonal(container));
        }
      }
    
      async function abrirModalTrabajador(id = null) {
        let t = null;
        if (id) {
          try {
            t = await HRG_API.trabajadores.obtener(id);
          } catch (err) {
            toast("Error: " + err.message, true);
            return;
          }
        }
    
        const html = `
          <div class="form-grid">
            <div class="field">
              <label for="tr-cod">Código de Trabajador *</label>
              <input type="text" id="tr-cod" name="codigo" value="${esc(t?.codigo || "")}" required />
            </div>
            <div class="field">
              <label for="tr-dni">DNI / Documento de Identidad</label>
              <input type="text" id="tr-dni" name="dni" value="${esc(t?.dni || "")}" />
            </div>
            <div class="field">
              <label for="tr-nom">Nombres *</label>
              <input type="text" id="tr-nom" name="nombres" value="${esc(t?.nombres || "")}" required />
            </div>
            <div class="field">
              <label for="tr-ape">Apellidos *</label>
              <input type="text" id="tr-ape" name="apellidos" value="${esc(t?.apellidos || "")}" required />
            </div>
            <div class="field">
              <label for="tr-area">Área Operativa</label>
              <select id="tr-area" name="area">
                <option value="HABILITACION" ${t?.area === "HABILITACION" ? "selected" : ""}>Habilitación</option>
                <option value="MECANIZADO" ${t?.area === "MECANIZADO" ? "selected" : ""}>Mecanizado</option>
                <option value="SOLDADURA" ${t?.area === "SOLDADURA" ? "selected" : ""}>Soldadura</option>
                <option value="PINTURA" ${t?.area === "PINTURA" ? "selected" : ""}>Pintura</option>
                <option value="ENSAMBLAJE" ${t?.area === "ENSAMBLAJE" ? "selected" : ""}>Ensamblaje</option>
                <option value="DESPACHO" ${t?.area === "DESPACHO" ? "selected" : ""}>Despacho</option>
              </select>
            </div>
            <div class="field">
              <label for="tr-mail">Correo</label>
              <input type="email" id="tr-mail" name="correo" value="${esc(t?.correo || "")}" />
            </div>
            <div class="field">
              <label for="tr-tel">Teléfono</label>
              <input type="text" id="tr-tel" name="telefono" value="${esc(t?.telefono || "")}" />
            </div>
            <div class="field">
              <label for="tr-ing">Fecha de Ingreso</label>
              <input type="date" id="tr-ing" name="fechaIngreso" value="${t?.fechaIngreso || ""}" />
            </div>
          </div>
        `;
    
        openFormModal(
          id ? "Editar Ficha de Trabajador" : "Nuevo Trabajador",
          html,
          async (fd) => {
            const payload = {
              codigo: fd.get("codigo")?.trim(),
              dni: fd.get("dni")?.trim(),
              nombres: fd.get("nombres")?.trim(),
              apellidos: fd.get("apellidos")?.trim(),
              cargo: null,
              area: fd.get("area")?.trim() || null,
              correo: fd.get("correo")?.trim() || null,
              telefono: fd.get("telefono")?.trim() || null,
              fechaIngreso: fd.get("fechaIngreso") || null,
            };
    
            if (id) {
              await HRG_API.trabajadores.actualizar(id, payload);
              toast("Ficha de trabajador actualizada");
            } else {
              await HRG_API.trabajadores.crear(payload);
              toast("Trabajador registrado en el padrón");
            }
            renderActiveView();
          },
        );
      }
    
      function desactivarTrabajador(id, nombre) {
        showConfirm(
          "Desactivar trabajador",
          `Se desactivará a "${nombre}". El historial asociado se conservará. ¿Continuar?`,
          async () => {
            try {
              await HRG_API.trabajadores.desactivar(id);
              toast("Trabajador desactivado; se conservó su historial");
              renderActiveView();
            } catch (err) {
              toast("Error al desactivar: " + err.message, true);
            }
          },
        );
      }
    
      // =========================================================
      // VISTA 14: REPORTES
      // =========================================================

    return {
      render: renderPersonal
    };
  }

  window.HRG_WORKERS_SCREEN = { create: createScreen };
})();
