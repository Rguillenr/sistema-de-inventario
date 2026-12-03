((root) => {
  'use strict';

  function bindSequenceControls(container, plans, api, render, toast) {
    container.querySelectorAll('.btn-mover-op').forEach(button => {
      button.onclick = async () => {
        const plan = plans.find(item => String(item.resumen.id) === button.dataset.plan);
        if (!plan) return;
        const ids = plan.detalle.ordenes.map(order => order.id);
        const index = Number(button.dataset.indice);
        const destination = index + Number(button.dataset.delta);
        if (!Number.isInteger(index) || destination < 0 || destination >= ids.length) return;
        [ids[index], ids[destination]] = [ids[destination], ids[index]];
        button.disabled = true;
        try {
          await api.produccion.ordenarOPs(plan.resumen.id, ids);
          toast('Orden de OP actualizado.');
          await render(container, plan.resumen.id);
        } catch (error) {
          toast('No se pudo cambiar el orden: ' + error.message, true);
          button.disabled = false;
        }
      };
    });

    container.querySelectorAll('.btn-mover-lote').forEach(button => {
      button.onclick = async () => {
        const plan = plans.find(item => String(item.resumen.id) === button.dataset.plan);
        const order = plan?.detalle.ordenes.find(item => String(item.id) === button.dataset.orden);
        if (!plan || !order?.lotes?.length) return;
        const ids = order.lotes.map(lot => lot.id);
        const index = Number(button.dataset.indice);
        const destination = index + Number(button.dataset.delta);
        if (!Number.isInteger(index) || destination < 0 || destination >= ids.length) return;
        [ids[index], ids[destination]] = [ids[destination], ids[index]];
        button.disabled = true;
        try {
          await api.produccion.ordenarLotes(plan.resumen.id, order.id, ids);
          toast('Orden de lotes actualizado.');
          await render(container, plan.resumen.id);
        } catch (error) {
          toast('No se pudo cambiar el orden de lotes: ' + error.message, true);
          button.disabled = false;
        }
      };
    });
  }

  const controller = { bindSequenceControls };
  if (typeof module !== 'undefined' && module.exports) module.exports = controller;
  if (root) root.HRGProductionController = controller;
})(typeof window !== 'undefined' ? window : globalThis);
