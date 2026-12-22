# 멈칫 출시 빌드 규칙. 라이브러리 대부분은 자체 규칙을 함께 줘요(Room, Firebase, Play Billing, kotlinx.serialization).

# 접근성 서비스와 액티비티는 매니페스트에서 이름으로 찾아요(기본 규칙이 지켜요). 서버 JSON을 읽는 직렬화 클래스:
-keep,includedescriptorclasses class app.mumchit.**$$serializer { *; }
-keepclassmembers class app.mumchit.** {
    *** Companion;
}
-keepclasseswithmembers class app.mumchit.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Ktor와 supabase-kt가 참조하지만 Android에 없는 클래스
-dontwarn org.slf4j.**
-dontwarn java.lang.management.**
-dontwarn io.ktor.util.debug.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# kotlinx-datetime 0.9가 문자열로 바꿀 때만 참조해요. Android에는 없고 쓰지도 않아요.
-dontwarn java.time.zone.ZoneRulesProvider

# 크래시 보고에서 줄 번호를 볼 수 있게
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# 테스트 기간에는 이름을 바꾸지 않아요. 설정의 오류 기록을 그대로 읽을 수 있어요. 코드 줄이기는 그대로 해요.
-dontobfuscate
