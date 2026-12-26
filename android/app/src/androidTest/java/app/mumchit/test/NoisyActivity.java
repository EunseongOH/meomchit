package app.mumchit.test;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityManager;

/**
 * 가려져 있어도 화면이 바뀌었다는 신호를 계속 보내는 앱. Instagram처럼 화면 조각을 자주 바꾸는 앱을 흉내 내요.
 * 테스트 APK만의 프로세스에서 돌아서 Kotlin 라이브러리가 없어요. 그래서 Java로 써요.
 */
public class NoisyActivity extends Activity {
    /** 진짜 앱은 홈으로 나간 뒤까지 끝없이 신호를 보내지 않아요. 이 방송을 받으면 가려진 뒤에는 조용해져요. */
    static final String QUIET = "app.mumchit.test.QUIET";
    private boolean quiet;
    private boolean resumed;
    private final BroadcastReceiver quieter = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) { quiet = true; }
    };
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable noise = new Runnable() {
        @Override public void run() {
            if (quiet && !resumed) return;
            signal();
            handler.postDelayed(this, 400);
        }
    };

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(new View(this));
        registerReceiver(quieter, new IntentFilter(QUIET), Context.RECEIVER_EXPORTED);
        handler.post(noise);
    }

    /** 멈칫 화면이 사라지면 꺼진 화면에서도 잠시 앞으로 나와요. 그때마다 신호를 보내요. */
    @Override protected void onResume() {
        super.onResume();
        resumed = true;
        signal();
    }

    /** 멈추는 순간에도 화면 조각을 정리하며 신호를 보내요. */
    @Override protected void onPause() {
        resumed = false;
        signal();
        super.onPause();
    }

    private void signal() {
        AccessibilityManager manager = getSystemService(AccessibilityManager.class);
        if (!manager.isEnabled()) return;
        AccessibilityEvent event = AccessibilityEvent.obtain(AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED);
        event.setPackageName(getPackageName());
        event.setClassName(getClass().getName());
        manager.sendAccessibilityEvent(event);
    }

    @Override protected void onDestroy() {
        handler.removeCallbacks(noise);
        unregisterReceiver(quieter);
        super.onDestroy();
    }
}
