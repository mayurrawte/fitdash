import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

val keystorePath: String? = System.getenv("FITDASH_KEYSTORE")
// Debug builds only, from the git-ignored local.properties; a key inside a store build can be pulled out of the APK.
val anthropicKey: String = rootProject.file("local.properties").takeIf { it.exists() }
    ?.let { f -> Properties().apply { f.inputStream().use { load(it) } }.getProperty("anthropic.key") }.orEmpty()

android {
    namespace = "app.fitdash"
    compileSdk = 37

    defaultConfig {
        applicationId = "app.fitdash"
        minSdk = 26
        targetSdk = 36
        versionCode = 15
        versionName = "0.11.3"
    }

    flavorDimensions += "store"
    productFlavors {
        create("github") {
            dimension = "store"
            buildConfigField("boolean", "SHOW_SUPPORT", "true")
        }
        create("play") {
            dimension = "store"
            buildConfigField("boolean", "SHOW_SUPPORT", "false")
        }
    }

    signingConfigs {
        if (keystorePath != null) {
            create("release") {
                storeFile = file(keystorePath)
                storePassword = System.getenv("FITDASH_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("FITDASH_KEY_ALIAS")
                keyPassword = System.getenv("FITDASH_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        debug {
            buildConfigField("String", "ANTHROPIC_KEY", "\"$anthropicKey\"")
            buildConfigField("String", "BRIEF_URL", "\"\"")
        }
        release {
            buildConfigField("String", "ANTHROPIC_KEY", "\"\"")
            buildConfigField("String", "BRIEF_URL", "\"https://fitdash-brief.vercel.app/api/brief\"")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (keystorePath != null) signingConfig = signingConfigs.getByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures { compose = true; buildConfig = true }
}

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.material3)
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.tooling.preview)
    debugImplementation(libs.compose.ui.tooling)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.coroutines.android)
    implementation(libs.core.splashscreen)
    implementation(libs.health.connect)
    implementation(libs.glance.appwidget)
    implementation(libs.work.runtime)
    debugImplementation("com.anthropic:anthropic-java:3.3.0")
    implementation("androidx.profileinstaller:profileinstaller:1.4.1")
    "playImplementation"("com.android.billingclient:billing:8.0.0")

    testImplementation(libs.junit)
    testImplementation(libs.coroutines.test)
    testImplementation("org.json:json:20240303")
}
