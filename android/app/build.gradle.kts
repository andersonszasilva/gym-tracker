import java.net.URI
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

/** URL da API no debug: padrão é a API local vista pelo emulador. */
val debugApiBaseUrl = local("gymtracker.api.baseUrl", "http://10.0.2.2:8081/")

/**
 * Hosts liberados para HTTP sem TLS no debug: a API local (emulador e "adb reverse")
 * e, se o baseUrl do local.properties for http://, o host dele (ex.: IP do ingress no AKS).
 * Fica fora do código para o IP público não ir para o git.
 */
val debugCleartextHosts = buildList {
    add("10.0.2.2")
    add("localhost")
    val uri = URI(debugApiBaseUrl)
    if (uri.scheme == "http" && uri.host != null) add(uri.host)
}.distinct()

/** Gera res/xml/network_security_config.xml do debug com [debugCleartextHosts]. */
abstract class GenerateNetworkSecurityConfig : DefaultTask() {
    @get:Input
    abstract val cleartextHosts: ListProperty<String>

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @TaskAction
    fun generate() {
        val domains = cleartextHosts.get().joinToString("\n") {
            "        <domain includeSubdomains=\"false\">$it</domain>"
        }
        val file = outputDir.file("xml/network_security_config.xml").get().asFile
        file.parentFile.mkdirs()
        file.writeText(
            """
            |<?xml version="1.0" encoding="utf-8"?>
            |<!-- Gerado pelo build (app/build.gradle.kts): não editar. -->
            |<network-security-config>
            |    <base-config cleartextTrafficPermitted="false" />
            |    <domain-config cleartextTrafficPermitted="true">
            |$domains
            |    </domain-config>
            |</network-security-config>
            |""".trimMargin(),
        )
    }
}

val generateDebugNetworkSecurityConfig = tasks.register<GenerateNetworkSecurityConfig>(
    "generateDebugNetworkSecurityConfig",
) {
    cleartextHosts.set(debugCleartextHosts)
}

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
            buildConfigField("String", "API_BASE_URL", debugApiBaseUrl.quoted())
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

androidComponents {
    onVariants(selector().withBuildType("debug")) { variant ->
        variant.sources.res?.addGeneratedSourceDirectory(
            generateDebugNetworkSecurityConfig,
            GenerateNetworkSecurityConfig::outputDir,
        )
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
