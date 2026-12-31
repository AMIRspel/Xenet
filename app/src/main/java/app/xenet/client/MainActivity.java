package app.xenet.client;
import android.Manifest;import android.app.*;import android.os.*;import android.content.*;import android.content.pm.PackageManager;import android.content.res.ColorStateList;import android.graphics.*;import android.graphics.drawable.*;import android.net.*;import android.text.*;import android.view.*;import android.widget.*;import java.util.*;import java.util.concurrent.*;import org.json.*;
/** English-only native UI. No network or disk waits on the UI thread. */
public final class MainActivity extends Activity {
 private final ExecutorService io=Executors.newSingleThreadExecutor();private final Handler main=new Handler(Looper.getMainLooper());
 private final Map<String,Typeface> fonts=new HashMap<>();private final Set<String> collapsed=new HashSet<>();private final Map<String,JSONObject> results=new HashMap<>();private final List<Row> rows=new ArrayList<>();private List<Profile> profiles=new ArrayList<>();private JSONObject data;
 private int scrollState;private boolean pendingRebuild;private LinearLayout root;private InlineNotice homeNotice,sheetNotice;private Dialog currentSheet;private ScrollView sheetScroll;private ListView list;private TextView status,helper,activeLabel;private Power power;private Adapter adapter;private View sectionBlock;private int ink,paper,card,muted,line;private boolean dark,bound,working;private String state="idle",kind="",lastError="",pendingProfile="",pendingSmartScope="",pendingApplyProfile="",updating="",activeName="";private int done,total,subscriptionProxyPort;private Messenger remote;private Runnable afterPermission;
 private final RouteGlobe.Timeline routeTimeline=new RouteGlobe.Timeline();
 private String activeId="",sourceCountry="",exitCountry="";
 private final Messenger receiver=new Messenger(new Handler(Looper.getMainLooper(),m->{if(m.what==EngineService.STATE){Bundle b=m.getData();state=b.getString("state","idle");activeName=b.getString("activeProfileName","");activeId=b.getString("activeProfileId","");sourceCountry=b.getString("sourceCountry","");exitCountry=b.getString("exitCountry","");if(data!=null&&!activeId.isEmpty()&&EngineService.VPN.equals(b.getString("kind",""))){try{data.put("selected",activeId);}catch(Exception ignored){}}String next=b.getString("kind","");if(!next.isEmpty())kind=next;done=b.getInt("done");total=b.getInt("total");subscriptionProxyPort=b.getInt("subscriptionProxyPort");checkEntryUpdate();String e=b.getString("error","");lastError=e.equals("CANCELLED")||e.equals("BUSY")||EngineService.DIAG.equals(kind)?"":e;try{JSONArray a=new JSONArray(b.getString("results","[]"));for(int i=0;i<a.length();i++){JSONObject r=a.getJSONObject(i);results.put(r.getString("id"),r);}}catch(Exception ignored){}if(state.equals("idle")&&!pendingApplyProfile.isEmpty()){String reconnectId=pendingApplyProfile;pendingApplyProfile="";command(EngineService.VPN,reconnectId,"");}updateStatus();rebuild(true);}return true;}));
 private final SubscriptionJob.Listener subscriptionListener=this::subscriptionChanged;
 private final ServiceConnection connection=new ServiceConnection(){public void onServiceConnected(ComponentName n,IBinder b){remote=new Messenger(b);try{Message m=Message.obtain(null,EngineService.REGISTER);m.replyTo=receiver;remote.send(m);}catch(Exception ignored){}}public void onServiceDisconnected(ComponentName n){remote=null;state="idle";lastError="ENGINE_RESET";updateStatus();}};
 @Override public void onCreate(Bundle saved){super.onCreate(saved);dark=getSharedPreferences("xenet-ui",0).getBoolean("dark",false);collapsed.addAll(getPreferences(0).getStringSet("collapsed",new HashSet<>()));if(saved!=null){pendingProfile=saved.getString("profile","");pageId=saved.getString("serverPage");}layout();load();}
 @Override protected void onStart(){super.onStart();checkOnEntry=true;SubscriptionJob.attach(subscriptionListener);if(power!=null)power.setActive(true);bound=bindService(new Intent(this,EngineService.class).setAction(EngineService.CONTROL),connection,BIND_AUTO_CREATE);}
 @Override protected void onResume(){super.onResume();checkAutoUpdateSubscriptions();}
 @Override protected void onStop(){checkOnEntry=false;SubscriptionJob.detach(subscriptionListener);if(power!=null)power.setActive(false);if(bound){try{if(remote!=null){Message unregister=Message.obtain(null,EngineService.UNREGISTER);unregister.replyTo=receiver;remote.send(unregister);}unbindService(connection);}catch(Exception ignored){}bound=false;}super.onStop();}
 @Override protected void onDestroy(){if(currentSheet!=null&&currentSheet.isShowing())try{currentSheet.dismiss();}catch(Exception ignored){}io.shutdown();super.onDestroy();}
 @Override protected void onSaveInstanceState(Bundle b){b.putString("profile",pendingProfile);b.putString("serverPage",pageId);super.onSaveInstanceState(b);}
 private boolean busy(){return !state.equals("idle");}private int dp(int x){return (int)(x*getResources().getDisplayMetrics().density+.5f);}private void notice(String s){if(isDestroyed()||s==null||s.isEmpty())return;if(sheetNotice!=null&&currentSheet!=null&&currentSheet.isShowing()){sheetNotice.showMessage(s);ScrollView shown=sheetScroll;if(shown!=null)shown.post(()->shown.smoothScrollTo(0,0));}else if(homeNotice!=null)homeNotice.showMessage(s);}
 private Typeface face(boolean bold){String f=bold?"fonts/Manrope-650.ttf":"fonts/Manrope-400.ttf";Typeface t=fonts.get(f);if(t==null){t=Typeface.createFromAsset(getAssets(),f);fonts.put(f,t);}return t;}
 private TextView text(String value,int size,boolean bold,int color){TextView t=new TextView(this);t.setText(value);t.setTextSize(size);t.setTypeface(face(bold));t.setTextColor(color);t.setIncludeFontPadding(false);t.setLineSpacing(0,1.15f);t.setGravity(Gravity.CENTER_VERTICAL);return t;}
 private LinearLayout col(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}private LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
 private void add(LinearLayout l,View v,int w,int h,float weight){l.addView(v,new LinearLayout.LayoutParams(w<0?w:dp(w),h<0?h:dp(h),weight));}private void gap(LinearLayout l,int h){add(l,new View(this),-1,h,0);}
 private GradientDrawable shape(int color,int radius){GradientDrawable g=new GradientDrawable();g.setColor(color);g.setCornerRadius(dp(radius));return g;}private GradientDrawable outlined(int fill,int stroke,int radius){GradientDrawable g=shape(fill,radius);g.setStroke(dp(1),stroke);return g;}
 private void tap(View v,int radius,Runnable action){v.setBackground(new RippleDrawable(ColorStateList.valueOf(dark?0x22ffffff:0x11000000),v.getBackground()==null?shape(Color.TRANSPARENT,radius):v.getBackground(),shape(Color.WHITE,radius)));v.setFocusable(true);v.setOnClickListener(w->action.run());}
 private ImageView icon(int res,int color){ImageView v=new ImageView(this);v.setImageResource(res);v.setColorFilter(color);v.setScaleType(ImageView.ScaleType.FIT_CENTER);v.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);return v;}
 private View action(int res,String label,Runnable run){FrameLayout f=new FrameLayout(this);f.setBackground(outlined(card,line,14));f.setContentDescription(label);f.addView(icon(res,ink),new FrameLayout.LayoutParams(dp(21),dp(21),Gravity.CENTER));tap(f,14,run);return f;}
 /** Center icon and text as a single unit; cap text before measuring narrow screens. */
 private View button(String label,int res,boolean solid,Runnable run){final TextView title=text(label,16,true,solid?paper:ink);title.setGravity(Gravity.CENTER);title.setMaxLines(3);FrameLayout shell=new FrameLayout(this){@Override protected void onMeasure(int w,int h){int size=View.MeasureSpec.getSize(w);if(size>0)title.setMaxWidth(Math.max(dp(48),size-dp(res==0?32:64)));super.onMeasure(w,h);}};shell.setPadding(dp(16),dp(14),dp(16),dp(14));shell.setMinimumHeight(dp(56));shell.setBackground(outlined(solid?ink:card,solid?ink:line,16));LinearLayout content=row();content.setGravity(Gravity.CENTER);content.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);if(res!=0){add(content,icon(res,solid?paper:ink),22,22,0);add(content,new View(this),10,1,0);}add(content,title,-2,-2,0);shell.addView(content,new FrameLayout.LayoutParams(-2,-2,Gravity.CENTER));shell.setContentDescription(label);tap(shell,16,run);return shell;}
 private void openUrl(String url){try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(url)));}catch(Exception e){notice("No app can open this link.");}}
 private void openContact(String id){openUrl("https://t.me/"+id);}
 private void toggleTheme(){int position=list.getFirstVisiblePosition(),offset=list.getChildCount()>0?list.getChildAt(0).getTop():0;dark=!dark;getSharedPreferences("xenet-ui",0).edit().putBoolean("dark",dark).apply();layout();list.setSelectionFromTop(Math.min(position,rows.size()),offset);}
 private void layout(){if(power!=null)power.dispose();ink=Color.parseColor(dark?"#ffffff":"#0e0e0e");paper=Color.parseColor(dark?"#000000":"#f6f6f6");card=Color.parseColor(dark?"#1d1d1d":"#FFFFFF");muted=Color.parseColor(dark?"#bebebe":"#595959");line=Color.parseColor(dark?"#4e4e4e":"#c9c9c9");FrameLayout screenFrame=new FrameLayout(this);screenFrame.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);screenFrame.setBackgroundColor(paper);root=col();root.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);screenFrame.addView(root,new FrameLayout.LayoutParams(-1,-1));setContentView(screenFrame);
  if(Build.VERSION.SDK_INT>=30)getWindow().setDecorFitsSystemWindows(false);else getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE|View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);
  screenFrame.setOnApplyWindowInsetsListener((v,i)->{v.setPadding(i.getSystemWindowInsetLeft(),i.getSystemWindowInsetTop(),i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom());return i;});screenFrame.requestApplyInsets();getWindow().setStatusBarColor(Build.VERSION.SDK_INT<23?Color.BLACK:paper);getWindow().setNavigationBarColor(Build.VERSION.SDK_INT<26?Color.BLACK:paper);if(Build.VERSION.SDK_INT>=23)getWindow().getDecorView().setSystemUiVisibility((getWindow().getDecorView().getSystemUiVisibility()&~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR)|(dark?0:View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR));
  if(Build.VERSION.SDK_INT>=26){int flags=getWindow().getDecorView().getSystemUiVisibility();getWindow().getDecorView().setSystemUiVisibility(dark?flags&~View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR:flags|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);}
  LinearLayout header=row();header.setPadding(dp(20),0,dp(20),0);TextView wordmark=text("Xenet",30,true,ink);Typeface wm=fonts.get("fonts/Manrope-800.ttf");if(wm==null){wm=Typeface.createFromAsset(getAssets(),"fonts/Manrope-800.ttf");fonts.put("fonts/Manrope-800.ttf",wm);}wordmark.setTypeface(wm);wordmark.setLetterSpacing(-.045f);add(header,wordmark,0,-2,1);
  updateBadge=text("↑ Update",12,true,dark?0xffffffff:0xff121212);
  updateBadge.setGravity(Gravity.CENTER);
  updateBadge.setBackground(shape(dark?0xff2a2a2a:0xffe7e7e7,16));
  updateBadge.setPadding(dp(10),0,dp(10),0);
  tap(updateBadge,16,this::updateGuide);
  FrameLayout badgeBox=new FrameLayout(this);
  badgeBox.addView(updateBadge,new FrameLayout.LayoutParams(-2,dp(32),Gravity.CENTER));
  badgeBox.setPadding(0,0,dp(10),0);
  add(header,badgeBox,-2,44,0);
  showUpdateBadge(availableVersion);
  add(header,action(R.drawable.ic_settings,"Settings",this::settings),44,44,0);add(root,header,-1,66,0);
  list=new ServerList();list.setDivider(null);list.setSelector(android.R.color.transparent);list.setVerticalScrollBarEnabled(false);list.setHorizontalScrollBarEnabled(false);list.setOverScrollMode(View.OVER_SCROLL_NEVER);list.setPadding(dp(20),0,dp(20),dp(18));list.setClipToPadding(false);list.setOnScrollListener(new AbsListView.OnScrollListener(){public void onScrollStateChanged(AbsListView v,int s){scrollState=s;if(power!=null)power.setScrolling(s!=SCROLL_STATE_IDLE);if(s==SCROLL_STATE_IDLE&&pendingRebuild){pendingRebuild=false;rebuild(true);}}public void onScroll(AbsListView v,int first,int visible,int total){if(power!=null)power.setInViewport(first==0);
   if(scrollState!=0&&power!=null&&power.motion())for(int i=0;i<v.getChildCount();i++){
    View item=v.getChildAt(i);
    if(item.getTag() instanceof Holder){
     float amount=Math.max(0,Math.min(1,(v.getHeight()-item.getTop())/(float)dp(52)));
     item.setAlpha(.55f+.45f*amount);
     item.setTranslationY(dp(8)*(1-amount));
    }
   }}});LinearLayout hero=col();FrameLayout f=new FrameLayout(this);power=new Power();
  int powerSize=Math.max(146,Math.min(186,getResources().getConfiguration().screenHeightDp/5));
  f.addView(power,new FrameLayout.LayoutParams(-1,dp(powerSize),Gravity.CENTER));
  add(hero,f,-1,powerSize+6,0);status=text("",23,true,ink);status.setGravity(Gravity.CENTER);status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);add(hero,status,-1,-2,0);helper=text("",14,false,muted);helper.setGravity(Gravity.CENTER);helper.setMaxLines(3);add(hero,helper,-1,-2,0);activeLabel=text("",15,true,ink);activeLabel.setGravity(Gravity.CENTER);activeLabel.setPadding(dp(8),dp(10),dp(8),0);activeLabel.setMaxLines(3);add(hero,activeLabel,-1,-2,0);gap(hero,13);sectionBlock=serverHeading();add(hero,sectionBlock,-1,-2,0);gap(hero,10);
  pageDots=row();
  pageDots.setGravity(Gravity.CENTER);
  list.addFooterView(pageDots,null,false);
  list.addHeaderView(hero,null,false);adapter=new Adapter();list.setAdapter(adapter);add(root,list,-1,0,1);
  LinearLayout dock=col();dock.setPadding(dp(20),dp(10),dp(20),dp(8));add(dock,button("Add Config",R.drawable.ic_server,true,this::addMenu),-1,56,0);gap(dock,8);LinearLayout contacts=row();String[] urls={"https://t.me/XenetVPN","https://t.me/XenetBot","https://t.me/XenetSup","https://github.com/AMIRspel/Xenet"},labels={"Channel","Bot","Support","GitHub"};int[] icons={R.drawable.ic_channel,R.drawable.ic_bot,R.drawable.ic_support,R.drawable.ic_github};for(int j=0;j<4;j++){final String targetUrl=urls[j];LinearLayout cell=row();cell.setGravity(Gravity.CENTER);cell.setContentDescription(labels[j]);add(cell,icon(icons[j],muted),16,16,0);add(cell,new View(this),4,1,0);TextView label=text(labels[j],12.5f,true,muted);label.setGravity(Gravity.CENTER);label.setMaxLines(1);add(cell,label,-2,-2,0);tap(cell,12,()->openUrl(targetUrl));add(contacts,cell,0,44,1);}add(dock,contacts,-1,44,0);add(root,dock,-1,-2,0);homeNotice=new InlineNotice(this,ink,card,line,face(false),true);screenFrame.addView(homeNotice,new FrameLayout.LayoutParams(-1,-2,Gravity.TOP|Gravity.CENTER_HORIZONTAL));rebuild(false);updateStatus();if(SubscriptionJob.running())subscriptionBanner(SubscriptionFeedback.running());
 }
 private void updateStatus(){if(status==null)return;String title="Ready to connect",hint=profiles.isEmpty()?"Add a config to get started.":"Select a server, then tap Connect.";power.stateChanged();String visibleState=power.presentedState();
  routeTimeline.update(this,visibleState.equals("connected"),activeId,sourceCountry,exitCountry);
  switch(visibleState){case "connected":title="You're connected";hint="Tap the button to disconnect.";break;case "waiting_network":title="Waiting for internet…";hint="Paused while offline — will reconnect automatically.";break;case "reconnecting":title="Reconnecting…";hint="Keeping the tunnel open while the network recovers.";break;case "starting":title=kind.equals(EngineService.VPN)?"Connecting…":kind.equals(EngineService.SMART)?"Comparing servers…":kind.equals(EngineService.DIAG)?"Checking VPN…":"Preparing test…";hint="Tap again to cancel.";break;case "testing":title=kind.equals(EngineService.SMART)?"Comparing servers…":kind.equals(EngineService.DIAG)?"Checking VPN…":"Testing your servers";hint=kind.equals(EngineService.DIAG)?"Verifying connection through your selected server":done+" of "+total+" checked · tap to stop";break;case "stopping":title="Stopping…";hint="Please wait a moment.";break;}
  if(state.equals("idle")&&!lastError.isEmpty()){title="Something needs attention";hint=message(lastError);}status.setText(title);
  helper.setVisibility(visibleState.equals("connected")?View.GONE:View.VISIBLE);
  helper.setText(hint);
  activeLabel.setVisibility((visibleState.equals("connected")||state.equals("reconnecting"))&&!activeName.isEmpty()?View.VISIBLE:View.GONE);activeLabel.setText(state.equals("reconnecting")?"Reconnecting to: "+activeName:activeName);power.setContentDescription(power.label());}
 private interface Edit {void apply(JSONObject d)throws Exception;}
 private void load(){io.execute(()->{try{JSONObject d=new Store(this).transaction(null);apply(d);}catch(Exception e){showError(e);}});}
 private void apply(JSONObject d)throws Exception{List<Profile> p=Store.profiles(d);Map<String,JSONObject> persisted=Store.resultsMap(d);int autoHours=8;try{autoHours=new ConnectionOptions(d.optJSONObject("options")).subAutoUpdateHours;}catch(Exception ignored){}SubAutoUpdater.syncSchedule(this,autoHours);main.post(()->{if(isDestroyed())return;data=d;profiles=p;results.clear();results.putAll(persisted);working=SubscriptionJob.running();updating=working?SubscriptionJob.current().id:"";rebuild(true);updateStatus();});}
 private void checkAutoUpdateSubscriptions(){if(working||SubscriptionJob.running())return;if(busy()&&!state.equals("connected"))return;int proxy=state.equals("connected")?subscriptionProxyPort:0;SubAutoUpdater.checkDueAsync(this,proxy,count->{if(isDestroyed()||count<=0)return;load();notice(count==1?"Subscription auto-updated.":count+" subscriptions auto-updated.");});}
 private boolean canEdit(){if(working){notice("Please wait for the current update.");return false;}if(busy()){notice("Disconnect or stop the test before making changes.");return false;}return true;}
 private void edit(Edit task,FeedbackPolicy.Event event){if(!canEdit())return;working=true;io.execute(()->{try{JSONObject d=new Store(this).transaction(task::apply);apply(d);main.post(()->{if(!isDestroyed())notice(FeedbackPolicy.message(event));});}catch(Exception e){showError(e);}});}
 private void showError(Exception e){String code=Net.error(e);main.post(()->{if(isDestroyed())return;working=false;updating="";rebuild(true);sheet("Couldn't complete this action",(b,d)->{add(b,text(message(code),16,false,muted),-1,-2,0);gap(b,12);add(b,text("Error code: "+code,14,false,muted),-1,-2,0);gap(b,20);add(b,button("Close",0,true,d::dismiss),-1,-2,0);});});}
 private static final class Row {final Profile p;final JSONObject group;final String id,title;final int count;Row(String id,String title,Profile p,JSONObject g,int count){this.id=id;this.title=title;this.p=p;group=g;this.count=count;}String key(){return p!=null?"p:"+p.id:"g:"+id;}}
 private String pageId;
 private int pageIndex,pageCount;
 private TextView pageNumber;
 private LinearLayout pageDots;
 private View previousPage,nextPage;

 private LinearLayout serverHeading(){
  LinearLayout heading=row();
  add(heading,text("Your servers",16,true,ink),0,-2,1);
  previousPage=action(R.drawable.ic_left,"Previous subscription",()->movePage(-1));
  nextPage=action(R.drawable.ic_right,"Next subscription",()->movePage(1));
  pageNumber=text("",14,true,muted);
  pageNumber.setGravity(Gravity.CENTER);
  pageNumber.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
  add(heading,previousPage,44,44,0);
  add(heading,pageNumber,-2,-2,0);
  add(heading,nextPage,44,44,0);
  return heading;
 }
 private void updatePager(){
  int visibility=pageCount>1?View.VISIBLE:View.GONE;
  previousPage.setVisibility(visibility);
  nextPage.setVisibility(visibility);
  pageNumber.setVisibility(visibility);
  pageNumber.setText("  "+(pageIndex+1)+" / "+pageCount+"  ");
  previousPage.setEnabled(pageIndex>0);
  nextPage.setEnabled(pageIndex+1<pageCount);
  previousPage.setAlpha(previousPage.isEnabled()?1f:.35f);
  nextPage.setAlpha(nextPage.isEnabled()?1f:.35f);
  pageDots.setVisibility(visibility);
  pageDots.setPadding(0,dp(14),0,dp(8));
  int count=Math.min(7,pageCount);
  int active=pageIndex-Math.max(0,Math.min(pageIndex-3,pageCount-count));
  if(pageDots.getChildCount()==count&&pageDots.getTag()!=null&&pageDots.getTag().equals(active))return;
  pageDots.setTag(active);
  pageDots.removeAllViews();
  for(int i=0;i<count;i++){
   View dot=new View(this);
   dot.setBackground(shape(i==active?(dark?0xffffffff:0xff121212):line,4));
   if(i>0)add(pageDots,new View(this),8,1,0);
   add(pageDots,dot,i==active?20:7,7,0);
  }
 }
 private void movePage(int delta){
  int target=pageIndex+delta;
  if(target<0||target>=pageCount)return;
  boolean heroVisible=list.getFirstVisiblePosition()==0&&list.getChildCount()>0;
  int top=heroVisible?list.getChildAt(0).getTop():0;
  pageIndex=target;
  pageId="";
  rebuild(false);
  list.setSelectionFromTop(heroVisible?0:1,top);
  if(power.motion())list.post(()->{
   for(int i=0;i<list.getChildCount();i++){
    View v=list.getChildAt(i);
    if(!(v.getTag() instanceof Holder))continue;
    v.animate().cancel();
    v.setCameraDistance(dp(1000));
    v.setRotationY(delta*9);
    v.setTranslationX(delta*dp(32));
    v.setAlpha(.3f);
    v.animate().rotationY(0).translationX(0).alpha(1).setDuration(350).setInterpolator(new android.view.animation.DecelerateInterpolator()).start();
   }
  });
 }
 private final class ServerList extends ListView {
  private float startX,startY;
  private boolean tracking,swiped;
  ServerList(){super(MainActivity.this);}
  @Override public boolean dispatchTouchEvent(MotionEvent event){
   float x=event.getX(),y=event.getY();
   if(swiped&&event.getActionMasked()!=MotionEvent.ACTION_DOWN)return true;
   switch(event.getActionMasked()){
    case MotionEvent.ACTION_DOWN:
     swiped=false;
     startX=x;
     startY=y;
     tracking=pageCount>1&&pointToPosition((int)x,(int)y)>0;
     break;
    case MotionEvent.ACTION_POINTER_DOWN:
    case MotionEvent.ACTION_CANCEL:
     tracking=false;
     break;
    case MotionEvent.ACTION_MOVE:
     if(Math.abs(y-startY)>dp(24))tracking=false;
     if(tracking&&Math.abs(x-startX)>dp(56)){
      tracking=false;
      swiped=true;
      MotionEvent cancel=MotionEvent.obtain(event);
      cancel.setAction(MotionEvent.ACTION_CANCEL);
      super.dispatchTouchEvent(cancel);
      cancel.recycle();
      movePage(x<startX?1:-1);
      return true;
     }
   }
   return super.dispatchTouchEvent(event);
  }
 }
 private void rebuild(boolean preserve){if(adapter==null)return;if(preserve&&scrollState!=AbsListView.OnScrollListener.SCROLL_STATE_IDLE){pendingRebuild=true;return;}String anchor="";int y=0,index=list.getFirstVisiblePosition();if(preserve&&list.getChildCount()>0){View v=list.getChildAt(0);y=v.getTop();int r=index-1;if(r>=0&&r<rows.size())anchor=rows.get(r).key();}
  rows.clear();
  List<Profile> manual=new ArrayList<>();
  Map<String,List<Profile>> byGroup=new HashMap<>();
  String selected=data==null?"":data.optString("selected");
  String selectedPage="";
  for(Profile p:profiles){
   if(p.group.isEmpty())manual.add(p);
   else byGroup.computeIfAbsent(p.group,key->new ArrayList<>()).add(p);
   if(p.id.equals(selected))selectedPage=p.group.isEmpty()?"manual":p.group;
  }
  List<Row> pages=new ArrayList<>();
  if(!manual.isEmpty())pages.add(new Row("manual","My configs",null,null,manual.size()));
  JSONArray groups=data==null?null:data.optJSONArray("groups");
  if(groups!=null)for(int i=0;i<groups.length();i++){
   JSONObject g=groups.optJSONObject(i);
   if(g!=null)pages.add(new Row(g.optString("id"),g.optString("name"),null,g,0));
  }
  pageCount=pages.size();
  sectionBlock.setVisibility(pageCount==0?View.GONE:View.VISIBLE);
  if(pages.isEmpty()){
   if(data!=null)pageId=null;
   pageIndex=0;
   rows.add(new Row("empty","Your first connection",null,null,0));
  }else{
   String target=pageId==null?selectedPage:pageId;
   pageIndex=Math.min(pageIndex,pageCount-1);
   for(int i=0;i<pageCount;i++)if(pages.get(i).id.equals(target)){pageIndex=i;break;}
   Row page=pages.get(pageIndex);
   if(pageId!=null&&!pageId.isEmpty()&&!pageId.equals(page.id))index=y=0;
   pageId=page.id;
   append(page.id,page.title,page.group==null?manual:byGroup.getOrDefault(page.id,Collections.emptyList()),page.group);
  }
  updatePager();
  adapter.notifyDataSetChanged();if(preserve){int position=index;if(!anchor.isEmpty())for(int i=0;i<rows.size();i++)if(rows.get(i).key().equals(anchor)){position=i+1;break;}list.setSelectionFromTop(Math.min(position,rows.size()),y);}}
 private void append(String id,String title,List<Profile> found,JSONObject group){rows.add(new Row(id,title,null,group,found.size()));if(!collapsed.contains(id))for(Profile p:SpeedRanker.sort(found,results))rows.add(new Row(id,p.name,p,group,0));}
 private TextView groupButton(LinearLayout bar,String label,int iconId,float weight,Runnable run){
  if(bar.getChildCount()>0){
   View divider=new View(this);
   divider.setBackgroundColor(0x20ffffff);
   add(bar,divider,1,29,0);
  }
  int size=getResources().getConfiguration().screenWidthDp<380?11:12;
  TextView button=text(label,size,true,0xffdedfe1);
  button.setGravity(Gravity.CENTER);
  button.setMinimumHeight(dp(60));
  button.setPadding(dp(1),dp(7),dp(1),dp(7));
  Drawable glyph=getDrawable(iconId).mutate();
  glyph.setTint(Color.WHITE);
  glyph.setBounds(0,0,dp(20),dp(20));
  button.setCompoundDrawablePadding(dp(6));
  button.setCompoundDrawables(null,glyph,null,null);
  button.setContentDescription(label);
  button.setBackground(new RippleDrawable(ColorStateList.valueOf(0x26ffffff),null,shape(Color.WHITE,12)));
  button.setFocusable(true);
  button.setOnClickListener(v->run.run());
  // MATCH_PARENT in a wrapping horizontal row would let the short
  // dividers determine the height instead of measuring the captions.
  add(bar,button,0,-2,weight);
  return button;
 }

 private FrameLayout cardAction(int res,String label,Runnable run){
  FrameLayout v=new FrameLayout(this);
  v.setContentDescription(label);
  v.addView(icon(res,ink),new FrameLayout.LayoutParams(dp(21),dp(21),Gravity.CENTER));
  tap(v,12,run);
  return v;
 }
 private final class Adapter extends BaseAdapter {
  public int getCount(){return rows.size();}
  public Object getItem(int n){return rows.get(n);}
  public long getItemId(int n){return n;}
  public int getViewTypeCount(){return 2;}
  public int getItemViewType(int n){return rows.get(n).p==null?0:1;}
  public View getView(int pos,View recycled,ViewGroup parent){
   Row r=rows.get(pos);
   boolean header=r.p==null,empty=r.id.equals("empty");
   Holder h;
   if(recycled==null){
    h=new Holder();
    h.outer=col();
    h.outer.setPadding(0,dp(header?0:6),0,dp(header?12:0));
    LinearLayout panel=col();
    add(h.outer,panel,-1,-2,0);
    h.body=row();
    h.body.setPadding(dp(header?16:14),dp(header?12:8),dp(4),dp(header?12:8));
    if(!header)h.body.setMinimumHeight(dp(68));
    LinearLayout info=panel;
    if(header){
     GradientDrawable surface=new GradientDrawable(GradientDrawable.Orientation.TL_BR,
       new int[]{0xff151619,0xff212327,0xff17181b});
     surface.setCornerRadius(dp(20));
     surface.setStroke(dp(1),0xff414245);
     panel.setBackground(surface);
     LinearLayout overview=row();
     info=col();
     h.globe=new RouteGlobe(MainActivity.this);
     add(overview,info,0,-2,.51f);
     add(overview,h.globe,0,156,.49f);
     add(panel,overview,-1,-2,0);
     h.body.setBackground(new RippleDrawable(ColorStateList.valueOf(0x18888888),null,shape(Color.WHITE,20)));
    }
    LinearLayout labels=col();
    h.title=text("",header?17:15,true,header?Color.WHITE:ink);
    h.title.setMaxLines(header?2:1);
    h.title.setEllipsize(TextUtils.TruncateAt.END);
    h.sub=text("",13,false,header?0xffbebebe:muted);
    h.sub.setMaxLines(header?3:1);
    add(labels,h.title,-1,-2,0);
    gap(labels,4);
    add(labels,h.sub,-1,-2,0);
    add(h.body,labels,0,-2,1);
    if(!header)add(h.body,new Space(MainActivity.this),8,1,0);
    add(info,h.body,-1,-2,0);
    if(header){
     h.body.setOnClickListener(v->{Row cur=h.boundRow;if(cur==null)return;if(cur.id.equals("empty"))addMenu();else{if(!collapsed.add(cur.id))collapsed.remove(cur.id);getPreferences(0).edit().putStringSet("collapsed",new HashSet<>(collapsed)).apply();rebuild(true);}});
     h.quotaBox=col();
     h.quotaBox.setPadding(dp(16),dp(2),dp(4),dp(7));
     h.quotaLabel=text("",13,true,Color.WHITE);
     add(h.quotaBox,h.quotaLabel,-1,-2,0);
     h.track=row();
     h.track.setBackground(shape(0xff505153,99));
     h.fill=new View(MainActivity.this);
     h.fill.setBackground(shape(Color.WHITE,99));
     h.rest=new View(MainActivity.this);
     add(h.track,h.fill,0,6,0);
     add(h.track,h.rest,0,6,1);
     gap(h.quotaBox,7);
     add(h.quotaBox,h.track,-1,6,0);
     add(info,h.quotaBox,-1,-2,0);
     h.route=text("",12,true,0xffafe7cd);
     h.route.setPadding(dp(16),dp(3),dp(4),dp(12));
     h.route.setTextDirection(View.TEXT_DIRECTION_LTR);
     add(info,h.route,-1,-2,0);
     h.actions=row();
     h.actions.setBackground(outlined(0x99101113,0x1affffff,15));
     h.actions.setPadding(dp(3),dp(3),dp(3),dp(3));
     h.smart=groupButton(h.actions,"Smart Connect",R.drawable.ic_bolt,1.36f,()->smartConnect(h.boundRow.id));
     h.smart.setTextColor(Color.WHITE);
     groupButton(h.actions,"Speed Test",R.drawable.ic_speed,1.1f,()->tests(h.boundRow.id));
     h.refresh=groupButton(h.actions,"Update",R.drawable.ic_refresh,.85f,()->{
      Row cur=h.boundRow;
      if(cur!=null&&cur.group!=null)refresh(cur.group);
     });
     h.refresh.setContentDescription("Update subscription");
     h.refreshDivider=h.actions.getChildAt(h.actions.indexOfChild(h.refresh)-1);
     groupButton(h.actions,"Delete",R.drawable.ic_trash,.85f,()->deleteGroup(h.boundRow));
     LinearLayout.LayoutParams barParams=new LinearLayout.LayoutParams(-1,-2);
     barParams.setMargins(dp(10),0,dp(10),dp(10));
     panel.addView(h.actions,barParams);
    }else{
     h.plainBg=new RippleDrawable(ColorStateList.valueOf(0x24888888),outlined(card,dark?0xff555555:line,12),shape(Color.WHITE,12));
     h.selectedBg=new RippleDrawable(ColorStateList.valueOf(0x24888888),shape(ink,12),shape(Color.WHITE,12));
     // MATCH_PARENT values here would consume the weighted name column.
     LinearLayout metrics=col();
     metrics.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);
     h.latency=text("",12,true,ink);
     h.speed=text("",12,true,ink);
     add(metrics,h.latency,-2,-2,0);
     add(metrics,h.speed,-2,-2,0);
     h.speed.setPadding(0,dp(4),0,0);
     h.test=text("Test",12,true,ink);
     h.test.setGravity(Gravity.CENTER);
     h.test.setPadding(dp(10),0,dp(10),0);
     h.test.setMinHeight(dp(44));
     h.test.setCompoundDrawablePadding(dp(5));
     tap(h.test,12,()->{
      Row cur=h.boundRow;
      if(cur!=null&&cur.p!=null)tests("profile:"+cur.p.id);
     });
     add(metrics,h.test,-2,-2,0);
     add(h.body,metrics,-2,-2,0);
     h.more=cardAction(R.drawable.ic_more,"Server actions",()->{if(h.boundRow!=null)details(h.boundRow.p);});
     h.body.setOnClickListener(v->{Row cur=h.boundRow;if(cur!=null&&cur.p!=null&&(data==null||!data.optString("selected").equals(cur.p.id)))edit(d->d.put("selected",cur.p.id),FeedbackPolicy.Event.SELECTED);});
     h.body.setOnLongClickListener(v->h.more.performClick());
    }
    if(!header)add(h.body,h.more,44,44,0);
    h.outer.setTag(h);
    recycled=h.outer;
   }else h=(Holder)recycled.getTag();
   recycled.setAlpha(1f);
   recycled.setTranslationY(0);
   h.boundRow=r;
   String title=r.title;
   if(!header&&title.trim().isEmpty())title=r.p.host.isEmpty()?r.p.protocol.toUpperCase(Locale.ROOT):r.p.host;
   h.title.setText(title);
   if(header)h.title.setMaxLines(empty?2:1);
   if(header){
    int refreshVisibility=r.group==null?View.GONE:View.VISIBLE;
    h.refresh.setVisibility(refreshVisibility);
    h.refreshDivider.setVisibility(refreshVisibility);
    h.refresh.setEnabled(!working);
    h.refresh.setAlpha(working?.4f:1f);
    h.actions.setVisibility(empty?View.GONE:View.VISIBLE);
    h.smart.setEnabled(!working&&(!busy()||state.equals("connected")));
    h.smart.setAlpha(h.smart.isEnabled()?1f:.45f);
    boolean active=false;
    for(Profile profile:profiles){
     if(profile.id.equals(activeId)&&(profile.group.isEmpty()?"manual":profile.group).equals(r.id)){
      active=true;
      break;
     }
    }
    h.route.setText(h.globe.bind(active,routeTimeline));
    h.route.setVisibility(h.route.length()==0?View.GONE:View.VISIBLE);
    h.globe.setVisibility(empty?View.GONE:View.VISIBLE);
    String count=r.id.equals(updating)?"Updating servers…":r.count+(r.count==1?" server":" servers");
    SubMeta meta=SubMeta.fromGroup(r.group);
    String usage=meta.formatUsage();
    String expiry=meta.formatExpiry(System.currentTimeMillis());
    h.sub.setText(empty?"Add a config or subscription to get started.":count+(expiry.isEmpty()?"":" · "+expiry));
    h.body.setContentDescription(empty?r.title:r.title+", "+h.sub.getText()+", "+getString(collapsed.contains(r.id)?R.string.show_servers:R.string.hide_servers));
    h.quotaBox.setVisibility(usage.isEmpty()?View.GONE:View.VISIBLE);
    h.quotaLabel.setText(usage);
    float ratio=meta.usageRatio();
    h.track.setVisibility(ratio<0?View.GONE:View.VISIBLE);
    ((LinearLayout.LayoutParams)h.fill.getLayoutParams()).weight=Math.max(0,ratio);
    ((LinearLayout.LayoutParams)h.rest.getLayoutParams()).weight=Math.max(0,1-ratio);
    h.track.requestLayout();
   }else{
    Profile p=r.p;
    boolean selected=data!=null&&data.optString("selected").equals(p.id);
    int foreground=selected?paper:ink;
    h.title.setTextColor(foreground);
    h.sub.setTextColor(selected?paper:muted);
    JSONObject result=results.get(p.id);
    long ping=result==null||!result.optString("error").isEmpty()?-1:result.optLong("ping",-1);
    String info=facts(p);
    h.sub.setText(p.protocol.toUpperCase(Locale.ROOT));
    double speed=result==null?-1:result.optDouble("mbps",-1);
    boolean hasPing=ping>0;
    boolean hasSpeed=speed>0;
    boolean measured=hasPing||hasSpeed;
    h.latency.setVisibility(hasPing?View.VISIBLE:View.GONE);
    h.speed.setVisibility(hasSpeed?View.VISIBLE:View.GONE);
    h.test.setVisibility(measured?View.GONE:View.VISIBLE);
    h.latency.setTextColor(foreground);
    h.speed.setTextColor(foreground);
    h.latency.setText(hasPing?ping+" ms  ∿":"");
    h.speed.setText(hasSpeed?String.format(Locale.US,"%.1f Mbps  ↓",speed):"");
    if(!measured){
     boolean failed=result!=null&&!result.optString("error").isEmpty();
     h.test.setText(failed?"Retry":"Test");
     h.test.setTextColor(foreground);
     h.test.setEnabled(!working&&(!busy()||state.equals("connected")));
     h.test.setAlpha(h.test.isEnabled()?1f:.52f);
     h.test.setBackground(new RippleDrawable(ColorStateList.valueOf(0x28888888),
       outlined(selected?0x10888888:0x08888888,selected?0x39888888:line,12),shape(Color.WHITE,12)));
     h.test.setContentDescription((failed?"Retry test for ":"Test ")+title);
     Drawable meter=getDrawable(R.drawable.ic_speed).mutate();
     meter.setTint(foreground);
     meter.setBounds(0,0,dp(16),dp(16));
     h.test.setCompoundDrawables(meter,null,null,null);
    }
    h.body.setBackground(selected?h.selectedBg:h.plainBg);
    h.body.setSelected(selected);
    h.body.setContentDescription(title+", "+info+(hasPing?", "+ping+" ms":"")+
      (hasSpeed?", "+String.format(Locale.US,"%.1f Mbps",speed):""));
    h.more.setContentDescription("Actions for "+title);
    ((ImageView)h.more.getChildAt(0)).setColorFilter(foreground);
   }
   return recycled;
  }
 }
 private static final class Holder {
  Row boundRow;
  Drawable plainBg,selectedBg;
  LinearLayout outer,body,quotaBox,track;
  TextView title,sub,latency,quotaLabel,route,speed,smart,test;
  RouteGlobe globe;
  LinearLayout actions;
  TextView refresh;
  View refreshDivider;
  FrameLayout more;View fill,rest;
 }
 private String facts(Profile p){
  JSONObject r=results.get(p.id);
  String proto=p.protocol.toUpperCase(Locale.ROOT);
  if(r==null)return proto+" · Not tested";
  String e=r.optString("error");
  if("HTTP_403".equals(e))return "Test blocked (403) · "+proto;
  if(!e.isEmpty())return "Failed ("+shortError(e)+") · "+proto;
  double speed=r.optDouble("mbps",-1);
  String quality=SpeedRanker.qualityLabel(r);
  StringBuilder b=new StringBuilder();
  if(speed>=0)b.append(String.format(Locale.US,"%.2f Mbps · ",speed));
  if(speed<0&&EngineService.REAL.equals(r.optString("kind")))return b.append("Speed unavailable · ").append(proto).toString();
  if(!quality.isEmpty())b.append(quality).append(" · ");
  return b.append(proto).toString();
 }
 private String shortError(String code){
  if(code==null||code.isEmpty())return "Error";
  switch(code){
   case "TIMEOUT":return "Timeout";
   case "TLS":return "TLS error";
   case "DNS":return "DNS error";
   case "SHORT_SAMPLE":return "Too slow";
   case "RESPONSE":return "Invalid response";
   case "CORE_START":return "Config error";
   case "NETWORK":return "Network error";
   default:return code.startsWith("HTTP_")?"HTTP "+code.substring(5):code;
  }
 }
 private String formatBytes(long bytes){
  if(bytes>=1024*1024)return String.format(Locale.US,"%.2f MiB",bytes/(1024.0*1024.0));
  if(bytes>=1024)return String.format(Locale.US,"%.1f KiB",bytes/1024.0);
  return bytes+" B";
 }
 private String formatTimeAgo(long testedAt){
  if(testedAt<=0)return "";
  long diff=Math.max(0,System.currentTimeMillis()-testedAt);
  long min=diff/60000L;
  if(min<1)return "Just now";
  if(min<60)return min+" min ago";
  long hr=min/60;
  if(hr<24)return hr+" hr ago";
  return (hr/24)+" d ago";
 }
 private void deleteGroup(Row r){String copy=r.group==null?"Delete all manually added configs?":"Delete this subscription and all "+r.count+" configs inside it?";confirm("Delete “"+r.title+"”?",copy+" This cannot be undone.","Delete",()->{if(r.group!=null)edit(d->Catalog.deleteGroup(d,r.id),FeedbackPolicy.Event.DELETED);else edit(d->{JSONArray kept=new JSONArray(),a=d.getJSONArray("profiles");for(int i=0;i<a.length();i++)if(!a.getJSONObject(i).optString("group").isEmpty())kept.put(a.get(i));d.put("profiles",kept);},FeedbackPolicy.Event.DELETED);});}
 private void details(Profile p){sheet(p.name,(b,d)->{
  JSONObject r=results.get(p.id);
  if(r!=null){
   LinearLayout report=col();
   report.setPadding(dp(16),dp(14),dp(16),dp(14));
   report.setBackground(outlined(card,line,16));
   String err=r.optString("error");
   String testKind=EngineService.REAL.equals(r.optString("kind"))||r.optDouble("mbps",-1)>=0?"Real Test":"Real Ping";
   String quality=SpeedRanker.qualityLabel(r);
   String headerLine=testKind+" · "+(err.isEmpty()?(quality.isEmpty()?"Passed":"Passed ("+quality+")"):"Failed");
   if("HTTP_403".equals(err))headerLine=testKind+" · Test blocked";
   else if(err.isEmpty()&&EngineService.REAL.equals(r.optString("kind"))&&r.optDouble("mbps",-1)<0)
    headerLine=testKind+" · Ping only";
   add(report,text(headerLine,15,true,ink),-1,-2,0);
   gap(report,6);
   if(err.isEmpty()){
    StringBuilder lines=new StringBuilder();
    long ping=r.optLong("ping",-1);
    double speed=r.optDouble("mbps",-1);
    long bytes=r.optLong("bytes",0);
    if(ping>=0)lines.append("Real ping: ").append(ping).append(" ms");
    if(r.optLong("loaded",0)>0)lines.append("\nPing during download: ").append(r.optLong("loaded")).append(" ms");
    if(r.optInt("loss",-1)>=0){
     lines.append("\nDNS probe loss: ").append(r.optInt("loss")).append("%");
     if(r.optInt("jitter",-1)>=0)lines.append(" · Jitter: ").append(r.optInt("jitter")).append(" ms");
    }
    if(speed>=0){if(lines.length()>0)lines.append("\n");lines.append(String.format(Locale.US,"Download speed: %.2f Mbps",speed));}
    else if(EngineService.REAL.equals(r.optString("kind")))lines.append("\nDownload speed unavailable");
    if(bytes>0){if(lines.length()>0)lines.append("\n");lines.append("Sampled data: ").append(formatBytes(bytes));}
    String ago=formatTimeAgo(r.optLong("testedAt",0));
    if(!ago.isEmpty()){if(lines.length()>0)lines.append("\n");lines.append("Tested: ").append(ago);}
    add(report,text(lines.toString(),14,false,muted),-1,-2,0);
   }else{
    String ago=formatTimeAgo(r.optLong("testedAt",0));
    String reason="HTTP_403".equals(err)
     ?"The test endpoint denied access. We couldn’t verify this server."
     :message(err);
    String detail=reason+"\nError code: "+err+(ago.isEmpty()?"":"\nTested: "+ago);
    add(report,text(detail,14,false,muted),-1,-2,0);
   }
   add(b,report,-1,-2,0);
   gap(b,14);
  }
  if("ssh".equals(p.protocol)){
   add(b,button("Edit SSH server",R.drawable.ic_edit,true,()->{d.dismiss();sshDialog(p);}),-1,-2,0);
   gap(b,10);
  }
  add(b,button("Copy config JSON (private)",R.drawable.ic_copy,false,()->{d.dismiss();try{String value=Parser.obj("name",p.name,"outbounds",new JSONArray(p.outbounds)).toString();ClipData clip=ClipData.newPlainText("Private Xenet config",value);
   PersistableBundle extras=new PersistableBundle();
   extras.putBoolean(Build.VERSION.SDK_INT>=33?ClipDescription.EXTRA_IS_SENSITIVE:"android.content.extra.IS_SENSITIVE",true);
   clip.getDescription().setExtras(extras);
   ((android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(clip);notice(FeedbackPolicy.message(FeedbackPolicy.Event.PRIVATE_COPIED));}catch(Exception e){notice("Could not copy this config.");}d.dismiss();}),-1,-2,0);
  gap(b,10);
  add(b,button("Delete server",R.drawable.ic_trash,false,()->{
   d.dismiss();
   confirm("Delete server?","Remove “"+p.name+"”? This cannot be undone.","Delete",()->edit(doc->Catalog.deleteProfile(doc,p.id),FeedbackPolicy.Event.DELETED));
  }),-1,-2,0);
 });}
 private void refresh(JSONObject group){if(group==null)return;fetch(group.optString("id"),group.optString("name"),group.optString("url"));}
 private void subscriptionBanner(String value){if(homeNotice!=null)homeNotice.showMessage(value);if(sheetNotice!=null&&currentSheet!=null&&currentSheet.isShowing())notice(value);}
 private void subscriptionChanged(SubscriptionJob.Snapshot s){if(isDestroyed())return;if(s.phase==SubscriptionJob.Phase.RUNNING){working=true;updating=s.id;rebuild(true);subscriptionBanner(SubscriptionFeedback.running());return;}working=false;updating="";rebuild(true);if(s.phase==SubscriptionJob.Phase.SUCCESS){try{apply(s.data);main.post(()->{if(!isDestroyed())subscriptionBanner(SubscriptionFeedback.success(s.count,state.equals("connected")));});}catch(Exception e){subscriptionBanner("Subscription saved, but the server list could not be displayed. Restart Xenet.");}}else subscriptionBanner(SubscriptionFeedback.failure(message(s.error),s.error));SubscriptionJob.acknowledge(s);}
 private void fetch(String id,String name,String url){fetch(id,name,url,false);}
 private void fetch(String id,String name,String url,boolean autoName){if(working||SubscriptionJob.running()){notice("An update is already in progress.");return;}if(busy()&&!state.equals("connected")){notice("Stop the current test before updating.");return;}int proxy=state.equals("connected")?subscriptionProxyPort:0;if(!SubscriptionJob.start(this,id,name,url,proxy,autoName))notice("An update is already in progress.");}
 private void fetchAuto(String url){
  String u=url==null?"":url.trim();
  if(u.isEmpty())return;
  String autoName=Net.autoSubscriptionName(u);
  fetch(UUID.randomUUID().toString(),autoName,u,true);
 }
 private interface SheetBuild {void build(LinearLayout b,Dialog d);}
 private Dialog sheet(String title,SheetBuild build){Dialog d=new Dialog(this);d.requestWindowFeature(Window.FEATURE_NO_TITLE);LinearLayout b=col();b.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);b.setPadding(dp(24),dp(18),dp(24),dp(26));b.setBackground(shape(paper,24));LinearLayout head=row();TextView name=text(title,22,true,ink);name.setMaxLines(3);add(head,name,0,-2,1);add(head,action(R.drawable.ic_close,"Close",d::dismiss),44,44,0);add(b,head,-1,-2,0);gap(b,20);InlineNotice localNotice=new InlineNotice(this,ink,card,line,face(false),false);add(b,localNotice,-1,-2,0);build.build(b,d);ScrollView scroll=new ScrollView(this);scroll.setVerticalScrollBarEnabled(false);scroll.setHorizontalScrollBarEnabled(false);scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);scroll.addView(b);d.setContentView(scroll);d.getWindow().setBackgroundDrawableResource(android.R.color.transparent);d.getWindow().setGravity(Gravity.BOTTOM);d.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);d.show();currentSheet=d;sheetNotice=localNotice;sheetScroll=scroll;d.setOnDismissListener(ignored->{if(currentSheet==d){currentSheet=null;sheetNotice=null;sheetScroll=null;}});d.getWindow().setLayout(-1,-2);scroll.post(()->d.getWindow().setLayout(-1,Math.min(b.getMeasuredHeight(),(int)(root.getHeight()*.88))));return d;}
 private void confirm(String title,String copy,String label,Runnable yes){sheet(title,(b,d)->{add(b,text(copy,16,false,muted),-1,-2,0);gap(b,20);add(b,button(label,0,true,()->{d.dismiss();yes.run();}),-1,-2,0);});}
 private EditText field(String hint,String value,boolean multi){EditText e=new EditText(this);e.setTextSize(16);e.setTypeface(face(false));e.setTextColor(ink);e.setHintTextColor(muted);e.setBackground(outlined(card,line,14));e.setPadding(dp(14),dp(12),dp(14),dp(12));e.setHint(hint);e.setText(value);e.setSingleLine(!multi);e.setTextDirection(View.TEXT_DIRECTION_LTR);e.setFilters(new InputFilter[]{new InputFilter.LengthFilter(262144)});if(multi){e.setMinLines(3);e.setMaxLines(6);}if(Build.VERSION.SDK_INT>=26)e.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);return e;}
 private void addMenu(){
  sheet("Add Config",(b,d)->{
   add(b,settingsCard(R.drawable.ic_copy,"Paste from clipboard","Auto-detects any config or subscription link","AUTO",true,()->{d.dismiss();pasteSmart();}),-1,-2,0);
   gap(b,10);
   add(b,settingsCard(R.drawable.ic_link,"Subscription","Add links, manage subscriptions & auto-update",null,false,()->{d.dismiss();subscriptionsManager();}),-1,-2,0);
   gap(b,10);
   add(b,settingsCard(R.drawable.ic_bolt,"Add SSH config","Enter host, port, username & password manually",null,false,()->{d.dismiss();sshDialog(null);}),-1,-2,0);
   gap(b,10);
   add(b,settingsCard(R.drawable.ic_qr,"QR code","Scan with camera or pick an image from gallery",null,false,()->{d.dismiss();startActivityForResult(new Intent(this,ScanActivity.class),4);}),-1,-2,0);
  });
 }
 private void subscriptionsManager(){
  int autoHours=8;
  try{autoHours=new ConnectionOptions(data==null?null:data.optJSONObject("options")).subAutoUpdateHours;}catch(Exception ignored){}
  final int currentAuto=autoHours;
  sheet("Subscriptions",(b,d)->{
   add(b,button("Add Subscription",R.drawable.ic_link,true,()->{d.dismiss();subscription("","",null);}),-1,-2,0);
   gap(b,12);
   add(b,settingsCard(
    R.drawable.ic_refresh,
    "Auto-Update Schedule",
    currentAuto>0?"Active · "+SubAutoUpdater.label(currentAuto):"Off · manual updates only",
    SubAutoUpdater.badge(currentAuto),
    currentAuto>0,
    ()->{d.dismiss();editSubAutoUpdate(currentAuto);}
   ),-1,-2,0);
   gap(b,16);
   JSONArray groups=data==null?null:data.optJSONArray("groups");
   if(groups==null||groups.length()==0){
    LinearLayout empty=settingGroup(b);
    add(empty,text("No subscriptions yet",15.5f,true,ink),-1,-2,0);
    gap(empty,4);
    add(empty,text("Tap Add Subscription above, or copy a link and use Paste from clipboard.",13.5f,false,muted),-1,-2,0);
    return;
   }
   add(b,text("YOUR SUBSCRIPTIONS ("+groups.length()+")",12,true,muted),-1,-2,0);
   gap(b,10);
   for(int i=0;i<groups.length();i++){
    JSONObject g=groups.optJSONObject(i);
    if(g==null)continue;
    final String gid=g.optString("id");
    final String gname=g.optString("name","Subscription");
    final String gurl=g.optString("url","");
    int srvCount=0;
    for(Profile p:profiles)if(gid.equals(p.group))srvCount++;
    SubMeta meta=SubMeta.fromGroup(g);
    String metaText=meta.hasAny()?(" · "+meta.formatSummary(System.currentTimeMillis())):"";
    LinearLayout box=col();box.setPadding(dp(14),dp(12),dp(14),dp(12));box.setBackground(outlined(card,line,16));
    LinearLayout top=row();
    LinearLayout info=col();
    add(info,text(gname,15.5f,true,ink),-1,-2,0);
    gap(info,3);
    TextView subLine=text(srvCount+(srvCount==1?" server":" servers")+metaText,12.5f,false,muted);subLine.setMaxLines(2);
    add(info,subLine,-1,-2,0);
    gap(info,2);
    TextView urlLine=text(Net.subscriptionHost(gurl),13f,false,muted);urlLine.setMaxLines(1);urlLine.setEllipsize(TextUtils.TruncateAt.MIDDLE);
    add(info,urlLine,-1,-2,0);
    add(top,info,0,-2,1);
    add(box,top,-1,-2,0);
    gap(box,10);
    LinearLayout acts=row();
    add(acts,action(R.drawable.ic_refresh,"Update subscription",()->{d.dismiss();fetch(gid,gname,gurl);}),48,48,0);
    add(acts,new View(this),8,1,0);
    add(acts,action(R.drawable.ic_edit,"Edit subscription",()->{d.dismiss();subscription(gname,gurl,gid);}),48,48,0);
    add(acts,new View(this),8,1,0);
    add(acts,action(R.drawable.ic_trash,"Delete subscription",()->{d.dismiss();confirm("Delete “"+gname+"”?","Remove this subscription and all its servers? This cannot be undone.","Delete",()->edit(x->Catalog.deleteGroup(x,gid),FeedbackPolicy.Event.DELETED));}),48,48,0);
    add(box,acts,-1,-2,0);
    add(b,box,-1,-2,0);
    if(i<groups.length()-1)gap(b,10);
   }
  });
 }
 private void sshDialog(Profile existing){
  String initName="",initHost="",initPort="22",initUser="",initPass="",initSni="";
  JSONObject origSettings=null;
  if(existing!=null){
   initName=existing.name;initHost=existing.host;initPort=existing.port>0?String.valueOf(existing.port):"22";
   try{origSettings=new JSONArray(existing.outbounds).getJSONObject(0).optJSONObject("settings");}catch(Exception ignored){}
   if(origSettings!=null){
    if(initHost.isEmpty())initHost=origSettings.optString("address","");
    initUser=origSettings.optString("user","");
    initPass=origSettings.optString("password","");
    initSni=origSettings.optString("sni","");
   }
  }
  final JSONObject preserved=origSettings;
  final String fName=initName,fHost=initHost,fPort=initPort,fUser=initUser,fPass=initPass,fSni=initSni;
  sheet(existing==null?"Add SSH server":"Edit SSH server",(b,d)->{
   EditText name=field("Server name (optional)",fName,false);
   EditText host=field("Host / IP (e.g. 1.2.3.4)",fHost,false);
   EditText port=field("Port (default 22)",fPort,false);port.setInputType(InputType.TYPE_CLASS_NUMBER);
   EditText user=field("Username",fUser,false);
   EditText pass=field("Password",fPass,false);pass.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);
   EditText sni=field("SNI (optional, for SSH-SSL)",fSni,false);
   int savedGateway=preserved==null?0:preserved.optInt("udpgwPort",0);
   EditText gateway=field("UDP gateway port (optional)",savedGateway>0?String.valueOf(savedGateway):"",false);
   gateway.setInputType(InputType.TYPE_CLASS_NUMBER);
   add(b,name,-1,-2,0);gap(b,10);
   add(b,host,-1,-2,0);gap(b,10);
   add(b,port,-1,-2,0);gap(b,10);
   add(b,user,-1,-2,0);gap(b,10);
   add(b,pass,-1,-2,0);gap(b,10);
   add(b,sni,-1,-2,0);gap(b,10);
   add(b,gateway,-1,-2,0);gap(b,6);
   add(b,text("For UDP calls, enter the BadVPN UDPGW port supplied by your SSH provider. Leave blank for TCP only.",13,false,muted),-1,-2,0);gap(b,16);
   add(b,button(existing==null?"Save SSH server":"Save changes",0,true,()->{
    String h=host.getText().toString().trim(),pt=port.getText().toString().trim(),u=user.getText().toString().trim(),pw=pass.getText().toString(),nm=name.getText().toString().trim(),sniVal=sni.getText().toString().trim();
    if(pt.isEmpty())pt="22";
    try{
     int pNum=Parser.port(pt);
     String existingKey=preserved==null?"":preserved.optString("privateKey","");
     if(h.isEmpty()||u.isEmpty()||(pw.isEmpty()&&existingKey.isEmpty())){notice("Fill in host, username, and password.");return;}
     JSONObject set=Parser.obj("address",h,"port",pNum,"user",u,"password",pw);
     if(!sniVal.isEmpty())set.put("sni",sniVal);
     String gatewayText=gateway.getText().toString().trim();
     if(!gatewayText.isEmpty())set.put("udpgwPort",Parser.port(gatewayText));
     if(preserved!=null){
      if(!existingKey.isEmpty())set.put("privateKey",existingKey);
      if(!preserved.optString("passphrase","").isEmpty())set.put("passphrase",preserved.optString("passphrase"));
     }
     JSONObject out=Parser.obj("protocol","ssh","tag","proxy","settings",set);
     String id=existing!=null?existing.id:UUID.randomUUID().toString();
     String grp=existing!=null?existing.group:"";
     Profile prof=new Profile(id,grp,nm.isEmpty()?("SSH · "+h):nm,h,pNum,"ssh",Parser.arr(out).toString());
     d.dismiss();
     if(existing!=null){
      edit(x->Store.updateProfile(x,prof),FeedbackPolicy.Event.CONNECTION_SAVED);
     }else{
      edit(x->Store.append(x,Collections.singletonList(prof)),FeedbackPolicy.Event.IMPORTED);
     }
    }catch(Exception e){notice("Check host and port number.");}
   }),-1,-2,0);
  });
 }
 private void pasteSmart(){
  android.content.ClipboardManager c=(android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);
  String value=(c!=null&&c.hasPrimaryClip()&&c.getPrimaryClip().getItemCount()>0)?c.getPrimaryClip().getItemAt(0).coerceToText(this).toString().trim():"";
  if(value.isEmpty()){notice("Copy a config or subscription link first.");return;}
  incoming(value);
 }
 private void incoming(String raw){
  String value=raw==null?"":raw.trim();
  if(value.isEmpty()){notice("No config found.");return;}
  if((value.startsWith("https://")||value.startsWith("http://"))&&!value.contains("\n")){
   fetchAuto(value);
   return;
  }
  if(value.length()>262144){notice("This config is too large.");return;}
  try{
   List<Profile> parsed=Parser.batch(value,"");
   if(!parsed.isEmpty()){
    edit(x->Store.append(x,parsed),FeedbackPolicy.Event.IMPORTED);
    return;
   }
  }catch(Exception ignored){}
  notice("Could not recognize a valid config or subscription link.");
 }
 private void subscription(String initName,String initUrl,String editId){
  final boolean editing=editId!=null&&!editId.isEmpty();
  sheet(editing?"Edit subscription":"Add subscription",(b,d)->{
   EditText name=field("Subscription name (optional)",initName==null?"":initName,false);
   EditText url=field("https://…",initUrl==null?"":initUrl,false);
   url.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_URI|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
   if(Build.VERSION.SDK_INT>=26)url.setImeOptions(android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
   add(b,name,-1,-2,0);gap(b,12);
   add(b,url,-1,-2,0);gap(b,12);
   add(b,text("Leave the name blank to pick one automatically from the subscription link.",13.5f,false,muted),-1,-2,0);gap(b,16);
   add(b,button(editing?"Save & update":"Add subscription",0,true,()->{
    String u=url.getText().toString().trim(),n=name.getText().toString().trim();
    try{Net.subscriptionUrl(u);}catch(IllegalArgumentException invalid){
     url.setError("Enter an HTTP or HTTPS link without a username or password.");
     url.requestFocus();return;
    }
    boolean auto=n.isEmpty();
    String targetId=editing?editId:UUID.randomUUID().toString();
    String targetName=auto?Net.autoSubscriptionName(u):n;
    d.dismiss();
    fetch(targetId,targetName,u,auto);
   }),-1,-2,0);
  });
 }
 private void tests(String scope){
  boolean individual=scope.startsWith("profile:");
  sheet(individual?"Test server":"Connection tests",(b,d)->{
   if(busy()){
    boolean connected=state.equals("connected");
    String reason=connected?"Disconnect Xenet before measuring a different route.":"A test or connection is already in progress.";
    add(b,text(reason,15,false,muted),-1,-2,0);
    gap(b,16);
    add(b,button(connected?"Disconnect":"Stop",R.drawable.ic_power,true,()->{d.dismiss();stop();}),-1,-2,0);
    return;
   }
   String target=individual?"this server":"servers in this group";
   add(b,text("Real Ping checks delay for "+target+". Real Test also measures download speed.",15,false,muted),-1,-2,0);
   gap(b,16);
   add(b,button("Real Ping",R.drawable.ic_speed,false,()->{d.dismiss();beginTest(EngineService.PING,scope);}),-1,-2,0);
   gap(b,10);
   add(b,button("Real Test",R.drawable.ic_speed,true,()->{d.dismiss();beginTest(EngineService.REAL,scope);}),-1,-2,0);
  });
 }
 private void beginTest(String type,String scope){if(!canEdit())return;int n=0;for(Profile p:profiles)if(p.inScope(scope))n++;if(n==0){notice("Add a server first.");return;}Runnable run=()->{for(Profile p:profiles)if(p.inScope(scope)){collapsed.remove(p.group.isEmpty()?"manual":p.group);results.remove(p.id);}rebuild(true);permission(()->command(type,"",scope));};if(type.equals(EngineService.REAL))confirm("Start Real Test?",(n==1?"Tests this server. ":"Tests all "+n+" servers in this group, one at a time. ")+"Each server runs a real proxy ping followed by up to 2 MiB (or 4 seconds) of download sampling. Results are saved until you re-test or update the subscription. Disconnect other VPNs first. Tap the main button to stop.","Start test",run);else run.run();}
 private String appVersion(){try{return getPackageManager().getPackageInfo(getPackageName(),0).versionName;}catch(Exception e){return "unknown";}}
 private TextView updateBadge;
 private String availableVersion="";
 private boolean checkOnEntry;
 private long nextUpdateCheck;
 private int updateRequest;
 private void showUpdateBadge(String version){
  availableVersion=version;
  updateBadge.setVisibility(version.isEmpty()?View.GONE:View.VISIBLE);
  updateBadge.setContentDescription("Xenet "+version+" available. Show update instructions.");
 }
 private void checkEntryUpdate(){
  if(!checkOnEntry||(!"idle".equals(state)&&!"connected".equals(state)))return;
  if("connected".equals(state)&&subscriptionProxyPort<=0)return;
  checkOnEntry=false;
  if(SystemClock.elapsedRealtime()<nextUpdateCheck)return;
  nextUpdateCheck=SystemClock.elapsedRealtime()+60000L;
  final int request=++updateRequest;
  final int proxy="connected".equals(state)?subscriptionProxyPort:0;
  final String current=appVersion();
  new Thread(()->{
   UpdateChecker.Result result=UpdateChecker.check(current,proxy);
   main.post(()->{
    if(!isDestroyed()&&request==updateRequest&&result.ok){
     nextUpdateCheck=SystemClock.elapsedRealtime()+900000L;
     showUpdateBadge(result.updateAvailable?result.latestVersion:"");
    }
   });
  },"Xenet-release-check").start();
 }
 private void updateGuide(){
  confirm("Update available","Xenet "+availableVersion+" is ready. Open Settings and choose Check for Updates. Review the changes, tap Download update, then Install update.","Open Settings",()->settings(true));
 }
 private void settings(){settings(false);}
 private void settings(boolean guide){sheet("Settings",(b,d)->{add(b,text("APPEARANCE",12,true,muted),-1,-2,0);gap(b,10);LinearLayout choices=row();add(choices,button("Light",R.drawable.ic_sun,!dark,()->setTheme(false,d)),0,-2,1);add(choices,new View(this),10,1,0);add(choices,button("Dark",R.drawable.ic_moon,dark,()->setTheme(true,d)),0,-2,1);add(b,choices,-1,-2,0);gap(b,20);add(b,text("TOOLS & CONNECTION",12,true,muted),-1,-2,0);gap(b,10);add(b,settingsCard(R.drawable.ic_speed,"Internet & VPN Speed Test","Cloudflare ping, jitter, download & upload",null,false,()->{d.dismiss();openDiagnostics();}),-1,-2,0);gap(b,10);add(b,settingsCard(R.drawable.ic_grid,"App Routing","Choose which apps use or bypass VPN",null,false,()->{d.dismiss();startActivityForResult(new Intent(this,AppRoutingActivity.class),12);}),-1,-2,0);gap(b,10);add(b,settingsCard(R.drawable.ic_sliders,"Connection Settings","Routing, DNS, MTU, Mux, Fragment & Auto-Update",null,false,()->{d.dismiss();connectionSettings();}),-1,-2,0);gap(b,10);
  boolean available=!availableVersion.isEmpty();
  View updateCard=settingsCard(R.drawable.ic_refresh,"Check for Updates",available?availableVersion+" available":"Current version: v"+appVersion(),available?"NEW":"CHECK",available,()->{d.dismiss();checkForUpdates();});
  add(b,updateCard,-1,-2,0);
  if(guide)updateCard.post(()->{
   if(d.isShowing()&&currentSheet==d&&sheetScroll!=null){
    updateCard.setFocusableInTouchMode(true);updateCard.requestFocus();
    sheetScroll.smoothScrollTo(0,updateCard.getTop());
   }
  });
  gap(b,16);add(b,text("Xenet v"+appVersion(),13,false,muted),-1,-2,0);});}
 private void checkForUpdates(){
  checkOnEntry=false;updateRequest++;
  notice("Checking GitHub for updates…");
  final String cur=appVersion();
  final int proxy=state.equals("connected")?subscriptionProxyPort:0;
  io.execute(()->{
   UpdateChecker.Result res=UpdateChecker.check(cur,proxy);
   boolean cached=res.updateAvailable&&UpdateChecker.cached(getApplicationContext(),res);
   main.post(()->{
    if(isDestroyed())return;
    if(!res.ok){
     notice("Could not check for updates ("+res.error+").");
     return;
    }
    nextUpdateCheck=SystemClock.elapsedRealtime()+900000L;
    showUpdateBadge(res.updateAvailable?res.latestVersion:"");
    if(!res.updateAvailable){
     notice("Xenet v"+cur+" is already up to date.");
     return;
    }
    sheet("Update Available",(b,d)->{
     add(b,text("v"+cur+"  →  "+res.latestVersion,18,true,ink),-1,-2,0);
     gap(b,14);add(b,text("WHAT’S NEW",12,true,muted),-1,-2,0);gap(b,6);
     TextView notes=text(res.notes.isEmpty()?"No release notes provided.":res.notes.replaceAll("(?m)^#{1,6} +",""),15,false,ink);
     notes.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG);
     ScrollView details=new ScrollView(this);details.addView(notes);details.setNestedScrollingEnabled(true);
     add(b,details,-1,180,0);gap(b,12);
     if(res.asset.isEmpty()){
      add(b,text("Verified APK unavailable. Check back later.",14,false,muted),-1,-2,0);
      add(b,button("View release",0,true,()->openUrl(res.releaseUrl)),-1,-2,0);
     }else{
      TextView status=text(String.format(Locale.US,"%.1f MB • Android",res.size/1e6),14,false,muted);
      add(b,status,-1,-2,0);
      ProgressBar bar=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
      add(b,bar,-1,16,0);gap(b,8);
      View install=button("Install update",0,true,()->{
       try{
        status.setText(UpdateProvider.install(this)?getString(R.string.update_confirm):getString(R.string.update_allow));
       }catch(Exception e){status.setText(getString(R.string.update_installer));}
      });
      install.setVisibility(View.GONE);
      View[] download=new View[1];
      download[0]=button("Download update",0,true,()->{
       download[0].setVisibility(View.GONE);bar.setProgress(0);status.setText(getString(R.string.update_starting));
       int port=state.equals("connected")?subscriptionProxyPort:0;
       io.execute(()->{
        try{
         UpdateChecker.download(getApplicationContext(),res,port,n->main.post(()->{
          bar.setProgress(n);status.setText(n==100?getString(R.string.update_checking):getString(R.string.update_percent,n));
         }));
         main.post(()->{if(d.isShowing()){status.setText(getString(R.string.update_verified));install.setVisibility(View.VISIBLE);}});
        }catch(Exception e){
         main.post(()->{if(d.isShowing()){status.setText(getString(R.string.update_failed));download[0].setVisibility(View.VISIBLE);}});
        }
       });
      });
      if(cached){
       download[0].setVisibility(View.GONE);install.setVisibility(View.VISIBLE);
       status.setText(getString(R.string.update_verified));bar.setProgress(100);
      }
      add(b,download[0],-1,-2,0);add(b,install,-1,-2,0);
     }
     gap(b,10);
     add(b,button("Later",0,false,d::dismiss),-1,-2,0);
    });
   });
  });
 }
 private String pendingSmartMode=SmartSelector.DAILY;
 private void smartConnect(String scope){
  if(!state.equals("connected")&&!canEdit())return;
  if(working){notice("Wait for the subscription update to finish.");return;}
  sheet("Smart Connect",(box,dialog)->{
   add(box,text("Everyday favors a stable response while downloading. Maximum speed compares longer downloads and uses more data.",16,false,muted),-1,-2,0);
   gap(box,16);
   add(box,button("Everyday",R.drawable.ic_bolt,true,()->{dialog.dismiss();prepareSmart(scope,SmartSelector.DAILY);}),-1,-2,0);
   gap(box,10);
   add(box,button("Maximum speed",R.drawable.ic_speed,false,()->{dialog.dismiss();prepareSmart(scope,SmartSelector.SPEED);}),-1,-2,0);
  });
 }
 private void prepareSmart(String scope,String mode){
  pendingSmartMode=mode;
  int n=0;for(Profile p:profiles)if(p.inScope(scope))n++;
  if(n==0){notice("Add a server first.");return;}
  if(!getSharedPreferences("xenet-controls",0).getBoolean("consent",false)){
   confirm("Before connecting","Xenet routes other apps through your selected server. Engine connections bypass the tunnel to avoid loops. Subscription updates use the active Xenet proxy when available; otherwise they connect directly. Only use trusted servers. This experimental build has not passed security or leak audits.","Continue",()->{getSharedPreferences("xenet-controls",0).edit().putBoolean("consent",true).apply();prepareSmart(scope,mode);});
   return;
  }
  pendingSmartScope=scope;
  if(state.equals("connected")){launchSmartConnect(scope);return;}
  permission(()->{
   Intent i=VpnService.prepare(this);
   if(i!=null)startActivityForResult(i,5);
   else launchSmartConnect(scope);
  });
 }
 private void launchSmartConnect(String scope){
  command(EngineService.SMART,pendingSmartMode,scope);
 }
 private void openDiagnostics(){
  boolean vpnOn=state.equals("connected")&&subscriptionProxyPort>0;
  Intent i=new Intent(this,SpeedTestActivity.class)
   .putExtra(SpeedTestActivity.EXTRA_VPN_CONNECTED,vpnOn)
   .putExtra(SpeedTestActivity.EXTRA_PROXY_PORT,vpnOn?subscriptionProxyPort:0)
   .putExtra(SpeedTestActivity.EXTRA_SERVER_NAME,vpnOn?activeName:"");
  startActivity(i);
 }
 private void setTheme(boolean value,Dialog d){d.dismiss();if(dark!=value)toggleTheme();settings();}
 private View settingsCard(int iconRes,String title,String subtitle,String badge,boolean highlight,Runnable onClick){
  LinearLayout box=row();box.setPadding(dp(14),dp(14),dp(14),dp(14));
  int fill=highlight?(dark?0xff2a2a2a:0xffe7e7e7):card;
  int stroke=highlight?(dark?0xff7e7e7e:0xff939393):line;
  int accent=highlight?(dark?0xffffffff:0xff121212):ink;
  box.setBackground(outlined(fill,stroke,18));
  FrameLayout icBox=new FrameLayout(this);
  icBox.setBackground(shape(highlight?(dark?0xff2c2c2c:0xffe1e1e1):(dark?0xff2b2b2b:0xfff4f4f4),12));
  icBox.addView(icon(iconRes,accent),new FrameLayout.LayoutParams(dp(20),dp(20),Gravity.CENTER));
  add(box,icBox,40,40,0);
  add(box,new View(this),12,1,0);
  LinearLayout texts=col();
  add(texts,text(title,15.5f,true,ink),-1,-2,0);
  if(subtitle!=null&&!subtitle.isEmpty()){gap(texts,3);TextView s=text(subtitle,13,false,muted);s.setMaxLines(2);add(texts,s,-1,-2,0);}
  add(box,texts,0,-2,1);
  add(box,new View(this),8,1,0);
  if(badge!=null&&!badge.isEmpty()){
   TextView b=text(badge,12,true,highlight?(dark?0xff000000:Color.WHITE):ink);
   b.setPadding(dp(11),dp(6),dp(11),dp(6));
   b.setBackground(shape(highlight?accent:(dark?0xff333333:0xffededed),10));
   add(box,b,-2,-2,0);
  }else{
   add(box,icon(R.drawable.ic_right,muted),18,18,0);
  }
  tap(box,18,onClick);
  return box;
 }
 private LinearLayout settingGroup(LinearLayout parent){
  LinearLayout box=col();box.setPadding(dp(16),dp(14),dp(16),dp(16));box.setBackground(outlined(card,line,18));
  add(parent,box,-1,-2,0);
  return box;
 }
 private TextView text(String value,float size,boolean bold,int color){TextView t=new TextView(this);t.setText(value);t.setTextSize(size);t.setTypeface(face(bold));t.setTextColor(color);t.setIncludeFontPadding(false);t.setLineSpacing(0,1.15f);t.setGravity(Gravity.CENTER_VERTICAL);return t;}
 private Spinner optionPicker(LinearLayout b,String label,String[] values,int selected){add(b,text(label,15,true,ink),-1,-2,0);gap(b,8);Spinner picker=new Spinner(this);ArrayAdapter<String> items=new ArrayAdapter<String>(this,android.R.layout.simple_spinner_item,values){@Override public View getView(int position,View convert,ViewGroup parent){LinearLayout selected=row();selected.setPadding(dp(14),dp(12),dp(14),dp(12));selected.setMinimumHeight(dp(52));TextView t=text(getItem(position),15,true,ink);MainActivity.this.add(selected,t,0,-2,1);ImageView arrow=icon(R.drawable.ic_right,muted);arrow.setRotation(90);MainActivity.this.add(selected,arrow,18,18,0);return selected;}@Override public View getDropDownView(int position,View convert,ViewGroup parent){TextView t=text(getItem(position),15,false,ink);t.setBackgroundColor(card);t.setPadding(dp(14),dp(14),dp(14),dp(14));t.setMinHeight(dp(50));return t;}};picker.setAdapter(items);picker.setBackground(outlined(paper,line,14));picker.setSelection(selected);add(b,picker,-1,-2,0);return picker;}
 private Switch styledSwitch(String title,boolean checked){
  Switch s=new Switch(this);s.setText(title);s.setTextColor(ink);s.setTextSize(15.5f);s.setTypeface(face(true));s.setChecked(checked);s.setMinHeight(dp(46));
  if(s.getThumbDrawable()!=null)s.getThumbDrawable().mutate().setColorFilter(ink,PorterDuff.Mode.SRC_IN);
  if(s.getTrackDrawable()!=null)s.getTrackDrawable().mutate().setColorFilter(line,PorterDuff.Mode.SRC_IN);
  return s;
 }
 private void connectionSettings(){
  ConnectionOptions o;
  try{o=new ConnectionOptions(data==null?null:data.optJSONObject("options"));}catch(Exception e){try{o=ConnectionOptions.defaults();}catch(Exception ignored){return;}}
  final int autoHours=o.subAutoUpdateHours;
  final String routeSub=(o.bypassLan?"LAN Direct":"All IPs")+" · "+(o.bypassIran?"Iran Direct":"Iran VPN")+" · Sniffing "+(o.sniffing?"On":"Off")+" · "+o.domainStrategy;
  final String netSub="DNS "+o.dns+" · MTU "+(o.autoMtu?"Auto":o.mtu)+" · IPv6 "+(o.ipv6?"On":"Off")+(o.tcpFastOpen?" · TFO":"");
  final String muxSub="Mux "+(o.mux.equals("on")?"On ("+o.concurrency+")":o.mux.equals("off")?"Off":"Config")+" · Fragment "+(o.fragment.equals("tlshello")?"On ("+o.fragmentSize+")":"Config");
  final String recSub="Auto-reconnect "+(o.reconnect?"On":"Off")+" · "+o.retryCount+" retries · "+(o.pingTimeout/1000)+"s ("+o.pingUrl+")";
  sheet("Connection settings",(b,d)->{
   add(b,settingsCard(
    R.drawable.ic_refresh,
    "Auto-Update Subscriptions",
    autoHours>0?"Active · "+SubAutoUpdater.label(autoHours)+" in background & on launch":"Off · Tap to choose automatic update interval",
    SubAutoUpdater.badge(autoHours),
    autoHours>0,
    ()->{d.dismiss();editSubAutoUpdate(autoHours);}
   ),-1,-2,0);
   gap(b,16);
   add(b,text("CONNECTION & ROUTING",12,true,muted),-1,-2,0);
   gap(b,10);
   add(b,settingsCard(R.drawable.ic_grid,"Routing & Bypass",routeSub,null,false,()->{d.dismiss();editConnectionSection(3);}),-1,-2,0);
   gap(b,10);
   add(b,settingsCard(R.drawable.ic_globe,"Network & DNS",netSub,null,false,()->{d.dismiss();editConnectionSection(0);}),-1,-2,0);
   gap(b,10);
   add(b,settingsCard(R.drawable.ic_sliders,"Mux & Fragment",muxSub,null,false,()->{d.dismiss();editConnectionSection(1);}),-1,-2,0);
   gap(b,10);
   add(b,settingsCard(R.drawable.ic_speed,"Recovery & Ping",recSub,null,false,()->{d.dismiss();editConnectionSection(2);}),-1,-2,0);
   gap(b,18);
   add(b,button("Restore connection defaults",0,false,()->{if(!canEdit())return;d.dismiss();edit(x->{ConnectionOptions current=new ConnectionOptions(x.optJSONObject("options"));x.put("options",ConnectionOptions.defaults().json().put("appMode",current.appMode).put("packages",new JSONArray(current.packages)));},FeedbackPolicy.Event.DEFAULTS_RESTORED);}),-1,-2,0);
  });
 }
 private void editSubAutoUpdate(int currentHours){
  final int[] values={0,1,3,6,8,12,24};
  final String[] labels={"Off · manual updates only","Every 1 hour","Every 3 hours","Every 6 hours","Every 8 hours · default","Every 12 hours","Every 24 hours"};
  int sel=4;
  for(int i=0;i<values.length;i++)if(values[i]==currentHours){sel=i;break;}
  final int initial=sel;
  sheet("Auto-Update Subscriptions",(b,d)->{
   LinearLayout g=settingGroup(b);
   Spinner interval=optionPicker(g,"Update interval",labels,initial);
   gap(g,8);
   add(g,text("Automatically refreshes all subscription links in the background and when you open Xenet.",13,false,muted),-1,-2,0);
   gap(b,18);
   add(b,button("Save schedule",0,true,()->{
    int chosen=values[interval.getSelectedItemPosition()];
    try{saveConnectionPatch(Parser.obj("subAutoUpdateHours",chosen),d);}catch(Exception e){showError(e);}
   }),-1,-2,0);
  });
 }
 private int index(String[] a,String value){int i=java.util.Arrays.asList(a).indexOf(value);return i<0?0:i;}
 private void saveConnectionPatch(JSONObject patch,Dialog d){if(!canEdit())return;d.dismiss();edit(x->x.put("options",ConnectionOptions.merge(x.optJSONObject("options"),patch)),FeedbackPolicy.Event.CONNECTION_SAVED);}
 private void selection(Spinner picker,Runnable change){picker.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){public void onItemSelected(AdapterView<?> a,View v,int i,long id){change.run();}public void onNothingSelected(AdapterView<?> a){}});}
 private void editConnectionSection(int section){try{ConnectionOptions o=new ConnectionOptions(data==null?null:data.optJSONObject("options"));String secTitle=section==0?"Network & DNS":section==1?"Mux & Fragment":section==2?"Recovery & Ping":"Routing & Bypass";sheet(secTitle,(b,d)->{
  if(section==3){
   LinearLayout g1=settingGroup(b);
   Switch lan=styledSwitch("Bypass LAN & Private IPs",o.bypassLan);
   add(g1,lan,-1,-2,0);
   gap(g1,6);add(g1,text("Keep local Wi-Fi routers, printers, and private network addresses direct.",13,false,muted),-1,-2,0);
   gap(b,12);
   LinearLayout g2=settingGroup(b);
   Switch iran=styledSwitch("Bypass Iran Sites (.ir)",o.bypassIran);
   add(g2,iran,-1,-2,0);
   gap(g2,6);add(g2,text("Route Iranian websites & local banking directly without VPN.",13,false,muted),-1,-2,0);
   gap(b,12);
   LinearLayout g3=settingGroup(b);
   Switch sniff=styledSwitch("Protocol Sniffing",o.sniffing);
   add(g3,sniff,-1,-2,0);
   gap(g3,10);
   String[] strats={"AsIs","IPIfNonMatch","IPOnDemand"};
   Spinner strat=optionPicker(g3,"Domain Strategy",new String[]{"AsIs · default (fastest)","IPIfNonMatch · resolve if unmatched","IPOnDemand · resolve for IP rules"},index(strats,o.domainStrategy));
   gap(b,18);
   add(b,button("Save routing settings",0,true,()->{try{saveConnectionPatch(Parser.obj("bypassLan",lan.isChecked(),"bypassIran",iran.isChecked(),"sniffing",sniff.isChecked(),"domainStrategy",strats[strat.getSelectedItemPosition()]),d);}catch(Exception e){showError(e);}}),-1,-2,0);
  }else if(section==0){
   String[] servers={"1.1.1.1","8.8.8.8","9.9.9.9","94.140.14.14","77.88.8.8"};
   int[] mtus={1400,1280,1360,1400,1500};
   int mtuIdx=o.autoMtu?0:o.mtu==1280?1:o.mtu==1360?2:o.mtu==1500?4:3;
   LinearLayout g1=settingGroup(b);
   Spinner dns=optionPicker(g1,"Tunnel DNS",new String[]{"Cloudflare · 1.1.1.1","Google · 8.8.8.8","Quad9 · 9.9.9.9","AdGuard · 94.140.14.14","Yandex · 77.88.8.8"},index(servers,o.dns));
   gap(g1,8);add(g1,text("DNS server used for apps inside the VPN tunnel.",13,false,muted),-1,-2,0);
   gap(b,12);
   LinearLayout g2=settingGroup(b);
   Spinner mtu=optionPicker(g2,"Packet size (MTU)",new String[]{"Auto · adapt to network","1280 · mobile","1360 · balanced","1400 · fixed","1500 · standard"},mtuIdx);
   gap(g2,12);
   Switch ipv6=styledSwitch("IPv6 Routing",o.ipv6);
   add(g2,ipv6,-1,-2,0);
   gap(g2,6);add(g2,text("Turn off IPv6 if your server only supports IPv4.",13,false,muted),-1,-2,0);
   gap(b,12);
   LinearLayout g3=settingGroup(b);
   Spinner keep=optionPicker(g3,"TCP Keep-Alive",new String[]{"Use config settings","On · keep idle connections alive"},o.keepAlive.equals("on")?1:0);
   gap(g3,10);
   Switch tfo=styledSwitch("TCP Fast Open",o.tcpFastOpen);
   add(g3,tfo,-1,-2,0);
   gap(b,18);
   add(b,button("Save network settings",0,true,()->{try{saveConnectionPatch(Parser.obj("dns",servers[dns.getSelectedItemPosition()],"autoMtu",mtu.getSelectedItemPosition()==0,"mtu",mtus[mtu.getSelectedItemPosition()],"ipv6",ipv6.isChecked(),"keepAlive",keep.getSelectedItemPosition()==1?"on":"config","tcpFastOpen",tfo.isChecked()),d);}catch(Exception e){showError(e);}}),-1,-2,0);
  }else if(section==1){
   LinearLayout g1=settingGroup(b);
   Spinner mux=optionPicker(g1,"Mux",new String[]{"Use config settings","Off","On · compatible profiles"},o.mux.equals("on")?2:o.mux.equals("off")?1:0);
   gap(g1,12);
   Spinner streams=optionPicker(g1,"Mux connections",new String[]{"1 · minimal","4 · default","8","16"},o.concurrency==1?0:o.concurrency==8?2:o.concurrency==16?3:1);
   gap(g1,8);add(g1,text("Applies to compatible TCP/WS profiles. Vision & Reality keep their own settings.",13,false,muted),-1,-2,0);
   gap(b,12);
   LinearLayout g2=settingGroup(b);
   Spinner fragment=optionPicker(g2,"TLS Hello Fragmentation",new String[]{"Use config settings","On · split ClientHello"},o.fragment.equals("tlshello")?1:0);
   String[] sizes={"50-100","100-200","200-400"},delays={"0-1","1-3","10-20"};
   gap(g2,12);
   Spinner size=optionPicker(g2,"Fragment size",new String[]{"50–100 bytes · small","100–200 bytes · default","200–400 bytes · large"},index(sizes,o.fragmentSize));
   gap(g2,12);
   Spinner delay=optionPicker(g2,"Gap between fragments",new String[]{"0–1 ms · shortest","1–3 ms · short","10–20 ms · default"},index(delays,o.fragmentDelay));
   Runnable enabled=()->{streams.setEnabled(mux.getSelectedItemPosition()==2);streams.setAlpha(streams.isEnabled()?1f:.45f);boolean on=fragment.getSelectedItemPosition()==1;size.setEnabled(on);delay.setEnabled(on);size.setAlpha(on?1f:.45f);delay.setAlpha(on?1f:.45f);};
   selection(mux,enabled);selection(fragment,enabled);enabled.run();
   gap(b,18);
   add(b,button("Save transport settings",0,true,()->{try{saveConnectionPatch(Parser.obj("mux",new String[]{"config","off","on"}[mux.getSelectedItemPosition()],"concurrency",new int[]{1,4,8,16}[streams.getSelectedItemPosition()],"fragment",fragment.getSelectedItemPosition()==1?"tlshello":"config","fragmentSize",sizes[size.getSelectedItemPosition()],"fragmentDelay",delays[delay.getSelectedItemPosition()]),d);}catch(Exception e){showError(e);}}),-1,-2,0);
  }else{
   LinearLayout g1=settingGroup(b);
   Switch reconnect=styledSwitch("Auto-pause & reconnect",o.reconnect);
   add(g1,reconnect,-1,-2,0);
   gap(g1,6);add(g1,text("Pauses the config when internet drops (e.g. phone calls) and reconnects automatically when internet returns.",13,false,muted),-1,-2,0);
   gap(b,12);
   LinearLayout g2=settingGroup(b);
   Spinner count=optionPicker(g2,"Retries per recovery",new String[]{"1 attempt","3 attempts · default","5 attempts"},o.retryCount==1?0:o.retryCount==5?2:1);
   gap(g2,12);
   Spinner delay=optionPicker(g2,"First retry delay",new String[]{"1 second · default","2 seconds","5 seconds"},o.retryDelay==2000?1:o.retryDelay==5000?2:0);
   gap(b,12);
   LinearLayout g3=settingGroup(b);
   Spinner ping=optionPicker(g3,"Ping timeout",new String[]{"2 seconds · default","4 seconds","6 seconds"},o.pingTimeout==4000?1:o.pingTimeout==6000?2:0);
   gap(g3,12);
   String[] pingKeys={"gstatic","cloudflare","android"};
   Spinner pingSrv=optionPicker(g3,"Ping test server",new String[]{"Google (gstatic) · default","Cloudflare (cp.cloudflare)","Android (connectivitycheck)"},index(pingKeys,o.pingUrl));
   gap(b,18);
   add(b,button("Save recovery settings",0,true,()->{try{saveConnectionPatch(Parser.obj("reconnect",reconnect.isChecked(),"retryCount",new int[]{1,3,5}[count.getSelectedItemPosition()],"retryDelay",new int[]{1000,2000,5000}[delay.getSelectedItemPosition()],"pingTimeout",new int[]{2000,4000,6000}[ping.getSelectedItemPosition()],"pingUrl",pingKeys[pingSrv.getSelectedItemPosition()]),d);}catch(Exception e){showError(e);}}),-1,-2,0);
  }
 });}catch(Exception e){showError(e);}}
 private void connect(){if(busy()){stop();return;}if(working){notice("Wait for the subscription update to finish.");return;}if(profiles.isEmpty()){addMenu();return;}if(!getSharedPreferences("xenet-controls",0).getBoolean("consent",false)){confirm("Before connecting","Xenet routes other apps through your selected server. Engine connections bypass the tunnel to avoid loops. Subscription updates use the active Xenet proxy when available; otherwise they connect directly. Only use trusted servers. This experimental build has not passed security or leak audits.","Continue",()->{getSharedPreferences("xenet-controls",0).edit().putBoolean("consent",true).apply();connect();});return;}pendingProfile=data.optString("selected");permission(()->{Intent i=VpnService.prepare(this);if(i!=null)startActivityForResult(i,3);else command(EngineService.VPN,pendingProfile,"");});}
 private void permission(Runnable next){if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED&&!getPreferences(0).getBoolean("noticeAsked",false)){afterPermission=next;getPreferences(0).edit().putBoolean("noticeAsked",true).apply();requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},9);}else next.run();}
 @Override public void onRequestPermissionsResult(int r,String[]p,int[]g){super.onRequestPermissionsResult(r,p,g);if(r==9&&afterPermission!=null){Runnable next=afterPermission;afterPermission=null;next.run();}}
 @Override protected void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);if(request==3&&result==RESULT_OK)command(EngineService.VPN,pendingProfile,"");if(request==5&&result==RESULT_OK)launchSmartConnect(pendingSmartScope);if(request==12){load();if(result==RESULT_OK){if(state.equals("connected")&&this.data!=null&&!this.data.optString("selected").isEmpty()){pendingApplyProfile=this.data.optString("selected");notice("App routing saved. Applying to VPN…");stop();}else notice("App routing saved.");}}if(request==4&&data!=null){if(result==RESULT_OK)incoming(data.getStringExtra("text"));else if(data.getBooleanExtra("cameraError",false))notice("Camera unavailable. Allow camera access or enter a config link instead.");}}
 private void command(String type,String profile,String scope){try{if(!type.equals(EngineService.STOP)){kind=type;state="starting";lastError="";updateStatus();}Intent i=new Intent(this,EngineService.class).setAction(type).putExtra("profile",profile).putExtra("scope",scope);if(Build.VERSION.SDK_INT>=26&&!type.equals(EngineService.STOP))startForegroundService(i);else startService(i);}catch(Exception e){state="idle";lastError="CORE_START";updateStatus();}}
 private void stop(){state="stopping";updateStatus();command(EngineService.STOP,"","");}
 private String message(String code){switch(code){case "SSH_HOST_KEY_CHANGED":return "SSH server key changed. Connection blocked. Verify the key with your provider.";case "SSH_HOST_KEY_STORE":return "Could not read or save the trusted SSH server key.";case "BAD_SSH_AUTH":return "SSH config requires a username and password (or private key).";case "SSH_AUTH_FAILED":return "SSH authentication failed. Check your username and password.";case "SSH_CONNECT":return "Could not establish the SSH tunnel. Check the server address, port, and internet.";case "NO_WORKING_SERVER":return "No working server found in this group. Check your internet or update the subscription.";case "BAD_OPTIONS":return "These connection settings are not valid. Restore defaults and try again.";case "NO_APPS_SELECTED":return "Choose at least one installed app in Only selected apps mode, or switch to All apps.";case "RECONNECT_FAILED":return "Could not restore the tunnel after the selected number of retries. Try another server or review connection settings.";case "STORE_TOO_LARGE":return "These configs exceed the 4 MiB encrypted storage limit. No changes were saved.";case "LIMIT_100":return "Maximum 100 configs total. Your existing configs were not changed.";case "SUBSCRIPTION_HTML":return "This link returned a web page, not server configs. Use the raw subscription link from your provider.";case "HTTP_401":case "HTTP_403":return "The provider rejected this link. It may be expired or require access. Check the link with your provider.";case "HTTPS_DOWNGRADE":return "The subscription tried to switch from HTTPS to insecure HTTP. No changes were saved.";case "REDIRECT_LOOP":case "TOO_MANY_REDIRECTS":case "BAD_REDIRECT":return "The subscription redirect could not be followed safely. Ask your provider for the final raw link.";case "BAD_URL":return "Enter a valid HTTP or HTTPS subscription link without a username or password in the URL.";case "NO_PROFILE":return "Add a server first.";case "OTHER_VPN":return "Disconnect other VPNs before testing.";case "TIMEOUT":return "The server took too long to respond. Try again or choose another server.";case "TLS":return "The secure connection could not be verified. Check the server or subscription link.";case "DNS":return "The server address could not be found. Check your internet connection.";case "SHORT_SAMPLE":return "Not enough data arrived to measure speed. Try another server.";case "ENGINE_RESET":return "The connection engine restarted. You can try connecting again.";case "STORE_CORRUPT":return "Your saved configs could not be read. Do not clear app data before recovering your private backup.";case "UNSUPPORTED_PROTOCOL":return "This protocol is not supported by the bundled engine.";case "OUTBOUND_JSON_ONLY":return "Import outbound JSON without routing, inbounds or API settings.";case "INPUT_TOO_LARGE":return "The response is too large. The maximum subscription response is 2 MiB.";default:return "The action could not be completed. Check your connection and config link, then try again.";}}
 private final class Power extends View {
  private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
  private final Paint key=new Paint(Paint.ANTI_ALIAS_FLAG);
  private final Path logo=new Path(),wifi=new Path();
  private float logoScale,settleFrom;
  private long settleStart;
  private static final long REVOLUTION_MS=2400;
  private Shader light;
  private long finishDuration;
  private final Runnable reveal=()->{
   finishDuration=0;
   if(state.equals("connected")&&power==this){
    updateStatus();
    rebuild(true);
   }
  };
  String presentedState(){return finishDuration>0?"starting":state;}
  private final Runnable tick=this::animateFrame;
  private android.animation.ValueAnimator press;
  private float lift=1f,unit;
  private boolean active=true,scrolling,inViewport=true;
  private long epoch=SystemClock.uptimeMillis();
  private String seen="";
  private Shader surface,mintSurface,edge,mintEdge,halo,onlineHalo;
  Power(){super(MainActivity.this);setFocusable(true);setClickable(true);setOnClickListener(v->{performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);connect();});}
  private boolean motion(){
   if(Build.VERSION.SDK_INT>=26)return android.animation.ValueAnimator.areAnimatorsEnabled();
   return android.provider.Settings.Global.getFloat(getContentResolver(),"animator_duration_scale",1)>0;
  }
  private boolean rendering(){
   return active&&inViewport&&!scrolling&&isAttachedToWindow()&&getWindowVisibility()==VISIBLE&&isShown()&&motion();
  }
  private void animateFrame(){
   if(!rendering())return;
   invalidate();
   postDelayed(tick,spinning(state)||finishDuration>0?16:66);
  }
  private void schedule(){
   removeCallbacks(tick);
   if(rendering())post(tick);
  }
  void setScrolling(boolean value){if(scrolling!=value){scrolling=value;schedule();}}
  void setInViewport(boolean value){if(inViewport!=value){inViewport=value;schedule();}}
  private boolean spinning(String value){
   return value.equals("starting")||value.equals("reconnecting")||value.equals("testing")||value.equals("waiting_network");
  }
  private float logoAngle(long now){
   if(now==0)return 0;
   if(spinning(seen))return ((now-epoch)%REVOLUTION_MS)*360f/REVOLUTION_MS;
   if(finishDuration==0)return 0;
   float t=Math.max(0,Math.min(1,(now-settleStart)/(float)finishDuration));
   float fraction=t*(.65f+t*(1.7f-1.35f*t));
   return settleFrom+(360-settleFrom)*fraction;
  }
  void stateChanged(){
   // Visual completion is independent of the service and its stop action.
   if(!state.equals(seen)){
    long now=SystemClock.uptimeMillis();
    float angle=logoAngle(now);
    removeCallbacks(reveal);
    finishDuration=0;
    if(state.equals("connected")&&rendering()&&(spinning(seen)||seen.equals("idle"))){
     settleFrom=angle;
     settleStart=now;
     finishDuration=Math.max(280,Math.round((360-angle)*4.3f));
     postDelayed(reveal,finishDuration);
    }
    if(!spinning(seen))epoch=now;
    seen=state;
    schedule();
   }
   invalidate();
  }
  void setActive(boolean value){active=value;schedule();invalidate();}
  void dispose(){removeCallbacks(reveal);finishDuration=0;active=false;removeCallbacks(tick);if(press!=null)press.cancel();}
  @Override protected void onAttachedToWindow(){super.onAttachedToWindow();active=true;schedule();}
  @Override protected void onDetachedFromWindow(){dispose();super.onDetachedFromWindow();}
  @Override protected void onWindowVisibilityChanged(int value){super.onWindowVisibilityChanged(value);schedule();}
  @Override public void onInitializeAccessibilityNodeInfo(android.view.accessibility.AccessibilityNodeInfo node){
   super.onInitializeAccessibilityNodeInfo(node);
   node.setClassName("android.widget.Button");
  }
  String label(){
   if(state.equals("connected"))return "Stop";
   if(state.equals("stopping"))return "Stopping";
   if(busy())return "Cancel";
   return profiles.isEmpty()?"Add server":"Connect";
  }
  private boolean hit(MotionEvent e){
   float radius=350*logoScale;
   return Math.abs(e.getX()-getWidth()/2f)<=radius&&Math.abs(e.getY()-getHeight()/2f)<=radius;
  }
  @Override public boolean onTouchEvent(MotionEvent e){
   if(e.getActionMasked()==MotionEvent.ACTION_DOWN&&!hit(e))return false;
   if(e.getActionMasked()==MotionEvent.ACTION_MOVE&&!hit(e)&&isPressed()){
    setPressed(false);
   }
   return super.onTouchEvent(e);
  }
  @Override public void setPressed(boolean value){
   if(value!=isPressed())pressTo(value ? .3f : 1f);
   super.setPressed(value);
  }
  private void pressTo(float target){if(press!=null)press.cancel();if(!motion()){lift=target;invalidate();return;}press=android.animation.ValueAnimator.ofFloat(lift,target);press.setDuration(target==1f?220:110);press.setInterpolator(new android.view.animation.DecelerateInterpolator());press.addUpdateListener(a->{lift=(Float)a.getAnimatedValue();invalidate();});press.start();}

  // Coordinates use the 640-unit artwork in design/xenet-logo.svg.
  private void buildLogo(){
   logo.moveTo(0,0);
   logo.lineTo(229,0);logo.lineTo(324,139);logo.lineTo(415,0);
   logo.lineTo(640,0);logo.lineTo(640,63);logo.lineTo(457,315);
   logo.lineTo(640,569);logo.lineTo(640,640);logo.lineTo(406,640);
   logo.lineTo(318,504);logo.lineTo(232,640);logo.lineTo(0,640);
   logo.lineTo(0,571);logo.lineTo(177,322);logo.lineTo(0,71);
   logo.close();
   wifi.moveTo(192,282);wifi.quadTo(320,174,448,282);
   wifi.lineTo(427,306);wifi.quadTo(320,225,215,306);wifi.close();
   wifi.moveTo(233,323);wifi.quadTo(321,256,409,323);
   wifi.lineTo(384,348);wifi.quadTo(321,304,258,348);wifi.close();
   wifi.moveTo(276,366);wifi.quadTo(321,335,366,366);
   wifi.lineTo(321,411);wifi.close();
  }
  private Shader metal(int top,int middle,int base){
   return new LinearGradient(128,0,480,640,new int[]{top,middle,base},new float[]{0,.48f,1},Shader.TileMode.CLAMP);
  }
  private Shader bevel(int shade,int highlight){
   return new LinearGradient(0,0,640,0,new int[]{shade,highlight,shade,highlight,shade},null,Shader.TileMode.CLAMP);
  }
  @Override protected void onSizeChanged(int w,int h,int oldW,int oldH){
   super.onSizeChanged(w,h,oldW,oldH);
   unit=Math.min(w,h)/256f;
   float x=w/2f,y=h/2f;
   logoScale=unit*178/730f;
   if(logo.isEmpty())buildLogo();
   surface=dark?metal(Color.WHITE,0xffd5d5d5,0xffbebebe):metal(0xff0e0e0e,0xff353535,0xff595959);
   mintSurface=metal(0xffe2fff0,0xffa4dec0,0xff72b996);
   edge=dark?bevel(0xff4e4e4e,0xffbebebe):bevel(0xffc9c9c9,0xff595959);
   mintEdge=bevel(0xff376d57,0xff72b996);
   halo=new RadialGradient(x,y,128*unit,new int[]{paper,paper,0x18999999,0x00999999},new float[]{0,.49f,.65f,1},Shader.TileMode.CLAMP);
   onlineHalo=new RadialGradient(x,y,128*unit,new int[]{paper,0x4478cda4,0x0078cda4},new float[]{0,.63f,1},Shader.TileMode.CLAMP);
   light=new RadialGradient(0,0,145*unit,dark?0x17ffffff:0x13000000,0x00888888,Shader.TileMode.CLAMP);
  }
  private void drawLight(Canvas canvas,long now){
   float drift=(float)Math.sin(now*Math.PI/8500);
   p.setShader(light);
   for(int side=-1;side<=1;side+=2){
    canvas.save();
    canvas.translate(getWidth()/2f+side*(104+35*drift)*unit,getHeight()/2f+side*22*unit*drift);
    canvas.drawCircle(0,0,145*unit,p);
    canvas.restore();
   }
   p.setShader(null);
  }
  @Override protected void onDraw(Canvas c){
   super.onDraw(c);
   if(unit<=0)return;
   boolean connected=presentedState().equals("connected");
   long time=motion()?SystemClock.uptimeMillis():0;
   float x=getWidth()/2f,y=getHeight()/2f;
   drawLight(c,time);
   p.setShader(connected?onlineHalo:halo);
   c.drawCircle(x,y,128*unit,p);
   p.setShader(null);

   c.save();
   c.translate(x,y);
   c.scale(logoScale,logoScale);
   c.rotate(logoAngle(time));
   c.translate(-320,-340);
   key.setStyle(Paint.Style.FILL_AND_STROKE);
   key.setStrokeJoin(Paint.Join.ROUND);
   key.setStrokeWidth(10);
   key.setShader(connected?mintEdge:edge);
   for(int depth=40;depth>0;depth-=8){
    c.save();
    c.translate(0,depth);
    c.drawPath(logo,key);
    c.restore();
   }
   c.translate(0,40*(1-lift));
   key.setStrokeWidth(7);
   key.setShader(null);
   key.setColor(connected?0xffd3f6e5:ink);
   c.drawPath(logo,key);
   key.setStyle(Paint.Style.FILL);
   key.setShader(connected?mintSurface:surface);
   c.drawPath(logo,key);
   key.setShader(null);
   key.setColor(connected?0xff133529:paper);
   c.drawPath(wifi,key);
   c.restore();
  }
 }
}
