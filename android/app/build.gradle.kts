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
        // 테스트 기간의 빌드예요. 처음 켤 때 베타 테스트 참여 약관에 동의를 받아요. 정식 출시 빌드를 만들기 전에 false로 바꿔요(docs/release.md).
        buildConfigField("boolean", "BETA", "true")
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
    // 라이브러리가 가져오는 다른 언어의 문구는 빼요. 앱 문구와 다른 언어가 섞여 보이지 않아요.
    androidResources { localeFilters += listOf("en", "ko", "ja") }
    // Play는 휴대폰 언어의 문구만 골라 설치해요. 앱에서 다른 언어를 고를 수 있게 세 언어를 모두 넣어요.
    bundle { language { enableSplit = false } }
    buildFeatures { compose = true; buildConfig = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
/**
 * 약관과 개인정보처리방침을 웹(web/)에서 그대로 가져와 앱에 넣어요. 문서는 한 곳(web/)에서만 고쳐요.
 * 한국어는 web/terms, 영어와 일본어는 web/en/terms, web/ja/terms예요.
 * 판매자 표시(web/ja/commerce)는 일본 법에 필요한 문서라 일본어에만 있어요.
 * 앱 안에서는 사이트 머리글과 아래 링크를 빼고, 문서끼리 링크만 앱 안 파일로 바꿔요.
 */
abstract class CopyLegalDocs : DefaultTask() {
    @get:InputDirectory abstract val webDir: DirectoryProperty
    @get:OutputDirectory abstract val outputDir: DirectoryProperty

    @TaskAction
    fun run() {
        val legal = outputDir.get().asFile.resolve("legal").apply { deleteRecursively(); mkdirs() }
        val web = webDir.get().asFile
        for (lang in listOf("ko", "en", "ja")) for (name in listOfNotNull("terms", "privacy", "beta", "commerce".takeIf { lang == "ja" })) {
            val out = legal.resolve(lang).apply { mkdirs() }
            val prefix = if (lang == "ko") "" else "/$lang"
            web.resolve("legal.css").copyTo(out.resolve("legal.css"), overwrite = true)
            var html = web.resolve("${prefix.drop(1)}/$name/index.html".trimStart('/')).readText()
            html = html.replace("href=\"/legal.css\"", "href=\"legal.css\"")
                .replace("href=\"$prefix/terms/\"", "href=\"terms.html\"")
                .replace("href=\"$prefix/privacy/\"", "href=\"privacy.html\"")
                .replace("href=\"$prefix/commerce/\"", "href=\"commerce.html\"")
                .replace("href=\"/beta/\"", "href=\"../ko/beta.html\"")
                .replace(Regex("<a class=\"brand\"[^>]*>.*?</a>"), "")
                .replace(Regex("<nav class=\"links\">.*?</nav>", RegexOption.DOT_MATCHES_ALL), "")
                .replace("</head>", "<style>main{padding-top:4px} h1{display:none} .meta{margin-top:4px}</style>\n</head>")
            out.resolve("$name.html").writeText(html)
        }
    }
}

val copyLegalDocs = tasks.register<CopyLegalDocs>("copyLegalDocs") {
    webDir.set(rootProject.layout.projectDirectory.dir("../web"))
    outputDir.set(layout.buildDirectory.dir("generated/legal"))
}
androidComponents {
    onVariants { variant -> variant.sources.assets?.addGeneratedSourceDirectory(copyLegalDocs, CopyLegalDocs::outputDir) }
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
