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
import vn.bolac.host.Screen16x9;
import vn.bolac.host.Touch;

/** Vẽ khung hình logic lên màn hình (phóng đều, nét) và chuyển thao tác chạm cho game. */
class GameView extends SurfaceView implements SurfaceHolder.Callback {
    private final AndroidHost host;
    private final Paint paint = new Paint();
    private final Rect source = new Rect();
    private final Rect target = new Rect();
    private Bitmap bitmap;
    private int[] enlarged;
    private volatile boolean ready;
    private volatile float scale = 1;
    private volatile int offsetX, offsetY;

    private boolean twoFingers;
    private float panX, panY;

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

    /** Gọi từ luồng vẽ của game. */
    synchronized void draw(int[] argb, int width, int height) {
        if (!ready) return;
        int n = Screen16x9.prescale(scale);
        if (bitmap == null || bitmap.getWidth() != width * n || bitmap.getHeight() != height * n) {
            bitmap = Bitmap.createBitmap(width * n, height * n, Bitmap.Config.ARGB_8888);
            enlarged = new int[width * n * height * n];
        }
        Screen16x9.enlarge(argb, width, height, n, enlarged);
        bitmap.setPixels(enlarged, 0, width * n, 0, 0, width * n, height * n);
        source.set(0, 0, width * n, height * n);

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

    private int logicalX(float x) {
        return Math.round((x - offsetX) / scale - 0.5f);
    }

    private int logicalY(float y) {
        return Math.round((y - offsetY) / scale - 0.5f);
    }

    /** Một ngón: chạm / kéo chọn vùng. Hai ngón: kéo bản đồ. */
    @Override
    public boolean onTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                twoFingers = false;
                Touch.down(logicalX(event.getX()), logicalY(event.getY()));
                break;
            case MotionEvent.ACTION_POINTER_DOWN:
                Touch.cancel();
                twoFingers = true;
                panX = centreX(event);
                panY = centreY(event);
                break;
            case MotionEvent.ACTION_MOVE:
                if (!twoFingers) {
                    Touch.move(logicalX(event.getX()), logicalY(event.getY()));
                } else if (event.getPointerCount() >= 2) {
                    int dx = (int) ((centreX(event) - panX) / scale);
                    int dy = (int) ((centreY(event) - panY) / scale);
                    if (dx != 0 || dy != 0) {
                        Touch.pan(dx, dy);
                        panX += dx * scale;
                        panY += dy * scale;
                    }
                }
                break;
            case MotionEvent.ACTION_UP:
                if (!twoFingers) Touch.up(logicalX(event.getX()), logicalY(event.getY()));
                break;
            case MotionEvent.ACTION_CANCEL:
                Touch.cancel();
                break;
            default:
                break;
        }
        return true;
    }

    private static float centreX(MotionEvent e) {
        return (e.getX(0) + e.getX(1)) / 2;
    }

    private static float centreY(MotionEvent e) {
        return (e.getY(0) + e.getY(1)) / 2;
    }
}
