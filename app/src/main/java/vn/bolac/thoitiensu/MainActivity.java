package vn.bolac.thoitiensu;

import android.app.Activity;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import vn.bolac.host.Runtime2d;
import vn.bolac.host.Screen16x9;
import vn.bolac.host.Touch;

/** Màn hình duy nhất của app: toàn màn hình, nằm ngang, chứa game J2ME chạy trên lớp tương thích. */
public class MainActivity extends Activity {
    /** Game giữ trạng thái trong biến tĩnh nên chỉ khởi động một lần cho mỗi tiến trình. */
    private static AndroidHost host;

    private GameView view;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        boolean first = host == null;
        if (first) host = new AndroidHost(getApplicationContext());
        view = new GameView(this, host);
        setContentView(view);
        host.attach(this, view);
        if (first) {
            try {
                Runtime2d.start(host, "tribes", Screen16x9.WIDTH, Screen16x9.HEIGHT);
            } catch (Exception e) {
                throw new IllegalStateException("Không khởi động được game", e);
            }
        }
    }

    /**
     * Chỉ dùng cho bài thử trên máy ảo, chỉ có ở bản debug: "am start ... --es test win" thắng màn
     * đang chơi (bật bộ đếm kết thúc thắng của game), "--es test talk" làm hiện một lời thoại.
     */
    @Override
    protected void onNewIntent(android.content.Intent intent) {
        super.onNewIntent(intent);
        boolean debug = (getApplicationInfo().flags & android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0;
        String test = intent == null ? null : intent.getStringExtra("test");
        if (debug && test != null) Touch.debugCommand(test);
    }

    @Override
    protected void onResume() {
        super.onResume();
        hideSystemBars();
        host.attach(this, view);
        host.resumeAudio();
        Runtime2d.resume();
    }

    @Override
    protected void onPause() {
        Touch.cancel();
        Runtime2d.pause();
        host.pauseAudio();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        host.detach(this);
        super.onDestroy();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) hideSystemBars();
    }

    @SuppressWarnings("deprecation")
    private void hideSystemBars() {
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        Touch.back();
    }

    /** Bàn phím / tay cầm rời (nếu có) dùng được như phím điện thoại cũ. */
    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        int code;
        switch (event.getKeyCode()) {
            case KeyEvent.KEYCODE_DPAD_UP: code = -1; break;
            case KeyEvent.KEYCODE_DPAD_DOWN: code = -2; break;
            case KeyEvent.KEYCODE_DPAD_LEFT: code = -3; break;
            case KeyEvent.KEYCODE_DPAD_RIGHT: code = -4; break;
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_BUTTON_A: code = -5; break;
            default: return super.dispatchKeyEvent(event);
        }
        if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
            Runtime2d.key(code, true);
        } else if (event.getAction() == KeyEvent.ACTION_UP) {
            Runtime2d.key(code, false);
        }
        return true;
    }
}
