/**
 * Fameko Admin API & Shared Utilities Helper
 */

let cachedCsrfToken = null;

async function getCsrfToken() {
    if (cachedCsrfToken) return cachedCsrfToken;
    try {
        const admin = await getAdminUser();
        if (admin && admin.csrfToken) {
            cachedCsrfToken = admin.csrfToken;
            return cachedCsrfToken;
        }
    } catch (e) { /* Ignore */ }
    return '';
}

async function apiFetch(url, options = {}) {
    const defaultHeaders = {
        'Accept': 'application/json'
    };

    const method = (options.method || 'GET').toUpperCase();
    if (method !== 'GET' && method !== 'HEAD' && !url.includes('/admin/api-login') && !url.includes('/admin/login')) {
        const token = await getCsrfToken();
        if (token) {
            defaultHeaders['X-CSRF-Token'] = token;
        }
    }

    if (options.body && typeof options.body === 'object' && !(options.body instanceof FormData) && !(options.body instanceof URLSearchParams)) {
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

async function getAdminUser() {
    try {
        return await apiFetch('/api/admin/me');
    } catch (e) {
        return null;
    }
}
