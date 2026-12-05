package app.xenet.client;
import android.content.Context;import android.graphics.Color;import android.graphics.Typeface;import android.graphics.drawable.GradientDrawable;import android.os.Build;import android.os.Handler;import android.os.Looper;import android.view.*;import android.widget.*;
/** Sleek floating-style notice pill that animates cleanly and auto-dismisses after a short delay. */
public final class InlineNotice extends LinearLayout {
 private static final long AUTO_HIDE_MS=3600L;
 private final Handler handler=new Handler(Looper.getMainLooper());
 private final Runnable autoHide=this::dismissAnimated;
 private final TextView text;
 private String current="";
 private int dp(int n){return (int)(n*getResources().getDisplayMetrics().density+.5f);}
 public InlineNotice(Context context,int ink,int card,int border,Typeface font,boolean gutters){
  super(context);
  setOrientation(VERTICAL);
  setPadding(gutters?dp(16):0,dp(4),gutters?dp(16):0,dp(8));
  setVisibility(GONE);
  boolean lightSurface=(Color.red(card)+Color.green(card)+Color.blue(card))>384;
  int pillBg=lightSurface?0xFF1C2028:0xFF282E38;
  int pillFg=0xFFF5F6F8;
  int pillBorder=lightSurface?0xFF2D3340:0xFF3E4654;
  LinearLayout surface=new LinearLayout(context);
  surface.setGravity(Gravity.CENTER_VERTICAL);
  surface.setMinimumHeight(dp(46));
  surface.setPadding(dp(14),dp(10),dp(6),dp(10));
  GradientDrawable bg=new GradientDrawable();
  bg.setColor(pillBg);
  bg.setCornerRadius(dp(16));
  bg.setStroke(dp(1),pillBorder);
  surface.setBackground(bg);
  if(Build.VERSION.SDK_INT>=21)surface.setElevation(dp(6));
  surface.setOnClickListener(v->dismissAnimated());
  addView(surface,new LayoutParams(-1,-2));
  ImageView icon=new ImageView(context);
  icon.setImageResource(R.drawable.ic_info);
  icon.setColorFilter(pillFg);
  icon.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
  LayoutParams glyph=new LayoutParams(dp(18),dp(18));
  glyph.rightMargin=dp(10);
  surface.addView(icon,glyph);
  text=new TextView(context);
  text.setTypeface(font);
  text.setTextSize(13.5f);
  text.setTextColor(pillFg);
  text.setIncludeFontPadding(false);
  text.setLineSpacing(0,1.2f);
  text.setMaxLines(3);
  text.setAccessibilityLiveRegion(ACCESSIBILITY_LIVE_REGION_POLITE);
  surface.addView(text,new LayoutParams(0,-2,1));
  ImageButton close=new ImageButton(context);
  close.setImageResource(R.drawable.ic_close);
  close.setColorFilter(0xFFB8C0CC);
  close.setBackgroundResource(android.R.color.transparent);
  close.setPadding(dp(10),dp(10),dp(10),dp(10));
  close.setContentDescription("Dismiss message");
  surface.addView(close,new LayoutParams(dp(36),dp(36)));
  close.setOnClickListener(v->dismissAnimated());
 }
 public void showMessage(String message){
  if(message==null||message.isEmpty())return;
  handler.removeCallbacks(autoHide);
  animate().cancel();
  boolean sameVisible=message.equals(current)&&getVisibility()==VISIBLE&&getAlpha()>0.9f;
  current=message;
  text.setText(message);
  if(!sameVisible){
   setVisibility(VISIBLE);
   setAlpha(0f);
   setTranslationY(dp(10));
   animate().alpha(1f).translationY(0f).setDuration(180).start();
  }
  boolean ongoing=message.endsWith("…")||message.endsWith("...");
  if(!ongoing)handler.postDelayed(autoHide,AUTO_HIDE_MS);
 }
 private void dismissAnimated(){
  handler.removeCallbacks(autoHide);
  if(getVisibility()!=VISIBLE)return;
  animate().cancel();
  animate().alpha(0f).translationY(dp(8)).setDuration(180).withEndAction(this::clear).start();
 }
 public void clear(){
  handler.removeCallbacks(autoHide);
  animate().cancel();
  current="";
  text.setText("");
  setAlpha(1f);
  setTranslationY(0f);
  setVisibility(GONE);
 }
 @Override protected void onDetachedFromWindow(){
  handler.removeCallbacks(autoHide);
  animate().cancel();
  super.onDetachedFromWindow();
 }
}
