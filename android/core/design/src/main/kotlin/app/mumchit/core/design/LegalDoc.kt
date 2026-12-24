package app.mumchit.core.design

import android.annotation.SuppressLint
import android.content.Intent
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView

/**
 * 약관과 개인정보처리방침. 웹(web/)과 같은 파일을 앱에 넣어 두고 인터넷 없이 보여 줘요.
 * 빌드할 때 web/terms, web/privacy를 assets/legal로 복사해요(app/build.gradle.kts). 앱 크기는 20KB쯤 늘어요.
 */
enum class LegalDoc(val title: String, val asset: String) {
    Terms("이용약관", "legal/terms.html"),
    Privacy("개인정보처리방침", "legal/privacy.html"),
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun LegalDocScreen(doc: LegalDoc, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    Column(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.White)) {
        UiTopNav(onBack = onBack, title = doc.title)
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                WebView(ctx).apply {
                    settings.javaScriptEnabled = false
                    settings.allowFileAccess = false
                    settings.allowContentAccess = false
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                            val url = request.url
                            // 문서 안의 다른 문서는 앱 안에서, 메일과 바깥 주소는 다른 앱으로 열어요
                            if (url.scheme == "file") return false
                            runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, url).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                            return true
                        }
                    }
                    loadUrl("file:///android_asset/${doc.asset}")
                }
            },
        )
    }
}
