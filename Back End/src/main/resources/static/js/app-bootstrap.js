/** Punto de entrada del dashboard: el módulo de aplicación registra sus vistas y
 * este archivo coordina el arranque del navegador cuando el DOM está listo. */
(() => {
  'use strict';

  function startDashboard() {
    const app = window.HRG_APP;
    if (!app || typeof app.initialize !== 'function') {
      console.error('No se pudo iniciar HRG: falta el módulo principal de la aplicación.');
      return;
    }
    app.initialize();
  }

  if (document.readyState === 'loading') {
    document.addEventListener('DOMContentLoaded', startDashboard, { once: true });
  } else {
    startDashboard();
  }
})();
