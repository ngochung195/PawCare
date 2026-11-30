(() => {
  'use strict';

  const modalEl = document.getElementById('pawConfirmModal');
  if (!modalEl) {
    return;
  }

  modalEl.addEventListener('show.bs.modal', (event) => {
    const trigger = event.relatedTarget;
    if (!trigger) {
      return;
    }

    const title = trigger.getAttribute('data-confirm-title') || 'Xác nhận thao tác';
    const message = trigger.getAttribute('data-confirm-message') || 'Bạn có chắc chắn muốn thực hiện thao tác này không?';
    const actionUrl = trigger.getAttribute('data-confirm-action') || '';
    const submitLabel = trigger.getAttribute('data-confirm-submit') || 'Xác nhận';
    const variant = trigger.getAttribute('data-confirm-variant') || 'danger';

    const titleEl = document.getElementById('pawConfirmModalTitle');
    const messageEl = document.getElementById('pawConfirmModalMessage');
    const formEl = document.getElementById('pawConfirmModalForm');
    const submitBtn = document.getElementById('pawConfirmModalSubmit');

    if (titleEl) titleEl.textContent = title;
    if (messageEl) messageEl.textContent = message;
    if (formEl) formEl.setAttribute('action', actionUrl);
    if (submitBtn) {
      submitBtn.textContent = submitLabel;
      submitBtn.disabled = false;
      submitBtn.removeAttribute('aria-busy');
      delete submitBtn.dataset.loadingActive;
      submitBtn.classList.remove('paw-btn-danger', 'paw-btn-primary');
      submitBtn.classList.add(variant === 'primary' ? 'paw-btn-primary' : 'paw-btn-danger');
    }
  });
})();
