/** Pantalla del directorio de proveedores. */
(() => {
  'use strict';

  function createSuppliersScreen(context) {
    const { HRG_API, esc, toast, statusBadge, showLoading, showError, showConfirm, openFormModal, renderActiveView } = context;
  async function renderProveedores(container) {
    showLoading(container, "Cargando directorio de proveedores…");
    try {
      const proveedores = (await HRG_API.proveedores.listar()).filter(
        (p) => p.activo !== false,
      );

      container.innerHTML = `
        <div class="view-head">
          <div class="heading">
            <div class="view-icon">
              <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M16 21v-2a4 4 0 0 0-4-4H5a4 4 0 0 0-4 4v2"></path><circle cx="8.5" cy="7" r="4"></circle><line x1="20" y1="8" x2="20" y2="14"></line><line x1="23" y1="11" x2="17" y2="11"></line></svg>
            </div>
            <div>
              <h2>Directorio de Proveedores</h2>
              <p>Datos fiscales, rubro y canales de contacto para cotizaciones y compras.</p>
            </div>
          </div>
          <button class="btn btn-primary" style="width: auto;" id="btnNuevoProv">+ Nuevo proveedor</button>
        </div>

        <section class="panel">
          <div class="panel-head">
            <h3>Proveedores registrados (${proveedores.length})</h3>
            <input type="search" id="searchProv" placeholder="Buscar por razón social, RUC o rubro…" style="padding: 7px 12px; font-size: 13px;" />
          </div>
          <div class="table-wrap">
            <table class="data" id="tableProv">
              <thead>
                <tr>
                  <th>Razón Social / RUC</th>
                  <th>Rubro</th>
                  <th>Contacto</th>
                  <th>Correo</th>
                  <th>Teléfono</th>
                  <th>Estado</th>
                  <th style="text-align: right;">Acciones</th>
                </tr>
              </thead>
              <tbody>
                ${
                  proveedores
                    .map(
                      (p) => `
                  <tr data-search="${esc((p.razonSocial + " " + (p.ruc || "") + " " + (p.rubro || "") + " " + (p.contacto || "")).toLowerCase())}">
                    <td><strong>${esc(p.razonSocial)}</strong><small class="cell-sub">RUC: ${esc(p.ruc || "—")}</small></td>
                    <td>${esc(p.rubro || "—")}</td>
                    <td>${esc(p.contacto || "—")}</td>
                    <td>${p.correo ? `<a href="mailto:${esc(p.correo)}" style="color:var(--blueprint); font-weight:500;">${esc(p.correo)}</a>` : "—"}</td>
                    <td>${p.telefono ? `<a href="tel:${esc(p.telefono)}" style="color:var(--blueprint);">${esc(p.telefono)}</a>` : "—"}</td>
                    <td>${statusBadge(p.activo ? "ACTIVO" : "INACTIVO")}</td>
                    <td class="row-actions" style="text-align: right;">
                      <button class="icon-action btn-edit-prov" data-id="${p.id}">Editar</button>
                      <button class="icon-action danger-text btn-del-prov" data-id="${p.id}" data-nombre="${esc(p.razonSocial)}">Baja</button>
                    </td>
                  </tr>
                `,
                    )
                    .join("") ||
                  `<tr><td colspan="7"><div class="empty-state">No hay proveedores registrados.</div></td></tr>`
                }
              </tbody>
            </table>
          </div>
        </section>
      `;

      container.querySelector("#btnNuevoProv").onclick = () =>
        abrirModalProveedor();
      container.querySelector("#searchProv").oninput = (e) => {
        const q = e.target.value.toLowerCase().trim();
        container
          .querySelectorAll("#tableProv tbody tr[data-search]")
          .forEach((r) => {
            r.hidden = q.length > 0 && !r.dataset.search.includes(q);
          });
      };
      container.querySelectorAll(".btn-edit-prov").forEach((b) => {
        b.onclick = () => abrirModalProveedor(b.dataset.id);
      });
      container.querySelectorAll(".btn-del-prov").forEach((b) => {
        b.onclick = () => desactivarProveedor(b.dataset.id, b.dataset.nombre);
      });
    } catch (err) {
      showError(container, err.message, () => renderProveedores(container));
    }
  }

  async function abrirModalProveedor(id = null) {
    let p = null;
    if (id) {
      try {
        p = await HRG_API.proveedores.obtener(id);
      } catch (err) {
        toast("Error: " + err.message, true);
        return;
      }
    }

    const html = `
      <div class="form-grid">
        <div class="field">
          <label for="pr-rs">Razón Social *</label>
          <input type="text" id="pr-rs" name="razonSocial" value="${esc(p?.razonSocial || "")}" required />
        </div>
        <div class="field">
          <label for="pr-ruc">RUC *</label>
          <input type="text" id="pr-ruc" name="ruc" value="${esc(p?.ruc || "")}" required />
        </div>
        <div class="field">
          <label for="pr-rubro">Rubro / Especialidad</label>
          <input type="text" id="pr-rubro" name="rubro" value="${esc(p?.rubro || "")}" />
        </div>
        <div class="field">
          <label for="pr-cont">Persona de Contacto</label>
          <input type="text" id="pr-cont" name="contacto" value="${esc(p?.contacto || "")}" />
        </div>
        <div class="field">
          <label for="pr-mail">Correo Electrónico</label>
          <input type="email" id="pr-mail" name="correo" value="${esc(p?.correo || "")}" />
        </div>
        <div class="field">
          <label for="pr-tel">Teléfono</label>
          <input type="text" id="pr-tel" name="telefono" value="${esc(p?.telefono || "")}" />
        </div>
        <div class="field field-full">
          <label for="pr-dir">Dirección Fiscal / Despacho</label>
          <input type="text" id="pr-dir" name="direccion" value="${esc(p?.direccion || "")}" />
        </div>
      </div>
    `;

    openFormModal(
      id ? "Editar Proveedor" : "Nuevo Proveedor",
      html,
      async (fd) => {
        const payload = {
          razonSocial: fd.get("razonSocial")?.trim(),
          ruc: fd.get("ruc")?.trim(),
          rubro: fd.get("rubro")?.trim() || null,
          contacto: fd.get("contacto")?.trim() || null,
          correo: fd.get("correo")?.trim() || null,
          telefono: fd.get("telefono")?.trim() || null,
          direccion: fd.get("direccion")?.trim() || null,
        };

        if (id) {
          await HRG_API.proveedores.actualizar(id, payload);
          toast("Proveedor actualizado con éxito");
        } else {
          await HRG_API.proveedores.crear(payload);
          toast("Proveedor registrado en el sistema");
        }
        renderActiveView();
      },
    );
  }

  function desactivarProveedor(id, nombre) {
    showConfirm(
      "Eliminar proveedor y relacionados",
      `Se eliminará permanentemente "${nombre}" y sus órdenes de compra, recepciones y registros vinculados. Esta acción no se puede deshacer. ¿Continuar?`,
      async () => {
        try {
          await HRG_API.proveedores.desactivar(id);
          toast("Proveedor y registros relacionados eliminados");
          renderActiveView();
        } catch (err) {
          toast("Error al desactivar: " + err.message, true);
        }
      },
    );
  }

  // =========================================================
    return Object.freeze({ render: renderProveedores });
  }

  window.HRG_SUPPLIERS_SCREEN = Object.freeze({ create: createSuppliersScreen });
})();