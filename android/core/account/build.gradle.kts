plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.serialization)
}

/** 비밀이 아닌 공개 설정값. CI 비밀 값(환경 변수)이나 ~/.gradle/gradle.properties에서 읽고, 없으면 빈 값이에요. */
fun cfg(name: String): String = (System.getenv(name) ?: (findProperty(name) as String?) ?: "").replace("\"", "")

android {
    namespace = "app.mumchit.core.account"
    // Compose 1.13은 Android 37.1 API로 빌드해야 해요.
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }
    defaultConfig {
        minSdk = 26
        buildConfigField("String", "SUPABASE_URL", "\"${cfg("MUMCHIT_SUPABASE_URL")}\"")
        buildConfigField("String", "SUPABASE_ANON_KEY", "\"${cfg("MUMCHIT_SUPABASE_ANON_KEY")}\"")
        buildConfigField("String", "KAKAO_APP_KEY", "\"${cfg("MUMCHIT_KAKAO_APP_KEY")}\"")
        buildConfigField("String", "NAVER_CLIENT_ID", "\"${cfg("MUMCHIT_NAVER_CLIENT_ID")}\"")
        buildConfigField("String", "NAVER_CLIENT_SECRET", "\"${cfg("MUMCHIT_NAVER_CLIENT_SECRET")}\"")
        buildConfigField("String", "GOOGLE_WEB_CLIENT_ID", "\"${cfg("MUMCHIT_GOOGLE_WEB_CLIENT_ID")}\"")
        // FCM(google-services.json 없이 앱에서 직접 초기화해요)
        buildConfigField("String", "FIREBASE_PROJECT_ID", "\"${cfg("MUMCHIT_FIREBASE_PROJECT_ID")}\"")
        buildConfigField("String", "FIREBASE_APP_ID", "\"${cfg("MUMCHIT_FIREBASE_APP_ID")}\"")
        buildConfigField("String", "FIREBASE_API_KEY", "\"${cfg("MUMCHIT_FIREBASE_API_KEY")}\"")
        buildConfigField("String", "FIREBASE_SENDER_ID", "\"${cfg("MUMCHIT_FIREBASE_SENDER_ID")}\"")
    }
    buildFeatures { buildConfig = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
dependencies {
    api(project(":core:data"))
    api(platform(libs.supabase.bom))
    api(libs.supabase.auth)
    api(libs.supabase.postgrest)
    implementation(libs.androidx.core.ktx)
    implementation(libs.ktor.client.okhttp)
    implementation(libs.kotlinx.serialization.json)
    testImplementation(libs.junit)
}
kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        optIn.add("kotlin.time.ExperimentalTime")
    }
}
