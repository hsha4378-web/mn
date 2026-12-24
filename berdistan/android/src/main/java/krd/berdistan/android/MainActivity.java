package krd.berdistan.android;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.view.WindowManager;
import com.badlogic.gdx.backends.android.AndroidApplication;
import com.badlogic.gdx.backends.android.AndroidApplicationConfiguration;
import com.badlogic.gdx.graphics.Pixmap;
import krd.berdistan.Game;

/** Starts the game full screen; Android itself writes the Kurdish text. */
public class MainActivity extends AndroidApplication {
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (Build.VERSION.SDK_INT >= 28) { WindowManager.LayoutParams p = getWindow().getAttributes(); p.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES; getWindow().setAttributes(p); }
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        AndroidApplicationConfiguration c = new AndroidApplicationConfiguration();
        c.useGL30 = true; c.depth = 24; c.useImmersiveMode = true; c.useAccelerometer = false; c.useCompass = false; c.useGyroscope = false; c.maxSimultaneousSounds = 16;
        Typeface face = Typeface.createFromAsset(getAssets(), "font/font.ttf");
        initialize(new Game((s, px) -> draw(face, s, px)), c);
    }
    private static Pixmap draw(Typeface face, String s, int px) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); p.setTypeface(face); p.setTextSize(px); p.setColor(0xffffffff);
        int w = Math.max(1, (int) Math.ceil(p.measureText(s)) + 2), h = (int) (px * 1.6f);
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); new Canvas(b).drawText(s, 1, h * .5f + px * .33f, p);
        int[] row = new int[w * h]; b.getPixels(row, 0, w, 0, 0, w, h); b.recycle();
        Pixmap o = new Pixmap(w, h, Pixmap.Format.RGBA8888); java.nio.ByteBuffer q = o.getPixels(); for (int c : row) q.put((byte) 255).put((byte) 255).put((byte) 255).put((byte) (c >>> 24)); q.flip();
        return o;
    }
}
