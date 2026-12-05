package app.xenet.client;
import android.app.*;import android.content.*;import android.graphics.*;import android.graphics.drawable.*;import android.os.*;import android.view.*;import android.widget.*;import java.util.*;import java.util.concurrent.*;import java.util.concurrent.atomic.*;
/** Dedicated full-screen Cloudflare Speed Test screen with explicit Start button, live progress, and copyable report. */
public final class SpeedTestActivity extends Activity {
 public static final String EXTRA_VPN_CONNECTED="vpnConnected",EXTRA_PROXY_PORT="proxyPort",EXTRA_SERVER_NAME="serverName";
 private final ExecutorService io=Executors.newSingleThreadExecutor();
 private final Handler main=new Handler(Looper.getMainLooper());
 private int ink,paper,card,muted,line,accentBg;
 private boolean dark,vpnConnected,running,otherVpn;
 private int proxyPort,runSeq;
 private long testedAt;
 private String serverName="",stage="";
 private AtomicBoolean cancelFlag=new AtomicBoolean();
 private NetDiagnostics.ProbeResult vpnResult,directResult;
 private Typeface regular,bold;
 private LinearLayout body;
 private InlineNotice notice;

 private int dp(int n){return (int)(n*getResources().getDisplayMetrics().density+.5f);}
 private TextView text(String value,float size,boolean strong,int color){TextView t=new TextView(this);t.setText(value);t.setTextSize(size);t.setTextColor(color);t.setTypeface(strong?bold:regular);t.setIncludeFontPadding(false);t.setLineSpacing(0,1.2f);t.setGravity(Gravity.CENTER_VERTICAL);return t;}
 private LinearLayout col(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
 private LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
 private void add(LinearLayout l,View v,int w,int h,float weight){l.addView(v,new LinearLayout.LayoutParams(w<0?w:dp(w),h<0?h:dp(h),weight));}
 private void gap(LinearLayout l,int h){add(l,new View(this),-1,h,0);}
 private GradientDrawable bg(int fill,int stroke,int radius){GradientDrawable d=new GradientDrawable();d.setColor(fill);d.setCornerRadius(dp(radius));d.setStroke(dp(1),stroke);return d;}
 private View button(String label,int iconRes,boolean solid,Runnable onClick){
  LinearLayout b=row();b.setGravity(Gravity.CENTER);b.setPadding(dp(16),dp(14),dp(16),dp(14));b.setMinimumHeight(dp(54));
  b.setBackground(bg(solid?ink:card,solid?ink:line,16));
  if(iconRes!=0){ImageView iv=new ImageView(this);iv.setImageResource(iconRes);iv.setColorFilter(solid?paper:ink);iv.setScaleType(ImageView.ScaleType.FIT_CENTER);add(b,iv,20,20,0);add(b,new View(this),10,1,0);}
  add(b,text(label,16,true,solid?paper:ink),-2,-2,0);
  b.setOnClickListener(v->onClick.run());
  return b;
 }
 private String appVersion(){try{return getPackageManager().getPackageInfo(getPackageName(),0).versionName;}catch(Exception e){return "";}}

 @Override protected void onCreate(Bundle saved){
  super.onCreate(saved);
  dark=getSharedPreferences("xenet-ui",0).getBoolean("dark",false);
  ink=Color.parseColor(dark?"#f5f6f8":"#171a20");paper=Color.parseColor(dark?"#101214":"#f7f8fa");
  card=Color.parseColor(dark?"#1b1e22":"#ffffff");muted=Color.parseColor(dark?"#b2b8c2":"#626b78");
  line=Color.parseColor(dark?"#343b44":"#dfe4eb");accentBg=dark?0xff242b34:0xffedf1f7;
  regular=Typeface.createFromAsset(getAssets(),"fonts/Manrope-400.ttf");bold=Typeface.createFromAsset(getAssets(),"fonts/Manrope-650.ttf");
  Intent in=getIntent();
  vpnConnected=in.getBooleanExtra(EXTRA_VPN_CONNECTED,false);
  proxyPort=in.getIntExtra(EXTRA_PROXY_PORT,0);
  serverName=in.getStringExtra(EXTRA_SERVER_NAME);if(serverName==null)serverName="";
  if(proxyPort<=0)vpnConnected=false;
  otherVpn=NetDiagnostics.hasOtherVpn(this,vpnConnected);

  LinearLayout root=col();root.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);root.setBackgroundColor(paper);
  setContentView(root);
  if(Build.VERSION.SDK_INT>=30)getWindow().setDecorFitsSystemWindows(false);else getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE|View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);
  root.setOnApplyWindowInsetsListener((v,i)->{v.setPadding(i.getSystemWindowInsetLeft(),i.getSystemWindowInsetTop(),i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom());return i;});
  root.requestApplyInsets();
  getWindow().setStatusBarColor(Build.VERSION.SDK_INT<23?Color.BLACK:paper);getWindow().setNavigationBarColor(Build.VERSION.SDK_INT<26?Color.BLACK:paper);
  if(!dark){int flags=getWindow().getDecorView().getSystemUiVisibility();if(Build.VERSION.SDK_INT>=23)flags|=View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;if(Build.VERSION.SDK_INT>=26)flags|=View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;getWindow().getDecorView().setSystemUiVisibility(flags);}

  LinearLayout header=row();header.setPadding(dp(20),0,dp(20),0);
  ImageButton back=new ImageButton(this);back.setImageResource(R.drawable.ic_left);back.setColorFilter(ink);back.setBackground(bg(card,line,14));back.setPadding(dp(12),dp(12),dp(12),dp(12));back.setContentDescription("Back");back.setOnClickListener(v->finish());
  add(header,back,44,44,0);
  TextView title=text("Speed Test",22,true,ink);title.setPadding(dp(12),0,0,0);
  add(header,title,0,-2,1);
  add(root,header,-1,72,0);

  ScrollView scroll=new ScrollView(this);scroll.setVerticalScrollBarEnabled(false);scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
  body=col();body.setPadding(dp(20),dp(6),dp(20),dp(24));
  scroll.addView(body);
  add(root,scroll,-1,0,1);

  notice=new InlineNotice(this,ink,card,line,regular,true);
  add(root,notice,-1,-2,0);
  render();
 }

 private void startTest(){
  if(running)return;
  final int seq=++runSeq;
  cancelFlag=new AtomicBoolean(false);
  final AtomicBoolean localCancel=cancelFlag;
  running=true;vpnResult=null;directResult=null;testedAt=System.currentTimeMillis();
  stage=vpnConnected?"Starting Cloudflare Speed Test (With VPN first)…":"Starting Cloudflare Speed Test (Direct internet)…";
  render();
  NetDiagnostics.ProgressListener progress=s->main.post(()->{if(!isDestroyed()&&seq==runSeq&&running){stage=s;render();}});
  io.execute(()->{
   if(vpnConnected){
    NetDiagnostics.ProbeResult vpn=NetDiagnostics.probeProxyFull(proxyPort,8000,localCancel,progress);
    main.post(()->{if(!isDestroyed()&&seq==runSeq){vpnResult=vpn;render();}});
    if(localCancel.get()){
     main.post(()->{if(!isDestroyed()&&seq==runSeq){running=false;render();}});
     return;
    }
    NetDiagnostics.ProbeResult direct=NetDiagnostics.probeDirectFull(this,8000,localCancel,progress);
    main.post(()->{
     if(isDestroyed()||seq!=runSeq)return;
     directResult=direct;running=false;testedAt=System.currentTimeMillis();
     render();
    });
   }else{
    NetDiagnostics.ProbeResult direct=NetDiagnostics.probeDirectFull(this,8000,localCancel,progress);
    main.post(()->{
     if(isDestroyed()||seq!=runSeq)return;
     directResult=direct;
     vpnResult=new NetDiagnostics.ProbeResult(false,false,-1,"VPN","","","VPN is not connected.");
     running=false;testedAt=System.currentTimeMillis();
     render();
    });
   }
  });
 }

 private void stopTest(){
  cancelFlag.set(true);
  runSeq++;
  running=false;
  stage="Test stopped.";
  render();
 }

 private LinearLayout metricTile(String label,String value,String unit){
  LinearLayout tile=col();tile.setGravity(Gravity.CENTER_HORIZONTAL);tile.setPadding(dp(8),dp(10),dp(8),dp(10));
  tile.setBackground(bg(paper,line,12));
  TextView l=text(label,11,true,muted);l.setGravity(Gravity.CENTER);add(tile,l,-1,-2,0);
  gap(tile,4);
  TextView v=text(value,18,true,ink);v.setGravity(Gravity.CENTER);add(tile,v,-1,-2,0);
  if(!unit.isEmpty()){TextView u=text(unit,11,false,muted);u.setGravity(Gravity.CENTER);add(tile,u,-1,-2,0);}
  return tile;
 }

 private LinearLayout resultCard(String title,String subtitle,NetDiagnostics.ProbeResult r){
  LinearLayout box=col();box.setPadding(dp(16),dp(16),dp(16),dp(16));box.setBackground(bg(card,line,18));
  LinearLayout head=row();
  add(head,text(title,16,true,ink),0,-2,1);
  add(head,text(r.ok?"Working":"Failed",13,true,muted),-2,-2,0);
  add(box,head,-1,-2,0);
  if(subtitle!=null&&!subtitle.isEmpty()){gap(box,4);add(box,text(subtitle,13,false,muted),-1,-2,0);}
  gap(box,12);
  if(r.ok){
   LinearLayout grid=row();
   add(grid,metricTile("PING",r.latencyMs>=0?String.valueOf(r.latencyMs):"—",r.jitterMs>=0?"ms · ±"+r.jitterMs:"ms"),0,-2,1);
   add(grid,new View(this),8,1,0);
   add(grid,metricTile("DOWNLOAD",r.downloadMbps>=0?String.format(Locale.US,"%.2f",r.downloadMbps):"—","Mbps"),0,-2,1);
   add(grid,new View(this),8,1,0);
   add(grid,metricTile("UPLOAD",r.uploadMbps>=0?String.format(Locale.US,"%.2f",r.uploadMbps):"—","Mbps"),0,-2,1);
   add(box,grid,-1,-2,0);
   StringBuilder meta=new StringBuilder();
   if(!r.isp.isEmpty())meta.append("Route: ").append(r.isp);
   if(!r.ip.isEmpty()){if(meta.length()>0)meta.append("\n");meta.append("IP: ").append(r.ip);}
   if(!r.detail.isEmpty()&&!r.detail.equals("Reachable")){if(meta.length()>0)meta.append("\n");meta.append(r.detail);}
   if(meta.length()>0){gap(box,10);add(box,text(meta.toString(),13,false,muted),-1,-2,0);}
  }else{
   add(box,text("Error: "+(r.error.isEmpty()?"NETWORK":r.error)+(r.detail.isEmpty()||r.detail.equals(r.error)?"":"\n"+r.detail),14,false,muted),-1,-2,0);
  }
  return box;
 }

 private void render(){
  if(body==null)return;
  body.removeAllViews();
  boolean hasCompleted=!running&&(directResult!=null||(vpnConnected&&vpnResult!=null));
  if(!running&&!hasCompleted){
   LinearLayout intro=col();intro.setPadding(dp(18),dp(18),dp(18),dp(18));intro.setBackground(bg(card,line,18));
   add(intro,text(vpnConnected?"VPN is connected":"VPN is disconnected",17,true,ink),-1,-2,0);
   gap(intro,6);
   String desc=vpnConnected
    ?("Active server: "+(serverName.isEmpty()?"Connected":serverName)+"\n\nTap Start to run an accurate Cloudflare Speed Test (Ping, Jitter, Download & Upload) first with VPN and then without VPN on your real internet.")
    :"Tap Start to run an accurate Cloudflare Speed Test (Ping, Jitter, Download & Upload) on your direct internet connection.";
   add(intro,text(desc,14,false,muted),-1,-2,0);
   add(body,intro,-1,-2,0);
   gap(body,18);
   add(body,button("Start Speed Test",R.drawable.ic_speed,true,this::startTest),-1,-2,0);
   return;
  }
  if(running){
   LinearLayout prog=col();prog.setPadding(dp(18),dp(16),dp(18),dp(16));prog.setBackground(bg(accentBg,line,18));
   add(prog,text("Measuring accurate speed…",16,true,ink),-1,-2,0);
   gap(prog,6);
   add(prog,text(stage,14,false,muted),-1,-2,0);
   add(body,prog,-1,-2,0);
   gap(body,14);
  }else if(directResult!=null){
   NetDiagnostics.Verdict v=NetDiagnostics.diagnose(directResult,vpnResult,vpnConnected,false,otherVpn);
   LinearLayout verdict=col();verdict.setPadding(dp(18),dp(16),dp(18),dp(16));verdict.setBackground(bg(accentBg,line,18));
   add(verdict,text(v.title,17,true,ink),-1,-2,0);
   gap(verdict,6);
   add(verdict,text(v.summary,14,false,muted),-1,-2,0);
   add(body,verdict,-1,-2,0);
   gap(body,14);
  }
  if(vpnConnected&&vpnResult!=null&&vpnResult.tested){
   add(body,resultCard("With VPN",serverName.isEmpty()?"Active VPN tunnel":"Server: "+serverName,vpnResult),-1,-2,0);
   gap(body,12);
  }
  if(directResult!=null){
   add(body,resultCard("Without VPN (Direct)","Network: "+directResult.networkType,directResult),-1,-2,0);
   gap(body,18);
  }
  if(running){
   add(body,button("Stop test",R.drawable.ic_power,false,this::stopTest),-1,-2,0);
  }else{
   final NetDiagnostics.Verdict v=directResult!=null?NetDiagnostics.diagnose(directResult,vpnResult,vpnConnected,false,otherVpn):null;
   if(directResult!=null){
    add(body,button("Copy report",R.drawable.ic_copy,true,()->{
     String textReport=NetDiagnostics.formatReport(appVersion(),serverName,vpnConnected,vpnResult,directResult,v,testedAt);
     ((ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("Xenet Speed Report",textReport));
     notice.showMessage("Speed test report copied.");
    }),-1,-2,0);
    gap(body,10);
   }
   add(body,button("Run test again",R.drawable.ic_refresh,false,this::startTest),-1,-2,0);
  }
 }

 @Override protected void onDestroy(){
  cancelFlag.set(true);
  io.shutdownNow();
  super.onDestroy();
 }
}
