plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

android {
    namespace = "com.example.syncpass"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.example.syncpass"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // URLs de los 4 microservicios Spring Boot (SyncPass-backend, sin API Gateway).
        // Se usa 127.0.0.1 + "adb reverse" (script conectar_dispositivos.bat):
        // el celular por USB y el emulador llegan al backend del PC por el cable de adb,
        // sin depender del WiFi ni del firewall.
        //  - Alternativa solo emulador sin script: "http://10.0.2.2"
        //  - Alternativa por WiFi: la IP del PC (ej. "http://192.168.1.50") + agregarla en network_security_config.xml
        val host = "http://127.0.0.1"
        buildConfigField("String", "URL_USUARIOS", "\"$host:8081/\"")
        buildConfigField("String", "URL_ACTIVIDADES", "\"$host:8082/\"")
        buildConfigField("String", "URL_ASISTENCIAS", "\"$host:8083/\"")
        buildConfigField("String", "URL_ENCUESTAS", "\"$host:8084/\"")
    }

    buildTypes {
        release {
            optimization {
                enable = false
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    implementation("androidx.compose.material:material-icons-extended")
    implementation(libs.androidx.camera.core)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)
    implementation(libs.google.mlkit.barcode)
    implementation(libs.play.services.location)
    implementation(libs.retrofit)
    implementation(libs.retrofit.gson)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.zxing.core) // generar la imagen del QR del asistente

    ksp(libs.androidx.room.compiler)
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.6.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.6.1")
    implementation("androidx.navigation:navigation-compose:2.8.0")
    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}