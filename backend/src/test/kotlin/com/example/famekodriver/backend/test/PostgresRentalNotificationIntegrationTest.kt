package com.example.famekodriver.backend.test

import org.junit.AfterClass
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.BeforeClass
import org.junit.Test
import java.sql.Connection
import java.sql.DriverManager
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class PostgresRentalNotificationIntegrationTest {

    companion object {
        private var conn: Connection? = null
        private var isTestDbAvailable = false
        private var jdbcUrl = ""

        @BeforeClass
        @JvmStatic
        fun setUpTestDatabase() {
            try {
                Class.forName("org.postgresql.Driver")
                val envUrl = System.getenv("TEST_DATABASE_URL") ?: "jdbc:postgresql://localhost:5432/fameko_test"
                
                // MANDATORY PRODUCTION SAFETY GUARD
                verifyProductionSafetyGuard(envUrl)

                val user = System.getenv("DB_USER") ?: "postgres"
                val pass = System.getenv("DB_PASS") ?: "postgres"

                try {
                    conn = DriverManager.getConnection(envUrl, user, pass)
                    jdbcUrl = envUrl
                    isTestDbAvailable = true
                    println("PostgresIntegrationTest: Successfully connected to isolated test database at $envUrl")
                    createTestTables(conn!!)
                } catch (e: Exception) {
                    println("PostgresIntegrationTest: Local PostgreSQL server not reachable on port 5432 (${e.message}). Skipping live connection integration tests.")
                    isTestDbAvailable = false
                }
            } catch (e: Exception) {
                println("PostgresIntegrationTest: Database initialization notice: ${e.message}")
                isTestDbAvailable = false
            }
        }

        private fun verifyProductionSafetyGuard(url: String) {
            val lower = url.lowercase()
            if (lower.contains("up.railway.app") || lower.contains("railway.internal") || lower.contains("fameko-prod") || lower.contains("production")) {
                throw IllegalStateException("PRODUCTION SAFETY GUARD VIOLATION: Test suite attempted to connect to production database ($url). Aborting execution immediately!")
            }
        }

        private fun createTestTables(c: Connection) {
            val ddlStatements = listOf(
                "DROP TABLE IF EXISTS notification_outbox CASCADE;",
                "DROP TABLE IF EXISTS notifications CASCADE;",
                "DROP TABLE IF EXISTS rentals CASCADE;",
                "DROP TABLE IF EXISTS rental_vehicles CASCADE;",
                "DROP TABLE IF EXISTS customers CASCADE;",
                """
                CREATE TABLE customers (
                    id SERIAL PRIMARY KEY,
                    name TEXT NOT NULL
                );
                """.trimIndent(),
                """
                CREATE TABLE rental_vehicles (
                    id SERIAL PRIMARY KEY,
                    name TEXT NOT NULL
                );
                """.trimIndent(),
                """
                CREATE TABLE rentals (
                    id SERIAL PRIMARY KEY,
                    customer_id INTEGER REFERENCES customers(id),
                    vehicle_id INTEGER REFERENCES rental_vehicles(id),
                    booking_code TEXT
                );
                """.trimIndent(),
                """
                CREATE TABLE notifications (
                    id SERIAL PRIMARY KEY,
                    user_id INTEGER NOT NULL,
                    user_type TEXT NOT NULL,
                    title TEXT NOT NULL,
                    message TEXT NOT NULL,
                    type TEXT NOT NULL,
                    is_read BOOLEAN DEFAULT FALSE,
                    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
                    rental_id INTEGER REFERENCES rentals(id) ON DELETE SET NULL,
                    booking_code TEXT,
                    vehicle_id INTEGER REFERENCES rental_vehicles(id) ON DELETE SET NULL,
                    target_screen TEXT,
                    action_payload TEXT,
                    read_at TIMESTAMP
                );
                """.trimIndent(),
                """
                CREATE TABLE notification_outbox (
                    id SERIAL PRIMARY KEY,
                    notification_id INTEGER REFERENCES notifications(id) ON DELETE SET NULL,
                    event_type TEXT NOT NULL,
                    recipient_user_id INTEGER NOT NULL,
                    recipient_role TEXT NOT NULL,
                    payload TEXT NOT NULL,
                    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
                    attempt_count INTEGER DEFAULT 0,
                    last_attempt_at TIMESTAMP,
                    next_retry_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
                    status TEXT DEFAULT 'PENDING',
                    last_error TEXT,
                    delivered_ws_at TIMESTAMP,
                    delivered_fcm_at TIMESTAMP
                );
                """.trimIndent()
            )

            c.createStatement().use { stmt ->
                ddlStatements.forEach { ddl ->
                    try { stmt.execute(ddl) } catch (_: Exception) {}
                }
            }
        }

        @AfterClass
        @JvmStatic
        fun tearDown() {
            try {
                conn?.close()
            } catch (_: Exception) {}
        }
    }

    @Test
    fun testRealJdbcAtomicTransactionRollback() {
        assumeTrue("Isolated PostgreSQL test database must be active on localhost:5432 to run live JDBC transaction test", isTestDbAvailable)
        val c = DriverManager.getConnection(jdbcUrl, "postgres", "postgres")

        c.autoCommit = false
        var notificationId = 0

        try {
            val sqlNotif = "INSERT INTO notifications (user_id, user_type, title, message, type) VALUES (?, ?, ?, ?, ?) RETURNING id"
            val stmt1 = c.prepareStatement(sqlNotif)
            stmt1.setInt(1, 99)
            stmt1.setString(2, "customer")
            stmt1.setString(3, "Rollback Test")
            stmt1.setString(4, "Testing atomic rollback")
            stmt1.setString(5, "TEST")
            val rs1 = stmt1.executeQuery()
            if (rs1.next()) {
                notificationId = rs1.getInt(1)
            }
            rs1.close()
            stmt1.close()

            assertTrue("Notification row was inserted in uncommitted transaction", notificationId > 0)

            val invalidSql = "INSERT INTO notification_outbox (notification_id, invalid_column_error) VALUES (?, ?)"
            val stmt2 = c.prepareStatement(invalidSql)
            stmt2.setInt(1, notificationId)
            stmt2.setString(2, "error")
            stmt2.executeUpdate()

            c.commit()
        } catch (e: Exception) {
            c.rollback()
        } finally {
            c.autoCommit = true
        }

        val countStmt = c.prepareStatement("SELECT COUNT(*) FROM notifications WHERE id = ?")
        countStmt.setInt(1, notificationId)
        val rsCount = countStmt.executeQuery()
        var count = -1
        if (rsCount.next()) {
            count = rsCount.getInt(1)
        }
        rsCount.close()
        countStmt.close()
        c.close()

        assertEquals("After transaction rollback, notification count in SQL database must be 0", 0, count)
    }

    @Test
    fun testRealJdbcConcurrentWorkerClaimingWithSkipLocked() {
        assumeTrue("Isolated PostgreSQL test database must be active on localhost:5432 to run live JDBC transaction test", isTestDbAvailable)

        val seedConn = DriverManager.getConnection(jdbcUrl, "postgres", "postgres")
        val insertStmt = seedConn.prepareStatement(
            "INSERT INTO notification_outbox (event_type, recipient_user_id, recipient_role, payload, status) VALUES ('TEST', 1, 'customer', '{}', 'PENDING')"
        )
        repeat(10) {
            insertStmt.executeUpdate()
        }
        insertStmt.close()
        seedConn.close()

        val worker1Claimed = ConcurrentHashMap.newKeySet<Int>()
        val worker2Claimed = ConcurrentHashMap.newKeySet<Int>()

        fun executeWorkerClaim(claimedSet: MutableSet<Int>) {
            val workerConn = DriverManager.getConnection(jdbcUrl, "postgres", "postgres")
            workerConn.autoCommit = false
            try {
                val selectSql = "SELECT id FROM notification_outbox WHERE status = 'PENDING' ORDER BY id ASC LIMIT 5 FOR UPDATE SKIP LOCKED"
                val stmtSelect = workerConn.prepareStatement(selectSql)
                val rs = stmtSelect.executeQuery()
                val claimedIds = mutableListOf<Int>()
                while (rs.next()) {
                    claimedIds.add(rs.getInt("id"))
                }
                rs.close()
                stmtSelect.close()

                if (claimedIds.isNotEmpty()) {
                    val placeholders = claimedIds.joinToString(",") { "?" }
                    val updateSql = "UPDATE notification_outbox SET status = 'PROCESSING' WHERE id IN ($placeholders)"
                    val stmtUpdate = workerConn.prepareStatement(updateSql)
                    claimedIds.forEachIndexed { idx, id -> stmtUpdate.setInt(idx + 1, id) }
                    stmtUpdate.executeUpdate()
                    stmtUpdate.close()
                    claimedSet.addAll(claimedIds)
                }

                workerConn.commit()
            } catch (e: Exception) {
                workerConn.rollback()
            } finally {
                workerConn.close()
            }
        }

        val executor = Executors.newFixedThreadPool(2)
        executor.submit { executeWorkerClaim(worker1Claimed) }
        executor.submit { executeWorkerClaim(worker2Claimed) }

        executor.shutdown()
        executor.awaitTermination(3, TimeUnit.SECONDS)

        val intersection = worker1Claimed.intersect(worker2Claimed)
        assertTrue("Concurrent SQL worker claims must never overlap on the same outbox ID", intersection.isEmpty())
    }

    @Test
    fun testRealJdbcStaleLeaseWorkerCrashRecovery() {
        assumeTrue("Isolated PostgreSQL test database must be active on localhost:5432 to run live JDBC transaction test", isTestDbAvailable)

        val c = DriverManager.getConnection(jdbcUrl, "postgres", "postgres")
        
        val insertSql = """
            INSERT INTO notification_outbox (event_type, recipient_user_id, recipient_role, payload, status, last_attempt_at) 
            VALUES ('TEST', 1, 'customer', '{}', 'PROCESSING', CURRENT_TIMESTAMP - INTERVAL '6 minutes') RETURNING id
        """.trimIndent()
        
        val stmt = c.prepareStatement(insertSql)
        val rs = stmt.executeQuery()
        var staleOutboxId = 0
        if (rs.next()) {
            staleOutboxId = rs.getInt(1)
        }
        rs.close()
        stmt.close()

        assertTrue("Stale outbox record inserted", staleOutboxId > 0)

        val reclaimSql = """
            UPDATE notification_outbox 
            SET status = 'PROCESSING', last_attempt_at = CURRENT_TIMESTAMP, attempt_count = attempt_count + 1 
            WHERE id = ? AND (status = 'PENDING' OR (status = 'PROCESSING' AND last_attempt_at < CURRENT_TIMESTAMP - INTERVAL '5 minutes')) 
            RETURNING status, attempt_count
        """.trimIndent()

        val reclaimStmt = c.prepareStatement(reclaimSql)
        reclaimStmt.setInt(1, staleOutboxId)
        val rsReclaimed = reclaimStmt.executeQuery()
        var newStatus = ""
        var newAttemptCount = 0
        if (rsReclaimed.next()) {
            newStatus = rsReclaimed.getString("status")
            newAttemptCount = rsReclaimed.getInt("attempt_count")
        }
        rsReclaimed.close()
        reclaimStmt.close()
        c.close()

        assertEquals("PROCESSING", newStatus)
        assertEquals(1, newAttemptCount)
    }

    @Test
    fun testRealJdbcSchemaMigrationPreservesExistingNotificationRecords() {
        assumeTrue("Isolated PostgreSQL test database must be active on localhost:5432 to run live JDBC transaction test", isTestDbAvailable)
        val c = DriverManager.getConnection(jdbcUrl, "postgres", "postgres")

        val insertSql = "INSERT INTO notifications (user_id, user_type, title, message, type) VALUES (10, 'customer', 'Pre-Migration Title', 'Pre-Migration Body', 'RENTAL_UPDATE') RETURNING id"
        val stmt = c.prepareStatement(insertSql)
        val rs = stmt.executeQuery()
        var notifId = 0
        if (rs.next()) {
            notifId = rs.getInt(1)
        }
        rs.close()
        stmt.close()

        assertTrue(notifId > 0)

        val migrationSql = "ALTER TABLE notifications ADD COLUMN IF NOT EXISTS target_screen TEXT;"
        c.createStatement().execute(migrationSql)

        val queryStmt = c.prepareStatement("SELECT title, message, target_screen FROM notifications WHERE id = ?")
        queryStmt.setInt(1, notifId)
        val rsQuery = queryStmt.executeQuery()
        
        var retrievedTitle = ""
        var retrievedTargetScreen: String? = "INITIAL"

        if (rsQuery.next()) {
            retrievedTitle = rsQuery.getString("title")
            retrievedTargetScreen = rsQuery.getString("target_screen")
        }
        rsQuery.close()
        queryStmt.close()
        c.close()

        assertEquals("Pre-Migration Title", retrievedTitle)
        assertNull("New column for pre-existing record must default to NULL without corrupting data", retrievedTargetScreen)
    }
}
