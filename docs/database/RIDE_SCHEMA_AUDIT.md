# FAMEKO — RIDE SERVICE DATABASE SCHEMA AUDIT

## 1. Service Scope
The Ride Hailing Service manages passenger ride requests, real-time driver matching, fare calculations, milestone rewards, and passenger-driver communications.

---

## 2. Table & Column Dependency Audit

### 2.1 `customers` Table
- `id`: Essential primary key referenced by `orders`, `deliveries`, `customer_milestones`, `milestone_rewards`, `chat_messages`, `saved_places`.
- `phone`: Essential for authentication and SMS OTP verification.
- `wallet_balance`: Required for customer account balance and instant electronic payments.
- `rewards_points`: Active supporting field for milestone rewards tracking.
- `rating`: Customer rating metric updated after ride completion.

### 2.2 `drivers` Table
- `id`: Essential primary key referenced by `deliveries`, `driver_stats`, `wallet_topups`, `products`.
- `status`: Driver approval status (`APPROVED`, `PENDING`, `SUSPENDED`). Essential for dispatch eligibility.
- `is_online`: Real-time toggle used by dispatch matching algorithms.
- `daily_fee_expires_at`: Operational subscription expiration timestamp controlling dispatch access.
- `rating`: Average driver rating updated from customer ride feedback.

### 2.3 `orders` Table
- `id`: Primary key for every ride order.
- `total_amount`: Final payable fare computed by Ktor pricing engine.
- `original_fare`: Pre-discount fare preserved for auditability and financial reconciliation.
- `discount_type`, `discount_percent`, `discount_amount`: Preserves milestone or promotional discount breakdown.
- `verification_pin`: 4-digit PIN verified by driver upon arrival.
- `requested_vehicle_type`: Tiers like Economy, Comfort, Pragya.

### 2.4 `deliveries` Table
- `id`: Delivery dispatch execution record primary key.
- `order_id`: Foreign key link to `orders`.
- `driver_id`: Foreign key link to assigned `drivers`.
- `pickup_lat`, `pickup_lng`, `dropoff_lat`, `dropoff_lng`: Geolocation coordinates for routing and distance calculation.
- `distance_km`: Calculated trip distance.
- `estimated_earnings`: Driver payout calculation based on driver commission rate.

### 2.5 `customer_milestones` & `milestone_rewards`
- Tracks completed ride count per customer (`completed_rides`).
- Unlocks 10% discount rewards every 50 completed rides (`milestone_interval`).
- `reward_code`: Unique voucher code generated and redeemed upon ride checkout.

---

## 3. Operational Integrity Verification
- **Fare Calculation**: Preserves `original_fare`, `discount_amount`, and `total_amount` for audit trails.
- **Geospatial Tracking**: `driver_stats` uses H3 spatial index `h3_index` and coordinate index `idx_driver_stats_online_coords` for sub-second nearby driver discovery.
- **Verdict**: All columns in Ride Service tables are **CATEGORY A (ESSENTIAL)**. No column removals permitted.
