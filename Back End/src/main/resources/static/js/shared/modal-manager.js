/** Gestión compartida de los modales del dashboard. */
(() => {
  'use strict';
  const { toast } = window.HRG_UI_FEEDBACK;
  function openFormModal(title, bodyHtml, onSubmit) {
    const overlay = document.getElementById("modalOverlay");
    overlay.classList.toggle(
      "modal-nested",
      document.getElementById("detailOverlay")?.classList.contains("open") ===
        true,
    );
    overlay
      .querySelector(".modal-box")
      ?.classList.remove("modal-product-editor", "modal-assembly-model");
    document.getElementById("modalTitle").textContent = title;
    document.getElementById("modalBody").innerHTML = bodyHtml;
    overlay.classList.add("open");

    const form = document.getElementById("entityForm");
    form.onsubmit = async (e) => {
      e.preventDefault();
      const saveBtn = document.getElementById("modalSave");
      saveBtn.disabled = true;
      const prevText = saveBtn.textContent;
      saveBtn.textContent = "Guardando…";
      try {
        await onSubmit(new FormData(form));
        closeFormModal();
      } catch (err) {
        toast(err.message || "Error al guardar", true);
      } finally {
        saveBtn.disabled = false;
        saveBtn.textContent = prevText;
      }
    };
  }

  function closeFormModal() {
    const overlay = document.getElementById("modalOverlay");
    overlay.classList.remove("open", "modal-nested");
    overlay
      .querySelector(".modal-box")
      ?.classList.remove("modal-assembly-model");
  }

  function openDetailDrawer(title, bodyHtml) {
    document.getElementById("detailTitle").textContent = title;
    document.getElementById("detailBody").innerHTML = bodyHtml;
    document.getElementById("detailOverlay").classList.add("open");
  }

  function closeDetailDrawer() {
    document.getElementById("detailOverlay").classList.remove("open");
  }
  window.HRG_MODAL_MANAGER = Object.freeze({
    openFormModal,
    closeFormModal,
    openDetailDrawer,
    closeDetailDrawer
  });
})();