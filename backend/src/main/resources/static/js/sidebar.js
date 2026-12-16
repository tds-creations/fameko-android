/**
 * Reusable Admin Sidebar Navigation Component
 */

function renderSidebar(activePage = '') {
    const container = document.getElementById('sidebar-container');
    if (!container) return;

    const isCollapsed = localStorage.getItem('sidebarCollapsed') === 'true';

    container.innerHTML = `
        <aside class="sidebar ${isCollapsed ? 'collapsed' : ''}" id="sidebar">
            <div class="sidebar-header">
                <div style="display:flex; align-items:center; gap:10px">
                    <i class="fas fa-shield-alt"></i>
                    <h2 id="sidebar-title">FAMEKO</h2>
                </div>
                <i class="fas fa-bars toggle-sidebar" onclick="toggleSidebar()"></i>
            </div>
            <ul class="sidebar-menu">
                <li class="${activePage === 'dashboard' ? 'active' : ''}" onclick="window.location='/admin/dashboard'" data-title="Dashboard">
                    <i class="fas fa-th-large"></i> <span>Dashboard</span>
                </li>
                <li class="${activePage === 'support' ? 'active' : ''}" onclick="window.location='/admin/support'" data-title="Support Chat">
                    <i class="fas fa-comments"></i> <span>Support Chat</span>
                </li>
                <li class="${activePage === 'map' ? 'active' : ''}" onclick="window.location='/admin/map'" data-title="Live Map">
                    <i class="fas fa-map-location-dot"></i> <span>Live Map</span>
                </li>
                <li class="${activePage === 'region_alerts' ? 'active' : ''}" onclick="window.location='/admin/region-alerts'" data-title="Regional Alerts">
                    <i class="fas fa-bell"></i> <span>Regional Alerts</span>
                </li>
                <li class="${activePage === 'intelligence' ? 'active' : ''}" onclick="window.location='/admin/intelligence'" data-title="Intelligence">
                    <i class="fas fa-chart-pie"></i> <span>Intelligence</span>
                </li>
                <li class="${activePage === 'drivers' ? 'active' : ''}" onclick="window.location='/admin/drivers'" data-title="Drivers">
                    <i class="fas fa-id-card"></i> <span>Drivers</span>
                </li>
                <li class="${activePage === 'fleet-owners' ? 'active' : ''}" onclick="window.location='/admin/fleet-owners'" data-title="Fleet Owners">
                    <i class="fas fa-building"></i> <span>Fleet Owners</span>
                </li>
                <li class="${activePage === 'customers' ? 'active' : ''}" onclick="window.location='/admin/customers'" data-title="Customers">
                    <i class="fas fa-user-group"></i> <span>Customers</span>
                </li>
                <li class="${activePage === 'deliveries' ? 'active' : ''}" onclick="window.location='/admin/deliveries'" data-title="Deliveries">
                    <i class="fas fa-route"></i> <span>Deliveries</span>
                </li>
                <li class="${activePage === 'daily-payments' ? 'active' : ''}" onclick="window.location='/admin/daily-payments'" data-title="Daily Payments">
                    <i class="fas fa-money-check-dollar"></i> <span>Daily Payments</span>
                </li>
                <li class="${activePage === 'rentals' ? 'active' : ''}" onclick="window.location='/admin/rentals'" data-title="Rental Requests">
                    <i class="fas fa-car-side"></i> <span>Rental Requests</span>
                </li>
                <li class="${activePage === 'pricing' ? 'active' : ''}" onclick="window.location='/admin/pricing'" data-title="Pricing">
                    <i class="fas fa-tags"></i> <span>Pricing</span>
                </li>
                <li class="${activePage === 'financials' ? 'active' : ''}" onclick="window.location='/admin/financials'" data-title="Financials">
                    <i class="fas fa-chart-line"></i> <span>Financials</span>
                </li>
                <li id="menu-db" class="superadmin-only ${activePage === 'database' ? 'active' : ''}" style="display:none;" onclick="window.location='/admin/database'" data-title="Database">
                    <i class="fas fa-database"></i> <span>Database</span>
                </li>
                <li id="menu-settings" class="superadmin-only ${activePage === 'settings' ? 'active' : ''}" style="display:none;" onclick="window.location='/admin/settings'" data-title="Settings">
                    <i class="fas fa-gear"></i> <span>Settings</span>
                </li>
                <li id="menu-admins" class="superadmin-only ${activePage === 'admins' ? 'active' : ''}" style="display:none;" onclick="window.location='/admin/admins'" data-title="Regional Admins">
                    <i class="fas fa-user-shield"></i> <span>Regional Admins</span>
                </li>
                <li onclick="window.location='/admin/logout'" data-title="Logout">
                    <i class="fas fa-right-from-bracket"></i> <span>Logout</span>
                </li>
            </ul>
        </aside>
    `;

    // Fetch user details to conditionally show SUPERADMIN links
    if (typeof getAdminUser === 'function') {
        getAdminUser().then(user => {
            if (user && user.role === 'SUPERADMIN') {
                document.querySelectorAll('.superadmin-only').forEach(el => el.style.display = 'flex');
            }
        });
    }
}

function toggleSidebar() {
    const sidebar = document.getElementById('sidebar');
    if (!sidebar) return;
    sidebar.classList.toggle('collapsed');
    localStorage.setItem('sidebarCollapsed', sidebar.classList.contains('collapsed'));
}
