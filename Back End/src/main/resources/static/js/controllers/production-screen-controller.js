/** Pantalla y acciones del PMP/OP. La API conserva toda validación y regla productiva. */
(() => {
  'use strict';

  function createProductionScreen(context) {
    const { ETAPAS, HRG_API, esc, num, dateFmt, toast, statusBadge, showLoading, showError, showConfirm, openFormModal, closeFormModal, openDetailDrawer, closeDetailDrawer, renderActiveView, state, downloadCsv } = context;
  async function renderProduccion(container) {
    const planesAbiertos = new Set(
      [...container.querySelectorAll(".master-card[open]")].map(
        (el) => el.dataset.planId,
      ),
    );
    const opsAbiertas = new Set(
      [...container.querySelectorAll(".op-card[open]")].map(
        (el) => el.dataset.opKey,
      ),
    );
    showLoading(container, "Cargando planes, OP y lotes…");
    try {
      const resumenes = await HRG_API.produccion.maestras();
      const planes = await Promise.all(
        resumenes.map(async (plan) => ({
          ...plan,
          detalle: await HRG_API.produccion.maestra(plan.id),
        })),
      );
      let paginaSinPmp = await HRG_API.produccion.listarOrdenes({
        pagina: 0,
        tamanio: 100,
      });
      const todasLasOrdenesResumen = [...(paginaSinPmp.elementos || [])];
      for (
        let pagina = 1;
        pagina < Number(paginaSinPmp.totalPaginas || 0);
        pagina++
      ) {
        paginaSinPmp = await HRG_API.produccion.listarOrdenes({
          pagina,
          tamanio: 100,
        });
        todasLasOrdenesResumen.push(...(paginaSinPmp.elementos || []));
      }
      const ordenesSinPmp = await Promise.all(
        todasLasOrdenesResumen
          .filter((op) => !op.idOrdenMaestra)
          .filter(
            (op) =>
              !["COMPLETADA", "CANCELADA", "CANCELADO"].includes(
                String(op.estado || "").toUpperCase(),
              ),
          )
          .map(async (op) => ({
            resumen: op,
            detalle: await HRG_API.produccion.obtenerOrden(op.id),
          })),
      );
      const normalizar = (value) =>
        String(value || "")
          .normalize("NFD")
          .replace(/[\u0300-\u036f]/g, "")
          .toLocaleLowerCase("es-PE");

      const cards = planes
        .map((plan) => {
          const ordenes = plan.detalle.ordenes || [];
          const ordenesHtml = ordenes
            .map((op, opIndex) => {
              const lotes = (op.lotes || []).filter(
                (l) => String(l.estado).toUpperCase() !== "CANCELADO",
              );
              const pedidosHtml = (op.pedidos || [])
                .map(
                  (p) =>
                    `<span class="badge neutral" style="margin:2px;">${esc(p.codigoPedido || `Pedido #${p.idPedido}`)}: <strong>${num(p.cantidadAsignada)} und</strong></span>`,
                )
                .join("");
              const etapasProduccion = [
                ["HABILITACION", "Habilitado"],
                ["MECANIZADO", "Mecanizado"],
                ["SOLDADURA", "Soldadura"],
                ["PINTURA", "Pintura"],
                ["ENSAMBLAJE", "Ensamblaje"],
                ["DESPACHO", "Despacho"],
              ];
              const avancesModelo = new Map((op.progresoModelos || []).map((a) => [`${a.idOpModelo}:${a.area}`, Number(a.cantidad || 0)]));
              const avancesLegado = new Map((op.progresoLegado || []).map((a) => [a.area, Number(a.cantidad || 0)]));
              const despachosModelo = new Map((op.despachosModelos || []).map((d) => [Number(d.idOpModelo), Number(d.cantidad || 0)]));
              const indiceFaseModelo = (fase, modelo) => {
                const areas = modelo.areas || [];
                if (fase === "ENSAMBLADO") return areas.includes("ENSAMBLAJE") ? areas.indexOf("ENSAMBLAJE") : areas.indexOf("PINTURA");
                return areas.indexOf(fase === "PINTADO" ? "PINTURA" : "HABILITACION");
              };
              const etapasHtml = etapasProduccion.map(([area, titulo]) => {
                let programadas = 0, avanzadas = 0;
                for (const modelo of op.modelos || []) {
                  const areas = modelo.areas || [];
                  if (area === "DESPACHO") {
                    if (modelo.destino !== "PEDIDO") continue;
                    programadas += Number(modelo.cantidadProgramada || 0);
                    avanzadas += despachosModelo.get(Number(modelo.idOpModelo)) || 0;
                    continue;
                  }
                  const indice = areas.indexOf(area);
                  if (indice < 0) continue;
                  const ultima = modelo.destino === "PEDIDO" ? areas.length - 1 : indiceFaseModelo(modelo.faseObjetivoStock, modelo);
                  if (ultima < indice) continue;
                  programadas += Number(modelo.cantidadProgramada || 0);
                  avanzadas += avancesModelo.get(`${modelo.idOpModelo}:${area}`) || 0;
                }
                if (area !== "DESPACHO") avanzadas += avancesLegado.get(area) || 0;
                if (programadas <= 0) return "";
                const estado = avanzadas >= programadas ? "complete" : avanzadas > 0 ? "partial" : "pending";
                return `<div class="op-stage-card ${estado}"><span>${titulo}</span><strong>${num(avanzadas)} / ${num(programadas)}</strong></div>`;
              }).filter(Boolean).join("");
              const textoOp = [
                `OP ${op.id}`,
                op.codigoProducto,
                op.producto,
                ...(op.pedidos || []).map((p) => p.codigoPedido),
                ...lotes.map((l) => l.codigo),
              ].join(" ");
              const filasLote = lotes
                .map((lote, index) => {
                  const canEditLots =
                    plan.estado === "PROGRAMADA" &&
                    op.estado === "PROGRAMADA" &&
                    lote.estado === "PROGRAMADO";
                  const referencia =
                    (lote.pedidos || [])
                      .map(
                        (p) => `${p.codigoPedido}: ${num(p.cantidadAsignada)}`,
                      )
                      .join("<br>") ||
                    (Number(lote.cantidadStock || 0) > 0
                      ? `Stock: ${num(lote.cantidadStock)}`
                      : "—");
                  return `<tr data-lote-id="${lote.id}">
              <td><strong>${esc(lote.codigo)}</strong></td>
              <td class="num">${num(lote.cantidadProgramada)} und</td>
              <td class="num">${num(lote.cantidadProducida)} und</td>
              <td>${statusBadge(lote.estado)}</td>
              <td>${referencia}</td>
              <td class="row-actions">
                ${canEditLots ? `<button type="button" class="icon-action btn-dividir-lote" data-plan="${plan.id}" data-op="${op.id}" data-lote="${lote.id}" data-codigo="${esc(lote.codigo)}" data-cantidad="${lote.cantidadProgramada}">Crear lote</button>` : ""}
                ${canEditLots ? `<button type="button" class="icon-action btn-mover-lote" data-plan="${plan.id}" data-op="${op.id}" data-index="${index}" data-direction="-1" ${index === 0 ? "disabled" : ""} aria-label="Mover lote arriba">↑</button><button type="button" class="icon-action btn-mover-lote" data-plan="${plan.id}" data-op="${op.id}" data-index="${index}" data-direction="1" ${index === lotes.length - 1 ? "disabled" : ""} aria-label="Mover lote abajo">↓</button>` : ""}
              </td>
            </tr>`;
                })
                .join("");
              const lotesJson = esc(JSON.stringify(lotes));
              const marker = `${plan.id}:${op.id}`;
              const puedeReordenarOp =
                String(plan.estado).toUpperCase() === "PROGRAMADA" &&
                String(op.estado).toUpperCase() === "PROGRAMADA";
              return `<details class="op-card" open data-op-id="${op.id}" data-op-key="${marker}" data-search="${esc(textoOp)}">
            <summary class="op-summary">
              <strong>${esc(op.codigoProducto || `OP-${op.id}`)} — ${esc(op.producto || "Producto")}</strong>
              <span><b>${num(op.cantidadProgramada)} und</b> · ${statusBadge(op.estado)} · ${lotes.length} lote(s)</span>
            </summary>
            <div class="op-card-content">
              <div class="op-meta-line"><span>Prioridad: <b>${esc(op.prioridad || "NORMAL")}</b> · Entregado: <b>${num(op.cantidadEntregada)}</b> und</span></div>
              <div class="op-stage-grid">${etapasHtml || '<span class="cell-sub">No hay etapas configuradas en el BOM de estos modelos.</span>'}</div>
              <div class="op-controls-row">
                <small class="cell-sub">${lotes.length} lote(s)</small>
                <div class="production-navigation-actions">
                  ${lotes[0] && plan.estado === "PROGRAMADA" && op.estado === "PROGRAMADA" ? `<button type="button" class="icon-action btn-dividir-lote" data-plan="${plan.id}" data-op="${op.id}" data-lote="${lotes[0].id}" data-codigo="${esc(lotes[0].codigo)}" data-cantidad="${lotes[0].cantidadProgramada}">+ Lote</button>` : ""}
                  <button type="button" class="icon-action btn-exportar-entrega" data-op="${op.id}">Exportar orden de entrega</button>
                  <button type="button" class="btn btn-secondary btn-avance-op" data-op="${op.id}" data-lotes="${lotesJson}">Registrar avance</button>
                  <button type="button" class="btn btn-secondary btn-despacho-op" data-op="${op.id}">Registrar despacho</button>
                  <button type="button" class="icon-action btn-historial-op" data-op="${op.id}">Ver avances</button>
                  ${puedeReordenarOp ? `<button type="button" class="icon-action btn-mover-op" data-plan="${plan.id}" data-index="${opIndex}" data-direction="-1" ${opIndex === 0 ? "disabled" : ""} aria-label="Mover OP arriba">↑</button><button type="button" class="icon-action btn-mover-op" data-plan="${plan.id}" data-index="${opIndex}" data-direction="1" ${opIndex === ordenes.length - 1 ? "disabled" : ""} aria-label="Mover OP abajo">↓</button>` : ""}
                </div>
              </div>
              <details class="op-lots"><summary>Ver lotes y asignación a pedidos</summary>
                <div style="margin:10px 0 8px;"><small class="cell-sub">Pedidos asignados</small><div>${pedidosHtml || '<span class="cell-sub">Producción para stock, sin pedido asignado.</span>'}</div></div>
                <div class="table-wrap"><table class="data"><thead><tr><th>Lote y modelo</th><th>Cantidad</th><th>Avance</th><th>Estado</th><th>Pedido / stock</th><th>Acciones</th></tr></thead><tbody>${filasLote || '<tr><td colspan="6">Esta OP no tiene lotes activos.</td></tr>'}</tbody></table></div>
              </details>
            </div>
          </details>`;
            })
            .join("");

          const textoPlan = `${plan.codigo || ""} ${plan.descripcion || ""}`;
          const textoCompleto = [
            textoPlan,
            ...ordenes.map((op) =>
              [
                `OP ${op.id}`,
                op.codigoProducto,
                op.producto,
                ...(op.pedidos || []).map((p) => p.codigoPedido),
                ...(op.lotes || []).map((l) => l.codigo),
              ].join(" "),
            ),
          ].join(" ");
          const estadoFinal = ["COMPLETADA", "CANCELADA", "CANCELADO"].includes(
            String(plan.estado || "").toUpperCase(),
          );
          return `<details class="master-card" open data-plan-id="${plan.id}" data-history="${estadoFinal}" data-plan-search="${esc(textoPlan)}" data-search="${esc(textoCompleto)}">
          <summary class="master-toggle" style="display:flex;justify-content:space-between;gap:12px;">
            <span style="min-width:0;"><span class="eyebrow" style="display:block;">PMP · SECUENCIA #${plan.secuencia}</span><strong style="display:block;margin:4px 0;">${esc(plan.codigo)} — ${esc(plan.descripcion || "Sin descripción")}</strong><span class="cell-sub">${ordenes.length} OP(s) · ${num(plan.cantidadProgramada || 0)} unidades · ${dateFmt(plan.fechaInicio)} a ${dateFmt(plan.fechaObjetivo)}</span></span>
            <span style="display:flex;align-items:center;gap:10px;flex-shrink:0;">${statusBadge(plan.estado)} <span class="master-chevron" aria-hidden="true">⌄</span></span>
          </summary>
          <div class="master-content">
            <div class="master-foot">
              <button type="button" class="btn btn-secondary btn-simular-cap" data-id="${plan.id}" data-codigo="${esc(plan.codigo)}" data-op-ids="${esc(JSON.stringify(ordenes.map((op) => Number(op.id))))}" data-total="${Number(plan.cantidadProgramada || 0)}">Simular capacidad</button>
              ${!estadoFinal ? `<button type="button" class="btn btn-secondary btn-eliminar-pmp" data-id="${plan.id}" data-codigo="${esc(plan.codigo)}">Eliminar PMP</button>` : ""}
            </div>
            <div class="master-ops">${ordenesHtml || '<div class="empty-state">Este PMP no tiene OP activas.</div>'}</div>
            ${plan.observacion ? `<small class="cell-sub">${esc(plan.observacion)}</small>` : ""}
          </div>
        </details>`;
        })
        .join("");

      const opSinPmpHtml = ordenesSinPmp
        .map(({ resumen, detalle }) => {
          const orden = detalle.orden;
          const lotes = detalle.lotes || [];
          const pedidos = detalle.pedidos || [];
          const texto = [
            `OP ${orden.id}`,
            orden.codigoProducto,
            orden.producto,
            ...pedidos.map((p) => p.codigoPedido),
            ...lotes.map((l) => l.codigo),
          ].join(" ");
          const lotesAvance = lotes
            .map(
              (l) =>
                `<tr><td><strong>${esc(l.codigo)}</strong></td><td>${num(l.cantidadProgramada)} und</td><td>${num(l.cantidadProducida)} und</td><td>${statusBadge(l.estado)}</td></tr>`,
            )
            .join("");
          const lotesAvanceJson = esc(JSON.stringify(lotes));
          return `<details class="op-card detached-op-card" data-op-id="${orden.id}" data-op-key="sin-pmp:${orden.id}" data-search="${esc(texto)}">
          <summary class="op-summary"><strong>${esc(orden.codigoProducto || `OP-${orden.id}`)} — ${esc(orden.producto || "Producto")}</strong><span>${num(orden.cantidadProgramada)} und · ${statusBadge(orden.estado)}</span></summary>
          <div class="op-card-content"><p class="cell-sub">Esta OP conserva las unidades que ya habían avanzado cuando se eliminó su PMP.</p>
            <div class="production-navigation-actions"><button type="button" class="icon-action btn-exportar-entrega" data-op="${orden.id}">Exportar orden de entrega</button><button type="button" class="btn btn-secondary btn-avance-op" data-op="${orden.id}" data-lotes="${lotesAvanceJson}">Registrar avance</button><button type="button" class="btn btn-secondary btn-despacho-op" data-op="${orden.id}">Registrar despacho</button><button type="button" class="icon-action btn-historial-op" data-op="${orden.id}">Ver avances</button></div>
            <div class="table-wrap" style="margin-top:10px;"><table class="data"><thead><tr><th>Lote</th><th>Cantidad programada</th><th>Producida</th><th>Estado</th></tr></thead><tbody>${lotesAvance || '<tr><td colspan="4">Sin lotes activos.</td></tr>'}</tbody></table></div>
            <div style="margin-top:8px;">${pedidos.map((p) => `<span class="badge neutral" style="margin:2px;">${esc(p.codigoPedido)}: ${num(p.cantidadAsignada)} und</span>`).join("")}</div>
          </div>
        </details>`;
        })
        .join("");

      const historialCount = planes.filter((p) => ["COMPLETADA", "CANCELADA", "CANCELADO"].includes(String(p.estado || "").toUpperCase())).length;
      const activosCount = planes.length - historialCount;
      container.innerHTML = `<div class="view-head"><div class="heading"><div class="view-icon"><svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M14.7 6.3a1 1 0 0 0 0 1.4l1.6 1.6a1 1 0 0 0 1.4 0l3.77-3.77a6 6 0 0 1-7.94 7.94l-6.91 6.91a2.12 2.12 0 0 1-3-3l6.91-6.91a6 6 0 0 1 7.94-7.94l-3.76 3.76z"></path></svg></div><div><h2>Planificacion de produccion</h2><p>Orden maestra &rarr; ordenes por producto &rarr; lotes y demanda por pedido</p></div></div><button class="btn btn-primary" style="width:auto;" id="btnNuevaMaestra">+ Orden maestra</button></div>
        <section class="panel"><div class="panel-head"><h3>Planes Maestros (${planes.length})</h3></div>
          <div class="production-navigation">
            <div class="field"><label for="buscarPmp">Buscar PMP, OP, producto, pedido o lote</label><input type="search" id="buscarPmp" placeholder="Escribe código o nombre..." autocomplete="off"></div>
            <div class="production-navigation-actions"><button type="button" class="btn btn-secondary" id="expandirProduccion">Expandir todos</button><button type="button" class="btn btn-secondary" id="contraerProduccion">Contraer todos</button></div>
            <span class="cell-sub" id="contadorProduccion">Mostrando ${planes.length} PMP y ${planes.reduce((n, p) => n + (p.detalle.ordenes || []).length, 0) + ordenesSinPmp.length} OP</span>
          </div>
          <div class="pmp-tabs" role="tablist" aria-label="Planes maestros"><button type="button" class="pmp-tab active" data-tab="active">Plan activo (${activosCount})</button><button type="button" class="pmp-tab" data-tab="history">Historial (${historialCount})</button></div>
          <div id="listaPlanesProduccion" style="padding:8px 20px 18px;">${cards || '<div class="empty-state">No hay PMP activos en planta.</div>'}
            ${ordenesSinPmp.length ? `<section class="panel" style="margin-top:20px;"><div class="panel-head"><h3>OP avanzadas sin PMP (${ordenesSinPmp.length})</h3></div><div class="master-ops">${opSinPmpHtml}</div></section>` : ""}
            <div id="sinResultadosPmp" class="empty-state" hidden>No se encontraron PMP, OP, productos, pedidos o lotes con esa búsqueda.</div></div>
        </section>`;

      for (const planId of planesAbiertos) {
        const el = container.querySelector(
          `.master-card[data-plan-id="${planId}"]`,
        );
        if (el) el.open = true;
      }
      for (const opKey of opsAbiertas) {
        const el = container.querySelector(`.op-card[data-op-key="${opKey}"]`);
        if (el) el.open = true;
      }
      container.querySelector("#btnNuevaMaestra").onclick = () =>
        abrirModalNuevaMaestra();
      container.querySelectorAll(".pmp-tab").forEach((tab) => {
        tab.onclick = () => {
          const historial = tab.dataset.tab === "history";
          container.querySelectorAll(".pmp-tab").forEach((item) => item.classList.toggle("active", item === tab));
          container.querySelectorAll(".master-card").forEach((card) => card.classList.toggle("pmp-tab-hidden", (card.dataset.history === "true") !== historial));
        };
      });
      container.querySelector(".pmp-tab[data-tab=active]")?.click();
      container.querySelector("#buscarPmp").oninput = (e) => {
        const termino = normalizar(e.target.value.trim());
        let planesVisibles = 0,
          opsVisibles = 0;
        container.querySelectorAll(".master-card").forEach((card) => {
          const coincidenciaPlan =
            termino && normalizar(card.dataset.planSearch).includes(termino);
          const ops = [...card.querySelectorAll(".op-card")];
          let coincidenciasOp = 0;
          ops.forEach((op) => {
            const coincide =
              !termino || normalizar(op.dataset.search).includes(termino);
            op.hidden = Boolean(termino && !coincide && !coincidenciaPlan);
            if (!op.hidden) opsVisibles++;
            if (termino && coincide) {
              coincidenciasOp++;
              op.open = true;
            }
          });
          card.hidden = Boolean(
            termino && !coincidenciaPlan && coincidenciasOp === 0,
          );
          if (!card.hidden) {
            planesVisibles++;
            if (termino && !coincidenciaPlan) card.open = true;
          }
        });
        let opsSinPlanVisibles = 0;
        container.querySelectorAll(".detached-op-card").forEach((op) => {
          op.hidden = Boolean(
            termino && !normalizar(op.dataset.search).includes(termino),
          );
          if (!op.hidden) {
            opsSinPlanVisibles++;
            if (termino) op.open = true;
          }
        });
        opsVisibles += opsSinPlanVisibles;
        container.querySelector("#contadorProduccion").textContent =
          `Mostrando ${planesVisibles} PMP y ${opsVisibles} OP`;
        container.querySelector("#sinResultadosPmp").hidden =
          planesVisibles > 0 || opsSinPlanVisibles > 0;
      };
      container.querySelector("#expandirProduccion").onclick = () =>
        container
          .querySelectorAll(
            ".master-card:not([hidden]), .op-card:not([hidden])",
          )
          .forEach((el) => {
            el.open = true;
          });
      container.querySelector("#contraerProduccion").onclick = () =>
        container.querySelectorAll(".master-card, .op-card").forEach((el) => {
          el.open = false;
        });
      container
        .querySelectorAll(".btn-iniciar-op")
        .forEach(
          (b) =>
            (b.onclick = () =>
              iniciarOrdenProduccion(b.dataset.op, b.dataset.nombre)),
        );
      container.querySelectorAll(".btn-avance-op").forEach(
        (b) =>
          (b.onclick = async () => {
            try {
              await abrirModalAvanceOP(
                Number(b.dataset.op),
                JSON.parse(b.dataset.lotes || "[]"),
              );
            } catch (e) {
              toast(e.message || "No se pudieron cargar los datos de esta OP.", true);
            }
          }),
      );
      container.querySelectorAll(".btn-despacho-op").forEach((b) => {
        b.onclick = () => registrarDespachoOP(Number(b.dataset.op));
      });
      container.querySelectorAll(".btn-exportar-entrega").forEach((button) => {
        button.onclick = () => exportarOrdenEntrega(Number(button.dataset.op));
      });
      container
        .querySelectorAll(".btn-historial-op")
        .forEach((b) => (b.onclick = () => verAvancesOP(b.dataset.op)));
      container.querySelectorAll(".btn-mover-op").forEach(
        (b) =>
          (b.onclick = async () => {
            const plan = b.closest(".master-card");
            const ordenes = [...plan.querySelectorAll(".op-card")].map(
              (el) => el.dataset.opId,
            );
            const actual = Number(b.dataset.index),
              destino = actual + Number(b.dataset.direction);
            if (destino < 0 || destino >= ordenes.length) return;
            [ordenes[actual], ordenes[destino]] = [
              ordenes[destino],
              ordenes[actual],
            ];
            try {
              await HRG_API.produccion.ordenarOPs(
                b.dataset.plan,
                ordenes.map(Number),
              );
              await renderProduccion(container);
            } catch (err) {
              toast(
                err.message || "No se pudo cambiar el orden de las OP.",
                true,
              );
            }
          }),
      );
      container
        .querySelectorAll(".btn-dividir-lote")
        .forEach(
          (b) =>
            (b.onclick = () =>
              abrirModalDividirLote(
                container,
                b.dataset.plan,
                b.dataset.op,
                b.dataset.lote,
                b.dataset.codigo,
                Number(b.dataset.cantidad),
              )),
        );
      container.querySelectorAll(".btn-mover-lote").forEach(
        (b) =>
          (b.onclick = async () => {
            const card = b.closest(".op-card");
            const lotes = [
              ...card.querySelectorAll("tbody tr[data-lote-id]"),
            ].map((row) => row.dataset.loteId);
            const actual = Number(b.dataset.index),
              destino = actual + Number(b.dataset.direction);
            if (destino < 0 || destino >= lotes.length) return;
            [lotes[actual], lotes[destino]] = [lotes[destino], lotes[actual]];
            try {
              await HRG_API.produccion.ordenarLotes(
                b.dataset.plan,
                b.dataset.op,
                lotes.map(Number),
              );
              await renderProduccion(container);
            } catch (err) {
              toast(
                err.message || "No se pudo cambiar el orden de los lotes.",
                true,
              );
            }
          }),
      );
      container
        .querySelectorAll(".btn-simular-cap")
        .forEach(
          (b) =>
            (b.onclick = () => {
              let opIds = [];
              try { opIds = JSON.parse(b.dataset.opIds || "[]"); } catch {}
              abrirSimulacionCapacidad(b.dataset.id, b.dataset.codigo, opIds, Number(b.dataset.total || 0));
            }),
        );
      container.querySelectorAll(".btn-eliminar-pmp").forEach(
        (b) =>
          (b.onclick = () =>
            showConfirm(
              "Eliminar PMP",
              "Se libera la cantidad sin avance. Las unidades con avance conservan su OP activa fuera del plan; solo las unidades no avanzadas vuelven a quedar disponibles. ¿Eliminar " +
                b.dataset.codigo +
                "?",
              async () => {
                await HRG_API.produccion.eliminarMaestra(b.dataset.id);
                toast(
                  "PMP eliminado; las cantidades sin avance quedaron disponibles.",
                );
                await renderProduccion(container);
              },
            )),
      );
      const requestedOpId = Number(state?.navigationParams?.idOrden);
      if (Number.isInteger(requestedOpId) && requestedOpId > 0) {
        const opCard = container.querySelector(`.op-card[data-op-id="${requestedOpId}"]`);
        if (opCard) {
          const master = opCard.closest(".master-card");
          if (master) {
            master.hidden = false;
            master.classList.remove("pmp-tab-hidden");
            master.open = true;
            const history = master.dataset.history === "true";
            container.querySelector(`.pmp-tab[data-tab="${history ? "history" : "active"}"]`)?.click();
          }
          opCard.hidden = false;
          opCard.open = true;
          requestAnimationFrame(() => opCard.scrollIntoView({ behavior: "smooth", block: "center" }));
        }
        state.navigationParams = null;
      }
    } catch (err) {
      showError(container, err.message, () => renderProduccion(container));
    }
  }

  async function exportarOrdenEntrega(idOP) {
    try {
      const { orden, modelos = [] } = await HRG_API.produccion.obtenerOrden(idOP);
      const detalle = await HRG_API.productos.obtener(orden.idProducto);
      const componentes = detalle.componentes || detalle.bom || [];
      const filas = [];
      for (const modelo of modelos) {
        const bomModelo = componentes.filter((item) => item.activo !== false &&
          (item.idModelo == null || (Number(item.idModelo) === Number(modelo.idModelo) && String(item.area || "").toUpperCase() === "ENSAMBLAJE")) &&
          String(item.tipoInventario || "").toUpperCase().includes("ALMACEN"));
        for (const item of bomModelo) {
          const porUnidad = Number(item.cantidadUsada ?? item.cantidadPorUnidad ?? 0);
          filas.push([
            orden.codigoProducto, orden.producto, modelo.codigoModelo, modelo.nombre,
            modelo.cantidadProgramada, item.area, item.codigoInventario, item.inventario,
            item.tipoInventario, porUnidad, modelo.cantidadProgramada * porUnidad,
            item.unidad, item.costoUnitario, modelo.cantidadProgramada * porUnidad * Number(item.costoUnitario || 0),
          ]);
        }
      }
      if (!filas.length) throw new Error("La OP no tiene componentes activos de tipo Almacén en el BOM de sus modelos.");
      downloadCsv(`orden-entrega-${orden.codigo || idOP}.csv`, ["SKU", "Producto", "Código de modelo", "Modelo", "Unidades programadas", "Área BOM", "Código material", "Material", "Tipo inventario", "Cantidad por unidad", "Cantidad requerida", "Unidad", "Costo unitario", "Costo total"], filas);
      toast("Orden de entrega exportada para abrir en Excel.");
    } catch (error) {
      toast(`No se pudo exportar la orden de entrega: ${error.message}`, true);
    }
  }

  function abrirModalDividirLote(
    container,
    idMaestra,
    idOrden,
    idLote,
    codigoLote,
    cantidadActual,
  ) {
    const cantidadMaxima = Math.max(0, Number(cantidadActual) - 0.0001);
    openFormModal(
      `Crear lote desde ${codigoLote}`,
      `<p>El lote actual tiene <strong>${num(cantidadActual)} unidades</strong>. Ingresa cuántas separar para el nuevo lote; el resto continuará en el lote original.</p><div class="field"><label for="cantidadNuevoLote">Cantidad para el nuevo lote *</label><input type="number" id="cantidadNuevoLote" name="cantidad" min="0.0001" max="${cantidadMaxima}" step="0.0001" required autofocus></div>`,
      async (fd) => {
        const cantidad = Number(fd.get("cantidad"));
        if (
          !Number.isFinite(cantidad) ||
          cantidad <= 0 ||
          cantidad >= Number(cantidadActual)
        )
          throw new Error(
            "La cantidad debe ser positiva y dejar al menos una fracción en el lote original.",
          );
        await HRG_API.produccion.dividirLote(
          idMaestra,
          idOrden,
          idLote,
          cantidad,
        );
        closeFormModal();
        toast(`Se creó un lote con ${num(cantidad)} unidades.`);
        await renderProduccion(container);
      },
    );
  }

  function iniciarOrdenProduccion(idOP, nombreProd) {
    showConfirm(
      "Iniciar Orden de Producción",
      `Iniciar la producción de "${nombreProd}" descontará del inventario los componentes activos clasificados como Almacén o Materia Prima y registrará la salida en el kardex. Pinturas y componentes de ensamblaje se descontarán al registrar sus avances. ¿Confirmas el inicio de la orden?`,
      async () => {
        try {
          const res = await HRG_API.produccion.iniciarOrden(idOP);
          const consumidos = res.materialesConsumidos || [];
          toast(
            `OP iniciada exitosamente. Se descontaron ${consumidos.length} insumos de inventario.`,
          );
          closeDetailDrawer();
          renderActiveView();
        } catch (err) {
          toast("Error al iniciar OP: " + err.message, true);
        }
      },
    );
  }

  async function abrirModalAvanceOP(idOP, lotes = []) {
    const detalle = await HRG_API.produccion.obtenerOrden(idOP);
    const modelos = detalle.modelos || [];
    if (!modelos.length) throw new Error("Esta OP no tiene modelos programados.");
    // The OP detail is fetched from the API immediately before opening this
    // form. Use its fresh lot list instead of the summary-card snapshot, which
    // may be empty or stale after a lot was created or split.
    const lotesActivos=(detalle.lotes||[]).filter(l=>String(l.estado||"").toUpperCase()!=="CANCELADO");
    const ordenAreas=["HABILITACION","MECANIZADO","SOLDADURA","PINTURA","ENSAMBLAJE"];
    const modelosPorId=new Map(modelos.map(m=>[Number(m.idModelo),m]));
    const areasModelo=(modelo)=>new Set((modelo.areas||[]).map(a=>String(a).toUpperCase()));
    const indiceObjetivo=(modelo)=>{
      if(modelo.destino!=="STOCK")return Number.MAX_SAFE_INTEGER;
      const areas=[...areasModelo(modelo)];
      const faseArea={HABILITADO:"HABILITACION",PINTADO:"PINTURA",ENSAMBLADO:areas.includes("ENSAMBLAJE")?"ENSAMBLAJE":"PINTURA"}[modelo.faseObjetivoStock];
      return ordenAreas.indexOf(faseArea);
    };
    const puedeLlegar=(modelo,area)=>areasModelo(modelo).has(area)&&ordenAreas.indexOf(area)<=indiceObjetivo(modelo);
    const areaOrdenada=ordenAreas.filter(area=>modelos.some(m=>puedeLlegar(m,area)));
    const labelArea=(area)=>ETAPAS.find(e=>e.key===area)?.label||ETAPAS.find(e=>e[0]===area)?.[1]||area;
    const html = `
      <div class="info-card" style="margin-top:0;">
        <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><circle cx="12" cy="12" r="10"></circle><polyline points="12 6 12 12 16 14"></polyline></svg>
        <div>
          <strong>Avance Secuencial de Planta</strong>
          <div style="font-size:12px;">En áreas distintas de Ensamblaje eliges el lote, que identifica modelo y destino. En Ensamblaje eliges el modelo y el sistema reparte por orden de lote. Despacho se registra por separado.</div>
        </div>
      </div>

      <div class="form-grid">
        <div class="field">
          <label for="av-etapa">Etapa Productiva *</label>
          <select id="av-etapa" name="etapa" required>${areaOrdenada.map(a=>`<option value="${a}">${esc(labelArea(a))}</option>`).join("")}</select>
        </div>
        <div class="field" id="av-modelo-wrap" hidden>
          <label for="av-modelo">Modelo *</label>
          <select id="av-modelo" name="modelo"></select>
        </div>
        <div class="field" id="av-lote-wrap">
          <label for="av-lote">Lote de Producción</label>
          <select id="av-lote" name="idLote"></select>
        </div>
        <div class="field">
          <label for="av-cant">Cantidad Procesada *</label>
          <input type="number" step="1" min="1" id="av-cant" name="cantidad" required />
        </div>
        <div class="field">
          <label for="av-horas">Horas Reales Invertidas *</label>
          <input type="number" step="0.01" min="0" id="av-horas" name="horas" value="0" required />
        </div>
        <div class="field field-full">
          <label for="av-obs">Observación del Avance</label>
          <textarea id="av-obs" name="observacion" rows="2"></textarea>
        </div>
      </div>
    `;

    openFormModal("Registrar Avance de Producción", html, async (fd) => {
      const area=String(fd.get("etapa")||"");
      const esEnsamblaje=area==="ENSAMBLAJE";
      const modelo=esEnsamblaje?modelosPorId.get(Number(fd.get("modelo"))):null;
      if(esEnsamblaje&&!modelo)throw new Error("Selecciona un modelo para Ensamblaje.");
      const idLote=esEnsamblaje?null:Number(fd.get("idLote"));
      if(!esEnsamblaje&&(!idLote||!Number.isFinite(idLote)))throw new Error("Selecciona un lote que tenga asignación de modelo.");
      const payload = {
        etapa: area,
        idModelo: modelo?.idModelo ?? null,
        idLote,
        cantidad: Number(fd.get("cantidad")),
        horas: Number(fd.get("horas") || 0),
        claveIdempotencia: crypto.randomUUID(),
        observacion: fd.get("observacion")?.trim() || null,
      };
      try {
        await HRG_API.produccion.registrarAvance(idOP, payload);
      } catch (error) {
        const match=String(error.message||"").match(/MAXIMO_PRODUCIBLE:\s*(\d+(?:\.\d+)?)/i);
        if(!match)throw error;
        const maximo=Number(match[1]);
        if(maximo<1)throw new Error("No hay unidades disponibles para esta etapa. Máximo posible: 0.");
        if(maximo>=payload.cantidad)throw error;
        if(!confirm(`Con el BOM y el avance disponible de las etapas anteriores puedes producir máximo ${num(maximo)} unidades. ¿Confirmas esa cantidad?`))throw new Error(`La cantidad solicitada supera el máximo producible actual de ${num(maximo)} unidades.`);
        payload.cantidad=maximo;
        payload.claveIdempotencia=crypto.randomUUID();
        await HRG_API.produccion.registrarAvance(idOP,payload);
      }
      toast("Avance registrado exitosamente en el sistema");
      closeDetailDrawer();
      renderActiveView();
    });
    const selectorModelo=document.getElementById("av-modelo"),selectorArea=document.getElementById("av-etapa"),selectorLote=document.getElementById("av-lote");
    const actualizarCampos=()=>{
      const area=selectorArea.value,esEnsamblaje=area==="ENSAMBLAJE";
      document.getElementById("av-modelo-wrap").hidden=!esEnsamblaje;
      document.getElementById("av-lote-wrap").hidden=esEnsamblaje;
      if(esEnsamblaje){
        const opciones=[...new Map(modelos.filter(m=>puedeLlegar(m,area)).map(m=>[Number(m.idModelo),m])).values()];
        selectorModelo.innerHTML=opciones.map(m=>`<option value="${m.idModelo}">${esc(m.codigoModelo)} · ${esc(m.nombre)}</option>`).join("");
        selectorModelo.required=true;
        if(!opciones.length)selectorModelo.innerHTML='<option value="">No hay modelos con Ensamblaje pendiente</option>';
      }else{
        const opciones=lotesActivos.filter(l=>{
          const modelo=modelos.find(m=>Number(m.idOpModelo)===Number(l.idOpModelo))||modelosPorId.get(Number(l.idModelo));
          return modelo&&Number(l.idOpModelo)>0&&puedeLlegar(modelo,area);
        });
        selectorLote.innerHTML=opciones.map(l=>{
          const modelo=modelos.find(m=>Number(m.idOpModelo)===Number(l.idOpModelo))||modelosPorId.get(Number(l.idModelo));
          const destino=modelo?.destino==="STOCK"?`Stock hasta ${modelo.faseObjetivoStock}`:"Pedido";
          return `<option value="${l.id}">${esc(l.codigo)} · ${esc(modelo?.codigoModelo||"")} · ${destino} · ${num(l.cantidadProgramada)} und</option>`;
        }).join("");
        selectorModelo.required=false;selectorModelo.value="";
        if(!opciones.length)selectorLote.innerHTML='<option value="">No hay lotes asignados disponibles para esta área</option>';
      }
    };
    selectorArea.addEventListener("change",actualizarCampos);actualizarCampos();
  }

  async function registrarDespachoOP(idOP) {
    try {
      const lineas = await HRG_API.produccion.lineasDespacho(idOP);
      if (!lineas.length) {
        toast("No hay unidades ensambladas pendientes de despacho para pedidos.", true);
        return;
      }
      const html = `<div class="field field-full"><label for="desp-linea">Pedido, modelo y lote disponibles *</label><select id="desp-linea" name="indice" required>${lineas.map((x,i)=>`<option value="${i}" data-max="${Math.min(Number(x.disponible),Number(x.solicitado)-Number(x.despachado))}">${esc(x.codigoPedido)} · ${esc(x.cliente)} · ${esc(x.codigoModelo)} — ${esc(x.modelo)} · ${esc(x.codigoLote)} (disponible ${num(Math.min(Number(x.disponible),Number(x.solicitado)-Number(x.despachado)))})</option>`).join("")}</select></div><div class="field"><label for="desp-cantidad">Cantidad a despachar *</label><input id="desp-cantidad" name="cantidad" type="number" min="1" step="1" value="1" required></div><p class="cell-sub field-full">El pedido se marcará atendido únicamente cuando todas sus líneas hayan sido despachadas.</p>`;
      openFormModal("Registrar despacho", html, async (fd) => {
        const linea = lineas[Number(fd.get("indice"))];
        const cantidad = Number(fd.get("cantidad"));
        const maximo = Math.min(Number(linea.disponible),Number(linea.solicitado)-Number(linea.despachado));
        if (!Number.isInteger(cantidad) || cantidad < 1 || cantidad > maximo) throw new Error(`La cantidad debe ser un entero entre 1 y ${maximo}.`);
        await HRG_API.produccion.registrarDespacho(idOP, { idDetallePedido: linea.idDetallePedido, idModelo: linea.idModelo, idLote: linea.idLote, cantidad, claveIdempotencia: crypto.randomUUID() });
        toast("Despacho registrado; se actualizó el saldo de producto ensamblado y la atención del pedido.");
        closeDetailDrawer();
        renderActiveView();
      });
      const select=document.getElementById("desp-linea"),input=document.getElementById("desp-cantidad");
      const syncMax=()=>{const maximo=Number(select.selectedOptions[0]?.dataset.max||1);input.max=String(maximo);input.value=String(Math.min(Number(input.value)||1,maximo));};
      select.addEventListener("change",syncMax);syncMax();
    } catch (err) {
      toast("No se pudo preparar el despacho: "+err.message,true);
    }
  }

  async function verAvancesOP(idOP) {
    try {
      const [avances, detalle] = await Promise.all([
        HRG_API.produccion.avances(idOP),
        HRG_API.produccion.obtenerOrden(idOP),
      ]);
      const total = Number(detalle.orden?.cantidadProgramada || 0);
      const lotes = new Map((detalle.lotes || []).map((lote) => [Number(lote.id), lote.codigo]));
      const etapas = new Map(ETAPAS.map((etapa) => [etapa.key, { etiqueta: etapa.label, cantidad: 0, lotes: new Map() }]));
      for (const avance of avances) {
        const etapa = etapas.get(String(avance.area || avance.etapa || "").toUpperCase());
        if (!etapa) continue;
        const cantidad = Number(avance.cantidad || 0);
        etapa.cantidad += cantidad;
        const idLote = avance.idLote == null ? null : Number(avance.idLote);
        const nombreLote = idLote == null ? "Toda la OP" : lotes.get(idLote) || `Lote #${idLote}`;
        etapa.lotes.set(nombreLote, (etapa.lotes.get(nombreLote) || 0) + cantidad);
      }
      const etapasAvanzadas = [...etapas.values()].filter((etapa) => etapa.cantidad > 0);
      const tarjetas = etapasAvanzadas.map((etapa) => {
        const lotesEtapa = [...etapa.lotes.entries()].map(([lote, cantidad]) => `<div style="display:flex;justify-content:space-between;gap:12px;padding:8px 10px;border-top:1px solid var(--border)"><strong>${esc(lote)}</strong><span>${num(cantidad)} und</span></div>`).join("");
        return `<details style="border:1px solid var(--border);border-radius:10px;background:var(--surface);overflow:hidden"><summary style="display:flex;justify-content:space-between;align-items:center;gap:12px;padding:12px 14px;cursor:pointer"><strong>${esc(etapa.etiqueta)}</strong><span class="badge neutral">${num(etapa.cantidad)} / ${num(total)} und</span></summary><div style="padding:0 12px 10px"><small class="cell-sub">Lotes que avanzaron</small>${lotesEtapa}</div></details>`;
      }).join("");

      openDetailDrawer(
        `Historial de Avances · OP #${idOP}`,
        `
        <p class="cell-sub" style="margin-top:0">Avance registrado por etapa. Abre una etapa para ver los lotes y sus cantidades.</p>
        <div style="display:grid;gap:9px">${tarjetas || '<div class="empty-state">Todavía no hay etapas con avance registrado.</div>'}</div>
      `,
      );
    } catch (err) {
      toast("Error al consultar avances: " + err.message, true);
    }
  }

  async function gestionarPersonalOP(idOP) {
    try {
      const asignaciones = await HRG_API.produccion.personal(idOP);
      const trabajadores = await HRG_API.trabajadores.listar(null, true);

      const rows = asignaciones
        .map(
          (a) => `
        <tr>
          <td><strong>${esc(a.nombres)} ${esc(a.apellidos)}</strong><small class="cell-sub">${esc(a.codigoTrabajador)}</small></td>
          <td><span class="badge neutral">${esc(a.etapa)}</span></td>
          <td>${dateFmt(a.fechaTurno)}</td>
          <td class="num">${num(a.horasPlanificadas)} h</td>
          <td class="num">${a.horasReales !== null ? `${num(a.horasReales)} h` : "—"}</td>
          <td>${statusBadge(a.estado)}</td>
          <td class="row-actions">
            ${
              a.estado !== "CANCELADA"
                ? `
              <button class="icon-action danger-text" onclick="HRG_APP.cancelarPersonalOP(${idOP}, ${a.id})">Cancelar</button>
            `
                : ""
            }
          </td>
        </tr>
      `,
        )
        .join("");

      openDetailDrawer(
        `Personal Asignado · OP #${idOP}`,
        `
        <div class="dynamic-lines-header" style="margin-top:0;">
          <h4>Asignaciones de operarios a la orden</h4>
          <button type="button" class="btn btn-primary" style="width:auto; font-size:12px; padding:6px 12px;" id="btnNuevaAsigPers">
            + Asignar Trabajador
          </button>
        </div>

        <div class="table-wrap">
          <table class="data">
            <thead><tr><th>Trabajador</th><th>Etapa</th><th>Turno</th><th>Horas Plan.</th><th>Horas Reales</th><th>Estado</th><th>Acciones</th></tr></thead>
            <tbody>${rows || '<tr><td colspan="7"><div class="empty-state">No hay trabajadores asignados a esta OP.</div></td></tr>'}</tbody>
          </table>
        </div>
      `,
      );

      document.getElementById("btnNuevaAsigPers").onclick = () => {
        const formHtml = `
          <div class="form-grid">
            <div class="field">
              <label for="as-trab">Trabajador Activo *</label>
              <select id="as-trab" name="idTrabajador" required>
                ${trabajadores.map((t) => `<option value="${t.id}">${esc(t.nombres)} ${esc(t.apellidos)} — ${esc(t.area || t.cargo)}</option>`).join("")}
              </select>
            </div>
            <div class="field">
              <label for="as-etapa">Etapa *</label>
              <select id="as-etapa" name="etapa" required>
                ${ETAPAS.map((e) => `<option value="${e.key}">${esc(e.label)}</option>`).join("")}
              </select>
            </div>
            <div class="field">
              <label for="as-fecha">Fecha del Turno *</label>
              <input type="date" id="as-fecha" name="fechaTurno" value="${fechaActualLocalISO()}" required />
            </div>
            <div class="field">
              <label for="as-horas">Horas Planificadas *</label>
              <input type="number" step="0.5" min="0.5" id="as-horas" name="horasPlanificadas" value="8" required />
            </div>
            <div class="field">
              <label for="as-tipo">Tipo de Horas *</label>
              <select id="as-tipo" name="tipoHoras">
                <option value="ORDINARIAS">ORDINARIAS</option>
                <option value="EXTRAORDINARIAS">EXTRAORDINARIAS</option>
              </select>
            </div>
          </div>
        `;

        openFormModal(
          `Asignar Trabajador a OP #${idOP}`,
          formHtml,
          async (fd) => {
            const payload = {
              idTrabajador: Number(fd.get("idTrabajador")),
              etapa: fd.get("etapa"),
              area: null,
              fechaTurno: fd.get("fechaTurno"),
              horasPlanificadas: Number(fd.get("horasPlanificadas")),
              tipoHoras: fd.get("tipoHoras"),
            };
            await HRG_API.produccion.asignarPersonal(idOP, payload);
            toast("Trabajador asignado a la OP");
            gestionarPersonalOP(idOP);
          },
        );
      };
    } catch (err) {
      toast("Error al gestionar personal: " + err.message, true);
    }
  }

  async function abrirModalNuevaMaestra() {
    let peds = [];
    let catalogoProductos = [];
    let reservasActivas = new Map();
    try {
      const [pedidos, asignaciones, productos] = await Promise.all([
        HRG_API.pedidos.listar(),
        HRG_API.produccion.asignacionesActivas(),
        HRG_API.productos.listar(),
      ]);
      peds = pedidos;
      catalogoProductos = productos;
      (asignaciones || []).forEach((asignacion) =>
        reservasActivas.set(
          Number(asignacion.idDetalle),
          Number(asignacion.cantidadAsignada || 0),
        ),
      );
    } catch (err) {
      toast("Error: " + err.message, true);
      return;
    }

    const pedidosConPendientes = peds
      .map((p) => ({
        ...p,
        lineasPendientes: (p.detalles || [])
          .map((d) => ({
            ...d,
            pendiente: Math.max(
              0,
              Number(d.cantidad || 0) -
                Number(d.cantidadAtendida || 0) -
                (reservasActivas.get(Number(d.idDetalle)) || 0),
            ),
          }))
          .filter((d) => d.pendiente > 0),
      }))
      .filter(
        (p) =>
          p.lineasPendientes.length > 0 &&
          !["CANCELADO", "ANULADO", "COMPLETADO", "ENTREGADO"].includes(
            String(p.estado || "").toUpperCase(),
          ),
      );
    const productosPendientes = new Map();
    pedidosConPendientes.forEach((p) =>
      p.lineasPendientes.forEach((d) => {
        if (!productosPendientes.has(d.idProducto))
          productosPendientes.set(d.idProducto, {
            nombre: d.producto,
            sku: d.codigoSku,
          });
      }),
    );
    const prioridadHtml = [...productosPendientes.entries()]
      .map(
        ([id, p]) => `
      <label class="field" data-prioridad-producto="${id}" hidden>
        <span>Prioridad OP · ${esc(p.sku || "")} ${esc(p.nombre || "")}</span>
        <select name="prioridad-${id}"><option value="ALTA">Alta</option><option value="NORMAL" selected>Normal</option><option value="BAJA">Baja</option></select>
      </label>`,
      )
      .join("");

    const html = `
      <div class="form-grid">
        <div class="field">
          <label for="pmp-cod">Codigo PMP *</label>
          <input type="text" id="pmp-cod" name="codigo" value="PMP-${new Date().getFullYear()}-${Date.now().toString().slice(-3)}" required />
        </div>
        <div class="field">
          <label for="pmp-desc">Descripcion del programa *</label>
          <input type="text" id="pmp-desc" name="descripcion" placeholder="Ej. Campaña tolvas y chutes semana 42…" required />
        </div>
        <div class="field">
          <label for="pmp-prio">Prioridad general del plan *</label>
          <select id="pmp-prio" name="prioridad">
            <option value="ALTA">Alta</option>
            <option value="NORMAL" selected>Normal</option>
            <option value="BAJA">Baja</option>
          </select>
        </div>
        <div class="field">
          <label for="pmp-sec">Secuencia de Planta *</label>
          <input type="number" min="1" id="pmp-sec" name="secuencia" value="1" required />
        </div>
        <div class="field">
          <label for="pmp-ini">Fecha Inicio Planificada *</label>
          <input type="date" id="pmp-ini" name="fechaInicio" value="${fechaActualLocalISO()}" required />
        </div>
        <div class="field">
          <label for="pmp-obj">Fecha Objetivo de Entrega *</label>
          <input type="date" id="pmp-obj" name="fechaObjetivo" value="${fechaActualLocalISO()}" required />
        </div>
      </div>

      <h4 style="margin:18px 0 8px;">Pedidos pendientes para fabricar</h4>
      <p class="cell-sub" style="margin:0 0 12px;">Datos consultados de los pedidos actuales. Marca las líneas que entrarán a esta planificación; las líneas del mismo producto se consolidarán en una sola OP. Puedes programar solo una parte de la cantidad pendiente.</p>
      <p class="cell-sub" style="margin:0 0 12px;">Cada OP se crea con un único lote inicial; después podrás dividirlo desde el Plan Maestro.</p>
      <div class="form-grid" id="pmp-prioridades" style="margin-bottom:12px;">${prioridadHtml || '<p class="cell-sub">No hay productos pendientes.</p>'}</div>
      <div class="table-wrap" style="max-height:330px;overflow:auto;">
        <table class="data">
          <thead><tr><th>Incluir</th><th>Pedido / Cliente</th><th>Producto</th><th>Pendiente</th><th>Cantidad a fabricar</th></tr></thead>
          <tbody>${
            pedidosConPendientes
              .flatMap((p) =>
                p.lineasPendientes.map(
                  (d) => `
            <tr>
              <td><input class="pmp-seleccionar" type="checkbox" data-detalle="${d.idDetalle}" data-producto="${d.idProducto}" aria-label="Incluir línea del pedido ${esc(p.codigo)}" ${Math.floor(Number(d.pendiente)) < 1 ? "disabled" : ""}></td>
              <td><strong>${esc(p.codigo)}</strong><small class="cell-sub" style="display:block">${esc(p.cliente || "Cliente")}</small></td>
              <td><strong>${esc(d.codigoSku || "")}</strong><small class="cell-sub" style="display:block">${esc(d.producto || "Producto")}</small></td>
              <td>${num(d.pendiente)}</td>
              <td><input class="pmp-cantidad" type="number" min="1" max="${Math.floor(Number(d.pendiente))}" step="1" value="${Math.floor(Number(d.pendiente))}" data-detalle="${d.idDetalle}" data-producto="${d.idProducto}" disabled style="width:130px"></td>
            </tr>`,
                ),
              )
              .join("") ||
            '<tr><td colspan="5"><div class="empty-state">No hay cantidades pendientes en pedidos activos.</div></td></tr>'
          }</tbody>
        </table>
      </div>
      <h4 style="margin:20px 0 8px;">Producción adicional para stock</h4>
      <p class="cell-sub">Elige modelo y hasta qué fase debe recorrer la ruta. Si ese SKU ya está en las líneas de pedido, se agrupará en la misma OP.</p>
      <div class="form-grid" style="align-items:end;">
        <div class="field"><label for="pmp-stock-producto-buscar">Buscar producto *</label><input id="pmp-stock-producto-buscar" type="search" autocomplete="off" placeholder="Código o nombre..."><label for="pmp-stock-producto">Producto</label><select id="pmp-stock-producto">${catalogoProductos.map(p=>`<option value="${p.id}">${esc(p.sku)} · ${esc(p.nombre)}</option>`).join("")}</select></div>
        <div class="field"><label for="pmp-stock-modelo">Modelo *</label><select id="pmp-stock-modelo"><option value="">Cargando modelos…</option></select></div>
        <div class="field"><label for="pmp-stock-fase">Fase objetivo *</label><select id="pmp-stock-fase"><option value="HABILITADO">Habilitado</option><option value="PINTADO">Pintado</option><option value="ENSAMBLADO">Ensamblado</option></select></div>
        <div class="field"><label for="pmp-stock-cantidad">Unidades *</label><input id="pmp-stock-cantidad" type="number" min="1" step="1" value="1"></div>
        <button type="button" class="btn btn-secondary" id="pmp-stock-agregar">Agregar a stock</button>
      </div>
      <div id="pmp-stock-lista" class="cell-sub" style="margin-top:8px;">Aún no se agregó producción para stock.</div>
      <p id="pmp-resumen" class="cell-sub" style="margin-top:10px;">Selecciona las líneas que deseas incluir.</p>
    `;

    const stockProgramado = [];
    openFormModal("Nuevo Plan Maestro de Producción", html, async (fd) => {
      const seleccionadas = [
        ...document.querySelectorAll("#modalBody .pmp-seleccionar:checked"),
      ];
      if (!seleccionadas.length && stockProgramado.length === 0)
        throw new Error("Selecciona líneas de pedido o agrega producción para stock.");
      const porProducto = new Map();
      seleccionadas.forEach((check) => {
        const idDetalle = Number(check.dataset.detalle);
        const idProducto = Number(check.dataset.producto);
        const inputCantidad = document.querySelector(
          `#modalBody .pmp-cantidad[data-detalle="${idDetalle}"]`,
        );
        const cantidad = Number(inputCantidad?.value);
        const maximo = Number(inputCantidad?.max);
        if (!Number.isInteger(cantidad) || cantidad <= 0 || cantidad > maximo)
          throw new Error(
            "Las cantidades a fabricar deben ser enteras, mayores que cero y no superar lo pendiente del pedido.",
          );
        if (!porProducto.has(idProducto)) porProducto.set(idProducto, []);
        porProducto.get(idProducto).push({ idDetalle, cantidad });
      });
      const entradasPorProducto = new Map([...porProducto.entries()].map(([idProducto,asignaciones])=>[idProducto,{idProducto,asignaciones,modelos:[]} ]));
      for(const modelo of stockProgramado){
        if(!entradasPorProducto.has(modelo.idProducto))entradasPorProducto.set(modelo.idProducto,{idProducto:modelo.idProducto,asignaciones:[],modelos:[]});
        entradasPorProducto.get(modelo.idProducto).modelos.push({idModelo:modelo.idModelo,destino:"STOCK",faseObjetivoStock:modelo.faseObjetivoStock,cantidad:modelo.cantidad});
      }
      const payload = {
        codigo: fd.get("codigo")?.trim(),
        descripcion: fd.get("descripcion")?.trim(),
        prioridad: fd.get("prioridad"),
        secuencia: Number(fd.get("secuencia")),
        fechaInicio: fd.get("fechaInicio"),
        fechaObjetivo: fd.get("fechaObjetivo"),
        observacion: null,
        ordenes: [...entradasPorProducto.values()].map(
          ({idProducto, asignaciones,modelos}) => ({
            idProducto,
            prioridad: fd.get(`prioridad-${idProducto}`) || fd.get("prioridad"),
            tipoProduccion: "SERIE",
            asignaciones,
            modelos,
            lotes: [
              {
                codigo: `LOTE-${(productosPendientes.get(idProducto)?.sku || `PROD-${idProducto}`).replace(/[^A-Za-z0-9-]/g, "")}`,
                observacion:
                  "Lote inicial de la OP; se podrá dividir desde el PMP",
                cantidadStock: 0,
                asignaciones: asignaciones.map((a) => ({
                  idDetalle: a.idDetalle,
                  cantidad: a.cantidad,
                })),
              },
            ],
          }),
        ),
      };

      await HRG_API.produccion.crearMaestra(payload);
      toast("Plan Maestro de Producción creado exitosamente");
      renderActiveView();
    });

    const modal = document.getElementById("modalBody");
    const productoStock=modal.querySelector("#pmp-stock-producto"),buscarProductoStock=modal.querySelector("#pmp-stock-producto-buscar"),modeloStock=modal.querySelector("#pmp-stock-modelo"),faseStock=modal.querySelector("#pmp-stock-fase"),cantidadStock=modal.querySelector("#pmp-stock-cantidad"),listaStock=modal.querySelector("#pmp-stock-lista");
    let secuenciaModelosStock=0;
    const cargarModelosStock=async()=>{
      const secuencia=++secuenciaModelosStock,idProducto=Number(productoStock.value);
      if(!idProducto){modeloStock.innerHTML='<option value="">Busca y selecciona un producto</option>';modeloStock.disabled=true;return;}
      modeloStock.disabled=true;modeloStock.innerHTML='<option value="">Cargando modelos...</option>';
      try{
        const modelos=await HRG_API.ensamblaje.modelosPorProducto(idProducto);
        if(secuencia!==secuenciaModelosStock)return;
        modeloStock.innerHTML=modelos.map(m=>'<option value="'+m.id+'">'+esc(m.codigo)+' &middot; '+esc(m.nombre)+'</option>').join('')||'<option value="">Este producto no tiene modelos activos</option>';
        modeloStock.disabled=modelos.length===0;
      }catch(error){
        if(secuencia!==secuenciaModelosStock)return;
        modeloStock.innerHTML='<option value="">No se pudieron cargar modelos</option>';modeloStock.disabled=true;
        toast(error.message||"Error cargando modelos",true);
      }
    };
    const normalizarProductoStock=(valor)=>String(valor||"").normalize("NFD").replace(/[\u0300-\u036f]/g,"").toLocaleLowerCase("es-PE");
    buscarProductoStock.addEventListener("input",()=>{
      const termino=normalizarProductoStock(buscarProductoStock.value.trim());
      const anterior=productoStock.value;
      const filtrados=catalogoProductos.filter(p=>normalizarProductoStock(`${p.sku} ${p.nombre}`).includes(termino));
      productoStock.innerHTML=filtrados.map(p=>`<option value="${p.id}">${esc(p.sku)} · ${esc(p.nombre)}</option>`).join("")||'<option value="">Sin productos coincidentes</option>';
      productoStock.disabled=filtrados.length===0;
      if(filtrados.some(p=>String(p.id)===anterior)) productoStock.value=anterior;
      cargarModelosStock();
    });
    productoStock.addEventListener("change",cargarModelosStock);cargarModelosStock();
    const renderStockProgramado=()=>{
      listaStock.innerHTML=stockProgramado.length?stockProgramado.map((x,i)=>`<div style="display:flex;justify-content:space-between;padding:5px 0;border-bottom:1px solid var(--border)"><span>${esc(x.etiqueta)}</span><button type="button" class="icon-action pmp-stock-quitar" data-index="${i}">Quitar</button></div>`).join(""):"Aún no se agregó producción para stock.";
      listaStock.querySelectorAll(".pmp-stock-quitar").forEach(b=>b.addEventListener("click",()=>{stockProgramado.splice(Number(b.dataset.index),1);renderStockProgramado();}));
    };
    modal.querySelector("#pmp-stock-agregar").addEventListener("click",()=>{
      const idProducto=Number(productoStock.value),idModelo=Number(modeloStock.value),cantidad=Number(cantidadStock.value);
      if(!idProducto||!idModelo||!Number.isInteger(cantidad)||cantidad<=0){toast("Selecciona producto, modelo y una cantidad entera positiva.",true);return;}
      const faseObjetivoStock=faseStock.value,producto=catalogoProductos.find(p=>Number(p.id)===idProducto),modelo=modeloStock.selectedOptions[0]?.textContent||"";
      stockProgramado.push({idProducto,idModelo,cantidad,faseObjetivoStock,etiqueta:`${producto?.sku||"SKU"} · ${modelo} · ${cantidad} und hasta ${faseObjetivoStock}`});
      renderStockProgramado();
    });
    const actualizarSeleccion = () => {
      const checks = [...modal.querySelectorAll(".pmp-seleccionar")];
      const activos = new Set(
        checks.filter((c) => c.checked).map((c) => c.dataset.producto),
      );
      checks.forEach((c) => {
        const input = modal.querySelector(
          `.pmp-cantidad[data-detalle="${c.dataset.detalle}"]`,
        );
        if (input) input.disabled = !c.checked;
      });
      modal.querySelectorAll("[data-prioridad-producto]").forEach((label) => {
        label.hidden = !activos.has(label.dataset.prioridadProducto);
      });
      const unidades = checks
        .filter((c) => c.checked)
        .reduce(
          (s, c) =>
            s +
            Number(
              modal.querySelector(
                `.pmp-cantidad[data-detalle="${c.dataset.detalle}"]`,
              )?.value || 0,
            ),
          0,
        );
      const resumen = modal.querySelector("#pmp-resumen");
      if (resumen)
        resumen.textContent = `${checks.filter((c) => c.checked).length} línea(s) seleccionada(s), ${activos.size} OP(s) por producto y ${num(unidades)} unidad(es) programadas.`;
    };
    modal
      .querySelectorAll(".pmp-seleccionar, .pmp-cantidad")
      .forEach((el) => el.addEventListener("input", actualizarSeleccion));
    modal
      .querySelectorAll(".pmp-seleccionar")
      .forEach((el) => el.addEventListener("change", actualizarSeleccion));
    actualizarSeleccion();
  }

  async function abrirSimulacionCapacidad(idMaestra, codigo, opIds = [], totalPlan = 0) {
    const areas = [
      { etapa: "HABILITACION", etiqueta: "Habilitación", match: /habilit/ },
      { etapa: "MECANIZADO", etiqueta: "Mecanizado", match: /mecaniz/ },
      { etapa: "SOLDADURA", etiqueta: "Soldadura", match: /soldad/ },
      { etapa: "PINTURA", etiqueta: "Pintura", match: /pintur/ },
      { etapa: "ENSAMBLAJE", etiqueta: "Ensamblaje", match: /ensambl/ },
      { etapa: "DESPACHO", etiqueta: "Despacho", match: null },
    ];
    const progreso = areas.map((area) => ({ ...area, cantidad: 0 }));
    const html = `
      <p class="cell-sub" style="margin-top:0">La simulación descuenta el avance registrado en cada producto y etapa. Jornada normal: 48 horas semanales (5 días de 8.5 h y sábado 5.5 h).</p>
      <h4 style="margin:16px 0 8px">Avance por área</h4>
      <div id="simAvancePmp" style="display:grid;grid-template-columns:repeat(3,minmax(0,1fr));gap:8px"></div>
      <h4 style="margin:18px 0 8px">Personal disponible por área</h4>
      <div id="simPersonalPmp" style="display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:10px"></div>
      <div class="field" style="margin-top:12px;max-width:360px"><label for="sim-horas-semana">Horas normales disponibles por persona esta semana</label><input type="number" id="sim-horas-semana" min="1" max="168" value="48" required><small class="cell-sub">Ajusta este valor si hay feriados o menos horas disponibles. Se aplica a todas las áreas.</small></div>
      <button type="button" class="btn btn-primary" id="btnEjecutarSimPmp" style="width:auto;margin-top:12px;">Ejecutar simulación</button>
      <div id="simResultadoPmp" style="margin-top:18px;"></div>
    `;
    openDetailDrawer(`Simulación de capacidad · ${codigo}`, html);
    const avanceBox = document.getElementById("simAvancePmp");
    const personalBox = document.getElementById("simPersonalPmp");
    showLoading(personalBox, "Cargando personal activo por área…");
    avanceBox.innerHTML = areas.map((area) => `<div style="padding:10px;border:1px solid var(--border);border-radius:8px;background:var(--surface-muted,#f8fafc)"><small class="cell-sub">${area.etiqueta}</small><strong style="display:block;font-size:18px;margin-top:3px" data-avance-etapa="${area.etapa}">0 / ${num(totalPlan)} <small>und</small></strong></div>`).join("");

    try {
      const [trabajadores, ...listasAvances] = await Promise.all([
        HRG_API.trabajadores.listar("", true),
        ...opIds.map((id) => HRG_API.produccion.avances(id)),
      ]);
      for (const avance of listasAvances.flat()) {
        const tarjeta = progreso.find((area) => area.etapa === String(avance.etapa || "").toUpperCase());
        if (tarjeta) tarjeta.cantidad += Number(avance.cantidad || 0);
      }
      progreso.forEach((area) => {
        const elemento = avanceBox.querySelector(`[data-avance-etapa="${area.etapa}"]`);
        if (elemento) elemento.innerHTML = `${num(area.cantidad)} / ${num(totalPlan)} <small>und</small>`;
      });

      personalBox.innerHTML = areas.map((area) => {
        const asignados = area.etapa === "DESPACHO"
          ? []
          : trabajadores.filter((trabajador) => area.match.test(String(trabajador.area || "").normalize("NFD").replace(/[\u0300-\u036f]/g, "").toLowerCase()));
        const cantidad = area.etapa === "DESPACHO" ? 1 : asignados.length;
        return `<label class="field" style="margin:0;padding:10px;border:1px solid var(--border);border-radius:8px;background:var(--surface-muted,#f8fafc)"><span style="display:flex;justify-content:space-between;align-items:center;gap:8px"><strong>${area.etiqueta}</strong><span class="badge neutral">${cantidad} ${cantidad === 1 ? "persona" : "personas"}</span></span><input type="number" class="sim-trabajadores-etapa" data-etapa="${area.etapa}" min="0" value="${cantidad}" ${area.etapa === "DESPACHO" ? "readonly" : ""} style="margin-top:8px"><small class="cell-sub" style="display:block;margin-top:5px">${area.etapa === "DESPACHO" ? "Dotación fija" : asignados.map((t) => esc(`${t.nombres} ${t.apellidos}`)).join(", ") || "Sin personal activo asignado"}</small></label>`;
      }).join("");
    } catch (err) {
      personalBox.innerHTML = `<div class="error-box" style="grid-column:1/-1">No se pudo cargar el personal o los avances: ${esc(err.message)}</div>`;
    }

    document.getElementById("btnEjecutarSimPmp").onclick = async () => {
      const horasSemana = Number(document.getElementById("sim-horas-semana").value);
      if (!Number.isFinite(horasSemana) || horasSemana <= 0) {
        toast("Ingresa las horas semanales disponibles por persona.", true);
        return;
      }
      const resBox = document.getElementById("simResultadoPmp");
      showLoading(resBox, "Calculando carga y ruta crítica…");
      try {
        const res = await HRG_API.produccion.simularCapacidad(idMaestra, {
          horasSemana,
          capacidades: [...personalBox.querySelectorAll(".sim-trabajadores-etapa")].map((input) => ({
            etapa: input.dataset.etapa,
            trabajadoresDisponibles: Number(input.value || 0),
          })),
        });
        const filas = (res.etapas || []).map((etapa, index) => {
          const nombre = areas.find((area) => area.etapa === etapa.etapa)?.etiqueta || etapa.etapa;
          return `<details ${index === 0 ? "open" : ""} style="border:1px solid var(--border);border-radius:8px;padding:10px 12px;margin-top:8px"><summary style="cursor:pointer;font-weight:600">${esc(nombre)} · ${num(etapa.horasHombreEstimadas)} h pendientes · ${etapa.trabajadoresDisponibles} personas</summary><div class="table-wrap" style="margin-top:10px"><table class="data"><thead><tr><th>Horas requeridas</th><th>Personal actual</th><th>Horas extra totales para cumplir el plazo</th><th>Personal adicional sin horas extra</th></tr></thead><tbody><tr><td>${num(etapa.horasHombreEstimadas)} h</td><td>${etapa.trabajadoresDisponibles} personas</td><td>${Number(etapa.horasExtraTotales) > 0 ? `${num(etapa.horasExtraTotales)} h` : "0 h"}</td><td>${etapa.trabajadoresAdicionales > 0 ? `+${etapa.trabajadoresAdicionales} personas` : "0"}</td></tr></tbody></table></div></details>`;
        }).join("");
        resBox.innerHTML = `<div class="info-card"><div><strong>Evaluación de esta semana · ${num(res.horasSemana)} horas disponibles por persona</strong><p>Las horas extra muestran el trabajo que supera la capacidad normal del equipo de cada área esta semana. El personal adicional es una alternativa sin horas extra.</p>${res.requiereHorasExtraOPersonalAdicional ? '<span class="badge danger">Hay áreas que exceden la capacidad semanal</span>' : '<span class="badge ok">La carga cabe en la capacidad semanal actual</span>'}</div></div><h4 style="margin:16px 0 6px">Detalle de capacidad por área</h4>${filas}`;
      } catch (err) {
        showError(resBox, err.message);
      }
    };
  }

  // =========================================================
  // VISTA 9: PEDIDOS DE CLIENTES
  // =========================================================
    return Object.freeze({
      render: renderProduccion,
      iniciar: iniciarOrdenProduccion,
      abrirAvance: abrirModalAvanceOP,
      verAvances: verAvancesOP,
      gestionarPersonal: gestionarPersonalOP
    });
  }

  window.HRG_PRODUCTION_SCREEN = Object.freeze({ create: createProductionScreen });
})();
