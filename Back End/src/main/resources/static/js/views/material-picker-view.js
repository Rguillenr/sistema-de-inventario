/** Selector amplio de materiales para formularios de producto. */
(() => {
  'use strict';

  function escapeHtml(value) {
    return String(value ?? '').replace(/[&<>"']/g, char => ({
      '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;'
    })[char]);
  }

  function open({ items = [], selectedId = '', onSelect = () => {} }) {
    document.querySelector('.material-picker-overlay')?.remove();
    const overlay = document.createElement('div');
    overlay.className = 'material-picker-overlay';
    overlay.innerHTML = `
      <section class="material-picker-dialog" role="dialog" aria-modal="true" aria-labelledby="materialPickerTitle">
        <header class="material-picker-head">
          <div><h2 id="materialPickerTitle">Seleccionar material</h2><p>Busca por código o descripción y selecciona el artículo que se usará en el producto.</p></div>
          <button type="button" class="material-picker-close" aria-label="Cerrar selector">×</button>
        </header>
        <div class="material-picker-search-wrap">
          <label for="materialPickerSearch">Código o descripción</label>
          <input id="materialPickerSearch" type="search" autocomplete="off" placeholder="Ej.: AB-14 o abrazadera…" />
          <span class="material-picker-count" aria-live="polite"></span>
        </div>
        <div class="material-picker-results" role="listbox" aria-label="Materiales disponibles"></div>
        <footer class="material-picker-foot"><span>Haz clic en un material para agregarlo al producto.</span><button type="button" class="btn-secondary material-picker-cancel">Cancelar</button></footer>
      </section>`;
    document.body.append(overlay);

    const search = overlay.querySelector('#materialPickerSearch');
    const results = overlay.querySelector('.material-picker-results');
    const count = overlay.querySelector('.material-picker-count');
    const close = () => {
      document.removeEventListener('keydown', onKeyDown);
      overlay.remove();
    };
    const onKeyDown = event => { if (event.key === 'Escape') close(); };

    function render() {
      const term = search.value.trim().toLocaleLowerCase('es-PE');
      const matches = items.filter(item =>
        `${item.codigo || ''} ${item.nombre || ''} ${item.familia || ''} ${item.categoria || ''}`
          .toLocaleLowerCase('es-PE').includes(term)
      );
      count.textContent = `${matches.length} material${matches.length === 1 ? '' : 'es'}`;
      results.innerHTML = matches.length ? matches.map(item => `
        <button type="button" class="material-picker-option${Number(item.id) === Number(selectedId) ? ' is-current' : ''}" role="option" aria-selected="${Number(item.id) === Number(selectedId)}" data-id="${escapeHtml(item.id)}">
          <span class="material-picker-code">${escapeHtml(item.codigo || 'Sin código')}</span>
          <span class="material-picker-description"><strong>${escapeHtml(item.nombre || 'Sin descripción')}</strong><small>${escapeHtml([item.familia, item.categoria, item.subcategoria].filter(Boolean).join(' · ') || 'Sin clasificación')}</small></span>
          <span class="material-picker-unit">${escapeHtml(item.unidad || '—')}</span>
          <span class="material-picker-stock">Stock: ${escapeHtml(item.stockActual ?? '—')}</span>
          <span class="material-picker-action">${Number(item.id) === Number(selectedId) ? 'Seleccionado' : 'Elegir'}</span>
        </button>`).join('') : '<div class="material-picker-empty">No hay materiales que coincidan con la búsqueda.</div>';
    }

    search.addEventListener('input', render);
    results.addEventListener('click', event => {
      const option = event.target.closest('[data-id]');
      if (!option) return;
      const item = items.find(candidate => Number(candidate.id) === Number(option.dataset.id));
      if (item) onSelect(item);
      close();
    });
    overlay.addEventListener('click', event => {
      if (event.target === overlay || event.target.closest('.material-picker-close, .material-picker-cancel')) close();
    });
    document.addEventListener('keydown', onKeyDown);
    render();
    requestAnimationFrame(() => search.focus());
  }

  window.HRGMaterialPicker = { open };
})();
