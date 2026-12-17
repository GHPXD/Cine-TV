import java.util.Properties

plugins {
    id("com.android.application")
}

// Assinatura do APK de release. Padrao: a chave da casa, ao lado do projeto
//   ../launcher/assinatura/inicio.jks  (apelido "inicio", senha em senha.txt)
// Para outra chave, crie "assinatura.properties" (fora do Git):
//   storeFile=caminho/para/chave.jks
//   keyAlias=apelido
//   passwordFile=caminho/para/arquivo-com-a-senha.txt   (ou storePassword=... / keyPassword=...)
// Se a chave nao existir, o release e assinado com a chave de debug (serve so para testar).
val assinatura = Properties().apply {
    setProperty("storeFile", "../launcher/assinatura/inicio.jks")
    setProperty("keyAlias", "inicio")
    setProperty("passwordFile", "../launcher/assinatura/senha.txt")
    val f = rootProject.file("assinatura.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
val senhaArquivo = assinatura.getProperty("passwordFile")?.let { rootProject.file(it) }
val senha = senhaArquivo?.takeIf { it.exists() }?.readText()?.trim()
val chave = assinatura.getProperty("storeFile")?.let { rootProject.file(it) }?.takeIf { it.exists() }

android {
    namespace = "br.casa.cineus"
    compileSdk = 36

    defaultConfig {
        // O id interno continua o mesmo: o app atualiza por cima sem perder login e progresso.
        applicationId = "br.casa.cineus"
        minSdk = 26
        targetSdk = 34
        versionCode = 3
        versionName = "1.2"
    }

    signingConfigs {
        if (chave != null) {
            create("casa") {
                storeFile = chave
                keyAlias = assinatura.getProperty("keyAlias")
                storePassword = senha ?: assinatura.getProperty("storePassword")
                keyPassword = senha ?: assinatura.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("casa") ?: signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    packaging {
        resources.excludes += listOf("META-INF/*.version", "META-INF/**/LICENSE*", "kotlin/**", "DebugProbesKt.bin")
    }
}

dependencies {
    implementation("androidx.media3:media3-exoplayer:1.11.1")
    implementation("androidx.media3:media3-exoplayer-hls:1.11.1")
    implementation("androidx.recyclerview:recyclerview:1.4.0")
}
