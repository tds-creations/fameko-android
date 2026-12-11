# Fameko Hardcoded Data & Fallback Removal Report

## Executive Summary
A project-wide audit and cleanup was performed across all Fameko modules (`:backend`, `:app`, `:app-customer`, `:app-admin`, `:core`, `:shared-models`). All sample business data, fake accounts, hardcoded identities, fallback driver/fleet-owner default objects, and static lists were removed. Railway PostgreSQL is established as the sole authoritative source of truth via Ktor backend API endpoints.

---

## 1. Discovered & Eliminated Hardcoded/Fallback Data Sources

1. **`DatabaseInitializer.kt` (`:backend`)**:
   - `seedTestCustomer()`: Inserted fake customer (`testcustomer@fameko.com`, `Test Customer`).
   - `seedRentalVehicles()`: Inserted 6 demo rental vehicles (`2023 Toyota RAV4 XLE`, `2022 Toyota Corolla`, `2021 Honda CR-V`, `2022 Toyota Hilux 4x4`, `2020 Kia Sportage`, `2024 Hyundai Tucson`).
   - `seedRentals()`: Inserted fake rental bookings (`FMK-84920`, `FMK-83104`).
   - `seedAdmin()`: Inserted admin account with hardcoded email `niiodartei24@gmail.com`.
   - *Correction*: Removed all four seeding functions and their execution calls during DB initialization. Retained schema migrations (`createTables`, `migrateTables`, `migrateFleetOwners`, `seedRideCategories`).

2. **Backend Queries & Repositories (`Repositories.kt`, `Routing.kt`)**:
   - `getDriverRentals()`: Query previously mixed driver ID and vehicle owner ID with `OR` clauses (`r.driver_id = ? OR v.owner_id = ?`), confusing driver and fleet-owner identity when numeric IDs overlapped. Hardcoded fallbacks (`"GW-4821-23"`, `"+233 24 123 4567"`, `"KB"`, `"East Legon, Accra"`, `"Oct 12 – Oct 15, 2025"`, `"482915"`) were generated for missing columns.
   - `getDriverProfile()`: Fell back to `getFleetOwnerProfile(id)` when a driver ID was not found in `drivers`.
   - `getDriverEmail()` in `Routing.kt`: Fell back to `"driver_$driverId@example.com"`.
   - *Correction*:
     - Refactored `getDriverRentals()` to strictly isolate driver vs. fleet owner queries based on authenticated role (`ROLE`) or ID prefix (`OWNER:` vs `DRIVER:`).
     - Removed all fake identity/location/plate string fallbacks.
     - Removed fleet-owner fallback in `getDriverProfile()`.
     - `Routing.kt` now returns a proper HTTP 404 error if driver email is not in database.

3. **Android Client & Admin Screens (`:app`, `:app-customer`, `:app-admin`, `:core`)**:
   - **`RentalHistoryScreen.kt` (`:app-customer`)**: Contained a hardcoded static `remember { listOf(...) }` with 4 fake historical rentals (`FMK-84920`, `FMK-83104`, `FMK-81055`, `FMK-79412`). Updated to dynamically fetch from `RentalRepository.getCustomerRentals()`.
   - **Hardcoded Fallback IDs (`?: "1"`, `?: 1`)**: Found in `CustomerAccountScreen`, `CustomerMyRentalsScreen`, `RentalBookingScreen`, `CustomerHistoryScreens`, `CustomerSupportScreens`, `AddRentalVehicleScreen`, `ConfirmedBookingsScreen`, `FleetActiveRentalsScreen`, `FleetEarningsScreen`, `FleetExpectedReturnsScreen`, `FleetManagementScreen`, `FleetNotificationsScreen`, `FleetRentalHistoryScreen`, `RentalDashboardScreen`, `RentalInventoryScreen`, `RentalRequestsScreen`, `RentalsScreen`, and `FamekoSupportScreen`. Removed `?: 1` / `?: "1"` fallback IDs when unauthenticated or session ID is null.
   - **Sample UI Default Strings**: Default placeholders like `"Kwame Boateng"`, `"FMK-84920"`, `"2023 Toyota RAV4 XLE"`, `"GW-4821-23"`, `"1950.0"`, `"Oct 12 – Oct 15, 2025"`, `"482915"` in review, handover, inspection, return, and receipt screens were replaced with clean generic fallbacks (`""`, `"N/A"`, `"Customer"`, `"Rental Vehicle"`).

---

## 2. Files Modified

| Module | File | Modification Summary |
| :--- | :--- | :--- |
| `:backend` | `DatabaseInitializer.kt` | Removed `seedTestCustomer`, `seedRentalVehicles`, `seedRentals`, `seedAdmin`. |
| `:backend` | `Repositories.kt` | Added `fo` JOIN in `getAllRentals()` for vehicle owner info; refactored `getDriverRentals()` for strict driver/owner separation; removed fake default strings; removed fleet-owner fallback in `getDriverProfile()`. |
| `:backend` | `Routing.kt` | Removed `"driver_$driverId@example.com"` fallback; updated `/api/driver/rentals/{driverId}` to respect role/prefix. |
| `:backend` | `HardcodedAndFallbackDataRemovalTest.kt` | Added comprehensive regression test suite verifying 10 strict data removal criteria. |
| `:app-admin` | `AdminMapActivity.kt` | Updated `AdminRentalsScreen` to display actual vehicle owner name, company name, and phone number. |
| `:app-admin` | `AdminSupportChatScreen.kt` | Removed `?: 9999` hardcoded fallback ID. |
| `:app-customer` | `RentalHistoryScreen.kt` | Replaced static sample list with dynamic API call to `getCustomerRentals()`. |
| `:app-customer` | `CustomerAccountScreen.kt` | Removed `?: "1"` fallback customer ID. |
| `:app-customer` | `CustomerMyRentalsScreen.kt` | Removed `?: "1"` fallback customer ID. |
| `:app-customer` | `RentalBookingScreen.kt` | Removed `?: "1"` fallback customer ID. |
| `:app-customer` | `CustomerHistoryScreens.kt` | Removed `?: "1"` fallback customer ID. |
| `:app-customer` | `CustomerSupportScreens.kt` | Removed `?: "1"` fallback customer ID. |
| `:app-customer` | Customer Rental UI Screens | Cleaned sample default fallbacks in `ActiveRentalDashboardScreen`, `RentalDetailsScreen`, `RentalHandoverPrepScreen`, `RentalHandoverVerificationScreen`, `RentalReceiptScreen`, `RentalReturnInfoScreen`, `RentalReturnStatusScreen`, `RentalSupportScreen`, `RentalsScreen`. |
| `:app` | `AddRentalVehicleScreen.kt` | Removed `?: "1"` fallback ID and prefilled RAV4 sample text. |
| `:app` | `ConfirmedBookingsScreen.kt` | Removed `?: "1"` fallback ID and sample defaults. |
| `:app` | `FleetActiveRentalsScreen.kt` | Removed `?: "1"` fallback ID and sample defaults. |
| `:app` | `FleetEarningsScreen.kt` | Removed `?: "1"` fallback ID. |
| `:app` | `FleetExpectedReturnsScreen.kt` | Removed `?: "1"` fallback ID. |
| `:app` | `FleetManagementScreen.kt` | Removed `?: "1"` fallback ID. |
| `:app` | `FleetNotificationsScreen.kt` | Removed `?: "1"` fallback ID. |
| `:app` | `FleetRentalHistoryScreen.kt` | Removed `?: "1"` fallback ID. |
| `:app` | `RentalDashboardScreen.kt` | Removed `?: 1` fallback ID and sample defaults. |
| `:app` | `RentalInventoryScreen.kt` | Removed `?: 1` fallback ID. |
| `:app` | `RentalRequestsScreen.kt` | Removed `?: "1"` fallback ID and sample defaults. |
| `:app` | `ReviewRentalRequestScreen.kt` | Removed sample defaults and hardcoded `"GW-4821-23"` plate. |
| `:app` | Fleet Workflow Screens | Cleaned sample default fallbacks in `ConfirmApprovalScreen`, `FleetCashPaymentScreen`, `FleetConfirmReturnScreen`, `FleetHandoverPrepScreen`, `FleetHandoverSuccessScreen`, `FleetHandoverVerificationScreen`, `FleetReturnInspectionScreen`, `FleetReturnSuccessScreen`, `FleetVehicleDetailsScreen`, `RentalsScreen`. |
| `:core` | `FamekoSupportScreen.kt` | Removed `?: 1` fallback ID. |

---

## 3. Data Sources & Database Verification

- **Authoritative Flow**: Railway PostgreSQL -> Ktor backend repositories -> REST API JSON responses -> Android / Admin UI State.
- **Table Isolation**:
  - `drivers` table is authoritative for driver profiles (`full_name`, `email`, `phone`, `license_number`, `vehicle_number`, etc.).
  - `fleet_owners` table is authoritative for fleet owner profiles (`full_name`, `email`, `phone`, `company_name`, `registration_number`, etc.).
  - `rentals` -> `rental_vehicles` -> `fleet_owners` resolves vehicle ownership dynamically (`v.owner_id = fo.id`).
- **Data Integrity**: Existing production records in Railway PostgreSQL were preserved untouched; no destructive or database wipe operations were run.

---

## 4. Test & Build Execution Results

1. **Backend Unit Tests**:
   - Task: `:backend:test`
   - Result: `52 passed, 0 failed, 4 skipped`.
   - Included new test suite `HardcodedAndFallbackDataRemovalTest.kt` verifying all 10 criteria.

2. **Project Build**:
   - Task: `assembleDebug`
   - Result: `Build finished successfully`.

---

## 5. Remaining Hardcoded Content Classification

- **Service Categories (`ride_categories`)**:
  - Configuration entries (`Economy`, `Comfort`, `Pragya`) in `DatabaseInitializer.kt` define system service tiers and base pricing parameters. These are legitimate system service configuration data, not account or identity seeding.
- **Accra Presets & Location Autocomplete (`defaultAccraSpots`, `accraPresets`)**:
  - Pre-seeded map coordinates for major landmarks (e.g. Kotoka Airport, Accra Mall) used for UI location search autocomplete. These are legitimate geographic reference data.
- **UI System Texts & Labels**:
  - Material 3 button text, tab headers, and empty state instruction messages are standard static UI resource strings.

---

## Conclusion

Fameko now operates entirely using dynamically retrieved database records from Railway PostgreSQL. New fleet owners, drivers, customers, rental vehicles, and rental bookings appear automatically in the client and admin applications without requiring source code modifications or sample data seeding.
