plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}
android {
    namespace = "app.mumchit"
    // Compose 1.13은 Android 37.1 API로 빌드해야 해요.
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }
    defaultConfig {
        applicationId = "app.mumchit"
        minSdk = 26
        targetSdk = 36
        // CI가 실행 번호로 올려요. Play는 같은 versionCode를 두 번 받지 않아요.
        versionCode = System.getenv("VERSION_CODE")?.toIntOrNull() ?: 1
        versionName = "0.1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // 라이브러리의 네이티브 코드가 비정상 종료될 때 Play Console에서 원인을 볼 수 있게 기호 표를 AAB에 넣어요.
        ndk { debugSymbolLevel = "SYMBOL_TABLE" }
        // 카카오 계정 로그인에서 돌아올 스킴(kakao{앱 키}). 키가 없으면 쓰이지 않는 값이에요.
        val kakaoKey = System.getenv("MUMCHIT_KAKAO_APP_KEY") ?: (findProperty("MUMCHIT_KAKAO_APP_KEY") as String?) ?: ""
        manifestPlaceholders["kakaoScheme"] = "kakao" + kakaoKey.ifBlank { "none" }
        manifestPlaceholders["inviteHost"] = System.getenv("MUMCHIT_INVITE_HOST") ?: (findProperty("MUMCHIT_INVITE_HOST") as String?) ?: "mumchit.app"
    }
    // 업로드 키는 저장소에 넣지 않고 CI 비밀 값(환경 변수)에서만 읽어요. 개발 스펙 12장.
    val keystorePath = System.getenv("MUMCHIT_KEYSTORE_PATH")
    signingConfigs {
        if (keystorePath != null) {
            create("upload") {
                storeFile = file(keystorePath)
                storePassword = System.getenv("MUMCHIT_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("MUMCHIT_KEY_ALIAS")
                keyPassword = System.getenv("MUMCHIT_KEY_PASSWORD")
            }
        }
    }
    buildTypes {
        release {
            // 출시 빌드는 코드를 줄이고 난독화해요. 규칙은 proguard-rules.pro에 있어요.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (keystorePath != null) signingConfig = signingConfigs.getByName("upload")
        }
    }
    buildFeatures { compose = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
dependencies {
    implementation(project(":core:model"))
    implementation(project(":core:design"))
    implementation(project(":engine"))
    implementation(project(":core:data"))
    implementation(project(":feature:onboarding"))
    implementation(project(":feature:home"))
    implementation(project(":feature:apps"))
    implementation(project(":feature:sentences"))
    implementation(project(":feature:settings"))
    implementation(project(":feature:account"))
    implementation(project(":core:account"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime)
    implementation(libs.androidx.navigation.compose)
    testImplementation(libs.junit)
    // 기기 E2E(에뮬레이터): Compose 화면 조작과, 다른 앱 위에 뜨는 멈칫 화면 확인(UiAutomator)
    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.uiautomator)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        optIn.add("kotlin.time.ExperimentalTime")
    }
}
