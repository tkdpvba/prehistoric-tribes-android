package vn.bolac.thoitiensu;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Paint;
import android.graphics.Rect;
import android.os.Build;
import android.view.MotionEvent;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import vn.bolac.host.Gestures;
import vn.bolac.host.Screen16x9;

/** Vẽ khung hình logic lên màn hình (phóng đều, nét) và chuyển thao tác chạm cho game. */
class GameView extends SurfaceView implements SurfaceHolder.Callback {
    private final AndroidHost host;
    private final Paint paint = new Paint();
    private final Rect source = new Rect();
    private final Rect target = new Rect();
    private Bitmap bitmap;
    private volatile boolean ready;
    private volatile float scale = 1;
    private volatile int offsetX, offsetY;

    private final Gestures gestures = new Gestures();

    GameView(Context context, AndroidHost host) {
        super(context);
        this.host = host;
        getHolder().addCallback(this);
        setFocusable(true);
        paint.setFilterBitmap(true);
        paint.setDither(false);
        paint.setColorFilter(new ColorMatrixColorFilter(new ColorMatrix(Screen16x9.colorMatrix())));
    }

    @Override public void surfaceCreated(SurfaceHolder holder) {
        ready = true;
    }

    @Override public void surfaceChanged(SurfaceHolder holder, int format, int width, int height) {
        scale = Screen16x9.scale(width, height);
        int w = Math.round(Screen16x9.WIDTH * scale), h = Math.round(Screen16x9.HEIGHT * scale);
        offsetX = (width - w) / 2;
        offsetY = (height - h) / 2;
        synchronized (this) {
            target.set(offsetX, offsetY, offsetX + w, offsetY + h);
        }
        host.redraw();
    }

    @Override public synchronized void surfaceDestroyed(SurfaceHolder holder) {
        ready = false;
    }

    /** Gọi từ luồng vẽ của game. Khung hình đã nét gấp Screen16x9.RENDER lần nên chỉ co mịn. */
    synchronized void draw(int[] argb, int width, int height) {
        if (!ready) return;
        if (bitmap == null || bitmap.getWidth() != width || bitmap.getHeight() != height) {
            bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        }
        bitmap.setPixels(argb, 0, width, 0, 0, width, height);
        source.set(0, 0, width, height);

        SurfaceHolder holder = getHolder();
        Canvas canvas = Build.VERSION.SDK_INT >= 26
                ? holder.getSurface().isValid() ? holder.lockHardwareCanvas() : null
                : holder.lockCanvas();
        if (canvas == null) return;
        try {
            canvas.drawColor(Color.BLACK);
            canvas.drawBitmap(bitmap, source, target, paint);
        } finally {
            holder.unlockCanvasAndPost(canvas);
        }
    }

    private float logicalX(float x) {
        return (x - offsetX) / scale - 0.5f;
    }

    private float logicalY(float y) {
        return (y - offsetY) / scale - 0.5f;
    }

    /** Một ngón: chạm, kéo bản đồ, giữ rồi kéo để quét chọn. Hai ngón: cũng kéo bản đồ. */
    @Override
    public boolean onTouchEvent(MotionEvent event) {
        int n = event.getPointerCount();
        float[] xs = new float[n], ys = new float[n];
        for (int i = 0; i < n; i++) {
            xs[i] = logicalX(event.getX(i));
            ys[i] = logicalY(event.getY(i));
        }
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                gestures.down(xs[0], ys[0]);
                break;
            case MotionEvent.ACTION_POINTER_DOWN:
                gestures.pointerDown(xs, ys);
                break;
            case MotionEvent.ACTION_POINTER_UP:
                gestures.pointerUp(xs, ys, event.getActionIndex());
                break;
            case MotionEvent.ACTION_MOVE:
                gestures.move(xs, ys);
                break;
            case MotionEvent.ACTION_UP:
                gestures.up(xs[0], ys[0]);
                break;
            case MotionEvent.ACTION_CANCEL:
                gestures.cancel();
                break;
            default:
                break;
        }
        return true;
    }
}
