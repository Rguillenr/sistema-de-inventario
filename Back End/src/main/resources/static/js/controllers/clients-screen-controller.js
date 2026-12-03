/** Feature screen module: clients screen controller. */
(() => {
  'use strict';

  function createScreen(context) {
    const { HRG_API, esc, dateFmt, toast, statusBadge, showLoading, showError, showConfirm, openFormModal, renderActiveView } = context;

    async function renderClientes(container) {
        showLoading(container, "Cargando directorio de clientes…");
        try {
          const clientes = (await HRG_API.clientes.listar()).filter(
            (c) => c.activo !== false,
          );
    
          container.innerHTML = `
            <div class="view-head">
              <div class="heading">
                <div class="view-icon">
                  <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M17 21v-2a4 4 0 0 0-4-4H5a4 4 0 0 0-4 4v2"></path><circle cx="9" cy="7" r="4"></circle><path d="M23 21v-2a4 4 0 0 0-3-3.87"></path><path d="M16 3.13a4 4 0 0 1 0 7.75"></path></svg>
                </div>
                <div>
                  <h2>Directorio de Clientes</h2>
                  <p>Empresas clientes, información fiscal y contactos de mantenimiento y abastecimiento.</p>
                </div>
              </div>
              <button class="btn btn-primary" style="width: auto;" id="btnNuevoCliente">+ Nuevo cliente</button>
            </div>
    
            <section class="panel">
              <div class="panel-head">
                <h3>Clientes registrados (${clientes.length})</h3>
                <input type="search" id="searchCli" placeholder="Buscar por código, razón social o RUC…" style="padding: 7px 12px; font-size: 13px;" />
              </div>
              <div class="table-wrap">
                <table class="data" id="tableCli">
                  <thead>
                    <tr>
                      <th>Código</th>
                      <th>Razón Social</th>
                      <th>RUC</th>
                      <th>Correo</th>
                      <th>Teléfono</th>
                      <th>Dirección</th>
                      <th>Estado</th>
                      <th style="text-align: right;">Acciones</th>
                    </tr>
                  </thead>
                  <tbody>
                    ${
                      clientes
                        .map(
                          (c) => `
                      <tr data-search="${esc((c.codigo + " " + c.razonSocial + " " + (c.ruc || "")).toLowerCase())}">
                        <td><strong>${esc(c.codigo)}</strong></td>
                        <td><strong>${esc(c.razonSocial)}</strong></td>
                        <td>${esc(c.ruc || "—")}</td>
                        <td>${c.correo ? `<a href="mailto:${esc(c.correo)}" style="color:var(--blueprint);">${esc(c.correo)}</a>` : "—"}</td>
                        <td>${esc(c.telefono || "—")}</td>
                        <td><small class="cell-sub">${esc(c.direccion || "—")}</small></td>
                        <td>${statusBadge(c.activo ? "ACTIVO" : "INACTIVO")}</td>
                        <td class="row-actions" style="text-align: right;">
                          <button class="icon-action btn-edit-cli" data-id="${c.id}">Editar</button>
                          <button class="icon-action danger-text btn-del-cli" data-id="${c.id}" data-nombre="${esc(c.razonSocial)}">Baja</button>
                        </td>
                      </tr>
                    `,
                        )
                        .join("") ||
                      `<tr><td colspan="8"><div class="empty-state">No hay clientes registrados.</div></td></tr>`
                    }
                  </tbody>
                </table>
              </div>
            </section>
          `;
    
          container.querySelector("#btnNuevoCliente").onclick = () =>
            abrirModalCliente();
          container.querySelector("#searchCli").oninput = (e) => {
            const q = e.target.value.toLowerCase().trim();
            container
              .querySelectorAll("#tableCli tbody tr[data-search]")
              .forEach((r) => {
                r.hidden = q.length > 0 && !r.dataset.search.includes(q);
              });
          };
          container.querySelectorAll(".btn-edit-cli").forEach((b) => {
            b.onclick = () => abrirModalCliente(b.dataset.id);
          });
          container.querySelectorAll(".btn-del-cli").forEach((b) => {
            b.onclick = () => desactivarCliente(b.dataset.id, b.dataset.nombre);
          });
        } catch (err) {
          showError(container, err.message, () => renderClientes(container));
        }
      }
    
      async function abrirModalCliente(id = null) {
        let c = null;
        if (id) {
          try {
            c = await HRG_API.clientes.obtener(id);
          } catch (err) {
            toast("Error: " + err.message, true);
            return;
          }
        }
    
        const html = `
          <div class="form-grid">
            <div class="field">
              <label for="cl-cod">Código Cliente *</label>
              <input type="text" id="cl-cod" name="codigo" value="${esc(c?.codigo || "")}" required />
            </div>
            <div class="field">
              <label for="cl-rs">Razón Social *</label>
              <input type="text" id="cl-rs" name="razonSocial" value="${esc(c?.razonSocial || "")}" required />
            </div>
            <div class="field">
              <label for="cl-ruc">RUC *</label>
              <input type="text" id="cl-ruc" name="ruc" value="${esc(c?.ruc || "")}" required />
            </div>
            <div class="field">
              <label for="cl-mail">Correo Electrónico</label>
              <input type="email" id="cl-mail" name="correo" value="${esc(c?.correo || "")}" />
            </div>
            <div class="field">
              <label for="cl-tel">Teléfono</label>
              <input type="text" id="cl-tel" name="telefono" value="${esc(c?.telefono || "")}" />
            </div>
            <div class="field">
              <label for="cl-dir">Dirección</label>
              <input type="text" id="cl-dir" name="direccion" value="${esc(c?.direccion || "")}" />
            </div>
          </div>
        `;
    
        openFormModal(id ? "Editar Cliente" : "Nuevo Cliente", html, async (fd) => {
          const payload = {
            codigo: fd.get("codigo")?.trim(),
            razonSocial: fd.get("razonSocial")?.trim(),
            ruc: fd.get("ruc")?.trim(),
            correo: fd.get("correo")?.trim() || null,
            telefono: fd.get("telefono")?.trim() || null,
            direccion: fd.get("direccion")?.trim() || null,
          };
    
          if (id) {
            await HRG_API.clientes.actualizar(id, payload);
            toast("Cliente actualizado");
          } else {
            await HRG_API.clientes.crear(payload);
            toast("Cliente registrado en el sistema");
          }
          renderActiveView();
        });
      }
    
      function desactivarCliente(id, nombre) {
        showConfirm(
          "Eliminar cliente y relacionados",
          `Se eliminará permanentemente "${nombre}" y sus pedidos, órdenes, producción e historial relacionado. Esta acción no se puede deshacer. ¿Continuar?`,
          async () => {
            try {
              await HRG_API.clientes.desactivar(id);
              toast("Cliente y registros relacionados eliminados");
              renderActiveView();
            } catch (err) {
              toast("Error al desactivar: " + err.message, true);
            }
          },
        );
      }
    
      // =========================================================
      // ADMINISTRACIÓN DE CUENTAS DE USUARIO
      // =========================================================

    return {
      render: renderClientes
    };
  }

  window.HRG_CLIENTS_SCREEN = { create: createScreen };
})();
