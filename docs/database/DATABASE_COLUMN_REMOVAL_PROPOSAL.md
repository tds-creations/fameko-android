# FAMEKO — DATABASE COLUMN REMOVAL PROPOSAL

## 1. Executive Summary
Following a comprehensive audit across all four Fameko services (Ride Hailing, Package Delivery, Scheduled Rides, Vehicle Rentals), **ZERO database columns have been approved for removal**.

Every column currently present in PostgreSQL serves a verified, active role in core business operations, authentication, KYC compliance, financial accounting, or audit logging.

---

## 2. Unintended Column Removal Investigation (Root Cause Analysis)

### 2.1 Discovered Defect
In line 642 of `DatabaseInitializer.kt` (`migrateFleetOwners()` function), destructive raw DDL statements were executing on every backend startup:
```sql
ALTER TABLE rental_vehicles DROP CONSTRAINT IF EXISTS rental_vehicles_owner_id_fkey;
ALTER TABLE rental_vehicles DROP CONSTRAINT IF EXISTS rental_vehicles_fleet_owner_id_fkey;
ALTER TABLE rental_vehicles DROP COLUMN IF EXISTS fleet_owner_id CASCADE;
ALTER TABLE drivers DROP COLUMN IF EXISTS fleet_owner_id CASCADE;
```

### 2.2 Mechanism of Failure
Executing `DROP COLUMN IF EXISTS ... CASCADE` on database startup meant that whenever the backend restarted on Railway or local environments, PostgreSQL dropped constraints and foreign key columns, causing data loss and runtime `PSQLException` column errors.

### 2.3 Corrective Action
- Removed all destructive `DROP COLUMN` and `CASCADE` DDL statements from startup routines.
- Updated `DatabaseInitializer.kt` to perform non-destructive `ADD COLUMN IF NOT EXISTS` migrations only.
- Implemented `SchemaValidator.kt` to detect schema drift at startup without altering or dropping existing columns.

---

## 3. Removal Proposal Register
- **Proposed Removals**: NONE (0 columns).
- **Status**: ALL EXISTING POSTGRESQL COLUMNS ARE PRESERVED.
