-- Fameko Rental Notification Upgrade Migration V3
-- Offline SQL Migration Script Reference for DBAs
-- Note: DatabaseInitializer.kt is the primary authoritative migration runner for Fameko.

-- 1. Extend notifications table
ALTER TABLE notifications ADD COLUMN IF NOT EXISTS rental_id INTEGER REFERENCES rentals(id) ON DELETE SET NULL;
ALTER TABLE notifications ADD COLUMN IF NOT EXISTS booking_code TEXT;
ALTER TABLE notifications ADD COLUMN IF NOT EXISTS vehicle_id INTEGER REFERENCES rental_vehicles(id) ON DELETE SET NULL;
ALTER TABLE notifications ADD COLUMN IF NOT EXISTS target_screen TEXT;
ALTER TABLE notifications ADD COLUMN IF NOT EXISTS action_payload TEXT;
ALTER TABLE notifications ADD COLUMN IF NOT EXISTS read_at TIMESTAMP;

-- 2. Create notification_outbox table (ON DELETE SET NULL ensures inbox deletion does not delete active outbox work)
CREATE TABLE IF NOT EXISTS notification_outbox (
    id SERIAL PRIMARY KEY,
    notification_id INTEGER REFERENCES notifications(id) ON DELETE SET NULL,
    event_type TEXT NOT NULL,
    recipient_user_id INTEGER NOT NULL,
    recipient_role TEXT NOT NULL,
    payload TEXT NOT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    attempt_count INTEGER DEFAULT 0,
    last_attempt_at TIMESTAMP,
    next_retry_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    status TEXT DEFAULT 'PENDING',
    last_error TEXT,
    delivered_ws_at TIMESTAMP,
    delivered_fcm_at TIMESTAMP
);

-- 3. Create query performance indexes
CREATE INDEX IF NOT EXISTS idx_notifications_user ON notifications(user_id, user_type);
CREATE INDEX IF NOT EXISTS idx_notifications_is_read ON notifications(user_id, user_type, is_read);
CREATE INDEX IF NOT EXISTS idx_notifications_rental ON notifications(rental_id);
CREATE INDEX IF NOT EXISTS idx_outbox_status_retry ON notification_outbox(status, next_retry_at);
