/** Navegación de vistas del dashboard; el render concreto sigue perteneciendo a cada pantalla. */
(() => {
  'use strict';

  const titles = Object.freeze({
    inicio: ['Principal', 'Centro de control y estado de planta'],
    productos: ['Catálogo de Productos', 'Estructuras fabricadas, componentes BOM y tiempos estándar'],
    compras: ['Órdenes de Compra', 'Abastecimiento de materiales, recepción parcial e incremento de stock'],
    proveedores: ['Directorio de Proveedores', 'Razón social, RUC y canales directos de contacto'],
    almacen: ['Almacén e Inventario General', 'Materia prima, suministros y kardex oficial de movimientos'],
    inventarioProduccion: ['Inventario de Producción', 'Saldos de productos habilitados, pintados y ensamblados'],
    registrosProduccion: ['Registros de Producción', 'Historial de avances, fases y despachos'],
    produccion: ['Órdenes de Producción', 'Órdenes maestras, OPs consolidadas, lotes y avances de planta'],
    pedidos: ['Pedidos de Clientes', 'Demanda comercial, cantidades comprometidas y atención'],
    clientes: ['Directorio de Clientes', 'Empresas clientes, RUC y contactos comerciales'],
    personal: ['Ficha de Trabajadores', 'Padrón de personal técnico y áreas operativas'],
    usuarios: ['Gestión de Usuarios', 'Cuentas, trabajadores asociados y contraseñas'],
    registroInv: ['Registro de Inventario', 'Consumos, movimientos y entregas por operario'],
    reportes: ['Reportes y Estadísticas', 'Vista de consolidación histórica']
  });

  function crear({ state, render }) {
    return (viewKey, params = null) => {
      state.activeView = viewKey;
      state.navigationParams = params;
      document.querySelectorAll('.nav-link[data-view]').forEach(link => {
        link.classList.toggle('active', link.dataset.view === viewKey);
      });
      const [title, subtitle] = titles[viewKey] || ['HRG Construmet', 'Gestión de planta'];
      document.getElementById('topbarTitle').textContent = title;
      document.getElementById('topbarSub').textContent = subtitle;
      document.getElementById('sidebar').classList.remove('open');
      document.body.classList.remove('nav-open');
      document.getElementById('mainContent').scrollTo({ top: 0, behavior: 'smooth' });
      render();
    };
  }

  window.HRG_NAVIGATION = Object.freeze({ create: crear });
})();
