plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}
android {
    namespace = "app.mumchit"
    compileSdk = 35
    defaultConfig {
        applicationId = "app.mumchit"
        minSdk = 26
        targetSdk = 35
        // CI가 실행 번호로 올려요. Play는 같은 versionCode를 두 번 받지 않아요.
        versionCode = System.getenv("VERSION_CODE")?.toIntOrNull() ?: 1
        versionName = "0.1.0"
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
            // 처음에는 난독화를 끄고, 출시 전에 규칙을 정한 뒤 켜요.
            isMinifyEnabled = false
            if (keystorePath != null) signingConfig = signingConfigs.getByName("upload")
        }
    }
    buildFeatures { compose = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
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
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime)
    implementation(libs.androidx.navigation.compose)
    testImplementation(libs.junit)
}
