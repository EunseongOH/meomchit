package app.mumchit.core.account

/**
 * 계정 기능 설정. 값이 비어 있으면 그 로그인 방법은 "준비 중"으로 보이고, 멈칫 기능은 그대로 써요.
 * 앱에는 공개해도 되는 값(anon 키, 클라이언트 id)만 들어가요. 개발 스펙 12장.
 */
object AccountConfig {
    val supabaseUrl: String = BuildConfig.SUPABASE_URL
    val supabaseAnonKey: String = BuildConfig.SUPABASE_ANON_KEY
    val kakaoAppKey: String = BuildConfig.KAKAO_APP_KEY
    val naverClientId: String = BuildConfig.NAVER_CLIENT_ID
    /** 네이버 로그인 SDK가 앱에 넣도록 요구하는 값이에요(네이버 정책). */
    val naverClientSecret: String = BuildConfig.NAVER_CLIENT_SECRET
    val googleWebClientId: String = BuildConfig.GOOGLE_WEB_CLIENT_ID

    val firebaseProjectId: String = BuildConfig.FIREBASE_PROJECT_ID
    val firebaseAppId: String = BuildConfig.FIREBASE_APP_ID
    val firebaseApiKey: String = BuildConfig.FIREBASE_API_KEY
    val firebaseSenderId: String = BuildConfig.FIREBASE_SENDER_ID
    val pushReady: Boolean get() = listOf(firebaseProjectId, firebaseAppId, firebaseApiKey, firebaseSenderId).all { it.isNotBlank() }

    /** 카카오 서버에 미리보기를 못 올렸을 때 쓰는 공용 이미지(web/og.png) */
    const val SHARE_FALLBACK_IMAGE = "https://meomchit.sortify.kr/og.png"
    /** 보호자 동의를 부탁하는 카드의 이미지(web/og-guardian.png) */
    const val GUARDIAN_IMAGE = "https://meomchit.sortify.kr/og-guardian.png"
    const val GUARDIAN_IMAGE_JA = "https://meomchit.sortify.kr/og-guardian-ja.png"

    val serverReady: Boolean get() = supabaseUrl.isNotBlank() && supabaseAnonKey.isNotBlank()
    val kakaoReady: Boolean get() = serverReady && kakaoAppKey.isNotBlank()
    val naverReady: Boolean get() = serverReady && naverClientId.isNotBlank() && naverClientSecret.isNotBlank()
    val googleReady: Boolean get() = serverReady && googleWebClientId.isNotBlank()
}
