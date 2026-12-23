package app.xenet.client;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.hardware.Camera;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.BinaryBitmap;
import com.google.zxing.DecodeHintType;
import com.google.zxing.LuminanceSource;
import com.google.zxing.MultiFormatReader;
import com.google.zxing.RGBLuminanceSource;
import com.google.zxing.PlanarYUVLuminanceSource;
import com.google.zxing.Result;
import com.google.zxing.common.GlobalHistogramBinarizer;
import com.google.zxing.common.HybridBinarizer;
import java.io.InputStream;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicBoolean;

/** Local-only QR scanner with modern viewfinder, torch toggle, and gallery image import. */
@SuppressWarnings("deprecation")
public final class ScanActivity extends Activity implements SurfaceHolder.Callback {
 private static final int REQ_CAMERA = 1;
 private static final int REQ_GALLERY = 2;

 private SurfaceView preview;
 private ScanOverlayView overlay;
 private TextView hintText;
 private ImageButton flashBtn;
 private Camera camera;
 private boolean ready, resumed, torchOn, completed;
 private final ExecutorService decoder = Executors.newSingleThreadExecutor();
 private final AtomicBoolean decoding = new AtomicBoolean();
 private final Handler main = new Handler(Looper.getMainLooper());

 private int dp(int value) {
  return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
 }

 private GradientDrawable pill(int fill, int stroke, int radiusDp) {
  GradientDrawable g = new GradientDrawable();
  g.setColor(fill);
  g.setCornerRadius(dp(radiusDp));
  if (stroke != 0) g.setStroke(dp(1), stroke);
  return g;
 }

 @Override
 protected void onCreate(Bundle b) {
  super.onCreate(b);
  if (Build.VERSION.SDK_INT >= 30) {
   getWindow().setDecorFitsSystemWindows(false);
  } else {
   getWindow().getDecorView().setSystemUiVisibility(
    View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
   );
  }
  getWindow().setStatusBarColor(Color.TRANSPARENT);
  getWindow().setNavigationBarColor(0xcc0b0e12);

  Typeface fontBold = Typeface.createFromAsset(getAssets(), "fonts/Manrope-650.ttf");
  Typeface fontReg = Typeface.createFromAsset(getAssets(), "fonts/Manrope-400.ttf");

  FrameLayout root = new FrameLayout(this);
  root.setBackgroundColor(0xff0b0e12);
  root.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);

  // Full-screen camera preview
  preview = new SurfaceView(this);
  root.addView(preview, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));
  preview.getHolder().addCallback(this);

  // Viewfinder overlay with cutout, emerald corner brackets & animated laser
  overlay = new ScanOverlayView();
  root.addView(overlay, new FrameLayout.LayoutParams(-1, -1));

  // Overlay UI chrome container (respects system bar insets)
  FrameLayout chrome = new FrameLayout(this);
  chrome.setOnApplyWindowInsetsListener((v, insets) -> {
   v.setPadding(
    insets.getSystemWindowInsetLeft(),
    insets.getSystemWindowInsetTop(),
    insets.getSystemWindowInsetRight(),
    insets.getSystemWindowInsetBottom()
   );
   return insets;
  });
  root.addView(chrome, new FrameLayout.LayoutParams(-1, -1));

  // Top floating bar: Close | Title | Flashlight
  LinearLayout topBar = new LinearLayout(this);
  topBar.setOrientation(LinearLayout.HORIZONTAL);
  topBar.setGravity(Gravity.CENTER_VERTICAL);
  topBar.setPadding(dp(18), dp(14), dp(18), dp(10));

  ImageButton closeBtn = new ImageButton(this);
  closeBtn.setImageResource(R.drawable.ic_close);
  closeBtn.setColorFilter(Color.WHITE);
  closeBtn.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
  closeBtn.setPadding(dp(11), dp(11), dp(11), dp(11));
  closeBtn.setBackground(pill(0x8814181f, 0x33ffffff, 22));
  closeBtn.setContentDescription("Close scanner");
  closeBtn.setOnClickListener(v -> finish());
  topBar.addView(closeBtn, new LinearLayout.LayoutParams(dp(44), dp(44)));

  TextView title = new TextView(this);
  title.setText(R.string.scanner_title);
  title.setTextColor(Color.WHITE);
  title.setTextSize(18);
  title.setTypeface(fontBold);
  title.setGravity(Gravity.CENTER);
  topBar.addView(title, new LinearLayout.LayoutParams(0, -2, 1));

  flashBtn = new ImageButton(this);
  flashBtn.setImageResource(R.drawable.ic_bolt);
  flashBtn.setColorFilter(Color.WHITE);
  flashBtn.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
  flashBtn.setPadding(dp(11), dp(11), dp(11), dp(11));
  flashBtn.setBackground(pill(0x8814181f, 0x33ffffff, 22));
  flashBtn.setContentDescription("Toggle flashlight");
  flashBtn.setOnClickListener(v -> toggleTorch());
  topBar.addView(flashBtn, new LinearLayout.LayoutParams(dp(44), dp(44)));

  chrome.addView(topBar, new FrameLayout.LayoutParams(-1, -2, Gravity.TOP));

  // Bottom floating dock: status hint + Choose from Gallery pill
  LinearLayout bottomDock = new LinearLayout(this);
  bottomDock.setOrientation(LinearLayout.VERTICAL);
  bottomDock.setGravity(Gravity.CENTER_HORIZONTAL);
  bottomDock.setPadding(dp(24), dp(12), dp(24), dp(28));

  hintText = new TextView(this);
  hintText.setText("Point camera at a config or subscription QR code");
  hintText.setTextColor(0xddffffff);
  hintText.setTextSize(13.5f);
  hintText.setTypeface(fontReg);
  hintText.setGravity(Gravity.CENTER);
  hintText.setPadding(dp(16), dp(9), dp(16), dp(9));
  hintText.setBackground(pill(0x9912161c, 0x28ffffff, 99));
  LinearLayout.LayoutParams hintLp = new LinearLayout.LayoutParams(-2, -2);
  hintLp.bottomMargin = dp(18);
  bottomDock.addView(hintText, hintLp);

  LinearLayout galleryBtn = new LinearLayout(this);
  galleryBtn.setOrientation(LinearLayout.HORIZONTAL);
  galleryBtn.setGravity(Gravity.CENTER);
  galleryBtn.setPadding(dp(22), dp(14), dp(24), dp(14));
  galleryBtn.setBackground(pill(Color.WHITE, 0, 99));
  galleryBtn.setClickable(true);
  galleryBtn.setFocusable(true);
  galleryBtn.setContentDescription("Choose QR code image from gallery");
  galleryBtn.setOnClickListener(v -> pickFromGallery());

  ImageView galIcon = new ImageView(this);
  galIcon.setImageResource(R.drawable.ic_gallery);
  galIcon.setColorFilter(0xff101215);
  galIcon.setScaleType(ImageView.ScaleType.FIT_CENTER);
  LinearLayout.LayoutParams giLp = new LinearLayout.LayoutParams(dp(20), dp(20));
  giLp.rightMargin = dp(10);
  galleryBtn.addView(galIcon, giLp);

  TextView galLabel = new TextView(this);
  galLabel.setText("Choose from Gallery");
  galLabel.setTextColor(0xff101215);
  galLabel.setTextSize(15.5f);
  galLabel.setTypeface(fontBold);
  galleryBtn.addView(galLabel, new LinearLayout.LayoutParams(-2, -2));

  bottomDock.addView(galleryBtn, new LinearLayout.LayoutParams(-2, -2));
  chrome.addView(bottomDock, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));

  setContentView(root);
  chrome.requestApplyInsets();

  if (Build.VERSION.SDK_INT >= 23 && checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
   requestPermissions(new String[]{Manifest.permission.CAMERA}, REQ_CAMERA);
  }
 }

 private void pickFromGallery() {
  try {
   Intent pick = new Intent(Intent.ACTION_GET_CONTENT);
   pick.setType("image/*");
   pick.addCategory(Intent.CATEGORY_OPENABLE);
   startActivityForResult(Intent.createChooser(pick, "Select QR code image"), REQ_GALLERY);
  } catch (Exception e) {
   setHint("Could not open gallery on this device.");
  }
 }

 private void setHint(String msg) {
  if (hintText != null) hintText.setText(msg);
 }

 private void toggleTorch() {
  if (camera == null) return;
  try {
   Camera.Parameters p = camera.getParameters();
   List<String> modes = p.getSupportedFlashModes();
   if (modes == null || !modes.contains(Camera.Parameters.FLASH_MODE_TORCH)) {
    setHint("Flashlight not available on this camera.");
    return;
   }
   torchOn = !torchOn;
   p.setFlashMode(torchOn ? Camera.Parameters.FLASH_MODE_TORCH : Camera.Parameters.FLASH_MODE_OFF);
   camera.setParameters(p);
   flashBtn.setBackground(pill(torchOn ? 0xff73efb0 : 0x8814181f, torchOn ? 0xff73efb0 : 0x33ffffff, 22));
   flashBtn.setColorFilter(torchOn ? 0xff101215 : Color.WHITE);
  } catch (Exception ignored) {
   torchOn = false;
  }
 }

 @Override
 protected void onActivityResult(int requestCode, int resultCode, Intent data) {
  super.onActivityResult(requestCode, resultCode, data);
  if (requestCode == REQ_GALLERY && resultCode == RESULT_OK && data != null && data.getData() != null) {
   final Uri uri = data.getData();
   setHint("Scanning image from gallery…");
   decoder.execute(() -> {
    String decoded = decodeQrFromUri(uri);
    main.post(() -> {
     if (isFinishing()) return;
     if (decoded != null && !decoded.trim().isEmpty()) {
      deliverResult(decoded);
     } else {
      setHint("No QR code found in this image. Try another photo.");
     }
    });
   });
  }
 }

 private String decodeQrFromUri(Uri uri) {
  try {
   BitmapFactory.Options bounds = new BitmapFactory.Options();
   bounds.inJustDecodeBounds = true;
   try (InputStream in = getContentResolver().openInputStream(uri)) {
    if (in == null) return null;
    BitmapFactory.decodeStream(in, null, bounds);
   }
   if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null;
   int sample = 1;
   int maxDim = Math.max(bounds.outWidth, bounds.outHeight);
   while (maxDim / sample > 1400) sample *= 2;

   BitmapFactory.Options opts = new BitmapFactory.Options();
   opts.inSampleSize = sample;
   opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
   Bitmap bmp;
   try (InputStream in = getContentResolver().openInputStream(uri)) {
    if (in == null) return null;
    bmp = BitmapFactory.decodeStream(in, null, opts);
   }
   if (bmp == null) return null;
   try {
    int w = bmp.getWidth(), h = bmp.getHeight();
    int[] pixels = new int[w * h];
    bmp.getPixels(pixels, 0, w, 0, 0, w, h);
    LuminanceSource src = new RGBLuminanceSource(w, h, pixels);
    Map<DecodeHintType, Object> hints = new EnumMap<>(DecodeHintType.class);
    hints.put(DecodeHintType.POSSIBLE_FORMATS, Collections.singletonList(BarcodeFormat.QR_CODE));
    hints.put(DecodeHintType.TRY_HARDER, Boolean.TRUE);
    MultiFormatReader reader = new MultiFormatReader();
    try {
     Result r = reader.decode(new BinaryBitmap(new HybridBinarizer(src)), hints);
     if (r != null && r.getText() != null) return r.getText();
    } catch (Exception ignored) {}
    try {
     reader.reset();
     Result r = reader.decode(new BinaryBitmap(new GlobalHistogramBinarizer(src)), hints);
     if (r != null && r.getText() != null) return r.getText();
    } catch (Exception ignored) {}
   } finally {
    bmp.recycle();
   }
  } catch (Exception ignored) {}
  return null;
 }

 private void deliverResult(String text) {
  if (completed || isFinishing()) return;
  completed = true;
  if (preview != null) preview.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
  setResult(RESULT_OK, new Intent().putExtra("text", text));
  finish();
 }

 @Override
 public void surfaceCreated(SurfaceHolder h) {
  ready = true;
  open();
 }

 @Override
 public void surfaceChanged(SurfaceHolder h, int f, int w, int z) {}

 @Override
 public void surfaceDestroyed(SurfaceHolder h) {
  ready = false;
  close();
 }

 @Override
 protected void onResume() {
  super.onResume();
  resumed = true;
  if (overlay != null) overlay.startAnim();
  open();
 }

 @Override
 protected void onPause() {
  resumed = false;
  if (overlay != null) overlay.stopAnim();
  close();
  super.onPause();
 }

 @Override
 protected void onDestroy() {
  decoder.shutdownNow();
  super.onDestroy();
 }

 @Override
 public void onRequestPermissionsResult(int r, String[] p, int[] g) {
  super.onRequestPermissionsResult(r, p, g);
  if (r == REQ_CAMERA) {
   if (g.length > 0 && g[0] == PackageManager.PERMISSION_GRANTED) {
    open();
   } else {
    setHint("Camera denied — tap Choose from Gallery below.");
   }
  }
 }

 private void open() {
  if (!ready || !resumed || camera != null || completed) return;
  if (Build.VERSION.SDK_INT >= 23 && checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) return;
  try {
   camera = Camera.open();
   Camera.Parameters p = camera.getParameters();
   List<Camera.Size> sizes = p.getSupportedPreviewSizes();
   Camera.Size best = sizes.get(0);
   int targetArea = 1280 * 720;
   for (Camera.Size s : sizes) {
    if (Math.abs(s.width * s.height - targetArea) < Math.abs(best.width * best.height - targetArea)) {
     best = s;
    }
   }
   p.setPreviewSize(best.width, best.height);
   if (p.getSupportedFocusModes().contains(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE)) {
    p.setFocusMode(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE);
   }
   camera.setParameters(p);
   Camera.CameraInfo info = new Camera.CameraInfo();
   Camera.getCameraInfo(0, info);
   int rotation = getWindowManager().getDefaultDisplay().getRotation() * 90;
   int displayOrientation = (info.orientation - rotation + 360) % 360;
   camera.setDisplayOrientation(displayOrientation);
   fitPreviewAspect(best.width, best.height, displayOrientation == 90 || displayOrientation == 270);
   camera.setPreviewDisplay(preview.getHolder());
   camera.setPreviewCallback((bytes, c) -> {
    if (completed || !decoding.compareAndSet(false, true)) return;
    Camera.Size s = c.getParameters().getPreviewSize();
    byte[] frame = bytes.clone();
    try {
     decoder.execute(() -> {
      try {
       PlanarYUVLuminanceSource source = new PlanarYUVLuminanceSource(
        frame, s.width, s.height, 0, 0, s.width, s.height, false
       );
       Map<DecodeHintType, Object> hints = new EnumMap<>(DecodeHintType.class);
       hints.put(DecodeHintType.POSSIBLE_FORMATS, Collections.singletonList(BarcodeFormat.QR_CODE));
       Result result = new MultiFormatReader().decode(new BinaryBitmap(new HybridBinarizer(source)), hints);
       if (result != null && result.getText() != null) {
        main.post(() -> deliverResult(result.getText()));
       }
      } catch (Exception ignored) {
      } finally {
       decoding.set(false);
      }
     });
    } catch (RejectedExecutionException ignored) {
     decoding.set(false);
    }
   });
   camera.startPreview();
  } catch (Exception e) {
   close();
   setHint("Camera unavailable — tap Choose from Gallery below.");
  }
 }

 private void fitPreviewAspect(int camW, int camH, boolean rotated) {
  int viewW = getResources().getDisplayMetrics().widthPixels;
  int viewH = getResources().getDisplayMetrics().heightPixels;
  float srcW = rotated ? camH : camW;
  float srcH = rotated ? camW : camH;
  if (srcW <= 0 || srcH <= 0 || viewW <= 0 || viewH <= 0) return;
  float scale = Math.max(viewW / srcW, viewH / srcH);
  int targetW = Math.round(srcW * scale);
  int targetH = Math.round(srcH * scale);
  FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(targetW, targetH, Gravity.CENTER);
  preview.setLayoutParams(lp);
 }

 private void close() {
  torchOn = false;
  if (flashBtn != null) {
   flashBtn.setBackground(pill(0x8814181f, 0x33ffffff, 22));
   flashBtn.setColorFilter(Color.WHITE);
  }
  if (camera != null) {
   try {
    camera.setPreviewCallback(null);
    camera.stopPreview();
    camera.release();
   } catch (Exception ignored) {}
   camera = null;
  }
 }

 /** Sleek dark scrim with rounded cutout, emerald corner brackets, and animated scan beam. */
 private final class ScanOverlayView extends View {
  private final Paint scrimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final Paint clearPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final Paint cornerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final Paint beamPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final RectF box = new RectF();
  private final Path cornerPath = new Path();
  private boolean animating;
  private long startMs = SystemClock.uptimeMillis();
  private final Runnable tick = new Runnable() {
   @Override
   public void run() {
    if (!animating) return;
    invalidate();
    postDelayed(this, 24);
   }
  };

  ScanOverlayView() {
   super(ScanActivity.this);
   setLayerType(LAYER_TYPE_SOFTWARE, null);
   scrimPaint.setColor(0xa80b0e12);
   clearPaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR));
   borderPaint.setStyle(Paint.Style.STROKE);
   borderPaint.setStrokeWidth(dp(1));
   borderPaint.setColor(0x44ffffff);
   cornerPaint.setStyle(Paint.Style.STROKE);
   cornerPaint.setStrokeWidth(dp(4));
   cornerPaint.setStrokeCap(Paint.Cap.ROUND);
   cornerPaint.setStrokeJoin(Paint.Join.ROUND);
   cornerPaint.setColor(0xff73efb0);
  }

  void startAnim() {
   if (animating) return;
   animating = true;
   startMs = SystemClock.uptimeMillis();
   removeCallbacks(tick);
   post(tick);
  }

  void stopAnim() {
   animating = false;
   removeCallbacks(tick);
  }

  @Override
  protected void onSizeChanged(int w,int h,int oldW,int oldH) {
   super.onSizeChanged(w,h,oldW,oldH);
   float side = Math.min(dp(256), Math.min(w,h)*0.72f);
   float half = Math.max(1f,side/2f-dp(12));
   beamPaint.setShader(new LinearGradient(
    w/2f-half,0,w/2f+half,0,
    new int[]{0x0073efb0,0xee73efb0,0x0073efb0},null,Shader.TileMode.CLAMP
   ));
   beamPaint.setStrokeWidth(dp(2));
  }

  @Override
  protected void onDraw(Canvas c) {
   int w = getWidth(), h = getHeight();
   float side = Math.min(dp(256), Math.min(w, h) * 0.72f);
   float left = (w - side) / 2f;
   float top = (h - side) / 2f - dp(24);
   float radius = dp(24);
   box.set(left, top, left + side, top + side);

   // Dark scrim + transparent rounded square hole
   c.drawRect(0, 0, w, h, scrimPaint);
   c.drawRoundRect(box, radius, radius, clearPaint);
   c.drawRoundRect(box, radius, radius, borderPaint);

   // Animated emerald scan line inside frame
   float cycle = ((SystemClock.uptimeMillis() - startMs) % 2400L) / 2400f;
   float tri = cycle < 0.5f ? (cycle * 2f) : (2f - cycle * 2f);
   float y = box.top + dp(16) + tri * (side - dp(32));
   c.drawLine(box.left + dp(14), y, box.right - dp(14), y, beamPaint);

   // Crisp rounded corner brackets
   float arm = dp(28);
   float r = radius;
   cornerPath.reset();
   // Top-left
   cornerPath.moveTo(box.left, box.top + arm);
   cornerPath.lineTo(box.left, box.top + r);
   cornerPath.quadTo(box.left, box.top, box.left + r, box.top);
   cornerPath.lineTo(box.left + arm, box.top);
   // Top-right
   cornerPath.moveTo(box.right - arm, box.top);
   cornerPath.lineTo(box.right - r, box.top);
   cornerPath.quadTo(box.right, box.top, box.right, box.top + r);
   cornerPath.lineTo(box.right, box.top + arm);
   // Bottom-right
   cornerPath.moveTo(box.right, box.bottom - arm);
   cornerPath.lineTo(box.right, box.bottom - r);
   cornerPath.quadTo(box.right, box.bottom, box.right - r, box.bottom);
   cornerPath.lineTo(box.right - arm, box.bottom);
   // Bottom-left
   cornerPath.moveTo(box.left + arm, box.bottom);
   cornerPath.lineTo(box.left + r, box.bottom);
   cornerPath.quadTo(box.left, box.bottom, box.left, box.bottom - r);
   cornerPath.lineTo(box.left, box.bottom - arm);
   c.drawPath(cornerPath, cornerPaint);
  }
 }
}
