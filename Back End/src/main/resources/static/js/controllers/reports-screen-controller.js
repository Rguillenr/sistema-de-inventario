/** Feature screen module: reports screen controller. */
(() => {
  'use strict';

  function createScreen(context) {
    const { HRG_API, esc, money, num, dateFmt, dateTimeFmt, toast, statusBadge, showLoading, showError } = context;

    function renderReportes(container) {
        container.innerHTML = `
          <div class="view-head">
            <div class="heading">
              <div class="view-icon">
                <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><line x1="18" y1="20" x2="18" y2="10"></line><line x1="12" y1="20" x2="12" y2="4"></line><line x1="6" y1="20" x2="6" y2="14"></line></svg>
              </div>
              <div>
                <h2>Reportes y Estadísticas de Planta</h2>
                <p>Módulo analítico en preparación.</p>
              </div>
            </div>
          </div>
    
          <div class="info-card">
            <svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2">
              <circle cx="12" cy="12" r="10"></circle><line x1="12" y1="16" x2="12" y2="12"></line><line x1="12" y1="8" x2="12.01" y2="8"></line>
            </svg>
            <div>
              <strong>Módulo en Preparación</strong>
              <p>
                Esta pantalla se mantiene intencionalmente limpia en la etapa actual. La consolidación de métricas analíticas e indicadores históricos se integrará en una fase posterior.
              </p>
              <p style="margin-top:4px;">
                Conforme a las directrices del proyecto, no se incluye exportación a Excel.
              </p>
            </div>
          </div>
        `;
      }
    
      // =========================================================
      // INICIALIZACIÓN DE LA APLICACIÓN
      // =========================================================

    return {
      render: renderReportes
    };
  }

  window.HRG_REPORTS_SCREEN = { create: createScreen };
})();
