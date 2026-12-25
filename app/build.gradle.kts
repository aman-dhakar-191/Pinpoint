import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// CI passes these (version from scripts/next-version.sh). Local builds use the defaults.
val appVersionName = (findProperty("versionName") as String?) ?: "0.1.0"
val appVersionCode = (findProperty("versionCode") as String?)?.toInt() ?: 1

// Google Maps API key. Never commit it: CI reads the MAPS_API_KEY repository secret, local
// builds read MAPS_API_KEY from local.properties (which git ignores). Without a key the app
// still builds, and the map screen says the key is missing.
val localProperties = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) file.inputStream().use { load(it) }
}
val mapsApiKey: String = System.getenv("MAPS_API_KEY")?.takeIf { it.isNotBlank() }
    ?: localProperties.getProperty("MAPS_API_KEY")?.takeIf { it.isNotBlank() }
    ?: ""

// Firebase (friend mode and meet in the middle). google-services.json is never committed: CI
// writes it from the GOOGLE_SERVICES_JSON repository secret. Without it the app builds without
// the people features.
val googleServicesFile = file("google-services.json")
val hasFirebase = googleServicesFile.exists()
val firebaseDbUrl: String = if (hasFirebase) {
    @Suppress("UNCHECKED_CAST")
    val json = groovy.json.JsonSlurper().parse(googleServicesFile) as Map<String, Any?>
    val info = json["project_info"] as Map<String, Any?>
    (info["firebase_url"] as String?)?.takeIf { it.isNotBlank() }
        // The database was created in Singapore (asia-southeast1).
        ?: "https://${info["project_id"]}-default-rtdb.asia-southeast1.firebasedatabase.app"
} else {
    ""
}

android {
    namespace = "io.github.amandhakar.pinpoint"
    compileSdk = 36

    defaultConfig {
        applicationId = "io.github.amandhakar.pinpoint"
        minSdk = 26
        targetSdk = 36
        versionCode = appVersionCode
        versionName = appVersionName

        manifestPlaceholders["mapsApiKey"] = mapsApiKey
        buildConfigField("boolean", "HAS_MAPS_KEY", mapsApiKey.isNotEmpty().toString())
        // Places search calls Google's web API with the same key (see places/PlaceSearch.kt).
        buildConfigField("String", "MAPS_API_KEY", "\"$mapsApiKey\"")
        buildConfigField("boolean", "HAS_FIREBASE", hasFirebase.toString())
        buildConfigField("String", "FIREBASE_DB_URL", "\"$firebaseDbUrl\"")
    }

    signingConfigs {
        // Set by the Release workflow from repository secrets. Every release must be signed
        // with the same key, otherwise Android refuses to install it as an update.
        val keystore = System.getenv("KEYSTORE_FILE")
        if (keystore != null) {
            create("release") {
                storeFile = file(keystore)
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = System.getenv("KEY_ALIAS")
                keyPassword = System.getenv("KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            // No fallback to the debug key: without the secrets the APK stays unsigned, so a
            // debug-signed build can never be published by accident.
            signingConfig = signingConfigs.findByName("release")
        }
    }

    // Two builds of the same app. privateStore (the one released to the private app store) texts
    // an SOS by itself when there's no internet, so it declares SEND_SMS. play leaves that
    // permission out, since Google Play restricts it, and opens the messaging app instead.
    flavorDimensions += "distribution"
    productFlavors {
        create("privateStore") {
            dimension = "distribution"
            isDefault = true
        }
        create("play") {
            dimension = "distribution"
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        // The Navigation SDK needs core library desugaring.
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

// The Navigation SDK ships its own copy of the Maps SDK. Two copies in one app clash, so the
// standalone Maps SDK must never come in through another library.
configurations.all {
    exclude(group = "com.google.android.gms", module = "play-services-maps")
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2025.06.01")
    implementation(composeBom)
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.1")
    implementation("androidx.core:core-ktx:1.17.0")
    // QR codes for joining in person: ZXing draws them, Google's code scanner reads them
    // without Pinpoint needing the camera permission.
    implementation("com.google.zxing:core:3.5.3")
    implementation("com.google.android.gms:play-services-code-scanner:16.1.0")

    // Google Navigation SDK: the map and turn-by-turn guidance. Version 8 needs AGP 9, so this
    // stays on 7.9 until the build moves to AGP 9.
    implementation("com.google.android.libraries.navigation:navigation:7.9.0")
    implementation("org.chromium.net:cronet-fallback:119.6045.31")
    // Libraries the Navigation SDK expects the app to provide (from Google's 7.9 sample app).
    implementation("androidx.appcompat:appcompat:1.7.1")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.cardview:cardview:1.0.0")
    implementation("androidx.constraintlayout:constraintlayout:2.1.4")
    implementation("androidx.customview:customview:1.1.0")
    implementation("androidx.legacy:legacy-support-v4:1.0.0")
    implementation("androidx.lifecycle:lifecycle-common-java8:2.9.1")
    implementation("androidx.lifecycle:lifecycle-process:2.9.1")
    implementation("androidx.mediarouter:mediarouter:1.4.0")
    implementation("androidx.preference:preference:1.2.1")
    implementation("androidx.recyclerview:recyclerview:1.3.1")
    implementation("androidx.tracing:tracing:1.1.0")
    implementation("androidx.transition:transition:1.5.1")
    implementation("androidx.viewpager2:viewpager2:1.0.0")
    implementation("androidx.window:window:1.1.0")
    implementation("com.github.bumptech.glide:glide:4.13.2")
    implementation("com.google.android.datatransport:transport-api:3.0.0")
    implementation("com.google.android.datatransport:transport-backend-cct:3.1.4")
    implementation("com.google.android.datatransport:transport-runtime:3.1.4")
    implementation("joda-time:joda-time:2.10.14")
    implementation("com.google.guava:guava:31.0.1-android")
    // Firebase: anonymous sign-in and Realtime Database for sharing live locations.
    implementation(platform("com.google.firebase:firebase-bom:33.16.0"))
    implementation("com.google.firebase:firebase-auth")
    implementation("com.google.firebase:firebase-database")

    // Tools for AI agent apps on the phone (see agent/PinpointAgentTools.kt)
    implementation("aman-dhakar-191:agent-tools-sdk:0.15.0@aar")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2") // needed by the Agent Tools SDK

    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs_nio:2.1.5")

    debugImplementation("androidx.compose.ui:ui-tooling")

    testImplementation("junit:junit:4.13.2")
    // The real org.json for unit tests (android.jar only has stubs).
    testImplementation("org.json:json:20240303")
}

if (hasFirebase) {
    apply(plugin = "com.google.gms.google-services")
}
