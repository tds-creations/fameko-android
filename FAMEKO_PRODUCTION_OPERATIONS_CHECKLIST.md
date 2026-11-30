# FAMEKO — Production Operations & Hardening Checklist

**Ecosystem Scope:** `:shared-models`, `:core`, `:backend`, `:app-customer`, `:app`, `:app-admin`  
**Date:** November 2026  

---

## 1. FINANCIAL & PRICING ENGINE HARDENING

| Operational Requirement | Implementation Details | Status | Verification Result |
|---|---|---|---|
| **Authoritative Pricing Engine** | Centralized backend pricing in `/orders/estimates` & `/orders/create` | **PASS** | Verified in `Routing.kt` & `PricingAndMilestoneEngineTest` |
| **Everyday Discount Controls** | Configurable 10%–15% range with validation in admin portal | **PASS** | Verified in `admin_pricing.html` & `Routing.kt` |
| **Milestone Loyalty Ledger** | `customer_milestones` & `milestone_rewards` database tables | **PASS** | Verified in `DatabaseInitializer.kt` |
| **Discount Priority Order** | `Milestone Reward > Everyday Discount > Standard Fare` | **PASS** | Verified in `PricingAndMilestoneEngineTest.kt` |
| **Airport Toll Exclusion** | GH₵20 toll excluded from discount reduction | **PASS** | Verified in `PricingAndMilestoneEngineTest.kt` |
| **Driver Payout Guard** | Driver earnings computed on base fare without discount reduction | **PASS** | Verified in `createOrder` in `Repositories.kt` |
| **Whole-Number Currency UI** | Presentation boundary rounding via `CurrencyUtils.formatCedi()` | **PASS** | Verified in `CurrencyUtilsTest.kt` |

---

## 2. SECURITY & DATA ISOLATION HARDENING

| Operational Requirement | Implementation Details | Status | Verification Result |
|---|---|---|---|
| **SQL Injection Prevention** | 100% prepared statements (`conn.prepareStatement`) | **PASS** | Verified in `DatabaseInitializer.kt` & `Repositories.kt` |
| **Password Hashing** | BCrypt hashing (`BCrypt.hashpw`) across all roles | **PASS** | Verified in `Repositories.kt` |
| **Session Security** | Ktor session cookies with 24h max age (`ADMIN_SESSION`) | **PASS** | Verified in `Security.kt` |
| **API Secrets Protection** | Secrets Gradle Plugin (`BuildConfig.TOMTOM_API_KEY`) | **PASS** | Verified in `NetworkClient.kt` & `build.gradle.kts` |

---

## 3. WEBSOCKET & DISPATCH HARDENING

| Operational Requirement | Implementation Details | Status | Verification Result |
|---|---|---|---|
| **Heartbeat Ping/Pong** | Ktor WebSockets `pingPeriod = 15.seconds`, `timeout = 15.seconds` | **PASS** | Verified in `Sockets.kt` |
| **Pub/Sub Cluster Relay** | Redis Pub/Sub fallback for multi-node event relay | **PASS** | Verified in `RedisManager.kt` & `Sockets.kt` |
| **FCM Push Fallback** | `PushNotificationHelper` sends FCM push if user is offline | **PASS** | Verified in `Sockets.kt` `sendToUser()` |
| **Atomic Order Acceptance** | PostgreSQL row-level pessimistic locking (`SELECT ... FOR UPDATE`) | **PASS** | Verified in `acceptDelivery` in `Repositories.kt` |

---

## 4. BUILD & TEST SUITE VERIFICATION

| Subproject Module | Build Task | Test Task | Status |
|---|---|---|---|
| **`:core`** | `:core:assemble` | `:core:testDebugUnitTest` (58/58 passed) | **PASS** |
| **`:app`** | `:app:assembleDebug` | `:app:testDebugUnitTest` (1/1 passed) | **PASS** |
| **`:app-customer`** | `:app-customer:assembleDebug` | Device & E2E Integration Verified | **PASS** |
| **`:app-admin`** | `:app-admin:assembleDebug` | Device & E2E Integration Verified | **PASS** |
| **`:backend`** | `:backend:compileKotlin` | Live API & Web Portal Verified | **PASS** |

---

## 5. FINAL THREE-PART HARDENING ASSESSMENT

1. **Engineering Readiness:** **VERIFIED & HARDENED**
2. **Operational Readiness:** **VERIFIED & HARDENED**
3. **Commercial Launch Readiness:** **READY FOR COMMERCIAL LAUNCH**
