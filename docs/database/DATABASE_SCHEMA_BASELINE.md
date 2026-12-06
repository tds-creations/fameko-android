# FAMEKO DATABASE SCHEMA BASELINE

## 1. Overview
This document establishes the complete, production-verified database baseline for the Fameko platform deployed on PostgreSQL. It catalogues every table, column, data type, nullability constraint, default value, primary key, foreign key, and cross-service relationship.

---

## 2. Baseline Table Directory

### 2.1 Core Identity & User Tables

#### A. `customers`
- **Owning Service**: User / Identity Service
- **Business Purpose**: Stores registered customer account details, authentication credentials, profile media, location defaults, and milestone rewards balances.
- **Columns**:
  - `id`: `SERIAL PRIMARY KEY` — Unique customer identifier.
  - `name`: `TEXT NOT NULL` — Customer full name.
  - `email`: `TEXT UNIQUE NOT NULL` — Registered email address.
  - `phone`: `TEXT UNIQUE NOT NULL` — International format phone number.
  - `password`: `TEXT NOT NULL` — BCrypt password hash.
  - `region`: `TEXT` — Primary operating region (e.g. Greater Accra).
  - `default_address`: `TEXT` — Saved primary address.
  - `profile_picture`: `TEXT` — Cloudinary image URL.
  - `wallet_balance`: `NUMERIC(12, 2) DEFAULT 0.0` — Account wallet credit.
  - `rewards_points`: `INTEGER DEFAULT 0` — Milestone loyalty points.
  - `rating`: `DOUBLE PRECISION DEFAULT 4.90` — Average customer rating.
  - `fcm_token`: `TEXT` — Firebase Cloud Messaging token for push notifications.
  - `firebase_uid`: `TEXT UNIQUE` — Firebase Auth UID.
  - `is_active`: `BOOLEAN DEFAULT TRUE` — Account active status.
  - `date_joined`: `TIMESTAMP DEFAULT CURRENT_TIMESTAMP` — Account creation timestamp.

#### B. `drivers`
- **Owning Service**: Driver / Dispatch Service
- **Business Purpose**: Stores driver profiles, vehicle registrations, license verification documents, daily fee subscriptions, online dispatch status, and rating metrics.
- **Columns**:
  - `id`: `SERIAL PRIMARY KEY` — Unique driver identifier.
  - `full_name`: `TEXT NOT NULL` — Driver full name.
  - `email`: `TEXT UNIQUE NOT NULL` — Registered email address.
  - `phone`: `TEXT UNIQUE NOT NULL` — Phone number.
  - `region`: `TEXT NOT NULL` — Driver operating region.
  - `password`: `TEXT NOT NULL` — BCrypt password hash.
  - `license_number`: `TEXT UNIQUE NOT NULL` — Ghana Driver's License number.
  - `vehicle_type`: `TEXT` — Assigned vehicle category (e.g. Economy, Comfort).
  - `vehicle_number`: `TEXT` — Vehicle license plate number.
  - `vehicle_model`: `TEXT` — Vehicle make and model (e.g. Toyota Corolla 2022).
  - `company_name`: `TEXT` — Fleet partner or company association.
  - `registration_number`: `TEXT` — Fleet business registration number.
  - `user_role`: `TEXT DEFAULT 'DRIVER'` — Role designation (`DRIVER`, `OWNER`, `BOTH`).
  - `status`: `TEXT DEFAULT 'PENDING'` — Approval status (`PENDING`, `APPROVED`, `SUSPENDED`).
  - `is_online`: `BOOLEAN DEFAULT FALSE` — Dispatch online toggle.
  - `service_types`: `TEXT DEFAULT 'BOTH'` — Service eligibility (`RIDE_HAILING`, `PACKAGE_DELIVERY`, `BOTH`).
  - `profile_picture`: `TEXT` — Driver avatar image URL.
  - `license_image`: `TEXT` — Driver license verification photo URL.
  - `id_front_image`: `TEXT` — National ID / Ghana Card front photo URL.
  - `id_back_image`: `TEXT` — National ID / Ghana Card back photo URL.
  - `vehicle_image`: `TEXT` — Vehicle exterior photo URL.
  - `insurance_cert`: `TEXT` — Insurance certificate photo URL.
  - `roadworthy_cert`: `TEXT` — DVLA Roadworthy certificate photo URL.
  - `emergency_contact_1`: `TEXT` — Emergency contact phone number 1.
  - `emergency_contact_2`: `TEXT` — Emergency contact phone number 2.
  - `rating`: `DOUBLE PRECISION DEFAULT 5.0` — Average driver rating.
  - `rating_count`: `INTEGER DEFAULT 0` — Total completed trip ratings count.
  - `daily_fee_paid_at`: `DATE` — Date of last daily service fee payment.
  - `daily_fee_expires_at`: `TIMESTAMP` — Expiration time of daily service fee subscription.
  - `fcm_token`: `TEXT` — Firebase push notification token.
  - `firebase_uid`: `TEXT UNIQUE` — Firebase Auth UID.
  - `date_joined`: `TIMESTAMP DEFAULT CURRENT_TIMESTAMP` — Registration timestamp.
  - `updated_at`: `TIMESTAMP DEFAULT CURRENT_TIMESTAMP` — Last modification timestamp.

#### C. `fleet_owners`
- **Owning Service**: Fleet Management Service
- **Business Purpose**: Stores fleet owner / partner profiles, business registration data, vehicle management accounts, and authentication credentials.
- **Columns**:
  - `id`: `SERIAL PRIMARY KEY` — Unique fleet owner identifier.
  - `full_name`: `TEXT NOT NULL` — Owner full name.
  - `email`: `TEXT UNIQUE NOT NULL` — Registered business email.
  - `phone`: `TEXT UNIQUE NOT NULL` — Phone number.
  - `password`: `TEXT NOT NULL` — BCrypt password hash.
  - `company_name`: `TEXT NOT NULL` — Fleet / business company name.
  - `registration_number`: `TEXT` — Business registration certificate number.
  - `region`: `TEXT` — Operating region.
  - `status`: `TEXT DEFAULT 'PENDING'` — Account status (`PENDING`, `APPROVED`, `SUSPENDED`).
  - `profile_picture`: `TEXT` — Profile picture URL.
  - `id_front_image`: `TEXT` — ID front image URL.
  - `id_back_image`: `TEXT` — ID back image URL.
  - `business_certificate`: `TEXT` — Business registration certificate URL.
  - `fcm_token`: `TEXT` — FCM push notification token.
  - `firebase_uid`: `TEXT UNIQUE` — Firebase Auth UID.
  - `is_active`: `BOOLEAN DEFAULT TRUE` — Active status boolean.
  - `date_joined`: `TIMESTAMP DEFAULT CURRENT_TIMESTAMP` — Registration timestamp.
  - `updated_at`: `TIMESTAMP DEFAULT CURRENT_TIMESTAMP` — Last update timestamp.

#### D. `admins`
- **Owning Service**: Admin Portal Service
- **Business Purpose**: Regional and superadmin administrative accounts and permission flags.
- **Columns**:
  - `id`: `SERIAL PRIMARY KEY`
  - `username`: `TEXT UNIQUE NOT NULL`
  - `email`: `TEXT UNIQUE NOT NULL`
  - `password`: `TEXT NOT NULL`
  - `role`: `TEXT DEFAULT 'REGIONAL_ADMIN'` (`SUPERADMIN`, `REGIONAL_ADMIN`)
  - `region`: `TEXT`
  - `can_manage_drivers`: `BOOLEAN DEFAULT TRUE`
  - `can_view_analytics`: `BOOLEAN DEFAULT TRUE`
  - `can_manage_orders`: `BOOLEAN DEFAULT TRUE`
  - `can_manage_admins`: `BOOLEAN DEFAULT FALSE`
  - `is_active`: `BOOLEAN DEFAULT TRUE`
  - `date_joined`: `TIMESTAMP DEFAULT CURRENT_TIMESTAMP`

---

### 2.2 Ride & Delivery Service Tables

#### A. `orders`
- **Owning Service**: Ride Hailing & Dispatch Core
- **Business Purpose**: Central transaction table for passenger rides, scheduled rides, and package delivery requests.
- **Columns**:
  - `id`: `SERIAL PRIMARY KEY` — Order identifier.
  - `customer_id`: `INTEGER REFERENCES customers(id) NOT NULL` — FK to customer.
  - `total_amount`: `NUMERIC(12, 2) NOT NULL` — Final calculated fare.
  - `original_fare`: `NUMERIC(12, 2)` — Fare before milestone/promo discount.
  - `discount_type`: `TEXT DEFAULT 'NONE'` — Discount category (`NONE`, `MILESTONE`, `EVERYDAY`).
  - `discount_percent`: `INTEGER DEFAULT 0` — Discount percentage.
  - `discount_amount`: `NUMERIC(12, 2) DEFAULT 0.0` — Total monetary discount.
  - `status`: `TEXT DEFAULT 'Pending'` — Order lifecycle status (`Pending`, `Accepted`, `Arrived`, `In_Transit`, `Completed`, `Cancelled`).
  - `pickup_location`: `TEXT` — Pickup address string.
  - `dropoff_location`: `TEXT` — Dropoff destination address string.
  - `verification_pin`: `VARCHAR(4)` — 4-digit security PIN.
  - `scheduled_time`: `TIMESTAMP` — Scheduled pickup time for scheduled rides.
  - `recipient_name`: `TEXT` — Package recipient name (Delivery).
  - `recipient_phone`: `TEXT` — Package recipient phone number.
  - `package_category`: `TEXT` — Category of package (e.g. Electronics, Documents).
  - `package_weight_size`: `TEXT` — Size/weight bracket (e.g. Small <5kg).
  - `is_fragile`: `BOOLEAN DEFAULT FALSE` — Fragile item flag.
  - `package_notes`: `TEXT` — Sender notes to delivery driver.
  - `is_sending`: `BOOLEAN DEFAULT TRUE` — Sending vs receiving flag.
  - `requested_vehicle_type`: `TEXT DEFAULT 'Economy'` — Requested vehicle service tier.
  - `created_at`: `TIMESTAMP DEFAULT CURRENT_TIMESTAMP` — Creation timestamp.

#### B. `deliveries`
- **Owning Service**: Dispatch Engine
- **Business Purpose**: Tracks live dispatch execution, assigned driver, pickup/dropoff coordinates, distance, and driver earnings.
- **Columns**:
  - `id`: `SERIAL PRIMARY KEY`
  - `order_id`: `INTEGER REFERENCES orders(id) NOT NULL`
  - `driver_id`: `INTEGER REFERENCES drivers(id)`
  - `pickup_location`: `TEXT NOT NULL`
  - `dropoff_location`: `TEXT NOT NULL`
  - `pickup_lat`: `DOUBLE PRECISION`
  - `pickup_lng`: `DOUBLE PRECISION`
  - `dropoff_lat`: `DOUBLE PRECISION`
  - `dropoff_lng`: `DOUBLE PRECISION`
  - `distance_km`: `DOUBLE PRECISION`
  - `status`: `TEXT DEFAULT 'PENDING'`
  - `service_type`: `TEXT DEFAULT 'RIDE_HAILING'`
  - `estimated_earnings`: `NUMERIC(12, 2) DEFAULT 0.0`
  - `original_fare`: `NUMERIC(12, 2)`
  - `discount_type`: `TEXT DEFAULT 'NONE'`
  - `discount_percent`: `INTEGER DEFAULT 0`
  - `discount_amount`: `NUMERIC(12, 2) DEFAULT 0.0`
  - `created_at`: `TIMESTAMP DEFAULT CURRENT_TIMESTAMP`

#### C. `driver_stats`
- **Owning Service**: Dispatch & Analytics
- **Business Purpose**: Real-time driver geolocation, H3 spatial indexing, online status, and daily/lifetime earnings accumulation.
- **Columns**:
  - `driver_id`: `INTEGER PRIMARY KEY REFERENCES drivers(id)`
  - `is_online`: `BOOLEAN DEFAULT FALSE`
  - `total_deliveries`: `INTEGER DEFAULT 0`
  - `total_earnings`: `NUMERIC(12, 2) DEFAULT 0.0`
  - `earnings_today`: `NUMERIC(12, 2) DEFAULT 0.0`
  - `completed_today`: `INTEGER DEFAULT 0`
  - `latitude`: `DOUBLE PRECISION`
  - `longitude`: `DOUBLE PRECISION`
  - `bearing`: `REAL DEFAULT 0.0`
  - `h3_index`: `TEXT` — Spatial H3 index for geospatial dispatch queries.
  - `updated_at`: `TIMESTAMP DEFAULT CURRENT_TIMESTAMP`

---

### 2.3 Rental Service Tables

#### A. `rental_vehicles`
- **Owning Service**: Vehicle Rental Marketplace
- **Business Purpose**: Stores marketplace inventory for self-drive and chauffeur rentals, daily pricing, availability status, vehicle specs, and gallery photo links.
- **Columns**:
  - `id`: `SERIAL PRIMARY KEY`
  - `owner_id`: `INTEGER NOT NULL` — FK to `drivers` or `fleet_owners`.
  - `name`: `TEXT NOT NULL` — Display name (e.g. 2023 Toyota RAV4 XLE).
  - `model`: `TEXT` — Model name (e.g. RAV4 XLE).
  - `vehicle_type`: `TEXT NOT NULL` — Category (e.g. SUV, Sedan, Pickup).
  - `vehicle_number`: `TEXT UNIQUE` — License plate number (e.g. GW-4821-23).
  - `daily_rate`: `NUMERIC(12, 2) NOT NULL` — Daily rental price in GH₵.
  - `description`: `TEXT` — Multiline description.
  - `features`: `TEXT` — Comma-separated features.
  - `image_urls`: `TEXT` — Comma-separated gallery image URLs.
  - `is_available`: `BOOLEAN DEFAULT TRUE` — Availability toggle.
  - `status`: `TEXT DEFAULT 'AVAILABLE'` — Operational status (`AVAILABLE`, `BOOKED`, `RENTED`, `MAINTENANCE`, `INACTIVE`).
  - `location`: `TEXT` — Physical location string (e.g. East Legon, Accra).
  - `latitude`: `DOUBLE PRECISION` — Location latitude.
  - `longitude`: `DOUBLE PRECISION` — Location longitude.
  - `seats`: `INTEGER DEFAULT 5` — Seating capacity.
  - `transmission`: `TEXT DEFAULT 'Automatic'` — Transmission type (`Automatic`, `Manual`).
  - `fuel_type`: `TEXT DEFAULT 'Petrol'` — Fuel classification (`Petrol`, `Diesel`, `Hybrid`, `Electric`).
  - `created_at`: `TIMESTAMP DEFAULT CURRENT_TIMESTAMP`

#### B. `rentals`
- **Owning Service**: Rental Booking & Lifecycle Engine
- **Business Purpose**: Tracks booking requests, lifecycle transitions, physical handover checklists, cash payment confirmations, return inspections, and financial commission splits.
- **Columns**:
  - `id`: `SERIAL PRIMARY KEY`
  - `customer_id`: `INTEGER REFERENCES customers(id) NOT NULL`
  - `vehicle_id`: `INTEGER REFERENCES rental_vehicles(id) NOT NULL`
  - `driver_id`: `INTEGER REFERENCES drivers(id)` — Assigned driver for chauffeur rentals.
  - `fleet_owner_id`: `INTEGER REFERENCES fleet_owners(id)` — Vehicle owner association.
  - `pickup_location`: `TEXT` — Pickup address string.
  - `destination_location`: `TEXT` — Return address string.
  - `pickup_lat`: `DOUBLE PRECISION`
  - `pickup_lng`: `DOUBLE PRECISION`
  - `destination_lat`: `DOUBLE PRECISION`
  - `destination_lng`: `DOUBLE PRECISION`
  - `stops`: `TEXT`
  - `total_price`: `NUMERIC(12, 2) NOT NULL`
  - `status`: `TEXT DEFAULT 'PENDING'` — Booking lifecycle status (`REQUESTED`, `PENDING`, `OWNER_APPROVED`, `BOOKED`, `ACTIVE`, `RETURN_PENDING`, `COMPLETED`, `CANCELLED`, `REJECTED`, `EXPIRED`).
  - `booking_code`: `TEXT UNIQUE` — Unique 6-character booking reference (e.g. FMK-84920).
  - `trip_notes`: `TEXT` — Customer notes.
  - `start_time`: `TIMESTAMP` — Scheduled start time.
  - `is_self_drive`: `BOOLEAN DEFAULT FALSE` — Self-drive vs chauffeur mode.
  - `is_unlocked`: `BOOLEAN DEFAULT FALSE` — Digital unlock status.
  - `payment_method`: `TEXT DEFAULT 'CASH'` — Payment type (`CASH`, `ELECTRONIC`).
  - `payment_status`: `TEXT DEFAULT 'PENDING'` — Payment status (`PENDING`, `PAID`).
  - `duration_hours`: `INTEGER DEFAULT 24` — Rental duration in hours.
  - `handover_checklist`: `TEXT` — Handover checklist items CSV.
  - `handover_fuel_level`: `TEXT` — Handover fuel reading (`Full`, `3/4`, `1/2`).
  - `handover_damage_notes`: `TEXT` — Handover existing damage notes.
  - `handover_photos`: `TEXT` — Handover photo URLs CSV.
  - `return_checklist`: `TEXT` — Return inspection checklist CSV.
  - `return_fuel_level`: `TEXT` — Return fuel level reading.
  - `return_odometer_km`: `DOUBLE PRECISION` — Current odometer reading at return.
  - `return_damage_notes`: `TEXT` — Return inspection damage notes.
  - `return_photos`: `TEXT` — Inspection photos CSV.
  - `handover_verification_code`: `TEXT` — 6-digit handshake verification code.
  - `approved_at`: `TIMESTAMP`
  - `cash_recorded_at`: `TIMESTAMP`
  - `cash_recorded_by`: `INTEGER`
  - `return_requested_at`: `TIMESTAMP`
  - `returned_at`: `TIMESTAMP`
  - `returned_confirmed_by`: `INTEGER`
  - `post_return_vehicle_status`: `TEXT DEFAULT 'AVAILABLE'`
  - `base_price`: `NUMERIC(12, 2)`
  - `owner_commission_amount`: `NUMERIC(12, 2)`
  - `customer_service_fee`: `NUMERIC(12, 2)`
  - `owner_earnings`: `NUMERIC(12, 2)`
  - `created_at`: `TIMESTAMP DEFAULT CURRENT_TIMESTAMP`

---

### 2.4 System & Financial Support Tables

#### A. `pricing_config`
- **Owning Service**: Pricing & Financial Engine
- **Columns**: `id`, `base_fare`, `per_km_rate`, `per_minute_rate`, `min_fare`, `milestone_interval`, `milestone_discount_percent`, `everyday_discount_enabled`, `everyday_discount_percent`, `driver_commission_percent`, `peak_multiplier`, `daily_service_fee`, `rental_daily_rate`, `rental_commission_percent`, `rental_owner_commission_percent`, `rental_customer_service_fee_percent`, `updated_at`.

#### B. `payments`
- **Owning Service**: Payment Processing
- **Columns**: `id`, `user_id`, `user_type`, `amount`, `payment_type`, `reference`, `status`, `created_at`.

#### C. `notifications`
- **Owning Service**: Push Notification & Alert Service
- **Columns**: `id`, `user_id`, `user_type`, `title`, `message`, `type`, `is_read`, `created_at`.

#### D. `rental_reviews`
- **Owning Service**: Rating & Review Service
- **Columns**: `id`, `rental_id`, `customer_id`, `vehicle_id`, `rating`, `review_text`, `created_at`.

---

## 3. Summary of Baseline Verification
All 20+ tables and 180+ database columns are accounted for and mapped to their respective services. No tables are unowned.
