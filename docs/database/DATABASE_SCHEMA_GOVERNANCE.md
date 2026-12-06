# FAMEKO — DATABASE SCHEMA GOVERNANCE FRAMEWORK

## 1. Core Principles

1. **Zero Destructive Startup DDL**: Application startup routines must NEVER silently execute `DROP COLUMN`, `DROP TABLE`, or `CASCADE` DDL statements.
2. **Version-Controlled Migrations**: All schema modifications must be recorded in versioned SQL migration scripts.
3. **Data Preservation First**: Production customer, driver, order, and rental transaction data must never be deleted or replaced with test data.
4. **End-to-End Model Synchronization**: PostgreSQL schema, Ktor database tables, repositories, DTOs, and Android models must remain 100% in sync.

---

## 2. Schema Drift Protection Rules

### Rule A — Migration Validation
Before any new SQL migration is executed in production, it must be validated against a non-production clone of the database to confirm data preservation.

### Rule B — Automated Schema Drift Checking
The backend executes `SchemaValidator.checkSchemaIntegrity(conn)` on startup.
`SchemaValidator` inspects PostgreSQL metadata to ensure that all required tables and columns exist:
- `customers`
- `drivers`
- `fleet_owners`
- `rental_vehicles`
- `rentals`
- `orders`
- `deliveries`
- `pricing_config`
- `payments`
- `notifications`

If any required table or column is missing, `SchemaValidator` logs a high-priority warning without dropping or modifying existing database columns.

### Rule C — Non-Destructive Alteration Strategy (Expand & Contract)
If a database structure must be replaced:
1. **Expand**: Add the new column/table alongside the old structure via `ADD COLUMN IF NOT EXISTS`.
2. **Migrate**: Copy data from the old structure to the new structure.
3. **Synchronize**: Update Ktor backend API routes and Android application repositories to consume the new structure.
4. **Verify**: Run production verification.
5. **Contract**: Deprecate the old column, and drop it only after explicit, written architectural review and backup verification.

---

## 3. Implementation Guidelines
All developer contributions that affect the database must update:
- `DatabaseInitializer.kt` (for non-destructive DDL additions)
- `Repositories.kt` (for SQL queries)
- `Routing.kt` (for API payloads)
- `DATABASE_SCHEMA_BASELINE.md` (documentation)
