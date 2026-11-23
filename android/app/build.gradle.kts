import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

// URL del backend en release. No se versiona: se pasa con
// -Pglasser.apiBaseUrl.release=https://... o en ~/.gradle/gradle.properties (ver D-22).
val apiBaseUrlRelease = providers.gradleProperty("glasser.apiBaseUrl.release").orElse("")

android {
    namespace = "com.glasser.android"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.glasser.android"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        debug {
            // 10.0.2.2 es el localhost de la PC visto desde el emulador. El http solo se
            // permite en debug, por el network_security_config de src/debug.
            buildConfigField("String", "API_BASE_URL", "\"http://10.0.2.2:8080/\"")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            buildConfigField("String", "API_BASE_URL", "\"${apiBaseUrlRelease.get()}\"")
            // RNF-22: las librerías nativas de ML Kit y CameraX pesan por cada ABI. Los celulares reales son
            // arm64 o armeabi-v7a; x86 y x86_64 son solo de emuladores y se prueban con el build debug (D-187).
            ndk {
                abiFilters += listOf("arm64-v8a", "armeabi-v7a")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    // MigrationTestHelper lee los esquemas exportados desde los assets del APK de test.
    sourceSets.getByName("androidTest").assets.srcDir("$projectDir/schemas")
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_21)
    }
}

// Room exporta el esquema de cada versión acá. Se versiona en git y es la base para testear las
// migraciones (MigracionesTest, instrumentado).
ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

/** RNF-12: un build de release que no apunte a HTTPS no se arma. */
abstract class VerificarUrlHttps : DefaultTask() {
    @get:Input
    abstract val url: Property<String>

    @TaskAction
    fun verificar() {
        if (!url.get().startsWith("https://")) {
            throw GradleException(
                "Falta la URL HTTPS del backend para release: pasala con -Pglasser.apiBaseUrl.release=https://..."
            )
        }
    }
}

val verificarApiBaseUrlRelease = tasks.register<VerificarUrlHttps>("verificarApiBaseUrlRelease") {
    url.set(apiBaseUrlRelease)
}

tasks.named { it == "preReleaseBuild" }.configureEach {
    dependsOn(verificarApiBaseUrlRelease)
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.hilt.lifecycle.viewmodel.compose)
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)

    implementation(libs.retrofit)
    implementation(libs.retrofit.converter.kotlinx.serialization)
    implementation(libs.okhttp)
    // Misma versión que coroutines-test: si el core queda en la que traen las librerías de androidx,
    // los tests instrumentados fallan con NoSuchMethodError (runBlockingK).
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.androidx.datastore.preferences)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    // WorkManager envía la cola de salida (outbox). hilt-work + su compilador generan la fábrica
    // de los workers con @HiltWorker (D-54).
    implementation(libs.androidx.work.runtime)
    implementation(libs.androidx.hilt.work)
    ksp(libs.androidx.hilt.compiler)

    // Escáner de códigos de barras (spec 6, D-125): CameraX para la vista previa y el análisis de cuadros, y
    // ML Kit incluido en la app para que lea sin red y sin Google Play services.
    implementation(libs.androidx.camera.core)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)
    implementation(libs.mlkit.barcode.scanning)

    // Fotos de progreso (parte 13c, D-139): Coil muestra las miniaturas y la foto ampliada con muestreo y caché.
    implementation(libs.coil.compose)

    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.turbine)
    testImplementation(libs.okhttp.mockwebserver3)

    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.test.ext.junit)
    // Espresso 3.5 (el que arrastra Compose) usa InputManager.getInstance, que Android 17 ya no tiene.
    androidTestImplementation(libs.androidx.test.espresso.core)
    androidTestImplementation(libs.kotlinx.coroutines.test)
    androidTestImplementation(libs.androidx.room.testing)
    androidTestImplementation(libs.turbine)
}
