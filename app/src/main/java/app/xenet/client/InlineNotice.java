package app.xenet.client;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.animation.AccelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.Locale;

/**
 * Modern floating top pill notification (Dynamic Island-style).
 * Overlays cleanly without shifting the layout, color-codes status icons,
 * animates with a subtle spring, and auto-dismisses after a short delay.
 */
public final class InlineNotice extends LinearLayout {
 private static final long AUTO_HIDE_MS=3400L;
 private final Handler handler=new Handler(Looper.getMainLooper());
 private final Runnable autoHide=this::dismissAnimated;
 private final TextView text;
 private final ImageView icon;
 private final FrameLayout iconBadge;
 private final GradientDrawable badgeBg;
 private final boolean darkMode;
 private String current="";

 private int dp(int n){return (int)(n*getResources().getDisplayMetrics().density+.5f);}

 public InlineNotice(Context context,int ink,int card,int border,Typeface font,boolean floatingTop){
  super(context);
  setOrientation(VERTICAL);
  setGravity(Gravity.CENTER_HORIZONTAL);
  setPadding(floatingTop?dp(16):0,floatingTop?dp(10):0,floatingTop?dp(16):0,floatingTop?dp(4):dp(12));
  setClipChildren(false);
  setClipToPadding(false);
  setVisibility(GONE);

  // Determine theme from card brightness
  darkMode=(Color.red(card)+Color.green(card)+Color.blue(card))<=384;
  int pillBg=darkMode?0xF51A1E24:0xF8FFFFFF;
  int pillFg=darkMode?0xFFF5F6F8:0xFF14181F;
  int pillStroke=darkMode?0xFF343B46:0xFFDAE1E9;

  LinearLayout pill=new LinearLayout(context);
  pill.setOrientation(HORIZONTAL);
  pill.setGravity(Gravity.CENTER_VERTICAL);
  pill.setMinimumHeight(dp(46));
  pill.setPadding(dp(10),dp(8),dp(8),dp(8));

  GradientDrawable bg=new GradientDrawable();
  bg.setColor(pillBg);
  bg.setCornerRadius(dp(26));
  bg.setStroke(dp(1),pillStroke);
  pill.setBackground(bg);
  if(Build.VERSION.SDK_INT>=21){
   pill.setElevation(dp(floatingTop?12:4));
  }
  pill.setOnClickListener(v->dismissAnimated());

  LayoutParams pillLp=new LayoutParams(floatingTop?LayoutParams.WRAP_CONTENT:LayoutParams.MATCH_PARENT,LayoutParams.WRAP_CONTENT);
  if(floatingTop){
   int maxW=context.getResources().getDisplayMetrics().widthPixels-dp(32);
   pill.setMinimumWidth(Math.min(maxW,dp(210)));
  }
  addView(pill,pillLp);

  // Rounded semantic icon badge
  iconBadge=new FrameLayout(context);
  badgeBg=new GradientDrawable();
  badgeBg.setCornerRadius(dp(99));
  badgeBg.setColor(darkMode?0x2673EFB0:0x1C13774A);
  iconBadge.setBackground(badgeBg);

  icon=new ImageView(context);
  icon.setImageResource(R.drawable.ic_info);
  icon.setColorFilter(darkMode?0xFF73EFB0:0xFF13774A);
  icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
  icon.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
  iconBadge.addView(icon,new FrameLayout.LayoutParams(dp(15),dp(15),Gravity.CENTER));

  LayoutParams badgeLp=new LayoutParams(dp(28),dp(28));
  badgeLp.rightMargin=dp(10);
  pill.addView(iconBadge,badgeLp);

  text=new TextView(context);
  text.setTypeface(font);
  text.setTextSize(13.5f);
  text.setTextColor(pillFg);
  text.setIncludeFontPadding(false);
  text.setLineSpacing(0,1.2f);
  text.setMaxLines(3);
  text.setAccessibilityLiveRegion(ACCESSIBILITY_LIVE_REGION_POLITE);
  LayoutParams textLp=floatingTop?new LayoutParams(0,-2,1):new LayoutParams(0,-2,1);
  if(floatingTop){
   // Allow wrapping nicely inside narrow pills while capping width
   text.setMaxWidth(context.getResources().getDisplayMetrics().widthPixels-dp(120));
   textLp=new LayoutParams(LayoutParams.WRAP_CONTENT,LayoutParams.WRAP_CONTENT);
  }
  pill.addView(text,textLp);

  ImageButton close=new ImageButton(context);
  close.setImageResource(R.drawable.ic_close);
  close.setColorFilter(darkMode?0xFF8C96A5:0xFF6B7482);
  close.setBackgroundResource(android.R.color.transparent);
  close.setScaleType(ImageView.ScaleType.FIT_CENTER);
  close.setPadding(dp(8),dp(8),dp(8),dp(8));
  close.setContentDescription("Dismiss message");
  LayoutParams closeLp=new LayoutParams(dp(30),dp(30));
  closeLp.leftMargin=dp(6);
  pill.addView(close,closeLp);
  close.setOnClickListener(v->dismissAnimated());
 }

 private void styleForMessage(String msg){
  String low=msg.toLowerCase(Locale.ROOT);
  boolean isError=low.contains("error")||low.contains("failed")||low.contains("could not")||low.contains("cannot")
   ||low.contains("invalid")||low.contains("empty")||low.contains("too large")||low.contains("unavailable")
   ||low.contains("denied")||low.contains("fill in")||low.contains("check host")||low.contains("enter a")
   ||low.contains("not recognize")||low.contains("disconnect")||low.contains("stop the")||low.contains("wait for");
  boolean isSuccess=low.contains("saved")||low.contains("updated")||low.contains("added")||low.contains("imported")
   ||low.contains("copied")||low.contains("up to date")||low.contains("selected")||low.contains("deleted")
   ||low.contains("restored")||low.contains("applied");
  boolean isOngoing=msg.endsWith("…")||msg.endsWith("...");

  int fgColor;
  int bgColor;
  int resId;
  if(isError){
   fgColor=darkMode?0xFFFF7A7A:0xFFC0392B;
   bgColor=darkMode?0x2EFF7A7A:0x1AC0392B;
   resId=R.drawable.ic_info;
  }else if(isOngoing){
   fgColor=darkMode?0xFF7CB4FF:0xFF1D63D8;
   bgColor=darkMode?0x2E7CB4FF:0x1A1D63D8;
   resId=R.drawable.ic_refresh;
  }else if(isSuccess){
   fgColor=darkMode?0xFF73EFB0:0xFF13774A;
   bgColor=darkMode?0x2B73EFB0:0x1C13774A;
   resId=R.drawable.ic_check;
  }else{
   fgColor=darkMode?0xFFE5EAF0:0xFF1E242D;
   bgColor=darkMode?0x24FFFFFF:0x14000000;
   resId=R.drawable.ic_info;
  }
  icon.setImageResource(resId);
  icon.setColorFilter(fgColor);
  badgeBg.setColor(bgColor);
 }

 public void showMessage(String message){
  if(message==null||message.isEmpty())return;
  handler.removeCallbacks(autoHide);
  animate().cancel();
  boolean sameVisible=message.equals(current)&&getVisibility()==VISIBLE&&getAlpha()>0.9f;
  current=message;
  text.setText(message);
  styleForMessage(message);
  if(!sameVisible){
   setVisibility(VISIBLE);
   setAlpha(0f);
   setTranslationY(-dp(24));
   setScaleX(0.94f);
   setScaleY(0.94f);
   animate()
    .alpha(1f)
    .translationY(0f)
    .scaleX(1f)
    .scaleY(1f)
    .setDuration(260)
    .setInterpolator(new OvershootInterpolator(1.1f))
    .start();
  }
  boolean ongoing=message.endsWith("…")||message.endsWith("...");
  if(!ongoing)handler.postDelayed(autoHide,AUTO_HIDE_MS);
 }

 private void dismissAnimated(){
  handler.removeCallbacks(autoHide);
  if(getVisibility()!=VISIBLE)return;
  animate().cancel();
  animate()
   .alpha(0f)
   .translationY(-dp(18))
   .scaleX(0.95f)
   .scaleY(0.95f)
   .setDuration(180)
   .setInterpolator(new AccelerateInterpolator())
   .withEndAction(this::clear)
   .start();
 }

 public void clear(){
  handler.removeCallbacks(autoHide);
  animate().cancel();
  current="";
  text.setText("");
  setAlpha(1f);
  setTranslationY(0f);
  setScaleX(1f);
  setScaleY(1f);
  setVisibility(GONE);
 }

 @Override protected void onDetachedFromWindow(){
  handler.removeCallbacks(autoHide);
  animate().cancel();
  super.onDetachedFromWindow();
 }
}
