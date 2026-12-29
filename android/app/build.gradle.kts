import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

/** Configurações locais (fora do git): credenciais e URLs. Ver local.properties.example. */
val localProps = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) file.inputStream().use(::load)
}

fun local(key: String, default: String) = localProps.getProperty(key, default)

fun String.quoted() = "\"" + replace("\\", "\\\\").replace("\"", "\\\"") + "\""

android {
    namespace = "dev.gymtracker.app"
    compileSdk {
        // Compose 1.13 exige a API 37.1 (versão menor da plataforma 37)
        version = release(37) { minorApiLevel = 1 }
    }

    defaultConfig {
        applicationId = "dev.gymtracker.app"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "0.1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            // 10.0.2.2 = máquina host vista de dentro do emulador
            buildConfigField("String", "API_BASE_URL", local("gymtracker.api.baseUrl", "http://10.0.2.2:8081/").quoted())
            buildConfigField("String", "API_USERNAME", local("gymtracker.api.username", "dev").quoted())
            buildConfigField("String", "API_PASSWORD", local("gymtracker.api.password", "dev").quoted())
        }
        release {
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            buildConfigField("String", "API_BASE_URL", local("gymtracker.release.baseUrl", "https://change.me/").quoted())
            buildConfigField("String", "API_USERNAME", local("gymtracker.release.username", "").quoted())
            buildConfigField("String", "API_PASSWORD", local("gymtracker.release.password", "").quoted())
            // Sem keystore de release no MVP: assina com a chave de debug para permitir instalar.
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.hilt.lifecycle.viewmodel.compose)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)
    implementation(libs.compose.ui.tooling.preview)
    debugImplementation(libs.compose.ui.tooling)
    implementation(libs.reorderable)

    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    ksp(libs.kotlin.metadata.jvm)

    implementation(libs.retrofit)
    implementation(libs.retrofit.kotlinx.serialization)
    implementation(libs.okhttp)
    implementation(libs.okhttp.logging) // ativo só em builds debug (ver NetworkModule)
    implementation(libs.kotlinx.serialization.json)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.turbine)
    testImplementation(libs.okhttp.mockwebserver)
}
