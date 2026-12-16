/**
 * Shared Global SOS Notifier Client Script
 */

(function() {
    let isGlobalMuted = false;
    let sosWs = null;

    function createNotifierUI() {
        if (document.getElementById('global-sos-notifier')) return;

        const container = document.createElement('div');
        container.id = 'global-sos-notifier';
        container.style.cssText = 'display: none; position: fixed; top: 20px; right: 20px; width: 320px; background: #DC3545; color: white; border-radius: 12px; box-shadow: 0 10px 30px rgba(0,0,0,0.3); z-index: 9999; overflow: hidden; font-family: sans-serif;';
        container.innerHTML = `
            <div style="padding: 12px 15px; display: flex; align-items: center; justify-content: space-between; border-bottom: 1px solid rgba(255,255,255,0.2);">
                <div style="display: flex; align-items: center; gap: 8px; font-weight: 800; font-size: 0.9rem;">
                    <i class="fas fa-triangle-exclamation"></i> SOS EMERGENCY ACTIVE
                </div>
                <button onclick="toggleMuteSOS()" id="global-mute-btn" style="background: rgba(255,255,255,0.2); color: white; border: 1px solid rgba(255,255,255,0.3); padding: 2px 8px; border-radius: 4px; font-size: 0.7rem; font-weight: 700; cursor: pointer;">MUTE</button>
            </div>
            <div id="global-sos-content" style="padding: 15px;"></div>
            <div style="padding: 10px 15px; background: rgba(0,0,0,0.1);">
                <button onclick="window.location='/admin/map'" style="width: 100%; background: rgba(255,255,255,0.2); color: white; border: 1px solid rgba(255,255,255,0.3); padding: 6px; border-radius: 6px; font-size: 0.8rem; font-weight: 700; cursor: pointer;">GO TO MAP</button>
            </div>
        `;
        document.body.appendChild(container);
    }

    window.toggleMuteSOS = function() {
        isGlobalMuted = !isGlobalMuted;
        const btn = document.getElementById('global-mute-btn');
        if (btn) btn.innerText = isGlobalMuted ? "UNMUTE" : "MUTE";
    };

    function connectSOSWebSocket() {
        const protocol = window.location.protocol === 'https:' ? 'wss:' : 'ws:';
        const wsUrl = protocol + '//' + window.location.host + '/ws-sos';

        sosWs = new WebSocket(wsUrl);

        sosWs.onopen = function() {
            console.log("Admin SOS WebSocket Connected");
        };

        sosWs.onmessage = function(event) {
            try {
                const alert = JSON.parse(event.data);
                handleNewSOS(alert);
            } catch(e) {}
        };

        sosWs.onclose = function() {
            setTimeout(connectSOSWebSocket, 5000);
        };
    }

    function handleNewSOS(alert) {
        createNotifierUI();
        const notifier = document.getElementById('global-sos-notifier');
        const content = document.getElementById('global-sos-content');

        if (notifier && content) {
            notifier.style.display = 'block';
            content.innerHTML = `
                <div style="font-weight: 700; font-size: 1rem; margin-bottom: 5px;">${alert.driverName || 'Driver'}</div>
                <div style="font-size: 0.8rem; opacity: 0.9; margin-bottom: 8px;">${alert.driverPhone || ''}</div>
                <div style="background: rgba(255,255,255,0.2); padding: 4px 8px; border-radius: 4px; font-size: 0.7rem; font-weight: 800; display: inline-block;">
                    ${alert.type || 'SOS'}
                </div>
            `;
        }
    }

    document.addEventListener('DOMContentLoaded', () => {
        createNotifierUI();
        connectSOSWebSocket();
    });
})();
