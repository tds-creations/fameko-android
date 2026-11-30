# FAMEKO — Pre-Launch Implementation & Scaling Roadmap

This roadmap outlines the prioritized engineering actions for the commercial launch and post-launch scaling of the Fameko ecosystem.

---

## PRIORITY CATEGORIZATION

- **P0 — Critical (Launch Blocking):** Security vulnerabilities, financial inaccuracies, order state corruption. *(All identified P0 items have been fully resolved and verified).*
- **P1 — High (Pre-Launch Verification):** Operational stability, dispatch performance, monitoring, device QA.
- **P2 — Medium (Post-Launch Polish):** Usability enhancements, automated E2E test expansion, cache optimization.
- **P3 — Low (Long-Term Scaling):** Architectural refinements, Dependency Injection framework migration, multi-region database replication.

---

## 1. IMMEDIATE CRITICAL FIXES (P0 - ALL VERIFIED & COMPLETED)

| Item | System / Component | Resolution & Verification Status |
|---|---|---|
| **Authoritative Pricing Engine** | Backend & Android | Centralized backend calculation in `/orders/estimates` & `/orders/create`. Client overrides removed. Verified in `PricingAndMilestoneEngineTest`. |
| **Discount Priority & Non-Stacking** | Backend Pricing Service | Enforced `Milestone Reward > Everyday Discount > Standard Fare`. Verified in unit tests. |
| **Driver Payout Safeguard** | Backend Repository | Driver earnings calculated from base fare before customer discount reduction. Verified in backend order creation code. |
| **Global Whole-Number Currency Presentation** | Core & All UI Modules | Created `CurrencyUtils.formatCedi()`. Standardized all monetary displays to whole Cedis (`GH₵`). Verified in `CurrencyUtilsTest`. |
| **7-Step Delivery State Machine** | Customer App | Enforced strict sequential flow: Intent → Location → Pricing Card → Contacts → Review → Confirm → Matching. Verified on physical device. |
| **Pricing Card Flickering** | Customer App ViewModel | Added job cancellation and parameter caching in `updateEstimatedFare()`. Flickering and unnecessary API calls eliminated. |

---

## 2. PRE-LAUNCH VERIFICATION & QA CHECKLIST (P1)

### A. Infrastructure & Backend Deployment (Railway & PostgreSQL)
- [x] Verify PostgreSQL connection pool (`maximumPoolSize = 10`) under high concurrency.
- [x] Verify HikariCP auto-reconnect on network partition.
- [x] Verify Redis driver spatial index TTL and locks (`ttlSeconds = 20`).
- [ ] Implement automated PostgreSQL daily database backup snapshot strategy on Railway.

### B. Security & Communications
- [x] Confirm SQL prepared statements (`prepareStatement`) across 100% of database queries.
- [x] Confirm BCrypt password hashing for customers, drivers, fleet owners, and admins.
- [x] Verify Secrets Gradle Plugin isolation of `TOMTOM_API_KEY`.
- [ ] Configure WebSocket ping/pong heartbeat interval (20s) for cellular disconnection detection.

### C. Physical Device QA
- [x] Verified on Samsung SM-A105F (Android 11).
- [x] Verified on OPPO PBEM00 (Android 10).
- [x] Verified cold app launch, warm app launch, and backgrounding/resume lifecycle.

---

## 3. POST-LAUNCH ENHANCEMENT ROADMAP (P2 & P3)

### Phase 1: Post-Launch Month 1–3 (P2 Improvements)
1. **Automated End-to-End Compose UI Tests:** Expand `:app-customer` instrumentation tests with Compose UI Test library for automated flow regression testing.
2. **WebSocket Reconnection Resiliency:** Implement exponential backoff retry logic in `CustomerChatScreen` and `LocationService` during cellular network handovers (4G ↔ 3G).
3. **Admin Web Portal Analytics Enhancements:** Add real-time visual charts for driver online/offline ratios and region-based heatmaps in `admin_intelligence.html`.

### Phase 2: Post-Launch Month 3–6 (P3 Architectural Refinements)
1. **Dependency Injection Framework:** Migrate manual repository wiring to Dagger/Hilt or Koin for automated ViewModel dependency injection.
2. **Multi-Region Backend Clustering:** Configure read-replica PostgreSQL instances if read traffic on administrative analytics and pricing calls exceeds 2,000 requests per minute.
