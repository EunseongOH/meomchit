package app.mumchit.engine

import android.content.Context
import android.content.Intent
import app.mumchit.core.data.AppLocale
import app.mumchit.core.data.Event
import android.os.Bundle
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.semantics
import app.mumchit.core.data.SentencePackId
import app.mumchit.core.data.TimeLimit
import app.mumchit.core.data.Track
import app.mumchit.core.design.ButtonVariant
import app.mumchit.core.design.Gap
import app.mumchit.core.design.MIcon
import app.mumchit.core.design.Mascot
import app.mumchit.core.design.Mood
import app.mumchit.core.design.MumchitColors
import app.mumchit.core.design.MumchitTheme
import app.mumchit.core.design.SelectMode
import app.mumchit.core.design.UiBubble
import app.mumchit.core.design.UiButton
import app.mumchit.core.design.UiIcon
import app.mumchit.core.design.UiSelectCard
import app.mumchit.core.design.UiTextLink
import app.mumchit.core.design.WordText
import app.mumchit.core.model.Josa
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 멈칫 화면. 캔버스의 Entry, EmergencySheet, OpenReason, Typing, Wait, TimeSelect, Success, TimeUp을 한 액티비티에서 보여줘요.
 */
class InterventionActivity : ComponentActivity() {

    private lateinit var runtime: EngineRuntime
    private lateinit var pkg: String
    private var attemptId: String? = null
    private var resolved = false
    /** 온보딩의 미리 해보기. 기록하지 않고, 홈으로 보내지 않아요. */
    private var preview = false
    private val startedAt = SystemClock.elapsedRealtime()

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(newBase)
        AppLocale.configFor(newBase)?.let(::applyOverrideConfiguration)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 흰 배경에 맞춰 상태 표시줄 아이콘을 어둡게 해요.
        enableEdgeToEdge(SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT))
        runtime = EngineRuntime.get(this)
        pkg = intent.getStringExtra(EXTRA_PKG) ?: return finish()
        attemptId = intent.getStringExtra(EXTRA_ATTEMPT)
        val method = Method.valueOf(intent.getStringExtra(EXTRA_METHOD) ?: Method.TYPING.name)
        val timeUp = intent.getBooleanExtra(EXTRA_TIME_UP, false)
        preview = intent.getBooleanExtra(EXTRA_PREVIEW, false)
        val app = runtime.app(pkg)
        val label = intent.getStringExtra(EXTRA_LABEL) ?: runtime.label(pkg)

        // 뒤로 가기는 그만두기와 같아요(개발 스펙 4.2).
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = giveUpNow()
        })

        setContent {
            MumchitTheme {
                Surface(Modifier.fillMaxSize()) {
                    var today by remember { mutableStateOf<EngineRuntime.Today?>(null) }
                    var task by remember { mutableStateOf<EngineRuntime.Task?>(null) }
                    LaunchedEffect(Unit) {
                        task = if (preview) SentenceBook.get(this@InterventionActivity)[SentencePackId.BASIC].random().let {
                            EngineRuntime.Task(listOf(it), app?.meditationSec ?: 60)
                        } else runtime.taskFor(pkg)
                        if (!preview) today = runtime.today(pkg)
                    }
                    InterventionFlow(
                        label = label,
                        method = method,
                        timeUp = timeUp,
                        limitMin = intent.getIntExtra(EXTRA_LIMIT_MIN, 0).takeIf { it > 0 },
                        today = today,
                        task = task,
                        fixedPassMinutes = app?.passMinutes,
                        onGiveUp = ::markGaveUp,
                        onLeaveToHome = ::goHome,
                        onPass = ::pass,
                        onEmergency = ::emergency,
                        onStep = { onStep(it, task) },
                    )
                }
            }
        }
    }

    /** 이미 떠 있거나 가려진 채로 다시 불렸어요. 같은 시도면 그대로 두고, 다른 시도면 새로 시작해요. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (sameRequest(this.intent, intent)) return
        finishAsLeft()
        setIntent(intent)
        recreate()
    }

    private fun sameRequest(a: Intent, b: Intent) =
        listOf(EXTRA_PKG, EXTRA_ATTEMPT).all { a.getStringExtra(it) == b.getStringExtra(it) } &&
            listOf(EXTRA_TIME_UP, EXTRA_PREVIEW).all { a.getBooleanExtra(it, false) == b.getBooleanExtra(it, false) }

    private fun pass(minutes: Int, reason: Reason?) {
        if (resolved) return
        resolved = true
        if (preview) return finish()
        attemptId?.let { id -> runtime.launch { runtime.finish(id, pkg, Outcome.PASSED, elapsed(), minutes, reason) } } ?: timeUpResult(Outcome.PASSED, minutes)
        runtime.grantPass(pkg, minutes)
        MumchitAccessibilityService.instance?.onPassed(pkg)
        finish()
    }

    /** 급한 일 바로 열기. 통과 시간 없이 열고, 나갔다 오면 다시 판정해요. */
    private fun emergency(reason: Reason?) {
        if (resolved) return
        resolved = true
        if (preview) return finish()
        attemptId?.let { id -> runtime.launch { runtime.finish(id, pkg, Outcome.EMERGENCY, elapsed(), reason = reason) } }
        MumchitAccessibilityService.instance?.onOpened(pkg)
        finish()
    }

    /** 그만두기를 기록하고 성공 화면을 잠시 보여줘요. 화면이 끝나면 goHome. */
    private fun markGaveUp() {
        if (resolved) return
        resolved = true
        if (!preview) attemptId?.let { id -> runtime.launch { runtime.finish(id, pkg, Outcome.GAVE_UP, elapsed()) } } ?: timeUpResult(Outcome.GAVE_UP)
    }

    private fun goHome() {
        // 접근성의 performGlobalAction 대신 홈 화면 인텐트로 제한 앱을 가려요.
        if (!preview) {
            MumchitAccessibilityService.instance?.onGoingHome(pkg)
            startActivity(MumchitAccessibilityService.homeIntent())
        }
        finish()
    }

    private fun giveUpNow() {
        markGaveUp()
        goHome()
    }

    override fun onResume() {
        super.onResume()
        if (!preview && ::pkg.isInitialized) MumchitAccessibilityService.instance?.onInterventionShown(pkg)
    }

    override fun onPause() {
        super.onPause()
        if (!preview && ::pkg.isInitialized) MumchitAccessibilityService.instance?.onInterventionHidden(pkg)
    }

    override fun onStop() {
        super.onStop()
        // 아무것도 고르지 않고 홈이나 최근 앱으로 나갔으면 "나감"으로 끝내요.
        if (isChangingConfigurations) return
        finishAsLeft()
        finish()
    }

    private fun finishAsLeft() {
        if (resolved) return
        resolved = true
        if (!preview) attemptId?.let { id -> runtime.launch { runtime.finish(id, pkg, Outcome.LEFT, elapsed()) } } ?: timeUpResult(Outcome.LEFT)
    }

    /** 통과한 시간이 끝나 다시 뜬 화면은 시도로 세지 않아서 이용 기록에만 남겨요. */
    private fun timeUpResult(outcome: Outcome, minutes: Int? = null) {
        if (!intent.getBooleanExtra(EXTRA_TIME_UP, false)) return
        Track.log(Event.TIME_UP_RESULT, "method" to intent.getStringExtra(EXTRA_METHOD), "outcome" to outcome.name, "seconds" to elapsed() / 1000, "minutes" to minutes)
    }

    /** 어느 단계에서 그만두거나 나가는지 보려고 단계가 바뀔 때마다 남겨요. */
    private fun onStep(step: String, task: EngineRuntime.Task?) {
        val id = attemptId ?: return
        Track.log(Event.INTERVENTION_STEP, "attempt" to EngineRuntime.short(id), "step" to step, "sentences" to task?.sentences?.size, "cheer" to (task?.cheer != null))
    }

    private fun elapsed() = SystemClock.elapsedRealtime() - startedAt

    companion object {
        private const val EXTRA_PKG = "pkg"
        private const val EXTRA_ATTEMPT = "attempt"
        private const val EXTRA_METHOD = "method"
        private const val EXTRA_TIME_UP = "time_up"
        private const val EXTRA_LIMIT_MIN = "limit_min"
        private const val EXTRA_PREVIEW = "preview"
        private const val EXTRA_LABEL = "label"

        fun intent(context: Context, pkg: String, attemptId: String?, method: Method, timeUp: Boolean, limitMin: Int? = null) =
            Intent(context, InterventionActivity::class.java)
                .putExtra(EXTRA_PKG, pkg)
                .putExtra(EXTRA_ATTEMPT, attemptId)
                .putExtra(EXTRA_METHOD, method.name)
                .putExtra(EXTRA_TIME_UP, timeUp)
                .putExtra(EXTRA_LIMIT_MIN, limitMin ?: 0)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NO_ANIMATION)

        /** 온보딩 미리 해보기. 실제 앱을 열지 않고 멈칫 화면만 한 번 보여줘요. */
        fun preview(context: Context, pkg: String, label: String, method: Method) =
            intent(context, pkg, attemptId = null, method = method, timeUp = false)
                .putExtra(EXTRA_PREVIEW, true).putExtra(EXTRA_LABEL, label)
    }
}

private enum class Step { ENTRY, EMERGENCY, REASON, TASK, TIME, SUCCESS }

/** 통과 후 쓸 시간 선택지(분). 기능 명세 1장. */
private val PASS_CHOICES = listOf(5, 15, 30)

private val sky = Brush.verticalGradient(listOf(MumchitColors.GradientTop, MumchitColors.GradientMid, MumchitColors.White))

@Composable
private fun InterventionFlow(
    label: String,
    method: Method,
    timeUp: Boolean,
    /** 쓰던 중 하루에 그냥 쓸 시간을 다 써서 떴으면 그 시간(분) */
    limitMin: Int?,
    today: EngineRuntime.Today?,
    task: EngineRuntime.Task?,
    fixedPassMinutes: Int?,
    onGiveUp: () -> Unit,
    onLeaveToHome: () -> Unit,
    onPass: (Int, Reason?) -> Unit,
    onEmergency: (Reason?) -> Unit,
    onStep: (String) -> Unit,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var step by remember { mutableStateOf(Step.ENTRY) }
    LaunchedEffect(step) { if (step != Step.ENTRY && step != Step.SUCCESS) onStep(step.name.lowercase()) }
    var openReason by remember { mutableStateOf<Reason?>(null) }
    val afterTask = { if (fixedPassMinutes != null) onPass(fixedPassMinutes, openReason) else step = Step.TIME }
    val giveUp = { onGiveUp(); step = Step.SUCCESS }

    Column(
        Modifier.fillMaxSize().background(if (step == Step.ENTRY || step == Step.SUCCESS) sky else Brush.verticalGradient(listOf(MumchitColors.White, MumchitColors.White)))
            .verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        when (step) {
            Step.ENTRY -> {
                Gap(24)
                val nth = today?.let { it.attempts + 1 } // 지금 이 화면까지
                val spentMin = today?.timeLimitMin
                UiBubble(when {
                    timeUp && limitMin != null -> stringResource(R.string.limit_up_bubble, context.durationText(limitMin))
                    timeUp -> stringResource(R.string.time_up_bubble)
                    spentMin != null -> stringResource(R.string.limit_spent_bubble, context.durationText(spentMin))
                    nth != null && nth > 1 -> stringResource(R.string.entry_bubble_nth, nth)
                    else -> stringResource(R.string.entry_bubble)
                })
                Gap(12)
                Mascot(Mood.STOP, 160)
                Gap(20)
                Text(
                    if (timeUp) stringResource(R.string.time_up_title) else stringResource(R.string.entry_title, Josa.eulReul(label)),
                    fontSize = 24.sp, fontWeight = FontWeight.Bold, color = MumchitColors.Fg, textAlign = TextAlign.Center,
                )
                Gap(8)
                Text(stringResource(if (timeUp) R.string.time_up_body else R.string.entry_body), color = MumchitColors.FgSecondary, textAlign = TextAlign.Center)
                if (today != null && !timeUp) {
                    Gap(16)
                    Text(if (spentMin != null) stringResource(R.string.limit_used_today, context.durationText(TimeLimit.usedMin(today.usedMs)))
                        else stringResource(R.string.entry_today, today.gaveUp, today.opened), fontSize = 14.sp, color = MumchitColors.FgSecondary)
                }
                Gap(28)
                UiButton(stringResource(if (timeUp) R.string.time_up_stop else R.string.give_up), giveUp, variant = ButtonVariant.BRAND)
                UiTextLink(stringResource(if (timeUp) R.string.time_up_more else R.string.open_anyway), { step = if (timeUp) Step.TASK else Step.REASON })
                if (today != null && today.emergencyPerDay > 0 && !timeUp) {
                    if (today.emergencyLeft > 0) {
                        UiTextLink(stringResource(R.string.emergency_link, today.emergencyLeft), { step = Step.EMERGENCY })
                    } else {
                        Text(stringResource(R.string.emergency_used_up, today.emergencyPerDay), fontSize = 13.sp, color = MumchitColors.FgTertiary)
                    }
                }
            }
            Step.EMERGENCY -> {
                var reason by remember { mutableStateOf<Reason?>(null) }
                Text(stringResource(R.string.emergency_title), fontSize = 24.sp, fontWeight = FontWeight.Bold)
                Gap(8)
                Text(stringResource(R.string.emergency_body, today?.emergencyLeft ?: 0), color = MumchitColors.FgSecondary, textAlign = TextAlign.Center)
                Gap(20)
                ReasonPicker(Reason.EMERGENCY, reason, { reason = it })
                Gap(8)
                Text(stringResource(R.string.emergency_note), fontSize = 12.sp, color = MumchitColors.FgTertiary, textAlign = TextAlign.Center)
                Gap(20)
                UiButton(stringResource(R.string.emergency_open), { onEmergency(reason) })
                UiTextLink(stringResource(R.string.emergency_back), { step = Step.ENTRY })
            }
            // OpenReason: 이유는 고르지 않아도 넘어갈 수 있어요. 통과 시간이 끝나 다시 뜬 화면은 새 시도가 아니라 묻지 않아요.
            Step.REASON -> {
                Text(stringResource(R.string.open_reason_title), fontSize = 24.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                Gap(8)
                Text(stringResource(R.string.open_reason_body), color = MumchitColors.FgSecondary, textAlign = TextAlign.Center)
                Gap(20)
                ReasonPicker(Reason.OPEN, openReason, { openReason = it })
                Gap(20)
                UiButton(stringResource(R.string.open_reason_next), { step = Step.TASK })
                UiTextLink(stringResource(R.string.give_up), giveUp)
            }
            Step.TASK -> when {
                task == null -> Unit
                method == Method.TYPING -> TypingTask(task.sentences, task.cheer, onDone = afterTask)
                else -> MeditationTask(task.meditationSec, onDone = afterTask)
            }
            Step.TIME -> {
                Text(stringResource(R.string.time_select_title), fontSize = 24.sp, fontWeight = FontWeight.Bold)
                Gap(24)
                PASS_CHOICES.forEach { m ->
                    UiSelectCard(stringResource(R.string.minutes, m), { onPass(m, openReason) }, mode = SelectMode.NONE, modifier = Modifier.padding(vertical = 4.dp))
                }
                UiTextLink(stringResource(R.string.give_up), giveUp)
            }
            Step.SUCCESS -> {
                LaunchedEffect(Unit) { delay(2_500); onLeaveToHome() }
                Mascot(Mood.CHEER, 160)
                Gap(16)
                Text(stringResource(R.string.success_title), fontSize = 26.sp, fontWeight = FontWeight.Bold)
                Gap(8)
                Text(stringResource(R.string.success_body, label),
                    color = MumchitColors.FgSecondary, textAlign = TextAlign.Center)
                // 쓰던 중에 뜬 화면에서 그만둔 것은 새로 연 시도가 아니라 참은 횟수에 더하지 않아요.
                val gaveUp = today?.let { if (timeUp) it.gaveUp else it.gaveUp + 1 } ?: 0
                if (gaveUp > 0) {
                    Gap(16)
                    Text(stringResource(R.string.success_count, gaveUp), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = MumchitColors.SkyText)
                }
                Gap(24)
                Text(stringResource(R.string.success_home), fontSize = 13.sp, color = MumchitColors.FgTertiary)
            }
        }
    }
}

@Composable
private fun TypingTask(sentences: List<BookSentence>, cheer: app.mumchit.core.data.CheerCache?, onDone: () -> Unit) {
    val sentence = remember(sentences) { sentences.joinToString(" ") { it.text } }
    var typed by remember { mutableStateOf(TextFieldValue()) }
    var menu by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<Int?>(null) }
    val context = androidx.compose.ui.platform.LocalContext.current
    if (cheer != null) {
        // CheerMenuSheet: 친구 응원은 고칠 수 없고 숨기기와 신고만 돼요(기능 명세 6.3).
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.cheer_from, cheer.fromName), fontSize = 14.sp, color = MumchitColors.SkyText, fontWeight = FontWeight.Bold)
            androidx.compose.material3.IconButton(onClick = { menu = true }) {
                app.mumchit.core.design.UiIcon(app.mumchit.core.design.MIcon.More, MumchitColors.FgSecondary, size = 20.dp,
                    contentDescription = stringResource(R.string.cheer_more))
            }
        }
    } else {
        Text(stringResource(R.string.typing_title), fontSize = 14.sp, color = MumchitColors.FgSecondary)
    }
    notice?.let { Text(stringResource(it), fontSize = 13.sp, color = MumchitColors.FgSecondary) }
    if (menu && cheer != null) {
        app.mumchit.core.design.MumchitSheet(onDismissRequest = { menu = false }) {
            Column(Modifier.padding(bottom = 16.dp)) {
                Text(stringResource(R.string.cheer_hide), fontSize = 16.sp, modifier = Modifier.fillMaxWidth()
                    .clickable { menu = false; EngineRuntime.get(context).hideCheer(cheer.id); notice = R.string.cheer_hidden }.padding(16.dp))
                Text(stringResource(R.string.cheer_report), fontSize = 16.sp, color = MumchitColors.CriticalWeakFg, modifier = Modifier.fillMaxWidth()
                    .clickable { menu = false; EngineRuntime.get(context).reportCheer(cheer); notice = R.string.cheer_reported }.padding(16.dp))
            }
        }
    }
    Gap(12)
    if (sentences.size > 1) SentenceSteps(sentences, typed.text) else sentences.firstOrNull()?.let { SingleSentence(it) }
    Gap(20)
    CopyTextField(sentence, typed, { typed = it })
    Gap(16)
    UiButton(stringResource(R.string.typing_done), onDone, enabled = Typing.isDone(sentence, typed.text))
}

@Composable
private fun SingleSentence(s: BookSentence) {
    // 기능 명세 4.3: 40자까지 22sp, 넘으면 18sp, 최대 7줄
    WordText(s.text, fontSize = if (s.text.length <= 40) 22.sp else 18.sp, fontWeight = FontWeight.Bold, maxLines = 7, textAlign = TextAlign.Center)
    s.meaning?.let {
        Gap(8)
        WordText(it, fontSize = 14.sp, color = MumchitColors.FgSecondary, textAlign = TextAlign.Center)
    }
    s.source?.let {
        Gap(8)
        Text(it, fontSize = 13.sp, color = MumchitColors.FgTertiary, textAlign = TextAlign.Center)
    }
}

/** 이어 쓰는 여러 문장. 문장마다 출처를 붙여 나누고, 다 쓴 문장은 체크로, 지금 쓰는 문장은 진한 글자로 보여줘요. */
@Composable
private fun SentenceSteps(sentences: List<BookSentence>, typed: String) {
    val nowLabel = stringResource(R.string.sentence_now)
    val current = remember(sentences, typed) { Typing.currentSentence(sentences.map { it.text }, typed) }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        sentences.forEachIndexed { i, s ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StepMark(number = i + 1, done = i < current, now = i == current)
                Column(Modifier.weight(1f)) {
                    WordText(s.text, fontSize = 18.sp, lineHeight = 25.sp, fontWeight = FontWeight.Bold,
                        color = if (i == current) MumchitColors.Fg else MumchitColors.FgTertiary,
                        modifier = if (i == current) Modifier.semantics { stateDescription = nowLabel } else Modifier)
                    s.meaning?.let { WordText(it, fontSize = 14.sp, lineHeight = 20.sp, color = MumchitColors.FgSecondary) }
                    s.source?.let { Text(it, fontSize = 13.sp, lineHeight = 18.sp, color = MumchitColors.FgTertiary) }
                }
            }
        }
    }
}

@Composable
private fun StepMark(number: Int, done: Boolean, now: Boolean) {
    val density = LocalDensity.current
    // 글자 크기를 키워도 문장 첫 줄의 가운데에 맞춰요.
    Box(Modifier.height(with(density) { 25.sp.toDp() }), contentAlignment = Alignment.Center) {
        val color = if (done) MumchitColors.Control else if (now) MumchitColors.NeutralCta else MumchitColors.DisabledBg
        Box(Modifier.size(20.dp).background(color, CircleShape), contentAlignment = Alignment.Center) {
            if (done) UiIcon(MIcon.Check, MumchitColors.White, size = 12.dp, contentDescription = stringResource(R.string.sentence_done))
            else Text("$number", fontSize = with(density) { 12.dp.toSp() }, lineHeight = with(density) { 16.dp.toSp() }, fontWeight = FontWeight.Bold,
                color = if (now) MumchitColors.White else MumchitColors.FgSecondary)
        }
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
    Mascot(Mood.BREATHE, 160)
    Gap(16)
    Text(stringResource(R.string.meditation_title), fontSize = 24.sp, fontWeight = FontWeight.Bold)
    Gap(12)
    Text(stringResource(R.string.seconds_left, left), fontSize = 40.sp, color = MumchitColors.SkyText)
    Gap(24)
    UiButton(stringResource(if (left == 0) R.string.meditation_done else R.string.meditation_wait), onDone, enabled = left == 0)
}
