package app.xenet.client;

import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.os.Build;
import android.provider.Settings;
import android.view.View;
import android.view.animation.AccelerateDecelerateInterpolator;

/** Draw the contours once per layout. Only their position changes during motion. */
final class AmbientWaves extends View {
    private final int tint;
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path contours = new Path();
    private final ObjectAnimator drift;

    AmbientWaves(Context context, boolean dark) {
        super(context);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(getResources().getDisplayMetrics().density * .7f);
        tint = dark ? 0x22e6effc : 0x1e1e2c36;
        drift = ObjectAnimator.ofFloat(this, View.TRANSLATION_Y, -1, 1);
        drift.setInterpolator(new AccelerateDecelerateInterpolator());
        drift.setDuration(12500);
        drift.setRepeatMode(ValueAnimator.REVERSE);
        drift.setRepeatCount(ValueAnimator.INFINITE);
    }

    @Override protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        contours.rewind();
        for (int i = 0; i < 17; i++) {
            float t = i / 16f;
            contours.moveTo(0, h * (.095f + .185f*t));
            contours.cubicTo(.35f*w, h*(.29f+.03f*t), .65f*w, h*(.045f+.06f*t), w, h*(.185f+.085f*t));
            contours.moveTo(0, h * (.61f + .09f*t));
            contours.cubicTo(.40f*w, h*(.93f+.05f*t), .64f*w, h*(.52f+.12f*t), w, h*(.67f+.20f*t));
        }
        // Keep the middle quiet so small labels stay readable.
        stroke.setShader(new LinearGradient(0,0,w,0,
            new int[]{tint,tint & 0x00ffffff,tint},new float[]{0,.5f,1}, Shader.TileMode.CLAMP));
        drift.setFloatValues(-h*.045f, h*.045f);
    }

    @Override protected void onDraw(Canvas canvas) {
        canvas.drawPath(contours, stroke);
    }

    @Override protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        boolean enabled = Build.VERSION.SDK_INT >= 26 ? ValueAnimator.areAnimatorsEnabled()
            : Settings.Global.getFloat(getContext().getContentResolver(),"animator_duration_scale",1) > 0;
        if (visibility == VISIBLE && enabled) drift.start();
        else drift.cancel();
    }

    @Override protected void onDetachedFromWindow() {
        drift.cancel();
        super.onDetachedFromWindow();
    }
}
