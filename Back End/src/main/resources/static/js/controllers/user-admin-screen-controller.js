/** Feature screen module: user admin screen controller. */
(() => {
  'use strict';

  function createScreen(context) {
    const { HRG_API, esc, toast, statusBadge, showLoading, showError, showConfirm, openFormModal, renderActiveView } = context;

    async function renderUsuarios(container) {
        showLoading(container, "Cargando cuentas de usuario...");
        try {
          const [usuarios, trabajadores] = await Promise.all([
            HRG_API.usuarios.listar(),
            HRG_API.trabajadores.listar("", true),
          ]);
          container.innerHTML = `
            <div class="view-head"><div class="heading"><div class="view-icon">♙</div><div><h2>Gestión de Usuarios</h2><p>Crea cuentas, vincúlalas con trabajadores y administra contraseñas.</p></div></div>
              <button class="btn btn-primary" style="width:auto" id="btnNuevoUsuario">+ Nuevo usuario</button></div>
            <section class="panel"><div class="panel-head"><h3>Cuentas registradas (${usuarios.length})</h3><input type="search" id="buscarUsuario" placeholder="Buscar por usuario, trabajador o rol..."></div>
              <div class="table-wrap"><table class="data"><thead><tr><th>Usuario</th><th>Trabajador</th><th>Rol</th><th>Estado</th><th>Último acceso</th><th>Acciones</th></tr></thead><tbody>
                ${
                  usuarios
                    .map(
                      (
                        u,
                      ) => `<tr data-search="${esc(`${u.nombreUsuario} ${u.trabajador || ""} ${u.rol}`.toLowerCase())}">
                  <td><strong>${esc(u.nombreUsuario)}</strong>${u.debeCambiarPassword ? '<small class="cell-sub">Debe cambiar contraseña</small>' : ""}</td>
                  <td>${esc(u.trabajador || "Sin trabajador asociado")}${u.codigoTrabajador ? `<small class="cell-sub">${esc(u.codigoTrabajador)}</small>` : ""}</td>
                  <td>${esc(u.rol)}</td><td>${statusBadge(u.activo ? "ACTIVO" : "INACTIVO")}</td>
                  <td>${u.ultimoAcceso ? dateTimeFmt(u.ultimoAcceso) : "Nunca"}</td>
                  <td class="row-actions"><button class="icon-action btn-editar-usuario" data-id="${u.id}">Editar</button><button class="icon-action btn-password-usuario" data-id="${u.id}" data-nombre="${esc(u.nombreUsuario)}">Contraseña</button><button class="icon-action ${u.activo ? "danger-text" : ""} btn-estado-usuario" data-id="${u.id}" data-activo="${u.activo}" data-nombre="${esc(u.nombreUsuario)}">${u.activo ? "Desactivar" : "Activar"}</button></td>
                </tr>`,
                    )
                    .join("") ||
                  '<tr><td colspan="6"><div class="empty-state">No hay cuentas registradas.</div></td></tr>'
                }
              </tbody></table></div></section>`;
          container.querySelector("#btnNuevoUsuario").onclick = () =>
            abrirModalUsuario(null, trabajadores);
          container.querySelector("#buscarUsuario").oninput = (e) => {
            const q = e.target.value.toLocaleLowerCase("es-PE").trim();
            container.querySelectorAll("tbody tr[data-search]").forEach((row) => {
              row.hidden = q && !row.dataset.search.includes(q);
            });
          };
          container
            .querySelectorAll(".btn-editar-usuario")
            .forEach(
              (b) =>
                (b.onclick = () => abrirModalUsuario(b.dataset.id, trabajadores)),
            );
          container
            .querySelectorAll(".btn-password-usuario")
            .forEach(
              (b) =>
                (b.onclick = () =>
                  abrirModalPasswordUsuario(b.dataset.id, b.dataset.nombre)),
            );
          container
            .querySelectorAll(".btn-estado-usuario")
            .forEach(
              (b) =>
                (b.onclick = () =>
                  cambiarEstadoUsuario(
                    b.dataset.id,
                    b.dataset.nombre,
                    b.dataset.activo === "true",
                  )),
            );
        } catch (err) {
          showError(container, err.message, () => renderUsuarios(container));
        }
      }
    
      async function abrirModalUsuario(id, trabajadores) {
        let usuario = null;
        if (id) {
          try {
            usuario = await HRG_API.usuarios.obtener(id);
          } catch (err) {
            toast("No se pudo cargar la cuenta: " + err.message, true);
            return;
          }
        }
        const roles = ["ADMIN", "JEFE_PLANTA", "OPERARIO", "ALMACEN", "COMERCIAL"];
        const html = `<div class="form-grid">
          <div class="field"><label for="usr-nombre">Nombre de usuario *</label><input id="usr-nombre" name="nombreUsuario" maxlength="60" value="${esc(usuario?.nombreUsuario || "")}" required></div>
          <div class="field"><label for="usr-rol">Rol *</label><select id="usr-rol" name="rol" required>${roles.map((r) => `<option value="${r}" ${usuario?.rol === r ? "selected" : ""}>${r}</option>`).join("")}${usuario?.rol && !roles.includes(usuario.rol) ? `<option value="${esc(usuario.rol)}" selected>${esc(usuario.rol)}</option>` : ""}</select></div>
          <div class="field field-full"><label for="usr-trabajador">Trabajador asociado (opcional)</label><select id="usr-trabajador" name="idTrabajador"><option value="">Sin asociación</option>${trabajadores.map((t) => `<option value="${t.id}" ${Number(usuario?.idTrabajador) === Number(t.id) ? "selected" : ""}>${esc(t.codigo)} · ${esc(`${t.nombres} ${t.apellidos}`)} · ${esc(t.area || t.cargo || "")}</option>`).join("")}</select></div>
          ${usuario ? `<div class="field"><label><input type="checkbox" name="activo" ${usuario.activo ? "checked" : ""}> Cuenta activa</label></div><div class="field"><label><input type="checkbox" name="debeCambiarPassword" ${usuario.debeCambiarPassword ? "checked" : ""}> Solicitar cambio de contraseña al ingresar</label></div>` : `<div class="field"><label for="usr-password">Contraseña inicial *</label><input type="password" id="usr-password" name="password" minlength="8" maxlength="200" autocomplete="new-password" required></div><div class="field"><label><input type="checkbox" name="debeCambiarPassword" checked> Solicitar cambio de contraseña al ingresar</label></div>`}
          </div>`;
        openFormModal(
          usuario ? "Editar cuenta de usuario" : "Crear cuenta de usuario",
          html,
          async (fd) => {
            const trabajador = fd.get("idTrabajador");
            const debeCambiarPassword = fd.get("debeCambiarPassword") === "on";
            if (usuario)
              await HRG_API.usuarios.actualizar(usuario.id, {
                idTrabajador: trabajador ? Number(trabajador) : null,
                nombreUsuario: fd.get("nombreUsuario")?.trim(),
                rol: fd.get("rol"),
                activo: fd.get("activo") === "on",
                debeCambiarPassword,
              });
            else
              await HRG_API.usuarios.crear({
                idTrabajador: trabajador ? Number(trabajador) : null,
                nombreUsuario: fd.get("nombreUsuario")?.trim(),
                password: fd.get("password"),
                rol: fd.get("rol"),
                debeCambiarPassword,
              });
            toast(usuario ? "Cuenta actualizada." : "Cuenta creada.");
            renderActiveView();
          },
        );
      }
    
      function abrirModalPasswordUsuario(id, nombre) {
        openFormModal(
          `Cambiar contraseña · ${nombre}`,
          `<div class="form-grid"><div class="field field-full"><label for="usr-nueva-password">Nueva contraseña *</label><input type="password" id="usr-nueva-password" name="password" minlength="8" maxlength="200" autocomplete="new-password" required></div><div class="field field-full"><label><input type="checkbox" name="debeCambiarPassword" checked> Solicitar que el usuario la cambie al ingresar</label></div></div>`,
          async (fd) => {
            await HRG_API.usuarios.cambiarPassword(id, {
              password: fd.get("password"),
              debeCambiarPassword: fd.get("debeCambiarPassword") === "on",
            });
            toast("Contraseña actualizada.");
            renderActiveView();
          },
        );
      }
    
      function cambiarEstadoUsuario(id, nombre, activo) {
        showConfirm(
          `${activo ? "Desactivar" : "Activar"} usuario`,
          `¿Deseas ${activo ? "desactivar" : "activar"} la cuenta ${nombre}?`,
          async () => {
            if (activo) await HRG_API.usuarios.desactivar(id);
            else {
              const usuario = await HRG_API.usuarios.obtener(id);
              await HRG_API.usuarios.actualizar(id, {
                idTrabajador: usuario.idTrabajador,
                nombreUsuario: usuario.nombreUsuario,
                rol: usuario.rol,
                activo: true,
                debeCambiarPassword: usuario.debeCambiarPassword,
              });
            }
            toast("Estado de la cuenta actualizado.");
            renderActiveView();
          },
        );
      }
    
      // =========================================================
      // VISTA 12: TRABAJADORES (PERSONAL)
      // =========================================================

    return {
      render: renderUsuarios
    };
  }

  window.HRG_USER_ADMIN_SCREEN = { create: createScreen };
})();
