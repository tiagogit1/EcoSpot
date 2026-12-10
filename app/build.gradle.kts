import java.util.Properties

plugins {
    id("com.android.application")
}

// O plugin do Firebase só é aplicado quando o google-services.json existe,
// para o projeto compilar mesmo antes de o Firebase estar configurado.
if (file("google-services.json").exists()) {
    apply(plugin = "com.google.gms.google-services")
}

// Segredos lidos de local.properties (ficheiro no .gitignore, nunca vai para o Git).
// A chave é injetada no AndroidManifest no momento da compilação, por isso não
// aparece em nenhum ficheiro de código-fonte do repositório.
val segredos = Properties().apply {
    val f = rootProject.file("local.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
val mapsApiKey: String = segredos.getProperty("MAPS_API_KEY")
    ?: System.getenv("MAPS_API_KEY") // alternativa para CI
    ?: ""
if (mapsApiKey.isBlank()) {
    logger.warn("MAPS_API_KEY não definida em local.properties: o mapa vai aparecer vazio.")
}

android {
    namespace = "pt.ubi.ecoponto"
    compileSdk = 37

    defaultConfig {
        applicationId = "pt.ubi.ecoponto"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        manifestPlaceholders["MAPS_API_KEY"] = mapsApiKey
        testInstrumentationRunner = "pt.ubi.ecoponto.RunnerEmulador"
    }

    buildTypes {
        // Com -PemuladorFirebase=true, a versão de depuração usa os emuladores do
        // Firebase no computador em vez do projeto real (dados de demonstração).
        debug {
            buildConfigField("boolean", "USAR_EMULADOR",
                (project.findProperty("emuladorFirebase") == "true").toString())
        }
        // Versão otimizada para demonstrações: código encolhido e otimizado pelo R8.
        // A versão de depuração (debug) é bastante mais lenta por natureza.
        release {
            buildConfigField("boolean", "USAR_EMULADOR", "false")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            // Assinada com a chave de debug para se poder instalar sem keystore própria
            // (e para o login Google e a chave do Maps, restritos a esse SHA-1, funcionarem).
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    // A língua escolhe-se dentro da app, por isso o pacote leva sempre as duas.
    bundle {
        language {
            enableSplit = false
        }
    }

    buildFeatures {
        viewBinding = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    // Interface
    implementation("androidx.appcompat:appcompat:1.8.0")
    implementation("com.google.android.material:material:1.14.0")
    implementation("androidx.constraintlayout:constraintlayout:2.2.2")
    implementation("androidx.fragment:fragment:1.9.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel:2.11.1")
    implementation("androidx.lifecycle:lifecycle-livedata:2.11.1")
    implementation("androidx.exifinterface:exifinterface:1.4.2")
    implementation("androidx.work:work-runtime:2.12.0")

    // Mapa, localização e leitor de códigos de barras
    implementation("com.google.android.gms:play-services-maps:20.1.0")
    // Agrupamento de marcadores (clustering) quando o mapa está afastado
    implementation("com.google.maps.android:android-maps-utils:7.0.1")
    implementation("com.google.android.gms:play-services-location:21.4.0")
    implementation("com.google.android.gms:play-services-code-scanner:16.1.0")

    // APIs remotas (REST + JSON)
    implementation("com.squareup.retrofit2:retrofit:3.0.0")
    implementation("com.squareup.retrofit2:converter-gson:3.0.0")

    // Cache local
    implementation("androidx.room:room-runtime:2.8.5")
    annotationProcessor("androidx.room:room-compiler:2.8.5")

    // Firebase: autenticação e base de dados na nuvem
    implementation(platform("com.google.firebase:firebase-bom:35.2.0"))
    implementation("com.google.firebase:firebase-auth")
    implementation("com.google.firebase:firebase-firestore")

    // Login Google com Credential Manager
    implementation("androidx.credentials:credentials:1.6.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.6.0")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.2.1")

    testImplementation("junit:junit:4.13.2")
    // Servidor HTTP simulado para testar as APIs remotas (erros, lentidão, JSON inválido)
    testImplementation("com.squareup.okhttp3:mockwebserver:5.5.1")

    // Testes de interface (Espresso), correm num emulador: ./gradlew connectedDebugAndroidTest
    androidTestImplementation("androidx.test.ext:junit:1.3.0")
    androidTestImplementation("androidx.test:runner:1.7.0")
    androidTestImplementation("androidx.test:rules:1.7.0")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.7.0")
}
