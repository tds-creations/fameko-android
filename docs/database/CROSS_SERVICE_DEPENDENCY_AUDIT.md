# FAMEKO — CROSS-SERVICE DEPENDENCY AUDIT

## 1. Executive Summary
This audit inspects all cross-service dependencies, shared tables, foreign keys, and data relationships across Ride, Delivery, Scheduled Rides, and Rental modules.

---

## 2. Shared Table Dependencies

### 2.1 Identity & Accounts
- `customers`: Shared across Rides, Deliveries, Scheduled Rides, and Rentals.
- `drivers`: Shared across Rides, Deliveries, Scheduled Rides, Chauffeur Rentals, and Fleet Vehicle Ownership.
- `fleet_owners`: Shared across Fleet Vehicle Ownership, Rental Requests, Cash Confirmations, and Earnings Payouts.

### 2.2 Financial & Billing
- `pricing_config`: Shared across Ride Hailing, Package Delivery, Daily Service Fees, and Vehicle Rental Commission Splits (`rental_owner_commission_percent`, `rental_customer_service_fee_percent`).
- `payments`: Shared ledger recording `DAILY_FEE`, `RENTAL_BOOKING`, `RIDE_FARE`, and `TOPUP` transactions.

### 2.3 Real-Time & Communications
- `chat_messages`: Shared in-app messaging engine connecting passengers, drivers, and rental customers.
- `notifications`: Centralized push notification ledger servicing all user types (`CUSTOMER`, `DRIVER`, `FLEET_OWNER`).

---

## 3. Critical Dependency Matrix

| Column / Table | Ride Service | Delivery Service | Scheduled Rides | Rental Service | Admin Portal |
| :--- | :---: | :---: | :---: | :---: | :---: |
| `customers.id` | Yes | Yes | Yes | Yes | Yes |
| `drivers.id` | Yes | Yes | Yes | Yes (Chauffeur/Owner) | Yes |
| `rental_vehicles.owner_id` | No | No | No | Yes | Yes |
| `rentals.customer_id` | No | No | No | Yes | Yes |
| `orders.scheduled_time` | No | No | Yes | No | Yes |
| `pricing_config` | Yes | Yes | Yes | Yes | Yes |

---

## 4. Preservation Rule
Any column referenced in the Cross-Service Dependency Matrix is classified as **CATEGORY A (ESSENTIAL)**. Dropping or modifying any of these columns without dual-service migration is strictly prohibited.
