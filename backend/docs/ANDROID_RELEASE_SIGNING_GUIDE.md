# FAMEKO — Android Release Signing & ProGuard Configuration Guide

**Target Modules:** `:app` (Driver), `:app-customer` (Customer), `:app-admin` (Admin)  
**Date:** November 2026  

---

## 1. RELEASE SIGNING CONFIGURATION

Release signing configurations are established in `build.gradle.kts` for all three Android application modules:

```kotlin
    signingConfigs {
        create("release") {
            val keystoreFile = project.rootProject.file("fameko-release.jks")
            if (keystoreFile.exists()) {
                storeFile = keystoreFile
                storePassword = System.getenv("KEYSTORE_PASSWORD") ?: project.findProperty("KEYSTORE_PASSWORD")?.toString() ?: ""
                keyAlias = System.getenv("KEY_ALIAS") ?: project.findProperty("KEY_ALIAS")?.toString() ?: ""
                keyPassword = System.getenv("KEY_PASSWORD") ?: project.findProperty("KEY_PASSWORD")?.toString() ?: ""
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            val keystoreFile = project.rootProject.file("fameko-release.jks")
            if (keystoreFile.exists()) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }
```

---

## 2. PRODUCTION KEYSTORE SETUP INSTRUCTIONS

To generate and sign production APKs/AABs for Google Play Store submission:

1. **Generate Production Keystore:**
   ```bash
   keytool -genkey -v -keystore fameko-release.jks -alias fameko-key-alias -keyalg RSA -keysize 2048 -validity 10000
   ```
2. **Place `fameko-release.jks` in the project root directory:** `C:/Users/lampt/AndroidStudioProjects/FamekoDriver/fameko-release.jks`.
3. **Configure Environment Variables or `gradle.properties`:**
   ```properties
   KEYSTORE_PASSWORD=your_secure_keystore_password
   KEY_ALIAS=fameko-key-alias
   KEY_PASSWORD=your_secure_key_password
   ```
4. **Build Production Release Bundles / APKs:**
   ```bash
   ./gradlew :app-customer:assembleRelease :app:assembleRelease :app-admin:assembleRelease
   ```

---

## 3. PROGUARD / R8 RULES VERIFICATION

Release minification (`isMinifyEnabled = true`) and resource shrinking (`isShrinkResources = true`) are configured in `proguard-rules.pro` across all modules:
- Preserves Retrofit API data models (`com.example.famekodriver.core.domain.model.**`).
- Preserves Gson serialization models.
- Preserves MapLibre native JNI shared libraries (`libmaplibre-gl.so`).
- Preserves Room local database entities and DAOs.
