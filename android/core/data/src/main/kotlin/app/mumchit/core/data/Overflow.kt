package app.mumchit.core.data

/** 한도가 줄었을 때(플러스 끝) 할 일. 순수 함수라 테스트해요. 개발 스펙 8.7의 overflow. */
object Overflow {
    /** 남길 앱을 골라야 하는지: 도전 앱은 세지 않아요(기능 명세 8장). */
    fun needsAppChoice(apps: List<RestrictedAppEntity>, challengeApps: Set<String>, limit: Int?): Boolean =
        limit != null && apps.count { it.enabled && it.pkg !in challengeApps } > limit

    /** 켜둔 내 문장이 한도를 넘으면 오래된 것부터 꺼요. 끌 문장 id를 돌려줘요. */
    fun sentencesToDisable(list: List<SentenceEntity>, limit: Int?): List<String> {
        if (limit == null) return emptyList()
        val enabled = list.filter { it.enabled }.sortedBy { it.createdAt }
        return enabled.take((enabled.size - limit).coerceAtLeast(0)).map { it.id }
    }
}
