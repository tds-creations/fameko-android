# FAMEKO — RENTAL SERVICE DATABASE SCHEMA AUDIT

## 1. Service Scope
The Rental Service supports short-term and long-term vehicle rentals across Ghana for self-drive and chauffeur configurations. It manages vehicle inventory, fleet owner accounts, booking lifecycles, cash payment verification, physical handover checklists, and vehicle return inspections.

---

## 2. Table & Column Dependency Audit

### 2.1 `rental_vehicles` Table
- `id`: Primary key.
- `owner_id`: FK linking to `drivers` or `fleet_owners`. Essential for account isolation.
- `name`: Vehicle display name (e.g. 2023 Toyota RAV4 XLE).
- `model`: Model sub-name (e.g. RAV4 XLE).
- `vehicle_type`: Vehicle category (`SUV`, `Sedan`, `Pickup`, `Luxury`, `Van`).
- `vehicle_number`: License plate number (e.g. GW-4821-23).
- `daily_rate`: Price per day in GH₵.
- `description`: Detailed description.
- `features`: CSV features list (e.g. Air Conditioning, GPS, Backup Camera).
- `image_urls`: CSV gallery image URLs.
- `status`: Marketplace status (`AVAILABLE`, `BOOKED`, `RENTED`, `MAINTENANCE`, `INACTIVE`).
- `is_available`: Boolean toggle.
- `location`, `latitude`, `longitude`: Geolocation of handover hub.
- `seats`, `transmission`, `fuel_type`: Vehicle specifications.

### 2.2 `rentals` Table
- `id`: Primary key for rental booking.
- `customer_id`: FK to `customers`.
- `vehicle_id`: FK to `rental_vehicles`.
- `driver_id`: FK to `drivers` (assigned driver for chauffeur rentals).
- `fleet_owner_id`: FK to `fleet_owners`.
- `booking_code`: Unique 6-character code (e.g. FMK-84920).
- `status`: Lifecycle status (`REQUESTED`, `OWNER_APPROVED`, `BOOKED`, `ACTIVE`, `RETURN_PENDING`, `COMPLETED`, `CANCELLED`, `REJECTED`, `EXPIRED`).
- `total_price`: Total rental cost in GH₵.
- `is_self_drive`: Boolean toggle (`Self-drive` vs `Chauffeur`).
- `payment_method`: `CASH` or `ELECTRONIC`.
- `payment_status`: `PENDING` or `PAID`.
- `duration_hours`: Duration in hours.
- `handover_checklist`, `handover_fuel_level`, `handover_damage_notes`, `handover_photos`: Physical handover record.
- `return_checklist`, `return_fuel_level`, `return_odometer_km`, `return_damage_notes`, `return_photos`: Physical return inspection record.
- `handover_verification_code`: 6-digit handshake verification code.
- `owner_earnings`, `owner_commission_amount`, `customer_service_fee`: Commission breakdown.

### 2.3 `fleet_owners` Table
- `id`, `full_name`, `email`, `phone`, `company_name`, `registration_number`, `region`, `status`, `fcm_token`.

---

## 3. Operational Integrity Verification
- **Lifecycle Enforced**: `REQUESTED` → `OWNER_APPROVED` → `BOOKED` → `ACTIVE` → `RETURN_PENDING` → `COMPLETED`.
- **Handover & Return Integrity**: `handover_verification_code`, `handover_fuel_level`, `return_odometer_km`, `return_damage_notes` preserve physical inspection evidence.
- **Verdict**: All columns in Rental Service tables are **CATEGORY A (ESSENTIAL)**. No column removals permitted.
