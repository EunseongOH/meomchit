package app.mumchit.core.design

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource

/** 앱 언어 고르기. 설정과 스플래시에서 같은 창을 써요. [names]는 언어 코드와 그 언어로 적은 이름이고, null은 휴대폰 언어를 따르는 거예요. */
@Composable
fun UiLanguageSheet(chosen: String?, names: List<Pair<String, String>>, onDismiss: () -> Unit, onSave: (String?) -> Unit) {
    val codes = listOf(null) + names.map { it.first }
    UiOptionSheet(
        stringResource(R.string.language_row), null,
        listOf(stringResource(R.string.language_follow)) + names.map { it.second },
        selected = codes.indexOf(chosen), saveLabel = stringResource(R.string.language_save), onDismiss = onDismiss,
    ) { i -> onSave(codes[i]) }
}
