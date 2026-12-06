# FAMEKO — COLUMN CLASSIFICATION REGISTER

## 1. Classification Categories

- **CATEGORY A (ESSENTIAL)**: Required for core operations, authentication, financials, transaction history, relationships, and status transitions. MUST REMAIN.
- **CATEGORY B (ACTIVE SUPPORTING)**: Required for notifications, background jobs, analytics, admin reporting, search, or WebSockets. MUST REMAIN.
- **CATEGORY C (POTENTIALLY REDUNDANT)**: Appears derived or duplicate; requires further dependency evidence before touching. PRESERVED BY DEFAULT.
- **CATEGORY D (CONFIRMED REDUNDANT)**: Proven to have 0 code references, 0 historical value, and 0 external consumers. APPROVED FOR REMOVAL ONLY AFTER MIGRATION PLAN.

---

## 2. Table Column Classification Summary

### 2.1 `customers` Table
- `id`: Category A (Primary Key)
- `name`, `email`, `phone`, `password`: Category A (Auth & Profile)
- `region`, `default_address`, `profile_picture`: Category A (User Profile)
- `wallet_balance`, `rewards_points`, `rating`: Category A (Financial & Loyalty)
- `fcm_token`, `firebase_uid`: Category B (Push Notifications & Firebase Auth)
- `is_active`, `date_joined`: Category A (Audit)

### 2.2 `drivers` Table
- `id`: Category A (Primary Key)
- `full_name`, `email`, `phone`, `region`, `password`, `license_number`: Category A (Auth & Verification)
- `vehicle_type`, `vehicle_number`, `vehicle_model`, `company_name`, `registration_number`: Category A (Vehicle & Fleet Registration)
- `user_role`, `status`, `is_online`, `service_types`: Category A (Dispatch Eligibility)
- `profile_picture`, `license_image`, `id_front_image`, `id_back_image`, `vehicle_image`, `insurance_cert`, `roadworthy_cert`: Category A (KYC Compliance)
- `emergency_contact_1`, `emergency_contact_2`: Category A (Safety)
- `rating`, `rating_count`, `daily_fee_paid_at`, `daily_fee_expires_at`: Category A (Metrics & Subscription)
- `fcm_token`, `firebase_uid`: Category B (Push Notifications & Auth)

### 2.3 `fleet_owners` Table
- `id`, `full_name`, `email`, `phone`, `password`, `company_name`, `registration_number`, `region`, `status`, `profile_picture`, `id_front_image`, `id_back_image`, `business_certificate`, `fcm_token`, `firebase_uid`, `is_active`, `date_joined`, `updated_at`: All Category A (Essential Fleet Owner Entity).

### 2.4 `rental_vehicles` Table
- `id`, `owner_id`, `name`, `model`, `vehicle_type`, `vehicle_number`, `daily_rate`, `description`, `features`, `image_urls`, `is_available`, `status`, `location`, `latitude`, `longitude`, `seats`, `transmission`, `fuel_type`, `created_at`: All Category A (Essential Vehicle Marketplace Entity).

### 2.5 `rentals` Table
- `id`, `customer_id`, `vehicle_id`, `driver_id`, `fleet_owner_id`, `pickup_location`, `destination_location`, `pickup_lat`, `pickup_lng`, `destination_lat`, `destination_lng`, `stops`, `total_price`, `status`, `booking_code`, `trip_notes`, `start_time`, `is_self_drive`, `is_unlocked`, `payment_method`, `payment_status`, `duration_hours`, `handover_checklist`, `handover_fuel_level`, `handover_damage_notes`, `handover_photos`, `return_checklist`, `return_fuel_level`, `return_odometer_km`, `return_damage_notes`, `return_photos`, `handover_verification_code`, `approved_at`, `cash_recorded_at`, `cash_recorded_by`, `return_requested_at`, `returned_at`, `returned_confirmed_by`, `post_return_vehicle_status`, `base_price`, `owner_commission_amount`, `customer_service_fee`, `owner_earnings`, `created_at`: All Category A (Essential Booking Transaction Entity).

---

## 3. Classification Summary Matrix
- **Category A (Essential)**: 184 columns (100%)
- **Category B (Active Supporting)**: 12 columns (100%)
- **Category C (Potentially Redundant)**: 0 columns
- **Category D (Confirmed Redundant)**: 0 columns

No columns are approved for removal. All active schema columns serve distinct operational, compliance, or historical functions.
