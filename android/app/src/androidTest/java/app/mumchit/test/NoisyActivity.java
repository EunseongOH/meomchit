package app.mumchit.test;

import android.app.Activity;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.accessibility.AccessibilityEvent;

/**
 * 가려져 있어도 화면이 바뀌었다는 신호를 계속 보내는 앱. Instagram처럼 화면 조각을 자주 바꾸는 앱을 흉내 내요.
 * 테스트 APK만의 프로세스에서 돌아서 Kotlin 라이브러리가 없어요. 그래서 Java로 써요.
 */
public class NoisyActivity extends Activity {
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable noise = new Runnable() {
        @Override public void run() {
            getWindow().getDecorView().sendAccessibilityEvent(AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED);
            handler.postDelayed(this, 400);
        }
    };

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(new View(this));
        handler.post(noise);
    }

    @Override protected void onDestroy() {
        handler.removeCallbacks(noise);
        super.onDestroy();
    }
}
