package app.mumchit.engine

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.mumchit.core.design.MumchitColors
import app.mumchit.core.model.Josa
import kotlinx.coroutines.delay

/**
 * 멈칫 화면. 캔버스의 Entry, Typing, Wait, TimeSelect, Success, TimeUp 흐름을 한 액티비티에서 보여줘요.
 * 디자인을 그대로 옮기는 건 3단계에서 Ui* 컴포넌트를 만든 뒤에 해요.
 */
class InterventionActivity : ComponentActivity() {

    private lateinit var runtime: EngineRuntime
    private lateinit var pkg: String
    private var attemptId: String? = null
    private var resolved = false
    /** 온보딩의 미리 해보기. 기록하지 않고, 홈으로 보내지 않아요. */
    private var preview = false
    private val startedAt = SystemClock.elapsedRealtime()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        runtime = EngineRuntime.get(this)
        pkg = intent.getStringExtra(EXTRA_PKG) ?: return finish()
        attemptId = intent.getStringExtra(EXTRA_ATTEMPT)
        val method = Method.valueOf(intent.getStringExtra(EXTRA_METHOD) ?: Method.TYPING.name)
        val timeUp = intent.getBooleanExtra(EXTRA_TIME_UP, false)
        preview = intent.getBooleanExtra(EXTRA_PREVIEW, false)
        val app = runtime.app(pkg)

        // 뒤로 가기는 그만두기와 같아요(개발 스펙 4.2).
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = giveUp()
        })

        setContent {
            MaterialTheme {
                Surface(Modifier.fillMaxSize()) {
                    InterventionFlow(
                        label = intent.getStringExtra(EXTRA_LABEL) ?: runtime.label(pkg),
                        method = method,
                        timeUp = timeUp,
                        meditationSec = app?.meditationSec ?: 60,
                        fixedPassMinutes = app?.passMinutes,
                        onGiveUp = ::giveUp,
                        onPass = ::pass,
                    )
                }
            }
        }
    }

    private fun pass(minutes: Int) {
        if (resolved) return
        resolved = true
        if (preview) return finish()
        attemptId?.let { id -> runtime.launch { runtime.finish(id, pkg, Outcome.PASSED, elapsed()) } }
        runtime.grantPass(pkg, minutes)
        MumchitAccessibilityService.instance?.onPassed(pkg)
        finish()
    }

    private fun giveUp() {
        if (resolved) return
        resolved = true
        if (preview) return finish()
        attemptId?.let { id -> runtime.launch { runtime.finish(id, pkg, Outcome.GAVE_UP, elapsed()) } }
        // 접근성의 performGlobalAction 대신 홈 화면 인텐트로 제한 앱을 가려요.
        startActivity(MumchitAccessibilityService.homeIntent())
        finish()
    }

    override fun onStop() {
        super.onStop()
        // 아무것도 고르지 않고 홈이나 최근 앱으로 나갔으면 "나감"으로 끝내요.
        if (!resolved && !isChangingConfigurations) {
            resolved = true
            attemptId?.let { id -> runtime.launch { runtime.finish(id, pkg, Outcome.LEFT, elapsed()) } }
            finish()
        }
    }

    private fun elapsed() = SystemClock.elapsedRealtime() - startedAt

    companion object {
        private const val EXTRA_PKG = "pkg"
        private const val EXTRA_ATTEMPT = "attempt"
        private const val EXTRA_METHOD = "method"
        private const val EXTRA_TIME_UP = "time_up"
        private const val EXTRA_PREVIEW = "preview"
        private const val EXTRA_LABEL = "label"

        fun intent(context: Context, pkg: String, attemptId: String?, method: Method, timeUp: Boolean) =
            Intent(context, InterventionActivity::class.java)
                .putExtra(EXTRA_PKG, pkg)
                .putExtra(EXTRA_ATTEMPT, attemptId)
                .putExtra(EXTRA_METHOD, method.name)
                .putExtra(EXTRA_TIME_UP, timeUp)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NO_ANIMATION)

        /** 온보딩 미리 해보기. 실제 앱을 열지 않고 멈칫 화면만 한 번 보여줘요. */
        fun preview(context: Context, pkg: String, label: String, method: Method) =
            intent(context, pkg, attemptId = null, method = method, timeUp = false)
                .putExtra(EXTRA_PREVIEW, true).putExtra(EXTRA_LABEL, label)
    }
}

private enum class Step { ENTRY, TASK, TIME }

@Composable
private fun InterventionFlow(
    label: String,
    method: Method,
    timeUp: Boolean,
    meditationSec: Int,
    fixedPassMinutes: Int?,
    onGiveUp: () -> Unit,
    onPass: (Int) -> Unit,
) {
    var step by remember { mutableStateOf(Step.ENTRY) }
    val sentences = stringArrayResource(R.array.default_sentences)
    val sentence = remember { sentences.random() }

    Column(
        Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        when (step) {
            Step.ENTRY -> {
                Text(
                    if (timeUp) stringResource(R.string.time_up_title, label) else stringResource(R.string.entry_title, Josa.eulReul(label)),
                    fontSize = 22.sp, fontWeight = FontWeight.Bold, color = MumchitColors.Fg,
                )
                Spacer(Modifier.height(12.dp))
                Text(stringResource(R.string.entry_body), color = MumchitColors.FgSecondary)
                Spacer(Modifier.height(32.dp))
                Button(onClick = onGiveUp, modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = MumchitColors.NeutralCta)) {
                    Text(stringResource(R.string.give_up))
                }
                TextButton(onClick = { step = Step.TASK }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.open_anyway), color = MumchitColors.FgSecondary)
                }
            }
            Step.TASK -> if (method == Method.TYPING) {
                TypingTask(sentence, onDone = { if (fixedPassMinutes != null) onPass(fixedPassMinutes) else step = Step.TIME })
            } else {
                MeditationTask(meditationSec, onDone = { if (fixedPassMinutes != null) onPass(fixedPassMinutes) else step = Step.TIME })
            }
            Step.TIME -> {
                Text(stringResource(R.string.time_select_title), fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(24.dp))
                PASS_CHOICES.forEach { m ->
                    Button(onClick = { onPass(m) }, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MumchitColors.SelectedBg, contentColor = MumchitColors.SkyText)) {
                        Text(stringResource(R.string.minutes, m))
                    }
                }
                TextButton(onClick = onGiveUp, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.give_up), color = MumchitColors.FgSecondary)
                }
            }
        }
    }
}

/** 통과 후 쓸 시간 선택지(분). 개발 스펙 기능 명세 1장. */
private val PASS_CHOICES = listOf(5, 15, 30)

@Composable
private fun TypingTask(sentence: String, onDone: () -> Unit) {
    var typed by remember { mutableStateOf("") }
    Text(stringResource(R.string.typing_title), fontSize = 15.sp, color = MumchitColors.FgSecondary)
    Spacer(Modifier.height(12.dp))
    // 기능 명세 4.3: 40자까지 22sp, 넘으면 18sp
    Text(sentence, fontSize = if (sentence.length <= 40) 22.sp else 18.sp, fontWeight = FontWeight.Bold, maxLines = 7)
    Spacer(Modifier.height(20.dp))
    OutlinedTextField(
        value = typed,
        onValueChange = { new -> if (Typing.acceptChange(typed, new)) typed = new },
        modifier = Modifier.fillMaxWidth(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text, autoCorrectEnabled = false),
        isError = Typing.matchedPrefix(sentence, typed) < typed.count { it.isLetterOrDigit() },
    )
    Spacer(Modifier.height(16.dp))
    Button(onClick = onDone, enabled = Typing.isDone(sentence, typed), modifier = Modifier.fillMaxWidth(),
        colors = ButtonDefaults.buttonColors(containerColor = MumchitColors.NeutralCta)) {
        Text(stringResource(R.string.typing_done))
    }
}

@Composable
private fun MeditationTask(seconds: Int, onDone: () -> Unit) {
    var left by remember { mutableIntStateOf(seconds) }
    LaunchedEffect(Unit) {
        while (left > 0) {
            delay(1_000)
            left -= 1
        }
    }
    Text(stringResource(R.string.meditation_title), fontSize = 22.sp, fontWeight = FontWeight.Bold)
    Spacer(Modifier.height(12.dp))
    Text(stringResource(R.string.seconds_left, left), fontSize = 40.sp, color = MumchitColors.SkyText)
    Spacer(Modifier.height(24.dp))
    Button(onClick = onDone, enabled = left == 0, modifier = Modifier.fillMaxWidth(),
        colors = ButtonDefaults.buttonColors(containerColor = MumchitColors.NeutralCta)) {
        Text(stringResource(if (left == 0) R.string.meditation_done else R.string.meditation_wait))
    }
}
