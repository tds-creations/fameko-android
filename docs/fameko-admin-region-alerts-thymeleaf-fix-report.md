# Fameko Admin Region Alerts Thymeleaf Production Fix Report

## Executive Summary
A production bug causing template parsing failure on `/admin/region-alerts` was investigated, resolved, tested, and deployed to Railway. The root cause was identified as context-relative link expression processing inside `th:href` tags without Ktor `IWebContext` support. Replacing `th:href` with `th:attr="href=${...}"` resolved the parsing failure completely. Furthermore, XSS protection was applied across all frontend DOM rendering.

---

## 1. Confirmed Root Cause

- **Template**: [`admin_region_alerts.html`](file:///C:/Users/lampt/AndroidStudioProjects/FamekoDriver/backend/src/main/resources/templates/admin_region_alerts.html).
- **Exception**:
  `Link base "/admin/map" cannot be context relative unless the context used for executing the engine implements IWebContext.`
- **Mechanism**:
  The template contained:
  - First occurrence (active driver card): `th:href="@{'/admin/map'(lat=${d['latitude']}, lng=${d['longitude']})}"`
  - Second occurrence (historical alert card): `th:href="@{'/admin/map'(lat=${n['latitude']}, lng=${n['longitude']})}"`
  In Ktor's Thymeleaf integration, link expressions (`@{...}`) delegate to Thymeleaf's `StandardLinkBuilder`, which expects Ktor's context to implement `IWebContext`. Because Ktor provides a standard `Context`, Thymeleaf rejected context-relative URL construction and threw a `TemplateInputException`.

---

## 2. Corrective Actions Implemented

1. **Thymeleaf Attribute Substitution ([`admin_region_alerts.html`](file:///C:/Users/lampt/AndroidStudioProjects/FamekoDriver/backend/src/main/resources/templates/admin_region_alerts.html))**:
   - Replaced active driver card link:
     ```html
     <a th:attr="href=${'/admin/map?lat=' + d['latitude'] + '&lng=' + d['longitude']}"
        class="btn btn-primary" style="display: inline-flex; padding: 6px 12px; font-size: 0.8rem;">
         <i class="fas fa-crosshairs"></i> Locate
     </a>
     ```
   - Replaced historical alert card link:
     ```html
     <a th:attr="href=${'/admin/map?lat=' + n['latitude'] + '&lng=' + n['longitude']}"
        class="btn btn-primary">
         <i class="fas fa-location-dot"></i> Locate on Map
     </a>
     ```

2. **Frontend XSS Prevention**:
   - Implemented `escapeHtml(str)` in JavaScript.
   - Sanitized all dynamic WebSocket payload fields (`driverName`, `registeredRegion`, `currentRegion`, `locationDescription`, `createdAt`) before insertion into the DOM.

3. **WebSocket Exponential Backoff**:
   - Added reconnect logic with bounded exponential backoff (`Math.min(30000, 1000 * Math.pow(2, attempts))`) to preserve real-time updates across network drops.

---

## 3. Verification & Deployment Evidence

- **Backend Unit Tests**: `./gradlew :backend:test` $\rightarrow$ **9 Passed, 0 Failed**.
- **Project Assembly**: `./gradlew assembleDebug` $\rightarrow$ **Build Finished Successfully**.
- **Railway Push**: Commit `1c9109a` & `2d94fd2` pushed to `origin/main`.

---

## Conclusion
The Admin Regional Alerts dashboard renders cleanly without template parsing exceptions, providing full real-time cross-region monitoring.
