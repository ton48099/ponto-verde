plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.pontoverde.app"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.pontoverde.app"
        minSdk = 30
        targetSdk = 36
        versionCode = 10
        versionName = "0.2.8"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    buildTypes {
        debug {
            // Build de teste: mantém o log de treino e as opções de diagnóstico.
            buildConfigField("boolean", "MODO_PRESENTE", "false")
        }
        release {
            isMinifyEnabled = false
            // Assinado com a mesma chave do debug para atualizar por cima das
            // versões já instaladas. Serve para sideload; não é chave de loja.
            signingConfig = signingConfigs.getByName("debug")
            // Build de distribuição: sem log de treino e com print das ofertas
            // ligado por padrão. O debug continua com todas as ferramentas.
            buildConfigField("boolean", "MODO_PRESENTE", "true")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2026.09.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.9.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    implementation("com.google.mlkit:text-recognition:16.0.1")

    // Shizuku: opcional. Só serve para religar o serviço de acessibilidade pelo
    // shell emprestado; sem o Shizuku rodando o app não usa nada disto.
    implementation("dev.rikka.shizuku:api:13.1.5")
    implementation("dev.rikka.shizuku:provider:13.1.5")

    debugImplementation("androidx.compose.ui:ui-tooling")

    testImplementation("junit:junit:4.13.2")
}
