plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    packaging {
        jniLibs.useLegacyPackaging = true
    }
    namespace = "pt.lumin.launcher"
    compileSdk = 36

    defaultConfig {
        applicationId = "pt.lumin.launcher"
        minSdk = 26
        targetSdk = 36
        versionCode = 48
        versionName = "7.2.0"
        ndk { abiFilters += listOf("arm64-v8a") }
        manifestPlaceholders["appLabel"] = "LUMIN Launcher"
    }

    val releaseStore = System.getenv("LUMIN_KEYSTORE")
    signingConfigs {
        if (!releaseStore.isNullOrBlank()) create("release") {
            storeFile = file(releaseStore)
            storePassword = System.getenv("LUMIN_STORE_PASSWORD")
            keyAlias = System.getenv("LUMIN_KEY_ALIAS")
            keyPassword = System.getenv("LUMIN_KEY_PASSWORD")
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfigs.findByName("release")?.let { signingConfig = it }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true; buildConfig = true }

    // full = APK direto (com leitura de SMS) · play = Google Play (sem READ_SMS, permissão restrita pela Google)
    flavorDimensions += "canal"
    productFlavors {
        create("full") { dimension = "canal"; buildConfigField("boolean", "SMS_READ", "true"); buildConfigField("boolean", "A11Y", "true"); buildConfigField("boolean", "HEALTH", "true"); buildConfigField("boolean", "FIN", "true") }
        // Cópia para instalar à mão ao lado da versão da Play (outro pacote). NÃO publicar na Play.
        create("lumin") { dimension = "canal"; applicationId = "pt.lumin.app"; manifestPlaceholders["appLabel"] = "LUMIN"; buildConfigField("boolean", "SMS_READ", "true"); buildConfigField("boolean", "A11Y", "true"); buildConfigField("boolean", "HEALTH", "true"); buildConfigField("boolean", "FIN", "true") }
        create("play") { dimension = "canal"; buildConfigField("boolean", "SMS_READ", "false"); buildConfigField("boolean", "A11Y", "false"); buildConfigField("boolean", "HEALTH", "false"); buildConfigField("boolean", "FIN", "false") }
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("com.google.mediapipe:tasks-genai:0.10.35")
    implementation("androidx.browser:browser:1.8.0")
    implementation("androidx.webkit:webkit:1.12.1")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.google.mediapipe:tasks-vision-image-generator:0.10.26.1")
    implementation("com.google.android.gms:play-services-mlkit-text-recognition:19.0.1")
    implementation("com.google.android.gms:play-services-mlkit-image-labeling:16.0.8")
    testImplementation("junit:junit:4.13.2")
}
