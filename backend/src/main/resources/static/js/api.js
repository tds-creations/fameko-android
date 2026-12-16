/**
 * Fameko Admin API & Shared Utilities Helper
 */

async function apiFetch(url, options = {}) {
    const defaultHeaders = {
        'Accept': 'application/json'
    };

    if (options.body && typeof options.body === 'object' && !(options.body instanceof FormData)) {
        defaultHeaders['Content-Type'] = 'application/json';
        options.body = JSON.stringify(options.body);
    }

    options.headers = { ...defaultHeaders, ...options.headers };
    options.credentials = 'same-origin';

    try {
        const response = await fetch(url, options);

        if (response.status === 401 || response.status === 403) {
            if (!window.location.pathname.includes('/admin/login')) {
                window.location.href = '/admin/login?expired=true';
            }
            throw new Error('Unauthorized or Session Expired');
        }

        const contentType = response.headers.get('content-type');
        let data = null;
        if (contentType && contentType.includes('application/json')) {
            data = await response.json();
        } else {
            data = await response.text();
        }

        if (!response.ok) {
            const errorMsg = (data && data.error) ? data.error : (typeof data === 'string' ? data : response.statusText);
            throw new Error(errorMsg || 'Request failed with status ' + response.status);
        }

        return data;
    } catch (err) {
        console.error('API Fetch Error:', err);
        throw err;
    }
}

function showToast(message, type = 'info') {
    let container = document.getElementById('toast-container');
    if (!container) {
        container = document.createElement('div');
        container.id = 'toast-container';
        document.body.appendChild(container);
    }

    const toast = document.createElement('div');
    toast.className = `toast-msg toast-${type}`;
    toast.innerText = message;
    container.appendChild(toast);

    setTimeout(() => toast.classList.add('show'), 10);

    setTimeout(() => {
        toast.classList.remove('show');
        setTimeout(() => toast.remove(), 300);
    }, 4000);
}

function showLoading(elementOrId) {
    const el = typeof elementOrId === 'string' ? document.getElementById(elementOrId) : elementOrId;
    if (el) {
        el.dataset.originalHtml = el.innerHTML;
        el.innerHTML = '<div class="text-center p-3"><i class="fas fa-spinner fa-spin fa-2x text-primary"></i></div>';
    }
}

function hideLoading(elementOrId) {
    const el = typeof elementOrId === 'string' ? document.getElementById(elementOrId) : elementOrId;
    if (el && el.dataset.originalHtml) {
        el.innerHTML = el.dataset.originalHtml;
        delete el.dataset.originalHtml;
    }
}

async function getAdminUser() {
    try {
        return await apiFetch('/api/admin/me');
    } catch (e) {
        return null;
    }
}
