/**
 * Fameko Admin Global SOS Notifier Component
 * Production-ready, reusable Vanilla JS WebSocket & Audio Notifier
 */

(function() {
    if (window.SOSNotifierInitialized) return;
    window.SOSNotifierInitialized = true;

    let isGlobalMuted = false;
    let sosWs = null;
    let reconnectTimeout = null;
    let activeAlerts = [];

    document.addEventListener('DOMContentLoaded', () => {
        initSOSNotifierUI();
        initWebNotificationPermission();
        fetchActiveSOSAlerts();
        connectSOSWebSocket();
    });

    window.addEventListener('beforeunload', () => {
        cleanupSOSNotifier();
    });

    function initSOSNotifierUI() {
        if (document.getElementById('global-sos-notifier')) return;

        // Container
        const container = document.createElement('div');
        container.id = 'global-sos-notifier';
        container.style.cssText = 'display: none; position: fixed; top: 20px; right: 20px; width: 320px; background: #DC2626; color: white; border-radius: 12px; box-shadow: 0 10px 30px rgba(0,0,0,0.3); z-index: 9999; overflow: hidden; font-family: Inter, -apple-system, sans-serif;';

        // Header
        const header = document.createElement('div');
        header.style.cssText = 'padding: 14px 16px; display: flex; align-items: center; justify-content: space-between; border-bottom: 1px solid rgba(255,255,255,0.2);';

        const titleDiv = document.createElement('div');
        titleDiv.style.cssText = 'display: flex; align-items: center; gap: 8px; font-weight: 800; letter-spacing: 0.5px; font-size: 0.85rem;';

        const icon = document.createElement('i');
        icon.className = 'fas fa-triangle-exclamation';
        titleDiv.appendChild(icon);

        const titleText = document.createElement('span');
        titleText.textContent = 'SOS ACTIVE';
        titleDiv.appendChild(titleText);

        const muteBtn = document.createElement('button');
        muteBtn.id = 'global-mute-btn';
        muteBtn.textContent = 'MUTE';
        muteBtn.style.cssText = 'background: rgba(255,255,255,0.2); color: white; border: 1px solid rgba(255,255,255,0.3); padding: 4px 10px; border-radius: 6px; font-size: 0.7rem; font-weight: 700; cursor: pointer;';
        muteBtn.addEventListener('click', toggleMuteSOS);

        header.appendChild(titleDiv);
        header.appendChild(muteBtn);

        // Content Area
        const content = document.createElement('div');
        content.id = 'global-sos-content';
        content.style.cssText = 'padding: 16px;';

        // Footer Actions
        const footer = document.createElement('div');
        footer.style.cssText = 'padding: 10px 16px; background: rgba(0,0,0,0.15); display: flex; gap: 10px;';

        const mapBtn = document.createElement('button');
        mapBtn.textContent = 'GO TO MAP';
        mapBtn.style.cssText = 'flex: 1; background: rgba(255,255,255,0.25); color: white; border: 1px solid rgba(255,255,255,0.35); padding: 8px; border-radius: 6px; font-size: 0.8rem; font-weight: 700; cursor: pointer;';
        mapBtn.addEventListener('click', () => { window.location.href = '/admin/map'; });

        footer.appendChild(mapBtn);

        container.appendChild(header);
        container.appendChild(content);
        container.appendChild(footer);
        document.body.appendChild(container);

        // Audio Elements
        createAudioElement('audio-sos-general', 'https://www.soundjay.com/buttons/beep-01a.mp3');
        createAudioElement('audio-sos-accident', 'https://www.soundjay.com/mechanical/siren-1.mp3');
        createAudioElement('audio-sos-robbery', 'https://www.soundjay.com/communication/pager-beeps-1.mp3');
        createAudioElement('audio-sos-medical', 'https://www.soundjay.com/mechanical/siren-2.mp3');
        createAudioElement('audio-sos-breakdown', 'https://www.soundjay.com/communication/electronic-chime-01.mp3');
    }

    function createAudioElement(id, src) {
        if (document.getElementById(id)) return;
        const audio = document.createElement('audio');
        audio.id = id;
        audio.loop = true;
        const source = document.createElement('source');
        source.src = src;
        source.type = 'audio/mpeg';
        audio.appendChild(source);
        document.body.appendChild(audio);
    }

    function initWebNotificationPermission() {
        if (typeof Notification !== 'undefined' && Notification.permission !== 'granted' && Notification.permission !== 'denied') {
            try {
                Notification.requestPermission();
            } catch (e) { /* Ignore */ }
        }
    }

    function connectSOSWebSocket() {
        if (sosWs && (sosWs.readyState === WebSocket.OPEN || sosWs.readyState === WebSocket.CONNECTING)) return;

        const protocol = window.location.protocol === 'https:' ? 'wss:' : 'ws:';
        const wsUrl = protocol + '//' + window.location.host + '/ws-sos';

        try {
            sosWs = new WebSocket(wsUrl);

            sosWs.onopen = function() {
                console.log('Admin SOS WebSocket connected');
                if (reconnectTimeout) {
                    clearTimeout(reconnectTimeout);
                    reconnectTimeout = null;
                }
            };

            sosWs.onmessage = function(event) {
                try {
                    const alert = JSON.parse(event.data);
                    handleNewSOSAlert(alert);
                } catch (e) {
                    console.error('Failed to parse SOS WebSocket message:', e);
                }
            };

            sosWs.onclose = function() {
                console.log('Admin SOS WebSocket closed. Retrying connection in 5s...');
                scheduleReconnect();
            };

            sosWs.onerror = function(err) {
                console.warn('Admin SOS WebSocket error:', err);
                try { sosWs.close(); } catch (_) {}
            };
        } catch (e) {
            scheduleReconnect();
        }
    }

    function scheduleReconnect() {
        if (reconnectTimeout) return;
        reconnectTimeout = setTimeout(() => {
            reconnectTimeout = null;
            connectSOSWebSocket();
        }, 5000);
    }

    async function fetchActiveSOSAlerts() {
        if (typeof apiFetch !== 'function') return;
        try {
            const alerts = await apiFetch('/api/admin/active-sos');
            if (Array.isArray(alerts) && alerts.length > 0) {
                activeAlerts = alerts;
                handleNewSOSAlert(alerts[alerts.length - 1]);
            }
        } catch (e) { /* Ignore background fetch errors */ }
    }

    function handleNewSOSAlert(alert) {
        if (!alert) return;

        const notifier = document.getElementById('global-sos-notifier');
        const content = document.getElementById('global-sos-content');

        if (notifier && content) {
            // Safe DOM Construction (zero innerHTML string interpolation)
            content.textContent = '';

            const nameDiv = document.createElement('div');
            nameDiv.style.cssText = 'font-weight: 700; font-size: 1rem; margin-bottom: 4px;';
            nameDiv.textContent = alert.driverName || alert.driver_name || 'Driver / Customer';

            const phoneDiv = document.createElement('div');
            phoneDiv.style.cssText = 'font-size: 0.8rem; opacity: 0.9; margin-bottom: 10px;';
            phoneDiv.textContent = alert.driverPhone || alert.driver_phone || alert.phone || '';

            const badgeDiv = document.createElement('div');
            badgeDiv.style.cssText = 'background: rgba(255,255,255,0.2); padding: 4px 10px; border-radius: 4px; font-size: 0.7rem; font-weight: 800; display: inline-block; text-transform: uppercase;';
            badgeDiv.textContent = alert.type || 'GENERAL EMERGENCY';

            content.appendChild(nameDiv);
            if (phoneDiv.textContent) content.appendChild(phoneDiv);
            content.appendChild(badgeDiv);

            notifier.style.display = 'block';
        }

        playGlobalSound(alert.type);
        showWebNotification(alert);
    }

    function showWebNotification(alert) {
        if (typeof Notification !== 'undefined' && Notification.permission === 'granted') {
            try {
                const title = 'Fameko SOS: ' + (alert.type || 'Emergency');
                const body = (alert.driverName || alert.driver_name || 'User') + ' is requesting emergency assistance!';
                const n = new Notification(title, {
                    body: body,
                    icon: '/static/img/logo.png'
                });
                n.onclick = function() {
                    window.focus();
                    window.location.href = '/admin/map';
                };
            } catch (e) { /* Ignore */ }
        }
    }

    function toggleMuteSOS() {
        isGlobalMuted = !isGlobalMuted;
        const btn = document.getElementById('global-mute-btn');
        if (btn) btn.textContent = isGlobalMuted ? 'UNMUTE' : 'MUTE';

        if (isGlobalMuted) {
            stopAllGlobalSounds();
        } else {
            if (activeAlerts.length > 0) {
                playGlobalSound(activeAlerts[activeAlerts.length - 1].type);
            }
        }
    }

    function playGlobalSound(type) {
        if (isGlobalMuted) return;

        let audioId = 'audio-sos-general';
        const t = (type || '').toLowerCase();

        if (t.includes('accident')) audioId = 'audio-sos-accident';
        else if (t.includes('robbery') || t.includes('threat')) audioId = 'audio-sos-robbery';
        else if (t.includes('medical')) audioId = 'audio-sos-medical';
        else if (t.includes('breakdown')) audioId = 'audio-sos-breakdown';

        const audio = document.getElementById(audioId);
        if (audio && audio.paused) {
            audio.play().catch(() => { /* Browser autoplay policy block */ });
        }
    }

    function stopAllGlobalSounds() {
        const types = ['general', 'accident', 'robbery', 'medical', 'breakdown'];
        types.forEach(type => {
            const el = document.getElementById('audio-sos-' + type);
            if (el) {
                try {
                    el.pause();
                    el.currentTime = 0;
                } catch (_) {}
            }
        });
    }

    function cleanupSOSNotifier() {
        if (sosWs) {
            try { sosWs.close(); } catch (_) {}
            sosWs = null;
        }
        if (reconnectTimeout) {
            clearTimeout(reconnectTimeout);
            reconnectTimeout = null;
        }
        stopAllGlobalSounds();
    }
})();
