(() => {
  'use strict';

  const EYE_SVG = '<svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.75" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M2.062 12.348a1 1 0 0 1 0-.696 10.75 10.75 0 0 1 19.876 0 1 1 0 0 1 0 .696 10.75 10.75 0 0 1-19.876 0"/><circle cx="12" cy="12" r="3"/></svg>';
  const EYE_OFF_SVG = '<svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.75" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M10.733 5.076a10.744 10.744 0 0 1 11.205 6.575 1 1 0 0 1 0 .696 10.747 10.747 0 0 1-1.444 2.49"/><path d="M14.084 14.158a3 3 0 0 1-4.242-4.242"/><path d="M17.479 17.499a10.75 10.75 0 0 1-15.417-5.151 1 1 0 0 1 0-.696 10.75 10.75 0 0 1 4.446-5.143"/><path d="m2 2 20 20"/></svg>';

  const initActiveNavigation = () => {
    const path = window.location.pathname;
    document.querySelectorAll('[data-nav-prefix]').forEach((link) => {
      const prefix = link.getAttribute('data-nav-prefix');
      if (prefix && (path === prefix || path.startsWith(prefix + '/'))) {
        link.classList.add('active');
        link.setAttribute('aria-current', 'page');
        const parentDropdown = link.closest('.paw-nav-dropdown');
        if (parentDropdown) {
          const trigger = parentDropdown.querySelector('.paw-nav-dropdown-toggle');
          if (trigger) {
            trigger.classList.add('active');
          }
        }
      }
    });
  };

  const initPasswordToggles = () => {
    document.querySelectorAll('input[type="password"]').forEach((input) => {
      if (input.closest('.paw-password-wrap')) {
        return;
      }

      const wrapper = document.createElement('div');
      wrapper.className = 'paw-password-wrap';
      input.parentNode.insertBefore(wrapper, input);
      wrapper.appendChild(input);

      const toggleBtn = document.createElement('button');
      toggleBtn.type = 'button';
      toggleBtn.className = 'paw-password-toggle';
      toggleBtn.setAttribute('aria-label', 'Hiện mật khẩu');
      toggleBtn.setAttribute('aria-pressed', 'false');
      toggleBtn.innerHTML = EYE_SVG;

      toggleBtn.addEventListener('click', () => {
        const isHidden = input.type === 'password';
        input.type = isHidden ? 'text' : 'password';
        toggleBtn.setAttribute('aria-label', isHidden ? 'Ẩn mật khẩu' : 'Hiện mật khẩu');
        toggleBtn.setAttribute('aria-pressed', String(isHidden));
        toggleBtn.innerHTML = isHidden ? EYE_OFF_SVG : EYE_SVG;
        input.focus();
      });

      wrapper.appendChild(toggleBtn);
    });
  };

  const initImagePreviews = () => {
    document.querySelectorAll('[data-preview-target]').forEach((input) => {
      const targetId = input.getAttribute('data-preview-target');
      const previewImg = document.getElementById(targetId);
      if (!previewImg) {
        return;
      }

      if (input.type === 'file') {
        input.addEventListener('change', () => {
          const file = input.files && input.files[0];
          if (file && file.type.startsWith('image/')) {
            const reader = new FileReader();
            reader.onload = (e) => {
              if (e.target && typeof e.target.result === 'string') {
                previewImg.src = e.target.result;
                previewImg.style.display = 'block';
              }
            };
            reader.readAsDataURL(file);
          }
        });
      } else {
        input.addEventListener('input', () => {
          const val = input.value.trim();
          if (val.startsWith('http://') || val.startsWith('https://') || val.startsWith('/')) {
            previewImg.src = val;
            previewImg.style.display = 'block';
          }
        });
      }
    });
  };

  const dismissAlertSmoothly = (alert) => {
    if (!alert || alert.classList.contains('paw-alert-closing')) {
      return;
    }
    alert.classList.add('paw-alert-closing');
    window.setTimeout(() => alert.remove(), 200);
  };

  const initDismissibleAlerts = () => {
    document.querySelectorAll('[data-dismiss-alert]').forEach((btn) => {
      btn.addEventListener('click', () => {
        dismissAlertSmoothly(btn.closest('.paw-alert'));
      });
    });

    // Auto-dismiss only non-critical success alerts after 6s (pause on hover/focus)
    document.querySelectorAll('.paw-alert-success').forEach((alert) => {
      let timerId = window.setTimeout(() => dismissAlertSmoothly(alert), 6000);
      const cancelTimer = () => {
        if (timerId) {
          window.clearTimeout(timerId);
          timerId = null;
        }
      };
      alert.addEventListener('mouseenter', cancelTimer);
      alert.addEventListener('focusin', cancelTimer);
    });
  };

  const focusFirstInvalidField = () => {
    const firstInvalid = document.querySelector('.paw-input.is-invalid');
    if (firstInvalid instanceof HTMLElement) {
      firstInvalid.scrollIntoView({ behavior: 'smooth', block: 'center' });
      firstInvalid.focus({ preventScroll: true });
    }
  };

  const resetLoadingButtons = () => {
    document.querySelectorAll('button[data-loading-active="true"]').forEach((btn) => {
      if (btn.dataset.originalHtml) {
        btn.innerHTML = btn.dataset.originalHtml;
      }
      btn.disabled = false;
      btn.removeAttribute('aria-busy');
      delete btn.dataset.loadingActive;
    });
  };

  const initAll = () => {
    initActiveNavigation();
    initPasswordToggles();
    initImagePreviews();
    initDismissibleAlerts();
    focusFirstInvalidField();
  };

  if (document.readyState === 'loading') {
    document.addEventListener('DOMContentLoaded', initAll);
  } else {
    initAll();
  }

  // Restore buttons when navigating back via browser bfcache
  window.addEventListener('pageshow', resetLoadingButtons);

  // Loading button feedback + prevent duplicate submissions
  document.addEventListener('submit', (event) => {
    if (event.defaultPrevented) {
      return;
    }
    const form = event.target;
    if (!(form instanceof HTMLFormElement)) {
      return;
    }
    const submitBtn = form.querySelector('button[type="submit"]');
    if (submitBtn && !submitBtn.disabled) {
      submitBtn.dataset.originalHtml = submitBtn.innerHTML;
      submitBtn.dataset.loadingActive = 'true';
      submitBtn.disabled = true;
      submitBtn.setAttribute('aria-busy', 'true');
      submitBtn.innerHTML = '<span class="paw-spinner" aria-hidden="true"></span><span>Đang xử lý...</span>';
    }
  });
})();
