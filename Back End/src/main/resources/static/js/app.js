/**
 * HRG Construmet — Frontend Operativo de Gestión de Planta
 * Conectado exclusivamente a la API REST de Spring Boot / JPA.
 * Cero datos mock, cero fallbacks en localStorage, cero emojis/mojibake.
 */

(() => {
  "use strict";

  // =========================================================
  // CONSTANTES Y CONFIGURACIÓN DEL NEGOCIO
  // =========================================================
  const ETAPAS = [
    { key: "HABILITACION", label: "Habilitación", col: "teh", dto: "habilitado" },
    { key: "MECANIZADO", label: "Mecanizado", col: "tem", dto: "mecanizado" },
    { key: "SOLDADURA", label: "Soldadura", col: "tes", dto: "soldadura" },
    { key: "PINTURA", label: "Pintura", col: "tep", dto: "pintura" },
    { key: "ENSAMBLAJE", label: "Ensamblaje", col: "tee", dto: "ensamblaje" },
    { key: "DESPACHO", label: "Despacho", col: "ted", dto: "despacho" },
  ];

  const state = {
    activeView: "inicio",
    session: null,
    confirmCallback: null,
  };

  // =========================================================
  // UTILIDADES GENERALES
  // =========================================================
  const { escapeHtml: esc, money, number: num, date: dateFmt, dateTime: dateTimeFmt } = window.HRG_FORMAT;

  const { toast, statusBadge, showLoading, showError, showConfirm } = window.HRG_UI_FEEDBACK;

  // Modales generales
  const { openFormModal, closeFormModal, openDetailDrawer, closeDetailDrawer } = window.HRG_MODAL_MANAGER;

  // =========================================================
  // NAVEGACIÓN Y ENRUTAMIENTO
  // =========================================================
  const navigate = window.HRG_NAVIGATION.create({ state, render: renderActiveView });

  const screens = new Map();
  const screenPromises = new Map();
  const scriptPromises = new Map();
  const lazyScreens = Object.freeze({
    productos: { src: "js/controllers/products-screen-controller.js", global: "HRG_PRODUCTS_SCREEN", dependencies: ["js/models/bom-cost-model.js", "js/views/material-picker-view.js"] },
    compras: { src: "js/controllers/purchases-screen-controller.js", global: "HRG_PURCHASES_SCREEN" },
    proveedores: { src: "js/controllers/suppliers-screen-controller.js", global: "HRG_SUPPLIERS_SCREEN" },
    almacen: { src: "js/controllers/inventory-screen-controller.js", global: "HRG_INVENTORY_SCREEN", dependencies: ["js/inventario-model.js"] },
    registroInv: { src: "js/controllers/inventory-records-screen-controller.js", global: "HRG_INVENTORY_RECORDS_SCREEN", dependencies: ["js/views/registro-inventario-view.js"] },
    produccion: { src: "js/controllers/production-screen-controller.js", global: "HRG_PRODUCTION_SCREEN", views: ["js/views/production-inventory-view.js", "js/views/production-records-view.js"] },
    pedidos: { src: "js/controllers/orders-screen-controller.js", global: "HRG_ORDERS_SCREEN" },
    clientes: { src: "js/controllers/clients-screen-controller.js", global: "HRG_CLIENTS_SCREEN" },
    personal: { src: "js/controllers/workers-screen-controller.js", global: "HRG_WORKERS_SCREEN" },
    usuarios: { src: "js/controllers/user-admin-screen-controller.js", global: "HRG_USER_ADMIN_SCREEN" },
    reportes: { src: "js/controllers/reports-screen-controller.js", global: "HRG_REPORTS_SCREEN" },
  });

  function loadScript(src) {
    if (scriptPromises.has(src)) return scriptPromises.get(src);
    const promise = new Promise((resolve, reject) => {
      const script = document.createElement("script");
      script.src = `${src}?v=20261020-notas-v2`;
      script.async = true;
      script.onload = resolve;
      script.onerror = () => {
        script.remove();
        reject(new Error(`No se pudo cargar el módulo ${src}.`));
      };
      document.head.append(script);
    });
    scriptPromises.set(src, promise);
    promise.catch(() => scriptPromises.delete(src));
    return promise;
  }

  function screenContext(view) {
    const common = { HRG_API, esc, num, toast, statusBadge, showLoading, showError, showConfirm, openFormModal, renderActiveView, state, downloadCsv: window.HRG_FILE_DOWNLOAD.csv };
    switch (view) {
      case "productos": return { ...common, ETAPAS, money, closeFormModal, openDetailDrawer, closeDetailDrawer };
      case "compras": return { ...common, money, dateFmt, openDetailDrawer, closeDetailDrawer };
      case "proveedores": return common;
      case "almacen": return { ...common, money, dateTimeFmt, openDetailDrawer };
      case "registroInv": return { ...common, dateTimeFmt };
      case "produccion": return { ...common, ETAPAS, dateFmt, closeFormModal, openDetailDrawer, closeDetailDrawer };
      case "pedidos": return { ...common, dateFmt, dateTimeFmt, openDetailDrawer };
      case "clientes":
      case "personal": return { ...common, dateFmt };
      case "usuarios": return common;
      case "reportes": return { ...common, money, dateFmt, dateTimeFmt };
      default: throw new Error(`No existe el módulo de la vista ${view}.`);
    }
  }

  async function getScreen(view) {
    if (screens.has(view)) return screens.get(view);
    if (screenPromises.has(view)) return screenPromises.get(view);
    const config = lazyScreens[view];
    if (!config) throw new Error(`No existe el módulo de la vista ${view}.`);
    const promise = Promise.all([config.src, ...(config.views || []), ...(config.dependencies || [])].map(loadScript))
      .then(() => {
        const factory = window[config.global];
        if (!factory || typeof factory.create !== "function") throw new Error(`El módulo ${view} no registró su controlador.`);
        const screen = factory.create(screenContext(view));
        screens.set(view, screen);
        return screen;
      });
    screenPromises.set(view, promise);
    try { return await promise; }
    catch (error) { screenPromises.delete(view); throw error; }
  }

  async function renderActiveView() {
    const root = document.getElementById("viewContent");
    const view = state.activeView;
    if (view === "inicio") return renderInicio(root);
    if (view === "inventarioProduccion" || view === "registrosProduccion") {
      showLoading(root, "Cargando módulo…");
      try {
        const file = view === "inventarioProduccion" ? "js/views/production-inventory-view.js" : "js/views/production-records-view.js";
        await loadScript(file);
        if (state.activeView !== view) return;
        return view === "inventarioProduccion"
          ? await window.HRGProductionInventoryView.render(root, navigate)
          : await window.HRGProductionRecordsView.render(root, navigate);
      } catch (error) {
        if (state.activeView === view) showError(root, error.message, renderActiveView);
        return;
      }
    }
    try {
      showLoading(root, "Cargando módulo…");
      const screen = await getScreen(view);
      if (state.activeView !== view) return;
      return await screen.render(root);
    } catch (error) {
      if (state.activeView === view) showError(root, error.message, renderActiveView);
    }
  }

  async function refreshCurrentView() {
    const button = document.getElementById("refreshDataBtn");
    if (button?.disabled) return;
    if (button) {
      button.disabled = true;
      button.dataset.originalText = button.textContent.trim();
      button.textContent = "Actualizando…";
    }
    HRG_API.cache.clear();
    screens.get("almacen")?.invalidateCache();
    try {
      await renderActiveView();
    } finally {
      if (button) {
        button.disabled = false;
        button.textContent = button.dataset.originalText || "Actualizar datos";
      }
    }
  }

  // =========================================================
  // VISTA 1: PRINCIPAL (INICIO)
  // =========================================================
  function renderInicio(container) {
    container.innerHTML = `
      <div class="view-head">
        <div class="heading">
          <div class="view-icon">
            <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M3 9l9-7 9 7v11a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z"></path><polyline points="9 22 9 12 15 12 15 22"></polyline></svg>
          </div>
          <div>
            <h2>Centro de Operaciones de Planta</h2>
            <p>Sistema integral para la fabricación y control metalmecánico de HRG Construmet.</p>
          </div>
        </div>
      </div>

      <div class="info-card">
        <svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2">
          <circle cx="12" cy="12" r="10"></circle><line x1="12" y1="16" x2="12" y2="12"></line><line x1="12" y1="8" x2="12.01" y2="8"></line>
        </svg>
        <div>
          <strong>Módulos operativos en línea</strong>
          <p>La pantalla de inicio se mantiene limpia sin indicadores simulados. Puedes navegar directamente a los módulos operativos desde la barra lateral o mediante los accesos directos inferiores.</p>
        </div>
      </div>

      <div class="stat-grid" style="grid-template-columns: repeat(3, 1fr);">
        <div class="stat-card blueprint" style="cursor: pointer;" onclick="HRG_APP.navigate('productos')">
          <div class="top">
            <span class="label">Catálogo y BOM</span>
            <div class="ico-badge blueprint">
              <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><rect x="3" y="3" width="7" height="7"></rect><rect x="14" y="3" width="7" height="7"></rect><rect x="14" y="14" width="7" height="7"></rect><rect x="3" y="14" width="7" height="7"></rect></svg>
            </div>
          </div>
          <div class="value" style="font-size: 20px;">Productos</div>
          <div class="delta up">Estructuras y tiempos estándar</div>
          <div class="accent-bar"></div>
        </div>

        <div class="stat-card amber" style="cursor: pointer;" onclick="HRG_APP.navigate('almacen')">
          <div class="top">
            <span class="label">Control de Stock</span>
            <div class="ico-badge amber">
              <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M21 16V8a2 2 0 0 0-1-1.73l-7-4a2 2 0 0 0-2 0l-7 4A2 2 0 0 0 3 8v8a2 2 0 0 0 1 1.73l7 4a2 2 0 0 0 2 0l7-4A2 2 0 0 0 21 16z"></path></svg>
            </div>
          </div>
          <div class="value" style="font-size: 20px;">Almacén</div>
          <div class="delta up">Materia prima y kardex oficial</div>
          <div class="accent-bar"></div>
        </div>

        <div class="stat-card ok" style="cursor: pointer;" onclick="HRG_APP.navigate('produccion')">
          <div class="top">
            <span class="label">Programación de Planta</span>
            <div class="ico-badge ok">
              <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M14.7 6.3a1 1 0 0 0 0 1.4l1.6 1.6a1 1 0 0 0 1.4 0l3.77-3.77a6 6 0 0 1-7.94 7.94l-6.91 6.91a2.12 2.12 0 0 1-3-3l6.91-6.91a6 6 0 0 1 7.94-7.94l-3.76 3.76z"></path></svg>
            </div>
          </div>
          <div class="value" style="font-size: 20px;">Producción</div>
          <div class="delta up">Órdenes maestras y avances</div>
          <div class="accent-bar"></div>
        </div>
      </div>
    `;
  }

  // =========================================================
  // Utilidades compartidas para tablas responsivas
  // =========================================================
  function etiquetarCeldasDeTablas(root) {
    root.querySelectorAll("table.data").forEach((table) => {
      const labels = Array.from(table.querySelectorAll("thead th"), (th) =>
        th.textContent.trim(),
      );
      table.querySelectorAll("tbody tr").forEach((row) => {
        Array.from(row.cells).forEach((cell, index) => {
          if (cell.colSpan === 1 && labels[index])
            cell.dataset.label = labels[index];
        });
      });
    });
  }

  function prepararTablasResponsivas() {
    const roots = ["viewContent", "detailBody", "modalBody"]
      .map((id) => document.getElementById(id))
      .filter(Boolean);
    roots.forEach((root) => {
      etiquetarCeldasDeTablas(root);
      new MutationObserver(() => etiquetarCeldasDeTablas(root)).observe(root, {
        childList: true,
        subtree: true,
      });
    });
  }

  function initialize() {
    prepararTablasResponsivas();
    window.addEventListener("hrg:api-cache-invalidated", (event) => {
      const prefixes = event.detail?.prefixes || [];
      if (prefixes.includes("/api/inventario")) screens.get("almacen")?.invalidateCache();
    });
    // 1. Manejo de sesión de usuario en topbar
    try {
      const sessionData = sessionStorage.getItem("hrg_session");
      if (sessionData) {
        state.session = JSON.parse(sessionData);
        const nameEl = document.getElementById("userName");
        const roleEl = document.getElementById("userRole");
        const avatarEl = document.getElementById("userAvatar");
        if (nameEl)
          nameEl.textContent =
            state.session.trabajador || state.session.nombreUsuario;
        if (roleEl) roleEl.textContent = state.session.rol || "Sesión activa";
        if (avatarEl) {
          const initials = (
            state.session.trabajador ||
            state.session.nombreUsuario ||
            "HR"
          )
            .split(" ")
            .map((w) => w[0])
            .slice(0, 2)
            .join("")
            .toUpperCase();
          avatarEl.textContent = initials || "HR";
        }
      } else {
        const nameEl = document.getElementById("userName");
        const roleEl = document.getElementById("userRole");
        if (nameEl) nameEl.textContent = "Usuario sin sesión";
        if (roleEl) roleEl.textContent = "Acceso directo";
      }
    } catch {}

    // 2. Navegación
    document.querySelectorAll(".nav-link[data-view]").forEach((a) => {
      a.addEventListener("click", (e) => {
        e.preventDefault();
        document.getElementById("sidebar")?.classList.remove("open");
        document.body.classList.remove("nav-open");
        navigate(a.dataset.view);
      });
    });

    const menuBtn = document.getElementById("menuBtn");
    if (menuBtn) {
      menuBtn.addEventListener("click", () => {
        const open =
          document.getElementById("sidebar")?.classList.toggle("open") || false;
        document.body.classList.toggle("nav-open", open);
      });
    }

    document.addEventListener("click", (event) => {
      const sidebar = document.getElementById("sidebar");
      if (
        !document.body.classList.contains("nav-open") ||
        sidebar?.contains(event.target) ||
        menuBtn?.contains(event.target)
      )
        return;
      sidebar?.classList.remove("open");
      document.body.classList.remove("nav-open");
    });

    const logoutBtn = document.getElementById("logoutBtn");
    if (logoutBtn) {
      logoutBtn.addEventListener("click", (e) => {
        e.preventDefault();
        sessionStorage.removeItem("hrg_session");
        window.location.href = "index.html";
      });
    }

    document
      .getElementById("refreshDataBtn")
      ?.addEventListener("click", refreshCurrentView);

    // 3. Modales
    document
      .querySelectorAll("[data-close-modal]")
      .forEach((b) => b.addEventListener("click", closeFormModal));
    document
      .querySelectorAll("[data-close-detail]")
      .forEach((b) => b.addEventListener("click", closeDetailDrawer));
    const modalOverlay = document.getElementById("modalOverlay");
    if (modalOverlay) {
      modalOverlay.addEventListener("click", (e) => {
        if (e.target === modalOverlay) closeFormModal();
      });
    }
    const detailOverlay = document.getElementById("detailOverlay");
    if (detailOverlay) {
      detailOverlay.addEventListener("click", (e) => {
        if (e.target === detailOverlay) closeDetailDrawer();
      });
    }

    // 4. Verificación de conectividad backend
    const connPill = document.getElementById("connectionStatus");
    HRG_API.inventario
      .listar("", "", "", 0, 1)
      .then(() => {
        if (connPill) connPill.textContent = "Backend Conectado (MySQL 8.4)";
      })
      .catch((err) => {
        if (connPill) connPill.textContent = "Sin conexión backend (8080)";
      });

    // 5. Cargar vista inicial
    renderActiveView();
  }

  // Exportar utilidades para acciones globales en tablas/modales
  window.HRG_APP = {
    initialize,
    navigate,
    drawerKardex: (id, cod, nom, und, p) => screens.get("almacen")?.abrirKardex(id, cod, nom, und, p),
    recibirLineaOC: (idOC, idDet, pend, pEst) => screens.get("compras")?.recibirLinea(idOC, idDet, pend, pEst),
    confirmarCompraLinea: (...args) => screens.get("compras")?.confirmarLinea(...args),
    iniciarOP: (idOP, nom) => screens.get("produccion")?.iniciar(idOP, nom),
    abrirAvanceOP: (idOP, lotes) => screens.get("produccion")?.abrirAvance(idOP, lotes),
    verAvancesOP: (idOP) => screens.get("produccion")?.verAvances(idOP),
    gestionarPersonalOP: (idOP) => screens.get("produccion")?.gestionarPersonal(idOP),
    cancelarPersonalOP: (idOP, idAsig) => {
      showConfirm(
        "Cancelar Asignación",
        "¿Deseas cancelar la asignación de este trabajador a la orden?",
        async () => {
          try {
            await HRG_API.produccion.cancelarPersonal(idOP, idAsig);
            toast("Asignación cancelada");
            screens.get("produccion")?.gestionarPersonal(idOP);
          } catch (err) {
            toast("Error al cancelar: " + err.message, true);
          }
        },
      );
    },
  };
})();
