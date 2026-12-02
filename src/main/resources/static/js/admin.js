(function () {
    'use strict';

    const STORAGE_KEY = 'pawcare_admin_sidebar_collapsed';

    function initSidebarToggle() {
        const toggleBtn = document.getElementById('adminSidebarToggle');
        if (!toggleBtn) {
            return;
        }

        try {
            if (localStorage.getItem(STORAGE_KEY) === '1') {
                document.body.classList.add('admin-sidebar-collapsed');
                toggleBtn.setAttribute('aria-expanded', 'false');
            }
        } catch (_) {
            // Ignore storage restrictions
        }

        toggleBtn.addEventListener('click', function () {
            const collapsed = document.body.classList.toggle('admin-sidebar-collapsed');
            toggleBtn.setAttribute('aria-expanded', String(!collapsed));
            try {
                localStorage.setItem(STORAGE_KEY, collapsed ? '1' : '0');
            } catch (_) {
                // Ignore storage restrictions
            }
        });
    }

    function initActiveNav() {
        const path = window.location.pathname;
        document.querySelectorAll('[data-admin-nav]').forEach(function (link) {
            const prefix = link.getAttribute('data-admin-nav');
            if (!prefix) {
                return;
            }
            const isExactDashboard = prefix === '/admin' && (path === '/admin' || path === '/admin/');
            const isPrefixMatch = prefix !== '/admin' && (path === prefix || path.startsWith(prefix + '/'));
            if (isExactDashboard || isPrefixMatch) {
                link.classList.add('active');
                link.setAttribute('aria-current', 'page');
            }
        });
    }

    document.addEventListener('DOMContentLoaded', function () {
        initSidebarToggle();
        initActiveNav();
    });
})();
