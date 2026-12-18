package app.mumchit.feature.sentences

import app.mumchit.core.data.SentenceEntity

/** 내 문장 규칙. 순수 함수라 테스트해요. */
object SentenceRules {
    /** 기능 명세: 내 문장은 100자까지 */
    const val MAX_CHARS = 100

    fun canSave(text: String) = text.isNotBlank() && text.length <= MAX_CHARS

    /** 켜둔 문장 수. 한도(Gate sentences.max)는 켜둔 문장에만 적용해요. */
    fun enabledCount(list: List<SentenceEntity>) = list.count { it.enabled }

    /** 고른 앱 목록을 저장 값으로. 비어 있으면 모든 앱(null). */
    fun pkgsValue(selected: Set<String>): String? = if (selected.isEmpty()) null else selected.sorted().joinToString(",")
}
