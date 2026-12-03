/** Mensajes y estados visuales comunes del dashboard. */
(() => {
  'use strict';

  const esc = window.HRG_FORMAT.escapeHtml;
  let confirmCallback = null;

  function toast(msg, isError = false) {
    const toastEl = document.getElementById('toast');
    const toastMsg = document.getElementById('toastMsg');
    if (!toastEl || !toastMsg) return;
    toastMsg.textContent = msg;
    toastEl.classList.toggle('error', isError);
    toastEl.classList.add('show');
    clearTimeout(window.hrgToastTimer);
    window.hrgToastTimer = setTimeout(() => toastEl.classList.remove('show'), 3500);
  }

  function statusBadge(status) {
    if (!status) return '<span class="badge neutral">—</span>';
    const value = String(status).trim().toUpperCase();
    const labels = {
      ACTIVO:['ok','Activo'], INACTIVO:['danger','Inactivo'], BORRADOR:['neutral','Borrador'],
      ENVIADA:['warn','Enviada'], PARCIAL:['warn','Parcial'], COMPLETADA:['ok','Completada'],
      CANCELADA:['danger','Cancelada'], REGISTRADO:['neutral','Registrado'], EN_PRODUCCION:['warn','En Producción'],
      EN_PROCESO:['warn','En Proceso'], PROGRAMADA:['neutral','Programada'], PROGRAMADO:['neutral','Programado'],
      ENTREGADO:['ok','Entregado'], PRESENTE:['ok','Presente'], FALTA:['danger','Falta'], PERMISO:['warn','Permiso'],
      VACACIONES:['neutral','Vacaciones'], DESCANSO:['neutral','Descanso'], AJUSTE_ENTRADA:['ok','Entrada (Ajuste)'],
      AJUSTE_SALIDA:['warn','Salida (Ajuste)'], ENTRADA_COMPRA:['ok','Entrada (Compra)'],
      SALIDA_PRODUCCION:['danger','Salida (Producción)'], CONSUMO_PINTURA:['warn','Consumo (Pintura)'],
      SALIDA_ENSAMBLE:['danger','Consumo (Ensamblaje)'], ENTRADA_PRODUCCION:['ok','Entrada (Producción)'],
      DEVOLUCION:['blueprint','Devolución'], ANULADO:['danger','Anulado']
    };
    const [tone, label] = labels[value] || ['neutral', value.replace(/_/g, ' ')];
    return `<span class="badge ${tone}">${esc(label)}</span>`;
  }

  function showLoading(container, text = 'Cargando datos desde el servidor…') {
    container.innerHTML = `<div class="loading-box"><div class="spinner"></div><span>${esc(text)}</span></div>`;
  }

  function showError(container, errorMsg, onRetry) {
    container.innerHTML = `<div class="error-box"><svg width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" style="flex-shrink:0;"><circle cx="12" cy="12" r="10"></circle><line x1="12" y1="8" x2="12" y2="12"></line><line x1="12" y1="16" x2="12.01" y2="16"></line></svg><div><h4>Error de comunicación con el servidor</h4><p>${esc(errorMsg || 'No se pudieron recuperar los datos.')}</p>${onRetry ? '<button class="btn-secondary" id="hrgRetryBtn" type="button">Reintentar conexión</button>' : ''}</div></div>`;
    if (onRetry) container.querySelector('#hrgRetryBtn')?.addEventListener('click', onRetry);
  }

  function showConfirm(title, message, onAccept) {
    const overlay = document.getElementById('confirmOverlay');
    const titleEl = document.getElementById('confirmTitle');
    const msgEl = document.getElementById('confirmMessage');
    const acceptBtn = document.getElementById('confirmAcceptBtn');
    const cancelBtn = document.getElementById('confirmCancelBtn');
    const closeBtn = document.getElementById('confirmCloseBtn');
    if (!overlay || !titleEl || !msgEl || !acceptBtn || !cancelBtn || !closeBtn) {
      if (window.confirm(message)) Promise.resolve().then(onAccept).catch(err => toast(err.message || 'No se pudo completar la operación.', true));
      return;
    }
    titleEl.textContent = title;
    msgEl.textContent = message;
    confirmCallback = onAccept;
    overlay.classList.toggle('modal-nested', document.getElementById('detailOverlay')?.classList.contains('open') === true);
    overlay.classList.add('open');
    const close = () => {
      overlay.classList.remove('open', 'modal-nested');
      confirmCallback = null;
    };
    acceptBtn.onclick = async () => {
      const callback = confirmCallback;
      if (!callback || acceptBtn.disabled) return;
      const originalText = acceptBtn.textContent;
      acceptBtn.disabled = cancelBtn.disabled = closeBtn.disabled = true;
      acceptBtn.textContent = 'Procesando…';
      try { await callback(); close(); }
      catch (err) { toast(err.message || 'No se pudo completar la operación.', true); }
      finally {
        acceptBtn.disabled = cancelBtn.disabled = closeBtn.disabled = false;
        acceptBtn.textContent = originalText;
      }
    };
    cancelBtn.onclick = close;
    closeBtn.onclick = close;
  }

  window.HRG_UI_FEEDBACK = Object.freeze({ toast, statusBadge, showLoading, showError, showConfirm });
})();
