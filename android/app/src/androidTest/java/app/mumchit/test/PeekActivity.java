package app.mumchit.test;

import android.app.Activity;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;

/** 투명한 창으로 잠시 떴다가 스스로 닫혀요. 아래 화면은 멈추지만(onPause) 사라지지는 않아요(onStop 없음). */
public class PeekActivity extends Activity {
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        new Handler(Looper.getMainLooper()).postDelayed(this::finish, 600);
    }
}
