# FAMEKO — DELIVERY SERVICE DATABASE SCHEMA AUDIT

## 1. Service Scope
The Delivery Service handles package logistics, sender/recipient management, vehicle assignment (Okada bikes, Aboboyaa tricycles, Delivery Trucks, Bicycles), fragile item flags, and delivery proof records.

---

## 2. Table & Column Dependency Audit

### 2.1 `orders` (Delivery Specifications)
- `recipient_name`: Full name of recipient. Essential for courier handover validation.
- `recipient_phone`: Recipient phone number for delivery SMS notifications.
- `package_category`: Package contents classification (e.g. Electronics, Documents, Food).
- `package_weight_size`: Weight bracket (e.g. Small <5kg, Medium <20kg, Heavy <100kg).
- `is_fragile`: Boolean flag indicating special handling required.
- `package_notes`: Courier instructions from sender.
- `is_sending`: Boolean indicating whether customer is sender or receiver.

### 2.2 `deliveries` (Dispatch Execution)
- `service_type`: Classification tag (`PACKAGE_DELIVERY`, `OKADA`, `ABOBOYAA`, `TRUCK`).
- `estimated_earnings`: Driver commission payout for parcel delivery.
- `pickup_location` & `dropoff_location`: Text addresses for pickup and delivery points.
- `pickup_lat`, `pickup_lng`, `dropoff_lat`, `dropoff_lng`: Geocoded coordinates.

### 2.3 `products` Table (Marketplace / E-Commerce Items)
- `id`: Primary key for listed products.
- `seller_id`: FK to driver/seller.
- `price`: Product sale price.
- `images`: Comma-separated product photograph URLs.

---

## 3. Operational Integrity Verification
- Package safety and accountability rely on `recipient_name`, `recipient_phone`, `is_fragile`, and `verification_pin`.
- **Verdict**: All columns in Delivery Service tables are **CATEGORY A (ESSENTIAL)**. No column removals permitted.
