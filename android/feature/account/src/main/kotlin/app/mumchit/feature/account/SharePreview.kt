package app.mumchit.feature.account

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.TextUtils
import android.text.TextPaint
import androidx.core.content.res.ResourcesCompat
import app.mumchit.core.data.AppLanguage
import com.kakao.sdk.share.ShareClient
import com.kakao.sdk.template.model.Button
import com.kakao.sdk.template.model.Content
import com.kakao.sdk.template.model.FeedTemplate
import com.kakao.sdk.template.model.Link
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume
import app.mumchit.core.account.AccountConfig
import app.mumchit.core.design.R as D

/**
 * 공유 미리보기 카드. 카카오톡 채팅방에 보이는 이미지를 기기에서 그려요(1200x630).
 * 어두운 바탕, 위에 작게 서비스 이름, 큰 두 줄 문구, 오른쪽 아래에 걸친 쉼이.
 */
internal object SharePreview {
    private const val W = 1200
    private const val H = 630

    /** 카드를 JPEG로 만들어요(80KB 안팎). 서버에 올려 모든 메신저가 같은 이미지를 보여 줘요. */
    fun jpeg(context: Context, line1: String, line2: String): ByteArray {
        val bmp = draw(context, line1, line2)
        val out = java.io.ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.JPEG, 88, out)
        bmp.recycle()
        return out.toByteArray()
    }

    fun render(context: Context, line1: String, line2: String, key: String): File {
        val bmp = draw(context, line1, line2)
        val dir = File(context.cacheDir, "share").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val file = File(dir, "preview_${key.hashCode().toUInt()}.jpg")
        file.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 88, it) }
        bmp.recycle()
        return file
    }

    /** 틀(바탕, 쉼이, 서비스 이름)은 고정이고 문구만 바꿔 그려요. 기기에서 수십 ms면 끝나요. */
    private fun draw(context: Context, line1: String, line2: String): Bitmap {
        val bmp = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(0xFF17191D.toInt())

        // 쉼이: 오른쪽 아래로 잘려 나가게 크게
        BitmapFactory.decodeResource(context.resources, D.drawable.shimi_cheer)?.let { m ->
            val size = 600f
            val left = W + 30f - size
            val top = H + 120f - size
            c.drawBitmap(m, null, RectF(left, top, left + size, top + size), Paint(Paint.FILTER_BITMAP_FLAG))
        }

        // Pretendard에는 한자가 없어서 일본어는 휴대폰 글꼴로 그려요.
        val japanese = AppLanguage.of(context) == AppLanguage.JAPANESE
        val semibold = if (japanese) Typeface.DEFAULT_BOLD else ResourcesCompat.getFont(context, D.font.pretendard_semibold)
        val bold = if (japanese) Typeface.DEFAULT_BOLD else ResourcesCompat.getFont(context, D.font.pretendard_bold)
        val label = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = semibold; textSize = 26f; color = 0xFF8A9099.toInt() }
        c.drawText(context.getString(R.string.app_name_for_naver), 84f, 72f + 26f, label)

        // 문구는 쉼이와 겹치지 않는 폭 안에서 두 줄. 길면 글자를 줄이고, 그래도 길면 말줄임.
        val maxWidth = 640f
        val head = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = bold; color = 0xFFFFFFFF.toInt(); letterSpacing = -0.03f }
        var size = 66f
        while (size > 44f) {
            head.textSize = size
            if (head.measureText(line1) <= maxWidth && head.measureText(line2) <= maxWidth) break
            size -= 2f
        }
        head.textSize = size
        val l1 = TextUtils.ellipsize(line1, head, maxWidth, TextUtils.TruncateAt.END).toString()
        val l2 = TextUtils.ellipsize(line2, head, maxWidth, TextUtils.TruncateAt.END).toString()
        val lineGap = size * 1.24f
        val top = 214f
        c.drawText(l1, 84f, top + size, head)
        c.drawText(l2, 84f, top + size + lineGap, head)
        return bmp
    }
}

/** 카카오톡으로 보낼 카드 내용 */
internal data class KakaoCard(
    val line1: String,
    val line2: String,
    val title: String,
    val description: String,
    val button: String,
    val url: String,
)

/**
 * 카카오톡 공유(공식 SDK). 미리보기 이미지를 그려 카카오 서버에 올리고, 피드 카드로 보내요.
 * 카카오톡이 없거나 어느 단계든 실패하면 false를 돌려줘요. 그때는 부른 쪽이 보통 공유로 넘겨요.
 */
internal suspend fun shareToKakao(context: Context, card: KakaoCard, uploadedImage: String? = null): Boolean = runCatching {
    LoginSdks.ensureKakao(context)
    val client = ShareClient.instance
    if (!client.isKakaoTalkSharingAvailable(context)) return false
    // 서버에 올린 카드가 있으면 그대로 쓰고, 없을 때만 카카오 서버에 올려요
    val imageUrl = uploadedImage ?: run {
        val file = withContext(Dispatchers.Default) { SharePreview.render(context, card.line1, card.line2, card.url) }
        suspendCancellableCoroutine<String?> { cont ->
            client.uploadImage(file) { result, _ -> cont.resume(result?.infos?.original?.url) }
        }
    }
    val link = Link(webUrl = card.url, mobileWebUrl = card.url)
    val template = FeedTemplate(
        content = Content(
            title = card.title,
            description = card.description,
            imageUrl = imageUrl ?: AccountConfig.SHARE_FALLBACK_IMAGE,
            imageWidth = 1200,
            imageHeight = 630,
            link = link,
        ),
        buttons = listOf(Button(card.button, link)),
    )
    val intent = suspendCancellableCoroutine<Intent?> { cont ->
        client.shareDefault(context, template) { result, _ -> cont.resume(result?.intent) }
    } ?: return false
    context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    true
}.getOrDefault(false)
