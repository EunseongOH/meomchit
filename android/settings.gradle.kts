pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        // 카카오 SDK 저장소
        maven { url = uri("https://devrepo.kakao.com/nexus/content/groups/public/") }
    }
}
rootProject.name = "meomchit"

// 1단계 모듈. 나머지(:core:data, :core:network, :feature:*, :worker)는 개발 스펙 12장 순서대로 추가해요.
include(":app")
include(":core:model")
include(":core:design")
include(":core:data")
include(":engine")
include(":feature:onboarding")
include(":feature:home")
include(":feature:apps")
include(":feature:sentences")
include(":feature:settings")
include(":core:account")
include(":feature:account")
