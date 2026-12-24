package app.mumchit.core.data

/** 멈칫이 준비한 문장 모음. 문장 탭에서 켜고 끄고, 모든 앱에 같이 적용돼요. key는 설정과 백업에 저장하는 값이에요. */
enum class SentencePackId(val key: String) {
    BASIC("basic"), KOREAN("korean"), WORLD("world"), ENGLISH("english");

    companion object {
        /** 처음에 켜져 있는 모음. 영어는 원하는 사람만 켜요. */
        val DEFAULT_ON = setOf(BASIC, KOREAN, WORLD)

        fun of(key: String?): SentencePackId? = entries.firstOrNull { it.key == key }

        /**
         * 지금 켜져 있는 모음. 문장 탭에서 한 번도 고르지 않았으면([stored]가 null),
         * 예전에 앱마다 고른 문장 출처를 따라요. 한 앱에서라도 켰던 모음은 켜진 것으로 봐요.
         */
        fun enabled(stored: Set<String>?, apps: Collection<RestrictedAppEntity>): Set<SentencePackId> = when {
            stored != null -> stored.mapNotNull(::of).toSet()
            apps.isEmpty() -> DEFAULT_ON
            else -> buildSet {
                if (apps.any { it.sourceDefault }) addAll(DEFAULT_ON)
                if (apps.any { it.sourceEnglish }) add(ENGLISH)
            }
        }
    }
}
