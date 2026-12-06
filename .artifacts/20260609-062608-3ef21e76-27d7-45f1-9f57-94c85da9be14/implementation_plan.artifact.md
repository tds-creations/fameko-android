# Fameko Rental Lifecycle Standardization & Implementation Plan

Implement the approved 2-stage rental lifecycle, cash-only payment recording, physical vehicle return verification, and role-based permissions across the Ktor backend, shared models, customer Android app, and driver/fleet owner Android app.

## User Review Required

> [!IMPORTANT]
> **Key Architectural & Business Decisions:**
> 1. **Two-Stage Booking**: Booking request initiates as `PENDING_OWNER_APPROVAL`. Fleet Owner approves (`APPROVED_AWAITING_PAYMENT`) or rejects (`REJECTED`).
> 2. **CASH ONLY Payments for Rentals**: Payments for rentals are CASH ONLY. Cash collection must be explicitly recorded by an authorized Fleet Owner (`recordCashPayment`) before handover code verification (`verifyRentalCode`). Paystack rental checkout is disabled without affecting rides or deliveries.
> 3. **Physical Return Confirmation**: Customers initiate returns (`RETURN_PENDING`). Rentals are completed (`COMPLETED`) ONLY when the Fleet Owner confirms physical receipt and selects the post-return vehicle status (`AVAILABLE` or `MAINTENANCE`).
> 4. **Scheduler & Expiry**: Background scheduler expires unapproved/unpaid booking requests after deadline. Active rentals past end time trigger overdue notifications without auto-completing unreturned vehicles.

---

## Open Questions

None. All business rules and technical contracts are fully specified and verified against the codebase.

---

## Proposed Changes

### 1. Shared Models & Core Data Contracts

#### [MODIFY] [RentalStatus.kt](file:///C:/Users/lampt/AndroidStudioProjects/FamekoDriver/shared-models/src/main/kotlin/com/example/famekodriver/core/domain/model/RentalStatus.kt)
- Expand `RentalStatus` enum to support all approved target states: `PENDING_OWNER_APPROVAL`, `APPROVED_AWAITING_PAYMENT`, `BOOKED`, `ACTIVE`, `RETURN_PENDING`, `COMPLETED`, `REJECTED`, `CANCELLED`, `EXPIRED`.

#### [MODIFY] [RentalModels.kt](file:///C:/Users/lampt/AndroidStudioProjects/FamekoDriver/shared-models/src/main/kotlin/com/example/famekodriver/core/domain/model/RentalModels.kt)
- Update `RentalBookRequest`, `Rental`, `RentalVehicle`, and response data classes to support cash payment fields, approval status, return request timestamps, and post-return vehicle conditions.

---

### 2. Ktor Backend & Database Layer

#### [MODIFY] [DatabaseInitializer.kt](file:///C:/Users/lampt/AndroidStudioProjects/FamekoDriver/backend/src/main/kotlin/com/example/famekodriver/backend/db/DatabaseInitializer.kt)
- Add ALTER TABLE migration columns to `rentals` table: `approved_at`, `cash_recorded_at`, `cash_recorded_by`, `return_requested_at`, `returned_at`, `returned_confirmed_by`, `post_return_vehicle_status`.

#### [MODIFY] [Repositories.kt](file:///C:/Users/lampt/AndroidStudioProjects/FamekoDriver/backend/src/main/kotlin/com/example/famekodriver/backend/db/Repositories.kt)
- Update `bookRental`: Set initial status to `PENDING_OWNER_APPROVAL`, `payment_method = 'CASH'`, `payment_status = 'PENDING'`.
- Implement `approveRental(rentalId, ownerId)`: Transition `PENDING_OWNER_APPROVAL` $\rightarrow$ `APPROVED_AWAITING_PAYMENT`, update vehicle status to `BOOKED` (`is_available = false`).
- Implement `rejectRental(rentalId, ownerId)`: Transition to `REJECTED`, release vehicle if no other booking.
- Implement `recordCashPayment(rentalId, ownerId, amount)`: Verify caller authority, set `payment_status = 'PAID'`, transition to `BOOKED`.
- Update `verifyRentalBooking(rentalId, code)`: Enforce `payment_status == 'PAID'` requirement, transition `BOOKED` $\rightarrow$ `ACTIVE`, set vehicle status to `RENTED`.
- Implement `requestRentalReturn(rentalId, customerId)`: Transition `ACTIVE` $\rightarrow$ `RETURN_PENDING`.
- Implement `confirmVehicleReturn(rentalId, ownerId, postReturnStatus)`: Transition `RETURN_PENDING` $\rightarrow$ `COMPLETED`, update vehicle status to `AVAILABLE` or `MAINTENANCE`.
- Update `syncVehicleAvailabilityStatus`: Handle all 9 rental states and 5 vehicle states accurately.

#### [MODIFY] [Routing.kt](file:///C:/Users/lampt/AndroidStudioProjects/FamekoDriver/backend/src/main/kotlin/com/example/famekodriver/backend/plugins/Routing.kt)
- Add endpoints:
  - `POST /rentals/approve/{id}`
  - `POST /rentals/reject/{id}`
  - `POST /rentals/record-cash-payment`
  - `POST /rentals/request-return/{id}`
  - `POST /rentals/confirm-return`
- Update `/rentals/book` to remove Paystack initialization for rentals (Cash only).

#### [MODIFY] [RentalScheduler.kt](file:///C:/Users/lampt/AndroidStudioProjects/FamekoDriver/backend/src/main/kotlin/com/example/famekodriver/backend/plugins/RentalScheduler.kt)
- Expire unpaid/unapproved booking requests after deadline (`EXPIRED`).
- Dispatch overdue alerts for `ACTIVE` rentals exceeding duration without auto-completing physically unreturned vehicles.

---

### 3. Core Android Library & Network Services

#### [MODIFY] [GeocodingService.kt](file:///C:/Users/lampt/AndroidStudioProjects/FamekoDriver/core/src/main/java/com/example/famekodriver/core/network/GeocodingService.kt)
- Add Retrofit API declarations for approve, reject, record-cash-payment, request-return, and confirm-return endpoints.

#### [MODIFY] [RentalRepository.kt](file:///C:/Users/lampt/AndroidStudioProjects/FamekoDriver/core/src/main/java/com/example/famekodriver/core/data/repository/RentalRepository.kt) & [DriverRepository.kt](file:///C:/Users/lampt/AndroidStudioProjects/FamekoDriver/core/src/main/java/com/example/famekodriver/core/data/repository/DriverRepository.kt)
- Add repository helper methods for all new lifecycle stage operations.

---

### 4. Customer Android App (`:app-customer`)

#### [MODIFY] [FleetSelectionScreen.kt](file:///C:/Users/lampt/AndroidStudioProjects/FamekoDriver/app-customer/src/main/java/com/example/famekodriver/customer/FleetSelectionScreen.kt)
- Render vehicle cards with accurate status badges (`AVAILABLE`, `BOOKED`, `RENTED`, `MAINTENANCE`).

#### [MODIFY] [RentalBookingScreen.kt](file:///C:/Users/lampt/AndroidStudioProjects/FamekoDriver/app-customer/src/main/java/com/example/famekodriver/customer/RentalBookingScreen.kt)
- Show Cash payment notice ("Payment method is Cash on Handover") and submit booking request (`PENDING_OWNER_APPROVAL`).

#### [MODIFY] [RentalsScreen.kt](file:///C:/Users/lampt/AndroidStudioProjects/FamekoDriver/app-customer/src/main/java/com/example/famekodriver/customer/RentalsScreen.kt) & [RentalDetailsScreen.kt](file:///C:/Users/lampt/AndroidStudioProjects/FamekoDriver/app-customer/src/main/java/com/example/famekodriver/customer/RentalDetailsScreen.kt)
- Render 5-stage lifecycle stepper: Request Submitted $\rightarrow$ Owner Approved $\rightarrow$ Cash Paid & Booked $\rightarrow$ Active Rental $\rightarrow$ Return Requested $\rightarrow$ Completed.
- Add "Initiate Return" button for active rentals.

---

### 5. Driver & Fleet Owner Android App (`:app`)

#### [MODIFY] [RentalsScreen.kt](file:///C:/Users/lampt/AndroidStudioProjects/FamekoDriver/app/src/main/java/com/example/famekodriver/RentalsScreen.kt)
- Render Rental Request Inbox with **Approve** and **Reject** buttons for `PENDING_OWNER_APPROVAL` requests.
- Add **Record Cash Payment** button for `APPROVED_AWAITING_PAYMENT` rentals.
- Add **Verify Booking Code** button for `BOOKED` rentals.
- Add **Confirm Return** dialog for `RETURN_PENDING` rentals with post-return status toggle (`AVAILABLE` vs `MAINTENANCE`).

#### [MODIFY] [FleetManagementScreen.kt](file:///C:/Users/lampt/AndroidStudioProjects/FamekoDriver/app/src/main/java/com/example/famekodriver/FleetManagementScreen.kt)
- Display real-time fleet vehicle statuses (`AVAILABLE`, `BOOKED`, `RENTED`, `MAINTENANCE`).

---

### 6. Integration & Automated Test Suite

#### [NEW] [RentalLifecycleStandardizationTest.kt](file:///C:/Users/lampt/AndroidStudioProjects/FamekoDriver/backend/src/test/kotlin/com/example/famekodriver/backend/RentalLifecycleStandardizationTest.kt)
- Unit and integration tests for all 16 required backend & Android test cases:
  1. Customer request & owner approval
  2. Owner rejection
  3. Cash payment recording
  4. Duplicate payment prevention
  5. Handover code verification rejection before payment
  6. Successful activation upon code verification post-payment
  7. Customer return request initiation
  8. Owner return confirmation & post-return status selection (`AVAILABLE` vs `MAINTENANCE`)
  9. Expiry of unapproved/unpaid bookings
  10. Overdue active rental alert generation without premature completion
  11. Date overlap & transaction lock concurrency
  12. Self-drive vs chauffeur operational isolation
  13. Role-based permission enforcement

---

## Verification Plan

### Automated Tests
- Execute `./gradlew :backend:test --stacktrace` to verify all 86+ backend unit/integration tests pass cleanly.
- Execute `./gradlew app:assembleDebug app-customer:assembleDebug` to verify compilation across all Android modules.

### Manual Verification
- Deploy `app` and `app-customer` onto connected test device / emulator.
- Walk through end-to-end lifecycle: Customer Request $\rightarrow$ Owner Approval $\rightarrow$ Record Cash Payment $\rightarrow$ Handshake Verification $\rightarrow$ Initiate Return $\rightarrow$ Owner Confirm Return $\rightarrow$ Verify Vehicle Availability Status restored.
