package app.mumchit.engine

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import app.mumchit.core.data.EntitlementRepository
import app.mumchit.core.design.MumchitColors
import app.mumchit.core.design.SelectMode
import app.mumchit.core.design.UiSelectCard
import app.mumchit.core.model.entitlement.Feature
import app.mumchit.core.model.entitlement.GateResult

/** 앱을 열거나 잠시 쉬는 이유. 키로 저장해서 앱 언어를 바꿔도 그 언어로 보여요. [note]는 "기타"일 때 직접 쓴 글이에요. */
data class Reason(val key: String, val note: String = "") {
    /** 저장할 글. 앞뒤 빈칸을 빼고, 쓴 글이 없으면 null */
    val savedNote: String? get() = note.trim().takeIf { key == OTHER && it.isNotEmpty() }

    companion object {
        const val OTHER = "other"
        /** 직접 쓰는 이유의 글자 수 */
        const val NOTE_MAX = 20

        /** 그래도 열기 */
        val OPEN = listOf("reply", "work", "rest", "just", OTHER)
        /** 급한 일로 바로 열기 */
        val EMERGENCY = listOf("route", "work", "just", OTHER)
        /** 잠시 쉬기 */
        val SNOOZE = listOf("work", "out", "rest", OTHER)

        @StringRes
        fun label(key: String): Int = when (key) {
            "reply" -> R.string.reason_reply
            "route" -> R.string.emergency_reason_route
            "work" -> R.string.emergency_reason_work
            "out" -> R.string.reason_out
            "rest" -> R.string.reason_rest
            "just" -> R.string.emergency_reason_just
            else -> R.string.reason_write
        }
    }
}

/** 이유 고르기. 고른 것을 다시 누르면 풀려요. "기타"를 고르면 직접 쓰는 칸이 나와요. [chips]면 좁은 자리에 맞게 작게 보여줘요. */
@Composable
fun ReasonPicker(keys: List<String>, value: Reason?, onChange: (Reason?) -> Unit, chips: Boolean = false) {
    val context = LocalContext.current
    val canWrite = remember { EntitlementRepository.get(context).gate().check(Feature.REASON_NOTE) == GateResult.Allowed }
    val shown = if (canWrite) keys else keys - Reason.OTHER
    fun toggle(key: String) = onChange(if (value?.key == key) null else Reason(key))
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (chips) {
            val colors = FilterChipDefaults.filterChipColors(selectedContainerColor = MumchitColors.SelectedBg)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                shown.forEach { key -> FilterChip(selected = value?.key == key, onClick = { toggle(key) }, label = { Text(stringResource(Reason.label(key))) }, colors = colors) }
            }
        } else {
            shown.forEach { key -> UiSelectCard(stringResource(Reason.label(key)), { toggle(key) }, on = value?.key == key, mode = SelectMode.RADIO) }
        }
        if (value?.key == Reason.OTHER) {
            val focus = LocalFocusManager.current
            OutlinedTextField(
                value = value.note,
                onValueChange = { if (it.length <= Reason.NOTE_MAX) onChange(value.copy(note = it)) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.reason_note_label)) },
                supportingText = { Text("${value.note.length} / ${Reason.NOTE_MAX}") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
            )
        }
    }
}

/** 기록에 보여줄 이유. 직접 쓴 글이 있으면 그 글, 없으면 고른 이유예요. "기타"만 고르고 쓰지 않았으면 보여줄 것이 없어요. */
@Composable
fun reasonText(key: String?, note: String?): String? = note ?: key?.takeIf { it != Reason.OTHER }?.let { stringResource(Reason.label(it)) }
