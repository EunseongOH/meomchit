package app.mumchit.feature.account

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.mumchit.core.account.AccountRepository
import app.mumchit.core.account.Challenge
import app.mumchit.core.account.Invite
import app.mumchit.core.account.Member
import app.mumchit.core.account.SocialRepository
import app.mumchit.core.data.AppLanguage
import app.mumchit.core.data.Event
import app.mumchit.core.data.Track
import app.mumchit.core.design.ButtonVariant
import app.mumchit.core.design.MumchitColors
import app.mumchit.core.design.UiButton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** 보낼 내용. image가 있으면 카카오톡 카드가 그 이미지를 써요. */
internal data class ShareContent(val card: KakaoCard, val text: String, val image: String?)

/**
 * 카카오톡, 링크 복사, 다른 앱으로. 한국어 화면이 아니면 카카오톡 대신 휴대폰의 공유 창을 크게 둬요([shareLabel]). 처음 누를 때 prepare로 링크를 만들고, 그다음부터는 같은 링크를 써요.
 * 링크를 만들지 못하면 onError로 알려요(여럿이 도전을 만들 수 없는 경우도 여기로 와요).
 */
@Composable
internal fun ShareActions(
    kakaoLabel: String,
    prepare: suspend () -> ShareContent,
    onError: (Throwable) -> Unit,
    onShared: () -> Unit = {},
    shareLabel: String = stringResource(R.string.link_share),
    /** 이용 기록에 남길 이름(friend, challenge). 보호자에게 보내는 링크는 남기지 않아요. */
    what: String? = null,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var ready by remember { mutableStateOf<ShareContent?>(null) }
    var busy by remember { mutableStateOf(false) }
    var copied by remember { mutableStateOf(false) }

    fun share(how: String, send: suspend (ShareContent) -> Unit) {
        if (busy) return
        busy = true
        scope.launch {
            runCatching { ready ?: prepare().also { ready = it } }
                .onSuccess {
                    send(it)
                    if (what != null) Track.log(Event.SHARE, "what" to what, "how" to how, "result" to "ok")
                    onShared()
                }
                .onFailure {
                    if (what != null) Track.log(Event.SHARE, "what" to what, "how" to how, "result" to "failed")
                    onError(it)
                }
            busy = false
        }
    }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val korean = AppLanguage.isKorean(context)
        if (!korean) UiButton(shareLabel, { share("other") { c -> sendText(context, c.text, null) } }, enabled = !busy, loading = busy)
        else Button(
            // 공식 SDK로 미리보기 카드를 보내요. 안 되면 글과 링크만 카카오톡이나 다른 앱으로 넘겨요.
            onClick = { share("kakao") { c -> if (!shareToKakao(context, c.card, c.image)) sendText(context, c.text, "com.kakao.talk") } },
            enabled = !busy,
            modifier = Modifier.fillMaxWidth().height(52.dp),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = MumchitColors.Kakao, contentColor = Color(0xFF191919),
                disabledContainerColor = MumchitColors.Kakao, disabledContentColor = Color(0xFF191919),
            ),
        ) {
            if (busy) CircularProgressIndicator(Modifier.size(20.dp), color = Color(0xFF191919), strokeWidth = 2.dp)
            else {
                Icon(BrandMark.KAKAO.vector(), contentDescription = null, tint = Color.Unspecified, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(kakaoLabel, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            UiButton(stringResource(if (copied) R.string.link_copied_short else R.string.link_copy), {
                share("copy") { c ->
                    context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("mumchit", c.text))
                    copied = true
                }
            }, Modifier.weight(1f), variant = ButtonVariant.WEAK, enabled = !busy)
            if (korean) UiButton(stringResource(R.string.link_other), { share("other") { c -> sendText(context, c.text, null) } },
                Modifier.weight(1f), variant = ButtonVariant.WEAK, enabled = !busy)
        }
    }
}

private fun sendText(context: Context, text: String, pkg: String?) {
    val intent = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    val ok = pkg != null && runCatching { context.startActivity(Intent(intent).setPackage(pkg).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
    if (!ok) runCatching { context.startActivity(Intent.createChooser(intent, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

/** 카드 이미지를 그려 올려요. 메신저가 링크를 읽기 전에 올라가 있어야 미리보기에 나와요. 못 올려도 링크는 보내요. */
private suspend fun uploadCard(context: Context, invite: Invite, line1: String, line2: String): String? = withTimeoutOrNull(6_000) {
    runCatching {
        val jpeg = withContext(Dispatchers.Default) { SharePreview.jpeg(context, line1, line2) }
        SocialRepository.get(context).uploadInviteCard(invite.code, jpeg)
    }.getOrNull()
}

/** 링크를 받은 사람이 보는 웹 페이지와 미리보기도 보낸 사람의 언어로 나오게 해요. 한국어 링크는 짧게 그대로 둬요. */
private fun localized(context: Context, url: String): String =
    if (AppLanguage.isKorean(context)) url else url + (if ('?' in url) "&" else "?") + "l=" + AppLanguage.of(context)

private suspend fun myName(context: Context) =
    AccountRepository.get(context).nickname.first() ?: context.getString(R.string.push_someone)

/** 같이 하자는 초대. 받은 사람은 누가 보냈는지 바로 알 수 있어요. */
internal suspend fun friendShare(context: Context): ShareContent {
    val invite = SocialRepository.get(context).createInvite()
    val url = localized(context, invite.url)
    val card = KakaoCard(
        line1 = context.getString(R.string.invite_img_line1),
        line2 = context.getString(R.string.invite_img_line2),
        title = context.getString(R.string.invite_kakao_title, myName(context)),
        description = context.getString(R.string.invite_kakao_desc),
        button = context.getString(R.string.invite_kakao_button),
        url = url,
    )
    return ShareContent(card, context.getString(R.string.invite_share_text) + " " + url, uploadCard(context, invite, card.line1, card.line2))
}

/** 도전 초대. 앱, 기간, 기준, 내기가 카드에 들어가요. */
internal suspend fun challengeShare(context: Context, c: Challenge, me: Member?): ShareContent {
    val invite = SocialRepository.get(context).createInvite(c.id)
    val url = localized(context, invite.url)
    val label = me?.appLabel ?: me?.app.orEmpty()
    val rule = context.getString(R.string.link_card_rule, context.getString(criterionRes(c.criterion)))
    val card = KakaoCard(
        line1 = label,
        line2 = context.getString(R.string.share_img_line2),
        title = context.getString(R.string.share_kakao_title, myName(context), label, c.days),
        description = c.bet?.let { context.getString(R.string.share_kakao_desc_bet, rule, it) } ?: rule,
        button = context.getString(R.string.share_kakao_button),
        url = url,
    )
    return ShareContent(card, context.getString(R.string.link_share_text, label, c.days) + " " + url, uploadCard(context, invite, card.line1, card.line2))
}
