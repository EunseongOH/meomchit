package app.mumchit.engine

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.TextFieldValue

/** 문장을 똑같이 따라 쓰는 칸. 붙여넣기는 받지 않고, 다 쓴 글자가 틀렸을 때만 빨갛게 보여줘요. */
@Composable
fun CopyTextField(target: String, value: TextFieldValue, onChange: (TextFieldValue) -> Unit, label: String? = null, singleLine: Boolean = false) {
    OutlinedTextField(
        value = value,
        onValueChange = { new -> if (Typing.acceptChange(value.text, new.text)) onChange(new) },
        modifier = Modifier.fillMaxWidth(),
        label = label?.let { { Text(it) } },
        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false),
        isError = Typing.hasMistake(target, value.text, value.composition?.let { it.min until it.max }),
        singleLine = singleLine,
    )
}
