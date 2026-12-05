package app.xenet.client;
import android.app.*;import android.content.*;import android.graphics.*;import android.graphics.drawable.*;import android.os.*;import android.view.*;import android.widget.*;import java.util.*;import java.util.concurrent.*;import java.util.concurrent.atomic.*;
/** Dedicated full-screen Cloudflare Speed Test screen with animated gauge, color-coded verdict, and copyable report. */
public final class SpeedTestActivity extends Activity {
 public static final String EXTRA_VPN_CONNECTED="vpnConnected",EXTRA_PROXY_PORT="proxyPort",EXTRA_SERVER_NAME="serverName";
 private final ExecutorService io=Executors.newSingleThreadExecutor();
 private final Handler main=new Handler(Looper.getMainLooper());
 private int ink,paper,card,muted,line,accentBg,okColor,okBg,warnColor,warnBg,errColor,errBg;
 private boolean dark,vpnConnected,running,otherVpn;
 private int proxyPort,runSeq;
 private long testedAt;
 private String serverName="",stage="";
 private AtomicBoolean cancelFlag=new AtomicBoolean();
 private NetDiagnostics.ProbeResult vpnResult,directResult;
 private Typeface regular,bold,heavy;
 private LinearLayout body,footer;
 private GaugeView gauge;
 private InlineNotice notice;

 private int dp(int n){return (int)(n*getResources().getDisplayMetrics().density+.5f);}
 private TextView text(String value,float size,boolean strong,int color){TextView t=new TextView(this);t.setText(value);t.setTextSize(size);t.setTextColor(color);t.setTypeface(strong?bold:regular);t.setIncludeFontPadding(false);t.setLineSpacing(0,1.2f);t.setGravity(Gravity.CENTER_VERTICAL);return t;}
 private LinearLayout col(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
 private LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
 private void add(LinearLayout l,View v,int w,int h,float weight){l.addView(v,new LinearLayout.LayoutParams(w<0?w:dp(w),h<0?h:dp(h),weight));}
 private void gap(LinearLayout l,int h){add(l,new View(this),-1,h,0);}
 private GradientDrawable bg(int fill,int stroke,int radius){GradientDrawable d=new GradientDrawable();d.setColor(fill);d.setCornerRadius(dp(radius));d.setStroke(dp(1),stroke);return d;}
 private GradientDrawable pill(int fill,int radius){GradientDrawable d=new GradientDrawable();d.setColor(fill);d.setCornerRadius(dp(radius));return d;}
 private View button(String label,int iconRes,boolean solid,Runnable onClick){
  LinearLayout b=row();b.setGravity(Gravity.CENTER);b.setPadding(dp(16),dp(14),dp(16),dp(14));b.setMinimumHeight(dp(54));
  b.setBackground(bg(solid?ink:card,solid?ink:line,16));
  if(iconRes!=0){ImageView iv=new ImageView(this);iv.setImageResource(iconRes);iv.setColorFilter(solid?paper:ink);iv.setScaleType(ImageView.ScaleType.FIT_CENTER);add(b,iv,20,20,0);add(b,new View(this),10,1,0);}
  add(b,text(label,15.5f,true,solid?paper:ink),-2,-2,0);
  b.setOnClickListener(v->onClick.run());
  return b;
 }
 private String appVersion(){try{return getPackageManager().getPackageInfo(getPackageName(),0).versionName;}catch(Exception e){return "";}}

 @Override protected void onCreate(Bundle saved){
  super.onCreate(saved);
  dark=getSharedPreferences("xenet-ui",0).getBoolean("dark",false);
  ink=Color.parseColor(dark?"#F5F6F8":"#171A20");paper=Color.parseColor(dark?"#101214":"#F7F8FA");
  card=Color.parseColor(dark?"#1B1E22":"#FFFFFF");muted=Color.parseColor(dark?"#B2B8C2":"#626B78");
  line=Color.parseColor(dark?"#343B44":"#DFE4EB");accentBg=dark?0xff222831:0xffedf1f7;
  okColor=dark?0xff73efb0:0xff13774a;okBg=dark?0xff162920:0xffe8f6ee;
  warnColor=dark?0xfff6c177:0xff9a5b00;warnBg=dark?0xff2b2316:0xfffff4e2;
  errColor=dark?0xfff28b82:0xffb3261e;errBg=dark?0xff2c1a1a:0xfffdecec;
  regular=Typeface.createFromAsset(getAssets(),"fonts/Manrope-400.ttf");
  bold=Typeface.createFromAsset(getAssets(),"fonts/Manrope-650.ttf");
  heavy=Typeface.createFromAsset(getAssets(),"fonts/Manrope-800.ttf");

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

  // Header with connection mode chip
  LinearLayout header=row();header.setPadding(dp(20),0,dp(20),0);
  ImageButton back=new ImageButton(this);back.setImageResource(R.drawable.ic_left);back.setColorFilter(ink);back.setBackground(bg(card,line,14));back.setPadding(dp(12),dp(12),dp(12),dp(12));back.setContentDescription("Back");back.setOnClickListener(v->finish());
  add(header,back,44,44,0);
  TextView title=text("Speed Test",21,true,ink);title.setPadding(dp(12),0,0,0);
  add(header,title,0,-2,1);
  TextView chip=text(vpnConnected?"VPN Active":"Direct Only",12,true,vpnConnected?okColor:muted);
  chip.setPadding(dp(10),dp(6),dp(10),dp(6));
  chip.setBackground(pill(vpnConnected?okBg:accentBg,12));
  add(header,chip,-2,-2,0);
  add(root,header,-1,72,0);

  ScrollView scroll=new ScrollView(this);scroll.setVerticalScrollBarEnabled(false);scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
  body=col();body.setPadding(dp(20),dp(4),dp(20),dp(20));
  scroll.addView(body);
  add(root,scroll,-1,0,1);

  notice=new InlineNotice(this,ink,card,line,regular,true);
  add(root,notice,-1,-2,0);

  footer=col();footer.setPadding(dp(20),dp(8),dp(20),dp(14));
  add(root,footer,-1,-2,0);

  gauge=new GaugeView();
  render();
 }

 private void startTest(){
  if(running)return;
  final int seq=++runSeq;
  cancelFlag=new AtomicBoolean(false);
  final AtomicBoolean localCancel=cancelFlag;
  running=true;vpnResult=null;directResult=null;testedAt=System.currentTimeMillis();
  stage=vpnConnected?"Starting Cloudflare test (With VPN first)…":"Starting Cloudflare test (Direct internet)…";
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

 private LinearLayout metricTile(String label,String value,String unit,int accent){
  LinearLayout tile=col();tile.setGravity(Gravity.CENTER_HORIZONTAL);tile.setPadding(dp(8),dp(12),dp(8),dp(12));
  tile.setBackground(bg(paper,line,14));
  TextView l=text(label,11,true,muted);l.setGravity(Gravity.CENTER);l.setLetterSpacing(0.05f);add(tile,l,-1,-2,0);
  gap(tile,5);
  TextView v=text(value,19,true,accent);v.setTypeface(heavy);v.setGravity(Gravity.CENTER);add(tile,v,-1,-2,0);
  if(!unit.isEmpty()){gap(tile,2);TextView u=text(unit,11,false,muted);u.setGravity(Gravity.CENTER);add(tile,u,-1,-2,0);}
  return tile;
 }

 private LinearLayout resultCard(String title,String subtitle,NetDiagnostics.ProbeResult r){
  LinearLayout box=col();box.setPadding(dp(16),dp(16),dp(16),dp(16));box.setBackground(bg(card,line,20));
  LinearLayout head=row();
  LinearLayout left=col();
  add(left,text(title,16,true,ink),-1,-2,0);
  if(subtitle!=null&&!subtitle.isEmpty()){gap(left,2);add(left,text(subtitle,13,false,muted),-1,-2,0);}
  add(head,left,0,-2,1);
  TextView badge=text(r.ok?"Working":"Failed",12,true,r.ok?okColor:errColor);
  badge.setPadding(dp(10),dp(5),dp(10),dp(5));
  badge.setBackground(pill(r.ok?okBg:errBg,10));
  add(head,badge,-2,-2,0);
  add(box,head,-1,-2,0);
  gap(box,14);
  if(r.ok){
   LinearLayout grid=row();
   add(grid,metricTile("PING",r.latencyMs>=0?String.valueOf(r.latencyMs):"—",r.jitterMs>=0?"ms · ±"+r.jitterMs:"ms",ink),0,-2,1);
   add(grid,new View(this),8,1,0);
   add(grid,metricTile("DOWNLOAD",r.downloadMbps>=0?String.format(Locale.US,"%.1f",r.downloadMbps):"—","Mbps",r.downloadMbps>=5?okColor:ink),0,-2,1);
   add(grid,new View(this),8,1,0);
   add(grid,metricTile("UPLOAD",r.uploadMbps>=0?String.format(Locale.US,"%.1f",r.uploadMbps):"—","Mbps",ink),0,-2,1);
   add(box,grid,-1,-2,0);
   StringBuilder meta=new StringBuilder();
   if(!r.isp.isEmpty())meta.append("Route: ").append(r.isp);
   if(!r.ip.isEmpty()){if(meta.length()>0)meta.append("  ·  ");meta.append("IP: ").append(r.ip);}
   if(!r.detail.isEmpty()&&!r.detail.equals("Reachable")){if(meta.length()>0)meta.append("\n");meta.append(r.detail);}
   if(meta.length()>0){
    gap(box,12);
    TextView metaView=text(meta.toString(),12.5f,false,muted);
    metaView.setPadding(dp(12),dp(9),dp(12),dp(9));
    metaView.setBackground(pill(paper,12));
    add(box,metaView,-1,-2,0);
   }
  }else{
   TextView errView=text("Error: "+(r.error.isEmpty()?"NETWORK":r.error)+(r.detail.isEmpty()||r.detail.equals(r.error)?"":"\n"+r.detail),13.5f,false,errColor);
   errView.setPadding(dp(12),dp(10),dp(12),dp(10));
   errView.setBackground(pill(errBg,12));
   add(box,errView,-1,-2,0);
  }
  return box;
 }

 private void render(){
  if(body==null||footer==null)return;
  if(gauge.getParent() instanceof ViewGroup)((ViewGroup)gauge.getParent()).removeView(gauge);
  body.removeAllViews();
  footer.removeAllViews();

  boolean hasCompleted=!running&&(directResult!=null||(vpnConnected&&vpnResult!=null));
  // Hero Gauge card
  LinearLayout hero=col();hero.setGravity(Gravity.CENTER_HORIZONTAL);hero.setPadding(dp(16),dp(16),dp(16),dp(18));
  hero.setBackground(bg(card,line,22));
  add(hero,gauge,164,164,0);
  gap(hero,10);
  String heroTitle,heroSub;
  if(running){
   heroTitle="Cloudflare Speed Test";
   heroSub=stage;
  }else if(hasCompleted){
   NetDiagnostics.ProbeResult primary=vpnConnected&&vpnResult!=null&&vpnResult.tested?vpnResult:directResult;
   heroTitle=primary!=null&&primary.ok?"Test completed":"Connection issue detected";
   heroSub=vpnConnected?"Compared active VPN tunnel vs. direct internet":"Measured your direct internet connection";
  }else{
   heroTitle="Cloudflare Speed Test";
   heroSub=vpnConnected
    ?("Active server: "+(serverName.isEmpty()?"Connected":serverName)+"\nMeasures VPN speed first, then direct internet.")
    :"Measures your direct internet ping, jitter, download & upload.";
  }
  TextView ht=text(heroTitle,17,true,ink);ht.setGravity(Gravity.CENTER);add(hero,ht,-1,-2,0);
  gap(hero,4);
  TextView hs=text(heroSub,13.5f,false,muted);hs.setGravity(Gravity.CENTER);add(hero,hs,-1,-2,0);
  add(body,hero,-1,-2,0);
  gauge.sync();

  if(!running&&directResult!=null){
   gap(body,14);
   NetDiagnostics.Verdict v=NetDiagnostics.diagnose(directResult,vpnResult,vpnConnected,false,otherVpn);
   boolean allGood=directResult.ok&&(!vpnConnected||(vpnResult!=null&&vpnResult.ok));
   boolean mixed=directResult.ok^(vpnResult!=null&&vpnResult.ok);
   int vBg=allGood?okBg:(mixed?warnBg:errBg);
   int vFg=allGood?okColor:(mixed?warnColor:errColor);
   LinearLayout verdict=col();verdict.setPadding(dp(16),dp(14),dp(16),dp(14));verdict.setBackground(bg(vBg,vFg,18));
   add(verdict,text(v.title,15.5f,true,vFg),-1,-2,0);
   gap(verdict,4);
   add(verdict,text(v.summary,13.5f,false,ink),-1,-2,0);
   add(body,verdict,-1,-2,0);
  }
  if(vpnConnected&&vpnResult!=null&&vpnResult.tested){
   gap(body,14);
   add(body,resultCard("With VPN",serverName.isEmpty()?"Active VPN tunnel":"Server: "+serverName,vpnResult),-1,-2,0);
  }
  if(directResult!=null){
   gap(body,12);
   add(body,resultCard("Without VPN (Direct)","Network: "+directResult.networkType,directResult),-1,-2,0);
  }

  // Sticky bottom actions
  if(running){
   add(footer,button("Stop test",R.drawable.ic_power,false,this::stopTest),-1,-2,0);
  }else if(!hasCompleted){
   add(footer,button("Start Speed Test",R.drawable.ic_speed,true,this::startTest),-1,-2,0);
  }else{
   final NetDiagnostics.Verdict v=directResult!=null?NetDiagnostics.diagnose(directResult,vpnResult,vpnConnected,false,otherVpn):null;
   LinearLayout actions=row();
   if(directResult!=null){
    add(actions,button("Copy report",R.drawable.ic_copy,true,()->{
     String textReport=NetDiagnostics.formatReport(appVersion(),serverName,vpnConnected,vpnResult,directResult,v,testedAt);
     ((ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("Xenet Speed Report",textReport));
     notice.showMessage("Speed test report copied.");
    }),0,-2,1);
    add(actions,new View(this),10,1,0);
   }
   add(actions,button("Run again",R.drawable.ic_refresh,false,this::startTest),0,-2,1);
   add(footer,actions,-1,-2,0);
  }
 }

 /** Hardware-accelerated circular speed gauge. */
 private final class GaugeView extends View {
  private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
  private final RectF arc=new RectF();
  private long epoch=SystemClock.uptimeMillis();
  private final Runnable tick=new Runnable(){public void run(){if(running&&isAttachedToWindow()){invalidate();postDelayed(this,32);}}};
  GaugeView(){super(SpeedTestActivity.this);}
  void sync(){removeCallbacks(tick);epoch=SystemClock.uptimeMillis();if(running)post(tick);invalidate();}
  @Override protected void onDetachedFromWindow(){removeCallbacks(tick);super.onDetachedFromWindow();}
  @Override protected void onDraw(Canvas c){
   super.onDraw(c);
   float w=getWidth(),h=getHeight(),cx=w/2f,cy=h/2f,r=Math.min(w,h)*0.41f,u=Math.min(w,h)/164f;
   arc.set(cx-r,cy-r,cx+r,cy+r);
   paint.setStyle(Paint.Style.STROKE);paint.setStrokeCap(Paint.Cap.ROUND);
   paint.setStrokeWidth(7*u);paint.setColor(line);c.drawCircle(cx,cy,r,paint);

   NetDiagnostics.ProbeResult primary=vpnConnected&&vpnResult!=null&&vpnResult.tested?vpnResult:directResult;
   int accent=running?ink:(primary==null?muted:(primary.ok?okColor:errColor));
   paint.setColor(accent);
   if(running){
    float phase=((SystemClock.uptimeMillis()-epoch)%1400L)/1400f;
    c.drawArc(arc,-90+phase*360f,96f,false,paint);
   }else if(primary!=null){
    float sweep=primary.ok?Math.min(360f,Math.max(40f,(float)(Math.max(0,primary.downloadMbps)/60.0*360.0))):360f;
    c.drawArc(arc,-90f,sweep,false,paint);
   }else{
    c.drawArc(arc,-90f,64f,false,paint);
   }

   paint.setStyle(Paint.Style.FILL);paint.setTextAlign(Paint.Align.CENTER);
   float sp=getResources().getDisplayMetrics().scaledDensity;
   String big,small;
   if(running){
    big=stage.contains("download")?"DOWN":stage.contains("upload")?"UP":"PING";
    small="testing…";
   }else if(primary!=null&&primary.ok){
    big=primary.downloadMbps>=0?String.format(Locale.US,"%.1f",primary.downloadMbps):(primary.latencyMs+"");
    small=primary.downloadMbps>=0?"Mbps":"ms";
   }else if(primary!=null){
    big="ERR";small=primary.error;
   }else{
    big="READY";small="Cloudflare";
   }
   paint.setTypeface(heavy);paint.setColor(ink);paint.setTextSize((big.length()>4?20:26)*sp);
   c.drawText(big,cx,cy+6*u,paint);
   paint.setTypeface(bold);paint.setColor(muted);paint.setTextSize(12.5f*sp);
   c.drawText(small,cx,cy+27*u,paint);
  }
 }

 @Override protected void onDestroy(){
  cancelFlag.set(true);
  io.shutdownNow();
  super.onDestroy();
 }
}
