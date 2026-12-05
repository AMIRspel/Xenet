package app.xenet.client;
import android.Manifest;import android.app.*;import android.os.*;import android.content.*;import android.content.pm.PackageManager;import android.content.res.ColorStateList;import android.graphics.*;import android.graphics.drawable.*;import android.net.*;import android.text.*;import android.view.*;import android.widget.*;import java.util.*;import java.util.concurrent.*;import org.json.*;
/** English-only native UI. No network or disk waits on the UI thread. */
public final class MainActivity extends Activity {
 private final ExecutorService io=Executors.newSingleThreadExecutor();private final Handler main=new Handler(Looper.getMainLooper());
 private final Map<String,Typeface> fonts=new HashMap<>();private final Set<String> collapsed=new HashSet<>();private final Map<String,JSONObject> results=new HashMap<>();private final List<Row> rows=new ArrayList<>();private List<Profile> profiles=new ArrayList<>();private JSONObject data;
 private int scrollState,diagSeq;private boolean pendingRebuild,diagVpnConnected,diagOtherVpn,diagRunning;private long diagTimestamp;private LinearLayout root,diagBody;private InlineNotice homeNotice,sheetNotice;private Dialog currentSheet,diagDialog;private ScrollView sheetScroll;private ListView list;private TextView status,helper,activeLabel;private Power power;private Adapter adapter;private View sectionBlock;private int ink,paper,card,muted,line;private boolean dark,bound,working;private String state="idle",kind="",lastError="",pendingProfile="",pendingSmartScope="",pendingApplyProfile="",updating="",activeName="",diagServerName="",diagStage="";private int done,total,subscriptionProxyPort;private Messenger remote;private Runnable afterPermission;private NetDiagnostics.ProbeResult diagDirect,diagVpn;
 private final Messenger receiver=new Messenger(new Handler(Looper.getMainLooper(),m->{if(m.what==EngineService.STATE){Bundle b=m.getData();state=b.getString("state","idle");activeName=b.getString("activeProfileName","");String activeId=b.getString("activeProfileId","");if(data!=null&&!activeId.isEmpty()&&EngineService.VPN.equals(b.getString("kind",""))){try{data.put("selected",activeId);}catch(Exception ignored){}}String next=b.getString("kind","");if(!next.isEmpty())kind=next;done=b.getInt("done");total=b.getInt("total");subscriptionProxyPort=b.getInt("subscriptionProxyPort");String e=b.getString("error","");lastError=e.equals("CANCELLED")||e.equals("BUSY")||EngineService.DIAG.equals(kind)?"":e;try{JSONArray a=new JSONArray(b.getString("results","[]"));for(int i=0;i<a.length();i++){JSONObject r=a.getJSONObject(i);results.put(r.getString("id"),r);}}catch(Exception ignored){}if(state.equals("idle")&&!pendingApplyProfile.isEmpty()){String reconnectId=pendingApplyProfile;pendingApplyProfile="";command(EngineService.VPN,reconnectId,"");}rebuild(true);updateStatus();}return true;}));
 private final SubscriptionJob.Listener subscriptionListener=this::subscriptionChanged;
 private final ServiceConnection connection=new ServiceConnection(){public void onServiceConnected(ComponentName n,IBinder b){remote=new Messenger(b);try{Message m=Message.obtain(null,EngineService.REGISTER);m.replyTo=receiver;remote.send(m);}catch(Exception ignored){}}public void onServiceDisconnected(ComponentName n){remote=null;state="idle";lastError="ENGINE_RESET";updateStatus();}};
 @Override public void onCreate(Bundle saved){super.onCreate(saved);dark=getSharedPreferences("xenet-ui",0).getBoolean("dark",false);collapsed.addAll(getPreferences(0).getStringSet("collapsed",new HashSet<>()));if(saved!=null)pendingProfile=saved.getString("profile","");layout();load();}
 @Override protected void onStart(){super.onStart();SubscriptionJob.attach(subscriptionListener);if(power!=null)power.setActive(true);bound=bindService(new Intent(this,EngineService.class).setAction(EngineService.CONTROL),connection,BIND_AUTO_CREATE);}
 @Override protected void onStop(){SubscriptionJob.detach(subscriptionListener);if(power!=null)power.setActive(false);if(bound){try{if(remote!=null){Message unregister=Message.obtain(null,EngineService.UNREGISTER);unregister.replyTo=receiver;remote.send(unregister);}unbindService(connection);}catch(Exception ignored){}bound=false;}super.onStop();}
 @Override protected void onDestroy(){io.shutdown();super.onDestroy();}
 @Override protected void onSaveInstanceState(Bundle b){b.putString("profile",pendingProfile);super.onSaveInstanceState(b);}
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
 private void openContact(String id){try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("https://t.me/"+id)));}catch(Exception e){notice("No app can open this link.");}}
 private void toggleTheme(){int position=list.getFirstVisiblePosition(),offset=list.getChildCount()>0?list.getChildAt(0).getTop():0;dark=!dark;getSharedPreferences("xenet-ui",0).edit().putBoolean("dark",dark).apply();layout();list.setSelectionFromTop(Math.min(position,rows.size()),offset);}
 private void layout(){if(power!=null)power.dispose();ink=Color.parseColor(dark?"#F5F6F8":"#171A20");paper=Color.parseColor(dark?"#101214":"#F7F8FA");card=Color.parseColor(dark?"#1B1E22":"#FFFFFF");muted=Color.parseColor(dark?"#B2B8C2":"#626B78");line=Color.parseColor(dark?"#343B44":"#DFE4EB");root=col();root.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);root.setBackgroundColor(paper);setContentView(root);
  if(Build.VERSION.SDK_INT>=30)getWindow().setDecorFitsSystemWindows(false);else getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE|View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);
  root.setOnApplyWindowInsetsListener((v,i)->{v.setPadding(i.getSystemWindowInsetLeft(),i.getSystemWindowInsetTop(),i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom());return i;});root.requestApplyInsets();getWindow().setStatusBarColor(Build.VERSION.SDK_INT<23?Color.BLACK:paper);getWindow().setNavigationBarColor(Build.VERSION.SDK_INT<26?Color.BLACK:paper);if(Build.VERSION.SDK_INT>=23)getWindow().getDecorView().setSystemUiVisibility((getWindow().getDecorView().getSystemUiVisibility()&~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR)|(dark?0:View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR));
  if(Build.VERSION.SDK_INT>=26){int flags=getWindow().getDecorView().getSystemUiVisibility();getWindow().getDecorView().setSystemUiVisibility(dark?flags&~View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR:flags|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);}
  LinearLayout header=row();header.setPadding(dp(20),0,dp(20),0);TextView wordmark=text("Xenet",30,true,ink);Typeface wm=fonts.get("fonts/Manrope-800.ttf");if(wm==null){wm=Typeface.createFromAsset(getAssets(),"fonts/Manrope-800.ttf");fonts.put("fonts/Manrope-800.ttf",wm);}wordmark.setTypeface(wm);wordmark.setLetterSpacing(-.045f);add(header,wordmark,0,-2,1);add(header,action(R.drawable.ic_settings,"Settings",this::settings),44,44,0);add(root,header,-1,76,0);
  list=new ListView(this);list.setDivider(null);list.setSelector(android.R.color.transparent);list.setVerticalScrollBarEnabled(false);list.setHorizontalScrollBarEnabled(false);list.setOverScrollMode(View.OVER_SCROLL_NEVER);list.setPadding(dp(20),0,dp(20),dp(18));list.setClipToPadding(false);list.setOnScrollListener(new AbsListView.OnScrollListener(){public void onScrollStateChanged(AbsListView v,int state){scrollState=state;if(state==SCROLL_STATE_IDLE&&pendingRebuild){pendingRebuild=false;rebuild(true);}}public void onScroll(AbsListView v,int first,int visible,int total){}});LinearLayout hero=col();FrameLayout f=new FrameLayout(this);power=new Power();f.addView(power,new FrameLayout.LayoutParams(dp(256),dp(256),Gravity.CENTER));add(hero,f,-1,270,0);status=text("",23,true,ink);status.setGravity(Gravity.CENTER);status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);add(hero,status,-1,-2,0);helper=text("",14,false,muted);helper.setGravity(Gravity.CENTER);helper.setMaxLines(3);add(hero,helper,-1,-2,0);activeLabel=text("",15,true,ink);activeLabel.setGravity(Gravity.CENTER);activeLabel.setPadding(dp(8),dp(10),dp(8),0);activeLabel.setMaxLines(3);add(hero,activeLabel,-1,-2,0);gap(hero,26);sectionBlock=text("Your servers",16,true,ink);add(hero,sectionBlock,-1,-2,0);gap(hero,10);list.addHeaderView(hero,null,false);adapter=new Adapter();list.setAdapter(adapter);add(root,list,-1,0,1);
  homeNotice=new InlineNotice(this,ink,card,line,face(false),true);add(root,homeNotice,-1,-2,0);
  LinearLayout dock=col();dock.setPadding(dp(20),dp(10),dp(20),dp(8));add(dock,button("Add Config",R.drawable.ic_server,true,this::addMenu),-1,56,0);gap(dock,8);LinearLayout contacts=row();String[] ids={"XenetVPN","XenetBot","XenetSup"},labels={"Channel","Bot","Support"};int[] icons={R.drawable.ic_channel,R.drawable.ic_bot,R.drawable.ic_support};for(int j=0;j<3;j++){final String id=ids[j];LinearLayout cell=row();cell.setGravity(Gravity.CENTER);cell.setContentDescription(labels[j]+" · @"+id);add(cell,icon(icons[j],muted),18,18,0);add(cell,new View(this),6,1,0);TextView label=text(labels[j],14,true,muted);label.setGravity(Gravity.CENTER);label.setMaxLines(2);add(cell,label,0,-2,1);tap(cell,12,()->openContact(id));add(contacts,cell,0,44,1);}add(dock,contacts,-1,44,0);add(root,dock,-1,-2,0);rebuild(false);updateStatus();if(SubscriptionJob.running())subscriptionBanner(SubscriptionFeedback.running());
 }
 private void updateStatus(){if(status==null)return;String title="Ready to connect",hint=profiles.isEmpty()?"Add a config to get started.":"Select a server, then tap Connect.";switch(state){case "connected":title="You're connected";hint="Tap the button to disconnect.";break;case "reconnecting":title="Reconnecting…";hint="Keeping the tunnel open while the network recovers.";break;case "starting":title=kind.equals(EngineService.VPN)?"Connecting…":kind.equals(EngineService.SMART)?"Finding best server…":kind.equals(EngineService.DIAG)?"Checking VPN…":"Preparing test…";hint="Tap again to cancel.";break;case "testing":title=kind.equals(EngineService.SMART)?"Finding best server…":kind.equals(EngineService.DIAG)?"Checking VPN…":"Testing your servers";hint=kind.equals(EngineService.DIAG)?"Verifying connection through your selected server":done+" of "+total+" checked · tap to stop";break;case "stopping":title="Stopping…";hint="Please wait a moment.";break;}
  if(state.equals("idle")&&!lastError.isEmpty()){title="Something needs attention";hint=message(lastError);}status.setText(title);helper.setText(hint);activeLabel.setVisibility((state.equals("connected")||state.equals("reconnecting"))&&!activeName.isEmpty()?View.VISIBLE:View.GONE);activeLabel.setText((state.equals("reconnecting")?"Reconnecting to: ":"Connected to: ")+activeName);sectionBlock.setVisibility(profiles.isEmpty()?View.GONE:View.VISIBLE);power.stateChanged();power.setContentDescription(busy()?"Stop connection or test":"Connect VPN");}
 private interface Edit {void apply(JSONObject d)throws Exception;}
 private void load(){io.execute(()->{try{JSONObject d=new Store(this).transaction(null);apply(d);}catch(Exception e){showError(e);}});}
 private void apply(JSONObject d)throws Exception{List<Profile> p=Store.profiles(d);Map<String,JSONObject> persisted=Store.resultsMap(d);main.post(()->{if(isDestroyed())return;data=d;profiles=p;results.clear();results.putAll(persisted);working=SubscriptionJob.running();updating=working?SubscriptionJob.current().id:"";rebuild(true);updateStatus();});}
 private boolean canEdit(){if(working){notice("Please wait for the current update.");return false;}if(busy()){notice("Disconnect or stop the test before making changes.");return false;}return true;}
 private void edit(Edit task,FeedbackPolicy.Event event){if(!canEdit())return;working=true;io.execute(()->{try{JSONObject d=new Store(this).transaction(task::apply);apply(d);main.post(()->{if(!isDestroyed())notice(FeedbackPolicy.message(event));});}catch(Exception e){showError(e);}});}
 private void showError(Exception e){String code=Net.error(e);main.post(()->{if(isDestroyed())return;working=false;updating="";rebuild(true);sheet("Couldn't complete this action",(b,d)->{add(b,text(message(code),16,false,muted),-1,-2,0);gap(b,12);add(b,text("Error code: "+code,14,false,muted),-1,-2,0);gap(b,20);add(b,button("Close",0,true,d::dismiss),-1,-2,0);});});}
 private static final class Row {final Profile p;final JSONObject group;final String id,title;final int count;Row(String id,String title,Profile p,JSONObject g,int count){this.id=id;this.title=title;this.p=p;group=g;this.count=count;}String key(){return p!=null?"p:"+p.id:"g:"+id;}}
 private void rebuild(boolean preserve){if(adapter==null)return;if(preserve&&scrollState!=AbsListView.OnScrollListener.SCROLL_STATE_IDLE){pendingRebuild=true;adapter.notifyDataSetChanged();return;}String anchor="";int y=0,index=list.getFirstVisiblePosition();if(preserve&&list.getChildCount()>0){View v=list.getChildAt(0);y=v.getTop();int r=index-1;if(r>=0&&r<rows.size())anchor=rows.get(r).key();}rows.clear();try{List<Profile> manual=new ArrayList<>();for(Profile p:profiles)if(p.group.isEmpty())manual.add(p);if(!manual.isEmpty())append("manual","My configs",manual,null);if(data!=null){JSONArray groups=data.getJSONArray("groups");for(int i=0;i<groups.length();i++){JSONObject g=groups.getJSONObject(i);List<Profile> children=new ArrayList<>();for(Profile p:profiles)if(p.group.equals(g.getString("id")))children.add(p);append(g.getString("id"),g.getString("name"),children,g);}}if(rows.isEmpty())rows.add(new Row("empty","Your first connection",null,null,0));}catch(Exception ignored){}adapter.notifyDataSetChanged();if(preserve){int position=index;if(!anchor.isEmpty())for(int i=0;i<rows.size();i++)if(rows.get(i).key().equals(anchor)){position=i+1;break;}list.setSelectionFromTop(Math.min(position,rows.size()),y);}}
 private void append(String id,String title,List<Profile> found,JSONObject group){rows.add(new Row(id,title,null,group,found.size()));if(!collapsed.contains(id))for(Profile p:SpeedRanker.sort(found,results))rows.add(new Row(id,p.name,p,group,0));}
 /** One continuous panel per subscription, independent of recycled row boundaries. */
 private final class GroupPanel extends Drawable {
  private final boolean first,last;private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);private final RectF box=new RectF();private final Path path=new Path();
  GroupPanel(boolean first,boolean last){this.first=first;this.last=last;}
  @Override public void draw(Canvas c){box.set(getBounds());box.inset(dp(1),0);float r=dp(20),t=first?r:0,b=last?r:0;path.reset();path.addRoundRect(box,new float[]{t,t,t,t,b,b,b,b},Path.Direction.CW);paint.setStyle(Paint.Style.FILL);paint.setColor(card);c.drawPath(path,paint);paint.setStyle(Paint.Style.STROKE);paint.setColor(line);paint.setStrokeWidth(dp(1));int save=c.save();c.clipRect(0,first?0:dp(1),getBounds().right,last?getBounds().bottom:getBounds().bottom-dp(1));c.drawPath(path,paint);c.restoreToCount(save);}
  @Override public void setAlpha(int value){} @Override public void setColorFilter(ColorFilter filter){} @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
 }
 private final class Adapter extends BaseAdapter {
  public int getCount(){return rows.size();}public Object getItem(int n){return rows.get(n);}public long getItemId(int n){return n;}public int getViewTypeCount(){return 2;}public int getItemViewType(int n){return rows.get(n).p==null?0:1;}
  public View getView(int pos,View recycled,ViewGroup parent){Row r=rows.get(pos);boolean header=r.p==null,empty=r.id.equals("empty"),last=pos==rows.size()-1||rows.get(pos+1).p==null;Holder h;
   if(recycled==null){h=new Holder();h.outer=col();h.panel=col();h.panel.setPadding(dp(12),0,dp(12),0);add(h.outer,h.panel,-1,-2,0);h.body=row();h.body.setPadding(dp(12),dp(16),dp(12),dp(16));h.mark=icon(R.drawable.ic_right,muted);add(h.body,h.mark,24,24,0);add(h.body,new View(MainActivity.this),10,1,0);LinearLayout texts=col();h.title=text("",16,true,ink);h.title.setMaxLines(3);h.title.setEllipsize(TextUtils.TruncateAt.END);h.sub=text("",14,false,muted);h.sub.setMaxLines(4);add(texts,h.title,-1,-2,0);gap(texts,5);add(texts,h.sub,-1,-2,0);add(h.body,texts,0,-2,1);h.delete=action(R.drawable.ic_trash,"Delete server",()->{});if(!header){add(h.body,new View(MainActivity.this),8,1,0);add(h.body,h.delete,44,44,0);}add(h.panel,h.body,-1,-2,0);
    if(header){h.tools=row();h.tools.setPadding(dp(12),0,dp(12),dp(14));h.bolt=action(R.drawable.ic_bolt,"Smart connect to best server",()->{});h.refresh=action(R.drawable.ic_refresh,"Update subscription",()->{});h.test=action(R.drawable.ic_speed,"Test this group",()->{});h.caption=text("",14,false,muted);add(h.tools,h.caption,0,-2,1);add(h.tools,h.bolt,44,44,0);add(h.tools,new View(MainActivity.this),6,1,0);add(h.tools,h.refresh,44,44,0);add(h.tools,new View(MainActivity.this),6,1,0);add(h.tools,h.test,44,44,0);add(h.tools,new View(MainActivity.this),6,1,0);add(h.tools,h.delete,44,44,0);add(h.panel,h.tools,-1,-2,0);}
    h.divider=new View(MainActivity.this);add(h.panel,h.divider,-1,1,0);h.outer.setTag(h);recycled=h.outer;
   }else h=(Holder)recycled.getTag();
   h.outer.setPadding(0,header?dp(12):0,0,last?dp(12):0);h.panel.setBackground(new GroupPanel(header,last));h.panel.setPadding(dp(12),0,dp(12),last&&!header?dp(12):0);h.title.setText(r.title);h.divider.setBackgroundColor(line);h.divider.setVisibility(!last?View.VISIBLE:View.GONE);h.body.setOnLongClickListener(null);
   if(header){h.mark.setImageResource(empty?R.drawable.ic_server:R.drawable.ic_right);h.mark.setRotation(empty?0:!collapsed.contains(r.id)?90:0);h.sub.setText(empty?"Add a config or subscription to get started.":r.id.equals(updating)?"Updating servers…":r.count+" servers");h.tools.setVisibility(empty?View.GONE:View.VISIBLE);h.caption.setText(!collapsed.contains(r.id)?R.string.hide_servers:R.string.show_servers);h.refresh.setVisibility(r.group!=null?View.VISIBLE:View.GONE);h.refresh.setEnabled(!working);h.refresh.setContentDescription(r.id.equals(updating)?"Updating subscription":"Update subscription");h.refresh.setAlpha(working?.4f:1f);h.body.setBackground(null);tap(h.body,12,()->{if(empty)addMenu();else{if(!collapsed.add(r.id))collapsed.remove(r.id);getPreferences(0).edit().putStringSet("collapsed",new HashSet<>(collapsed)).apply();rebuild(true);}});final View groupBody=h.body;h.caption.setOnClickListener(v->groupBody.performClick());h.bolt.setOnClickListener(v->smartConnect(r.id));h.refresh.setOnClickListener(v->refresh(r.group));h.test.setOnClickListener(v->tests(r.id));h.delete.setContentDescription("Delete "+r.title+" and all its servers");h.delete.setOnClickListener(v->deleteGroup(r));
   }else{Profile p=r.p;boolean selected=data!=null&&data.optString("selected").equals(p.id);h.mark.setImageResource(selected?R.drawable.ic_check:R.drawable.ic_server);h.mark.setRotation(0);h.mark.setColorFilter(selected?(dark?paper:Color.WHITE):muted);h.mark.setBackground(selected?shape(ink,12):null);h.mark.setPadding(selected?dp(4):0,selected?dp(4):0,selected?dp(4):0,selected?dp(4):0);h.sub.setText((selected?"Selected · ":"")+facts(p));h.body.setBackground(selected?outlined(dark?0xff2b323c:0xffedf1f7,dark?0xff8695aa:0xff9cacc0,12):null);tap(h.body,12,()->{if(data==null||!data.optString("selected").equals(p.id))edit(d->d.put("selected",p.id),FeedbackPolicy.Event.SELECTED);});h.body.setOnLongClickListener(v->{details(p);return true;});h.body.setContentDescription(p.name+(selected?", selected, ":", ")+facts(p));h.delete.setContentDescription("Delete "+p.name);h.delete.setOnClickListener(v->confirm("Delete server?","Remove “"+p.name+"”? This cannot be undone.","Delete",()->edit(d->Catalog.deleteProfile(d,p.id),FeedbackPolicy.Event.DELETED)));
   }return recycled;
  }
 }
 private static final class Holder {LinearLayout outer,panel,body,tools;ImageView mark;TextView title,sub,caption;View bolt,refresh,test,delete,divider;}
 private String facts(Profile p){
  JSONObject r=results.get(p.id);
  String proto=p.protocol.toUpperCase(Locale.ROOT);
  if(r==null)return proto+" · Not tested";
  String e=r.optString("error");
  if(!e.isEmpty())return "Failed ("+shortError(e)+") · "+proto;
  long ping=r.optLong("ping",-1);
  double speed=r.optDouble("mbps",-1);
  String quality=SpeedRanker.qualityLabel(r);
  StringBuilder b=new StringBuilder();
  if(speed>=0)b.append(String.format(Locale.US,"%.2f Mbps · ",speed));
  if(ping>=0)b.append(ping).append(" ms · ");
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
   add(report,text(headerLine,15,true,ink),-1,-2,0);
   gap(report,6);
   if(err.isEmpty()){
    StringBuilder lines=new StringBuilder();
    long ping=r.optLong("ping",-1);
    double speed=r.optDouble("mbps",-1);
    long bytes=r.optLong("bytes",0);
    if(ping>=0)lines.append("Real ping: ").append(ping).append(" ms");
    if(speed>=0){if(lines.length()>0)lines.append("\n");lines.append(String.format(Locale.US,"Download speed: %.2f Mbps",speed));}
    if(bytes>0){if(lines.length()>0)lines.append("\n");lines.append("Sampled data: ").append(formatBytes(bytes));}
    String ago=formatTimeAgo(r.optLong("testedAt",0));
    if(!ago.isEmpty()){if(lines.length()>0)lines.append("\n");lines.append("Tested: ").append(ago);}
    add(report,text(lines.toString(),14,false,muted),-1,-2,0);
   }else{
    String ago=formatTimeAgo(r.optLong("testedAt",0));
    String detail=message(err)+"\nError code: "+err+(ago.isEmpty()?"":"\nTested: "+ago);
    add(report,text(detail,14,false,muted),-1,-2,0);
   }
   add(b,report,-1,-2,0);
   gap(b,14);
  }
  add(b,button("Copy config JSON (private)",R.drawable.ic_copy,false,()->{d.dismiss();try{String value=Parser.obj("name",p.name,"outbounds",new JSONArray(p.outbounds)).toString();((android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("Private Xenet config",value));notice(FeedbackPolicy.message(FeedbackPolicy.Event.PRIVATE_COPIED));}catch(Exception e){notice("Could not copy this config.");}d.dismiss();}),-1,-2,0);
 });}
 private void refresh(JSONObject group){if(group==null)return;fetch(group.optString("id"),group.optString("name"),group.optString("url"));}
 private void subscriptionBanner(String value){if(homeNotice!=null)homeNotice.showMessage(value);if(sheetNotice!=null&&currentSheet!=null&&currentSheet.isShowing())notice(value);}
 private void subscriptionChanged(SubscriptionJob.Snapshot s){if(isDestroyed())return;if(s.phase==SubscriptionJob.Phase.RUNNING){working=true;updating=s.id;rebuild(true);subscriptionBanner(SubscriptionFeedback.running());return;}working=false;updating="";rebuild(true);if(s.phase==SubscriptionJob.Phase.SUCCESS){try{apply(s.data);main.post(()->{if(!isDestroyed())subscriptionBanner(SubscriptionFeedback.success(s.count,state.equals("connected")));});}catch(Exception e){subscriptionBanner("Subscription saved, but the server list could not be displayed. Restart Xenet.");}}else subscriptionBanner(SubscriptionFeedback.failure(message(s.error),s.error));SubscriptionJob.acknowledge(s);}
 private void fetch(String id,String name,String url){if(working||SubscriptionJob.running()){notice("An update is already in progress.");return;}if(busy()&&!state.equals("connected")){notice("Stop the current test before updating.");return;}int proxy=state.equals("connected")?subscriptionProxyPort:0;if(!SubscriptionJob.start(this,id,name,url,proxy))notice("An update is already in progress.");}
 private interface SheetBuild {void build(LinearLayout b,Dialog d);}
 private Dialog sheet(String title,SheetBuild build){Dialog d=new Dialog(this);d.requestWindowFeature(Window.FEATURE_NO_TITLE);LinearLayout b=col();b.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);b.setPadding(dp(24),dp(18),dp(24),dp(26));b.setBackground(shape(paper,24));LinearLayout head=row();TextView name=text(title,22,true,ink);name.setMaxLines(3);add(head,name,0,-2,1);add(head,action(R.drawable.ic_close,"Close",d::dismiss),44,44,0);add(b,head,-1,-2,0);gap(b,20);InlineNotice localNotice=new InlineNotice(this,ink,card,line,face(false),false);add(b,localNotice,-1,-2,0);build.build(b,d);ScrollView scroll=new ScrollView(this);scroll.setVerticalScrollBarEnabled(false);scroll.setHorizontalScrollBarEnabled(false);scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);scroll.addView(b);d.setContentView(scroll);d.getWindow().setBackgroundDrawableResource(android.R.color.transparent);d.getWindow().setGravity(Gravity.BOTTOM);d.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);d.show();currentSheet=d;sheetNotice=localNotice;sheetScroll=scroll;d.setOnDismissListener(ignored->{if(currentSheet==d){currentSheet=null;sheetNotice=null;sheetScroll=null;}});d.getWindow().setLayout(-1,-2);scroll.post(()->d.getWindow().setLayout(-1,Math.min(b.getMeasuredHeight(),(int)(root.getHeight()*.88))));return d;}
 private void confirm(String title,String copy,String label,Runnable yes){sheet(title,(b,d)->{add(b,text(copy,16,false,muted),-1,-2,0);gap(b,20);add(b,button(label,0,true,()->{d.dismiss();yes.run();}),-1,-2,0);});}
 private EditText field(String hint,String value,boolean multi){EditText e=new EditText(this);e.setTextSize(16);e.setTypeface(face(false));e.setTextColor(ink);e.setHintTextColor(muted);e.setBackground(outlined(card,line,14));e.setPadding(dp(14),dp(12),dp(14),dp(12));e.setHint(hint);e.setText(value);e.setSingleLine(!multi);e.setTextDirection(View.TEXT_DIRECTION_LTR);e.setFilters(new InputFilter[]{new InputFilter.LengthFilter(262144)});if(multi){e.setMinLines(3);e.setMaxLines(6);}if(Build.VERSION.SDK_INT>=26)e.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);return e;}
 private void addMenu(){sheet("Add Config",(b,d)->{add(b,button("Paste from clipboard",R.drawable.ic_copy,true,()->{d.dismiss();paste();}),-1,-2,0);gap(b,10);add(b,button("Enter a config link",R.drawable.ic_server,false,()->{d.dismiss();importDialog("");}),-1,-2,0);gap(b,10);add(b,button("Add subscription",R.drawable.ic_link,false,()->{d.dismiss();subscription("");}),-1,-2,0);gap(b,10);add(b,button("Scan QR code",R.drawable.ic_qr,false,()->{d.dismiss();startActivityForResult(new Intent(this,ScanActivity.class),4);}),-1,-2,0);});}
 private void paste(){android.content.ClipboardManager c=(android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);String value=c.hasPrimaryClip()?c.getPrimaryClip().getItemAt(0).coerceToText(this).toString():"";if(value.trim().isEmpty())notice("Copy a config or subscription link first.");else incoming(value);}
 private void incoming(String raw){String value=raw==null?"":raw.trim();if((value.startsWith("https://")||value.startsWith("http://"))&&!value.contains("\n")){sheet("What kind of link is this?",(b,d)->{add(b,button("Subscription link",R.drawable.ic_link,true,()->{d.dismiss();subscription(value);}),-1,-2,0);gap(b,10);add(b,button("HTTP proxy config",R.drawable.ic_server,false,()->{d.dismiss();importDialog(value);}),-1,-2,0);});}else importDialog(value);}
 private void importDialog(String initial){if(initial.length()>262144){notice("This config is too large.");return;}sheet("Add config",(b,d)->{EditText raw=field("Paste a config link or outbound JSON",initial,true);add(b,raw,-1,-2,0);gap(b,16);add(b,button("Save config",0,true,()->{String value=raw.getText().toString();d.dismiss();edit(x->Store.append(x,Parser.batch(value,"")),FeedbackPolicy.Event.IMPORTED);}),-1,-2,0);});}
 private void subscription(String initial){sheet("Add subscription",(b,d)->{EditText name=field("Subscription name","",false),url=field("https://…",initial,false);add(b,name,-1,-2,0);gap(b,12);add(b,url,-1,-2,0);gap(b,12);add(b,text("Use a raw subscription link. HTTPS redirects are supported; secure links never switch to HTTP.",14,false,muted),-1,-2,0);gap(b,16);add(b,button("Add subscription",0,true,()->{String u=url.getText().toString().trim(),n=name.getText().toString().trim();d.dismiss();Runnable task=()->fetch(UUID.randomUUID().toString(),n.isEmpty()?"Subscription":n,u);if(u.startsWith("http://"))confirm("Unencrypted link","HTTP can expose your subscription. Use HTTPS if available.","Continue",task);else task.run();}),-1,-2,0);});}
 private void tests(String scope){sheet("Connection tests",(b,d)->{add(b,text("Ping measures real proxy delay through Xray. Real Test checks both real delay and download speed. Results stay saved until you re-test or update the subscription.",16,false,muted),-1,-2,0);gap(b,16);if(busy()){add(b,button("Stop connection or test",R.drawable.ic_power,true,()->{d.dismiss();stop();}),-1,-2,0);return;}add(b,button("Real Ping",R.drawable.ic_speed,false,()->{d.dismiss();beginTest(EngineService.PING,scope);}),-1,-2,0);gap(b,10);add(b,button("Real Test",R.drawable.ic_speed,true,()->{d.dismiss();beginTest(EngineService.REAL,scope);}),-1,-2,0);});}
 private void beginTest(String type,String scope){if(!canEdit())return;int n=0;for(Profile p:profiles)if(inScope(p,scope))n++;if(n==0){notice("Add a server first.");return;}Runnable run=()->{for(Profile p:profiles)if(inScope(p,scope)){collapsed.remove(p.group.isEmpty()?"manual":p.group);results.remove(p.id);}rebuild(true);permission(()->command(type,"",scope));};if(type.equals(EngineService.REAL))confirm("Start Real Test?","Tests all "+n+" servers in this group, one at a time. Each server runs a real proxy ping followed by up to 2 MiB (or 4 seconds) of download sampling. Results are saved until you re-test or update the subscription. Disconnect other VPNs first. Tap the main button to stop.","Start test",run);else run.run();}
 private boolean inScope(Profile p,String scope){return scope.isEmpty()||p.group.equals(scope)||(scope.equals("manual")&&p.group.isEmpty());}
 private String appVersion(){try{return getPackageManager().getPackageInfo(getPackageName(),0).versionName;}catch(Exception e){return "unknown";}}
 private void settings(){sheet("Settings",(b,d)->{add(b,text("APPEARANCE",14,true,muted),-1,-2,0);gap(b,12);LinearLayout choices=row();add(choices,button("Light",R.drawable.ic_sun,!dark,()->setTheme(false,d)),0,-2,1);add(choices,new View(this),10,1,0);add(choices,button("Dark",R.drawable.ic_moon,dark,()->setTheme(true,d)),0,-2,1);add(b,choices,-1,-2,0);gap(b,22);add(b,button("Internet & VPN speed test",R.drawable.ic_globe,false,()->{d.dismiss();openDiagnostics();}),-1,-2,0);gap(b,10);add(b,button("App routing",R.drawable.ic_grid,false,()->{d.dismiss();startActivityForResult(new Intent(this,AppRoutingActivity.class),12);}),-1,-2,0);gap(b,10);add(b,button("Connection settings",R.drawable.ic_sliders,false,()->{d.dismiss();connectionSettings();}),-1,-2,0);gap(b,18);add(b,text("Xenet "+appVersion()+" · Experimental build",14,false,muted),-1,-2,0);});}
 private void smartConnect(String scope){
  if(!canEdit())return;
  int n=0;for(Profile p:profiles)if(inScope(p,scope))n++;
  if(n==0){notice("Add a server first.");return;}
  if(!getSharedPreferences("xenet-controls",0).getBoolean("consent",false)){
   confirm("Before connecting","Xenet routes other apps through your selected server. Engine connections bypass the tunnel to avoid loops. Subscription updates use the active Xenet proxy when available; otherwise they connect directly. Only use trusted servers. This experimental build has not passed security or leak audits.","Continue",()->{getSharedPreferences("xenet-controls",0).edit().putBoolean("consent",true).apply();smartConnect(scope);});
   return;
  }
  pendingSmartScope=scope;
  permission(()->{
   Intent i=VpnService.prepare(this);
   if(i!=null)startActivityForResult(i,5);
   else launchSmartConnect(scope);
  });
 }
 private void launchSmartConnect(String scope){
  for(Profile p:profiles)if(inScope(p,scope)){collapsed.remove(p.group.isEmpty()?"manual":p.group);results.remove(p.id);}
  rebuild(true);
  command(EngineService.SMART,"",scope);
 }
 private void openDiagnostics(){
  Dialog d=sheet("Internet & VPN speed test",(b,dialog)->{
   diagDialog=dialog;
   diagBody=col();
   add(b,diagBody,-1,-2,0);
  });
  d.setOnDismissListener(ignored->{
   if(currentSheet==d){currentSheet=null;sheetNotice=null;sheetScroll=null;}
   if(diagDialog==d){diagDialog=null;diagBody=null;diagSeq++;diagRunning=false;}
  });
  runDiagnostics();
 }
 private void runDiagnostics(){
  if(diagBody==null||diagDialog==null||!diagDialog.isShowing())return;
  final int seq=++diagSeq;
  diagDirect=null;diagVpn=null;diagRunning=true;diagTimestamp=System.currentTimeMillis();
  diagVpnConnected=state.equals("connected")&&subscriptionProxyPort>0;
  final int activePort=diagVpnConnected?subscriptionProxyPort:0;
  diagServerName=diagVpnConnected&&!activeName.isEmpty()?activeName:"";
  diagOtherVpn=NetDiagnostics.hasOtherVpn(this,diagVpnConnected);
  diagStage=diagVpnConnected?"Step 1/2: Testing speed with VPN (ping, download, upload)…":"Testing your direct internet speed (ping, download, upload)…";
  renderDiagnostics();
  io.execute(()->{
   if(diagVpnConnected){
    NetDiagnostics.ProbeResult vpn=NetDiagnostics.probeProxyFull(activePort,5000);
    main.post(()->{
     if(isDestroyed()||seq!=diagSeq)return;
     diagVpn=vpn;
     diagStage="Step 2/2: Testing your real internet without VPN (ping, download, upload)…";
     renderDiagnostics();
    });
    NetDiagnostics.ProbeResult direct=NetDiagnostics.probeDirectFull(this,4500);
    main.post(()->{
     if(isDestroyed()||seq!=diagSeq)return;
     diagDirect=direct;diagRunning=false;diagTimestamp=System.currentTimeMillis();
     renderDiagnostics();
    });
   }else{
    NetDiagnostics.ProbeResult direct=NetDiagnostics.probeDirectFull(this,4500);
    main.post(()->{
     if(isDestroyed()||seq!=diagSeq)return;
     diagDirect=direct;
     diagVpn=new NetDiagnostics.ProbeResult(false,false,-1,"VPN","","","VPN is not connected.");
     diagRunning=false;diagTimestamp=System.currentTimeMillis();
     renderDiagnostics();
    });
   }
  });
 }
 private String speedDetail(NetDiagnostics.ProbeResult r,String prefix){
  StringBuilder sb=new StringBuilder();
  if(prefix!=null&&!prefix.isEmpty())sb.append(prefix).append("\n");
  if(!r.isp.isEmpty())sb.append("Route: ").append(r.isp).append("\n");
  if(!r.ip.isEmpty())sb.append("IP: ").append(r.ip).append("\n");
  sb.append("Status: ").append(r.ok?"Working":"Failed ("+shortError(r.error)+")");
  if(r.latencyMs>=0)sb.append("\nPing: ").append(r.latencyMs).append(" ms").append(r.jitterMs>=0?" (jitter "+r.jitterMs+" ms)":"");
  if(r.ok){
   sb.append("\nDownload: ").append(r.downloadMbps>=0?String.format(Locale.US,"%.2f Mbps",r.downloadMbps):"Failed");
   sb.append("\nUpload: ").append(r.uploadMbps>=0?String.format(Locale.US,"%.2f Mbps",r.uploadMbps):"Failed");
   if(!r.detail.isEmpty()&&!r.detail.equals("Reachable"))sb.append("\n").append(r.detail);
  }
  return sb.toString();
 }
 private LinearLayout diagCard(String heading,String badge,String detail){
  LinearLayout box=col();
  box.setPadding(dp(16),dp(14),dp(16),dp(14));
  box.setBackground(outlined(card,line,16));
  LinearLayout top=row();
  add(top,text(heading,15,true,ink),0,-2,1);
  if(!badge.isEmpty())add(top,text(badge,14,true,muted),-2,-2,0);
  add(box,top,-1,-2,0);
  if(!detail.isEmpty()){gap(box,6);add(box,text(detail,14,false,muted),-1,-2,0);}
  return box;
 }
 private void renderDiagnostics(){
  if(diagBody==null||diagDialog==null||!diagDialog.isShowing())return;
  diagBody.removeAllViews();
  NetDiagnostics.Verdict v=null;
  if(diagRunning){
   add(diagBody,diagCard("Testing connection…","",diagStage),-1,-2,0);
   gap(diagBody,12);
  }else{
   v=NetDiagnostics.diagnose(diagDirect,diagVpn,diagVpnConnected,false,diagOtherVpn);
   LinearLayout verdict=col();
   verdict.setPadding(dp(16),dp(14),dp(16),dp(14));
   verdict.setBackground(outlined(dark?0xff242b34:0xffedf1f7,line,16));
   add(verdict,text(v.title,16,true,ink),-1,-2,0);
   gap(verdict,6);
   add(verdict,text(v.summary,14,false,muted),-1,-2,0);
   add(diagBody,verdict,-1,-2,0);
   gap(diagBody,12);
  }
  if(diagVpnConnected&&diagVpn!=null&&diagVpn.tested){
   String badge=diagVpn.ok?(diagVpn.latencyMs+" ms"):shortError(diagVpn.error);
   String prefix=diagServerName.isEmpty()?"":"Server: "+diagServerName;
   add(diagBody,diagCard("With VPN",badge,speedDetail(diagVpn,prefix)),-1,-2,0);
   gap(diagBody,10);
  }
  if(diagDirect!=null){
   String badge=diagDirect.ok?(diagDirect.latencyMs+" ms"):shortError(diagDirect.error);
   add(diagBody,diagCard("Without VPN (Direct)",badge,speedDetail(diagDirect,"Network: "+diagDirect.networkType)),-1,-2,0);
   gap(diagBody,16);
  }else if(diagRunning&&diagVpnConnected&&diagVpn!=null){
   add(diagBody,diagCard("Without VPN (Direct)","Testing…","Measuring direct ping, download, and upload…"),-1,-2,0);
   gap(diagBody,16);
  }
  if(!diagRunning){
   final NetDiagnostics.Verdict finalVerdict=v;
   add(diagBody,button("Copy report",R.drawable.ic_copy,true,()->{
    String report=NetDiagnostics.formatReport(appVersion(),diagServerName,diagVpnConnected,diagVpn,diagDirect,finalVerdict,diagTimestamp);
    ((android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("Xenet Speed Report",report));
    notice("Speed test report copied.");
   }),-1,-2,0);
   gap(diagBody,10);
   add(diagBody,button("Test again",R.drawable.ic_refresh,false,this::runDiagnostics),-1,-2,0);
   gap(diagBody,10);
  }
  add(diagBody,button("Close",0,false,diagDialog::dismiss),-1,-2,0);
  ScrollView shown=sheetScroll;
  Dialog d=diagDialog;
  if(shown!=null&&d!=null&&d.getWindow()!=null){
   shown.post(()->{if(d.isShowing()&&d.getWindow()!=null)d.getWindow().setLayout(-1,Math.min(shown.getChildAt(0).getMeasuredHeight(),(int)(root.getHeight()*.88)));});
  }
 }
 private void setTheme(boolean value,Dialog d){d.dismiss();if(dark!=value)toggleTheme();settings();}
 private Spinner optionPicker(LinearLayout b,String label,String[] values,int selected){gap(b,18);add(b,text(label,15,true,ink),-1,-2,0);gap(b,8);Spinner picker=new Spinner(this);ArrayAdapter<String> items=new ArrayAdapter<String>(this,android.R.layout.simple_spinner_item,values){@Override public View getView(int position,View convert,ViewGroup parent){LinearLayout selected=row();selected.setPadding(dp(14),dp(12),dp(14),dp(12));selected.setMinimumHeight(dp(56));TextView t=text(getItem(position),16,true,ink);MainActivity.this.add(selected,t,0,-2,1);ImageView arrow=icon(R.drawable.ic_right,muted);arrow.setRotation(90);MainActivity.this.add(selected,arrow,18,18,0);return selected;}@Override public View getDropDownView(int position,View convert,ViewGroup parent){TextView t=text(getItem(position),16,false,ink);t.setBackgroundColor(card);t.setPadding(dp(14),dp(14),dp(14),dp(14));t.setMinHeight(dp(52));return t;}};picker.setAdapter(items);picker.setBackground(outlined(card,line,14));picker.setSelection(selected);add(b,picker,-1,-2,0);return picker;}
 private void connectionSettings(){sheet("Connection settings",(b,d)->{add(b,text("Start with the defaults. Advanced changes may help one network and make another slower. Stop the VPN before saving.",14,false,muted),-1,-2,0);gap(b,20);add(b,button("Network & battery",R.drawable.ic_globe,false,()->{d.dismiss();editConnectionSection(0);}),-1,-2,0);gap(b,10);add(b,button("Mux & Fragment",R.drawable.ic_sliders,false,()->{d.dismiss();editConnectionSection(1);}),-1,-2,0);gap(b,10);add(b,button("Recovery & ping tests",R.drawable.ic_refresh,false,()->{d.dismiss();editConnectionSection(2);}),-1,-2,0);gap(b,20);add(b,button("Restore connection defaults",0,false,()->{if(!canEdit())return;d.dismiss();edit(x->{ConnectionOptions current=new ConnectionOptions(x.optJSONObject("options"));x.put("options",ConnectionOptions.defaults().json().put("appMode",current.appMode).put("packages",new JSONArray(current.packages)));},FeedbackPolicy.Event.DEFAULTS_RESTORED);}),-1,-2,0);});}
 private int index(String[] a,String value){int i=java.util.Arrays.asList(a).indexOf(value);return i<0?0:i;}
 private void saveConnectionPatch(JSONObject patch,Dialog d){if(!canEdit())return;d.dismiss();edit(x->x.put("options",ConnectionOptions.merge(x.optJSONObject("options"),patch)),FeedbackPolicy.Event.CONNECTION_SAVED);}
 private void selection(Spinner picker,Runnable change){picker.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){public void onItemSelected(AdapterView<?> a,View v,int i,long id){change.run();}public void onNothingSelected(AdapterView<?> a){}});}
 private void editConnectionSection(int section){try{ConnectionOptions o=new ConnectionOptions(data==null?null:data.optJSONObject("options"));sheet(section==0?"Network & battery":section==1?"Mux & Fragment":"Recovery & ping tests",(b,d)->{
  if(section==0){add(b,text("Applied on your next full connection. Reconnect in the notification restarts the current profile with its existing settings.",14,false,muted),-1,-2,0);String[] servers={"1.1.1.1","8.8.8.8","9.9.9.9"};Spinner dns=optionPicker(b,"Tunnel DNS",new String[]{"Cloudflare · 1.1.1.1","Google · 8.8.8.8","Quad9 · 9.9.9.9"},index(servers,o.dns));add(b,text("For apps inside the VPN. This does not change how the engine looks up the server hostname.",14,false,muted),-1,-2,0);Spinner mtu=optionPicker(b,"Packet size · MTU",new String[]{"1280 · smaller packets","1400 · default","1500 · standard"},o.mtu==1280?0:o.mtu==1500?2:1);add(b,text("Try a smaller size if some pages stall. Smaller is not always faster.",14,false,muted),-1,-2,0);Spinner keep=optionPicker(b,"TCP keep-alive",new String[]{"Use config settings","On · help keep idle connections alive"},o.keepAlive.equals("on")?1:0);add(b,text("On sends TCP probes after 45 seconds idle, then every 15 seconds. May help unstable mobile networks, but uses extra battery. Only TCP-based transports are changed.",14,false,muted),-1,-2,0);gap(b,20);add(b,button("Save network settings",0,true,()->{try{saveConnectionPatch(Parser.obj("dns",servers[dns.getSelectedItemPosition()],"mtu",new int[]{1280,1400,1500}[mtu.getSelectedItemPosition()],"keepAlive",keep.getSelectedItemPosition()==1?"on":"config"),d);}catch(Exception e){showError(e);}}),-1,-2,0);
  }else if(section==1){add(b,text("Experimental options. Keep Use config settings unless you know the server supports a change. Imported configs are never overwritten.",14,false,muted),-1,-2,0);Spinner mux=optionPicker(b,"Mux",new String[]{"Use config settings","Off","On · compatible profiles"},o.mux.equals("on")?2:o.mux.equals("off")?1:0);Spinner streams=optionPicker(b,"Mux connections",new String[]{"1 · minimal","4 · default","8","16"},o.concurrency==1?0:o.concurrency==8?2:o.concurrency==16?3:1);add(b,text("Shares connections on compatible VMess, VLESS and Trojan TCP / WebSocket profiles. Vision and other transports keep their settings. More is not always faster.",14,false,muted),-1,-2,0);Spinner fragment=optionPicker(b,"TLS Hello fragmentation",new String[]{"Use config settings","On · compatible TLS profiles"},o.fragment.equals("tlshello")?1:0);String[] sizes={"50-100","100-200","200-400"},delays={"0-1","1-3","10-20"};Spinner size=optionPicker(b,"Fragment size",new String[]{"50–100 bytes · small","100–200 bytes · default","200–400 bytes · large"},index(sizes,o.fragmentSize));Spinner delay=optionPicker(b,"Gap between fragments",new String[]{"0–1 ms · shortest","1–3 ms · short","10–20 ms · default"},index(delays,o.fragmentDelay));add(b,text("Only TLS over TCP / WebSocket without an existing proxy chain. Reality, gRPC and other transports are left unchanged. Smaller chunks or longer gaps may make connections slower or fail.",14,false,muted),-1,-2,0);Runnable enabled=()->{streams.setEnabled(mux.getSelectedItemPosition()==2);streams.setAlpha(streams.isEnabled()?1f:.45f);boolean on=fragment.getSelectedItemPosition()==1;size.setEnabled(on);delay.setEnabled(on);size.setAlpha(on?1f:.45f);delay.setAlpha(on?1f:.45f);};selection(mux,enabled);selection(fragment,enabled);enabled.run();gap(b,20);add(b,button("Save transport settings",0,true,()->{try{saveConnectionPatch(Parser.obj("mux",new String[]{"config","off","on"}[mux.getSelectedItemPosition()],"concurrency",new int[]{1,4,8,16}[streams.getSelectedItemPosition()],"fragment",fragment.getSelectedItemPosition()==1?"tlshello":"config","fragmentSize",sizes[size.getSelectedItemPosition()],"fragmentDelay",delays[delay.getSelectedItemPosition()]),d);}catch(Exception e){showError(e);}}),-1,-2,0);
  }else{Switch reconnect=new Switch(this);reconnect.setText("Auto reconnect");reconnect.setTextColor(ink);reconnect.setTextSize(16);reconnect.setTypeface(face(true));reconnect.setChecked(o.reconnect);reconnect.setMinHeight(dp(56));if(reconnect.getThumbDrawable()!=null)reconnect.getThumbDrawable().mutate().setColorFilter(ink,PorterDuff.Mode.SRC_IN);if(reconnect.getTrackDrawable()!=null)reconnect.getTrackDrawable().mutate().setColorFilter(line,PorterDuff.Mode.SRC_IN);add(b,reconnect,-1,-2,0);add(b,text("Recovers after network changes or engine failure. The existing VPN interface stays open during recovery; this is not an audited kill switch.",14,false,muted),-1,-2,0);Spinner count=optionPicker(b,"Retries per recovery",new String[]{"1 attempt","3 attempts · default","5 attempts"},o.retryCount==1?0:o.retryCount==5?2:1);Spinner delay=optionPicker(b,"First retry delay",new String[]{"1 second · default","2 seconds","5 seconds"},o.retryDelay==2000?1:o.retryDelay==5000?2:0);add(b,text("Later retries back off, up to 30 seconds. The notification Reconnect button starts its first attempt immediately, even if Auto reconnect is off. It does not change servers.",14,false,muted),-1,-2,0);Spinner ping=optionPicker(b,"Ping timeout",new String[]{"2 seconds · default","4 seconds","6 seconds"},o.pingTimeout==4000?1:o.pingTimeout==6000?2:0);add(b,text("Per-request timeout for real proxy Ping tests. Higher values help slower or distant servers.",14,false,muted),-1,-2,0);gap(b,20);add(b,button("Save recovery settings",0,true,()->{try{saveConnectionPatch(Parser.obj("reconnect",reconnect.isChecked(),"retryCount",new int[]{1,3,5}[count.getSelectedItemPosition()],"retryDelay",new int[]{1000,2000,5000}[delay.getSelectedItemPosition()],"pingTimeout",new int[]{2000,4000,6000}[ping.getSelectedItemPosition()]),d);}catch(Exception e){showError(e);}}),-1,-2,0);}
 });}catch(Exception e){showError(e);}}
 private void connect(){if(busy()){stop();return;}if(working){notice("Wait for the subscription update to finish.");return;}if(profiles.isEmpty()){addMenu();return;}if(!getSharedPreferences("xenet-controls",0).getBoolean("consent",false)){confirm("Before connecting","Xenet routes other apps through your selected server. Engine connections bypass the tunnel to avoid loops. Subscription updates use the active Xenet proxy when available; otherwise they connect directly. Only use trusted servers. This experimental build has not passed security or leak audits.","Continue",()->{getSharedPreferences("xenet-controls",0).edit().putBoolean("consent",true).apply();connect();});return;}pendingProfile=data.optString("selected");permission(()->{Intent i=VpnService.prepare(this);if(i!=null)startActivityForResult(i,3);else command(EngineService.VPN,pendingProfile,"");});}
 private void permission(Runnable next){if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED&&!getPreferences(0).getBoolean("noticeAsked",false)){afterPermission=next;getPreferences(0).edit().putBoolean("noticeAsked",true).apply();requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},9);}else next.run();}
 @Override public void onRequestPermissionsResult(int r,String[]p,int[]g){super.onRequestPermissionsResult(r,p,g);if(r==9&&afterPermission!=null){Runnable next=afterPermission;afterPermission=null;next.run();}}
 @Override protected void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);if(request==3&&result==RESULT_OK)command(EngineService.VPN,pendingProfile,"");if(request==5&&result==RESULT_OK)launchSmartConnect(pendingSmartScope);if(request==12){load();if(result==RESULT_OK){if(state.equals("connected")&&this.data!=null&&!this.data.optString("selected").isEmpty()){pendingApplyProfile=this.data.optString("selected");notice("App routing saved. Applying to VPN…");stop();}else notice("App routing saved.");}}if(request==4&&data!=null){if(result==RESULT_OK)incoming(data.getStringExtra("text"));else if(data.getBooleanExtra("cameraError",false))notice("Camera unavailable. Allow camera access or enter a config link instead.");}}
 private void command(String type,String profile,String scope){try{if(!type.equals(EngineService.STOP)){kind=type;state="starting";lastError="";updateStatus();}Intent i=new Intent(this,EngineService.class).setAction(type).putExtra("profile",profile).putExtra("scope",scope);if(Build.VERSION.SDK_INT>=26&&!type.equals(EngineService.STOP))startForegroundService(i);else startService(i);}catch(Exception e){state="idle";lastError="CORE_START";updateStatus();}}
 private void stop(){state="stopping";updateStatus();command(EngineService.STOP,"","");}
 private String message(String code){switch(code){case "NO_WORKING_SERVER":return "No working server found in this group. Check your internet or update the subscription.";case "BAD_OPTIONS":return "These connection settings are not valid. Restore defaults and try again.";case "NO_APPS_SELECTED":return "Choose at least one installed app in Only selected apps mode, or switch to All apps.";case "RECONNECT_FAILED":return "Could not restore the tunnel after the selected number of retries. Try another server or review connection settings.";case "STORE_TOO_LARGE":return "These configs exceed the 4 MiB encrypted storage limit. No changes were saved.";case "LIMIT_100":return "Maximum 100 configs total. Your existing configs were not changed.";case "SUBSCRIPTION_HTML":return "This link returned a web page, not server configs. Use the raw subscription link from your provider.";case "HTTP_401":case "HTTP_403":return "The provider rejected this link. It may be expired or require access. Check the link with your provider.";case "HTTPS_DOWNGRADE":return "The subscription tried to switch from HTTPS to insecure HTTP. No changes were saved.";case "REDIRECT_LOOP":case "TOO_MANY_REDIRECTS":case "BAD_REDIRECT":return "The subscription redirect could not be followed safely. Ask your provider for the final raw link.";case "BAD_URL":return "Enter a valid HTTP or HTTPS subscription link without a username or password in the URL.";case "NO_PROFILE":return "Add a server first.";case "OTHER_VPN":return "Disconnect other VPNs before testing.";case "TIMEOUT":return "The server took too long to respond. Try again or choose another server.";case "TLS":return "The secure connection could not be verified. Check the server or subscription link.";case "DNS":return "The server address could not be found. Check your internet connection.";case "SHORT_SAMPLE":return "Not enough data arrived to measure speed. Try another server.";case "ENGINE_RESET":return "The connection engine restarted. You can try connecting again.";case "STORE_CORRUPT":return "Your saved configs could not be read. Do not clear app data before recovering your private backup.";case "UNSUPPORTED_PROTOCOL":return "This protocol is not supported by the bundled engine.";case "OUTBOUND_JSON_ONLY":return "Import outbound JSON without routing, inbounds or API settings.";case "INPUT_TOO_LARGE":return "The response is too large. The maximum subscription response is 2 MiB.";default:return "The action could not be completed. Check your connection and config link, then try again.";}}
 private final class Power extends View {
  final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);final RectF arc=new RectF();private final Runnable tick=this::animateFrame;private void animateFrame(){if(rendering()){invalidate();postDelayed(tick,42);}}private android.animation.ValueAnimator press;private float squeeze=1f;private String seen="";private boolean active=true;private long epoch=SystemClock.uptimeMillis();private float diskRadius;private Shader diskShader,haloShader,tintShader;
  Power(){super(MainActivity.this);setLayerType(View.LAYER_TYPE_SOFTWARE,null);setFocusable(true);setClickable(true);setOnClickListener(v->{performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);connect();});}
  private boolean motion(){return android.provider.Settings.Global.getFloat(getContentResolver(),"animator_duration_scale",1)>0;}
  private boolean rendering(){return MotionPolicy.animate(state,motion(),active&&isAttachedToWindow()&&isShown());}
  void stateChanged(){if(!seen.equals(state)){seen=state;epoch=SystemClock.uptimeMillis();removeCallbacks(tick);if(rendering())post(tick);}invalidate();}
  void setActive(boolean value){active=value;removeCallbacks(tick);if(rendering())post(tick);}
  void dispose(){active=false;removeCallbacks(tick);if(press!=null)press.cancel();}
  @Override protected void onAttachedToWindow(){super.onAttachedToWindow();active=true;stateChanged();if(rendering()){removeCallbacks(tick);post(tick);}}
  @Override protected void onDetachedFromWindow(){dispose();super.onDetachedFromWindow();}
  @Override protected void onWindowVisibilityChanged(int value){super.onWindowVisibilityChanged(value);removeCallbacks(tick);if(value==VISIBLE&&rendering())post(tick);}
  @Override public void onInitializeAccessibilityNodeInfo(android.view.accessibility.AccessibilityNodeInfo node){super.onInitializeAccessibilityNodeInfo(node);node.setClassName("android.widget.Button");}
  @Override public boolean performClick(){super.performClick();return true;}
  @Override public boolean onTouchEvent(MotionEvent e){switch(e.getActionMasked()){case MotionEvent.ACTION_DOWN:setPressed(true);pressTo(.95f);return true;case MotionEvent.ACTION_MOVE:if(e.getX()<0||e.getY()<0||e.getX()>getWidth()||e.getY()>getHeight()){setPressed(false);pressTo(1f);}return true;case MotionEvent.ACTION_UP:boolean click=isPressed();setPressed(false);pressTo(1f);if(click)performClick();return true;case MotionEvent.ACTION_CANCEL:setPressed(false);pressTo(1f);return true;default:return true;}}
  private void pressTo(float target){if(press!=null)press.cancel();if(!motion()){squeeze=target;invalidate();return;}press=android.animation.ValueAnimator.ofFloat(squeeze,target);press.setDuration(target==1f?220:110);press.setInterpolator(new android.view.animation.DecelerateInterpolator());press.addUpdateListener(a->{squeeze=(Float)a.getAnimatedValue();invalidate();});press.start();}
  @Override protected void onSizeChanged(int w,int h,int ow,int oh){super.onSizeChanged(w,h,ow,oh);float x=w/2f,y=h/2f;diskRadius=Math.min(w,h)*.325f;float unit=Math.min(w,h)/256f;haloShader=new RadialGradient(x,y,112*unit,new int[]{0x0040df94,0x2540df94,0x0040df94},new float[]{0f,.78f,1f},Shader.TileMode.CLAMP);tintShader=new RadialGradient(x,y,diskRadius,new int[]{0x0020db80,0x3020db80},null,Shader.TileMode.CLAMP);diskShader=new LinearGradient(x-diskRadius,y-diskRadius,x+diskRadius,y+diskRadius,dark?new int[]{0xfffafafa,0xffd9dce2}:new int[]{0xff30343c,0xff101216},null,Shader.TileMode.CLAMP);}
  @Override protected void onDraw(Canvas c){super.onDraw(c);float x=getWidth()/2f,y=getHeight()/2f,unit=Math.min(getWidth(),getHeight())/256f;boolean connected=state.equals("connected"),working=state.equals("starting")||state.equals("testing")||state.equals("reconnecting"),moving=motion();float phase=moving?MotionPolicy.phase(SystemClock.uptimeMillis()-epoch):0;int key=connected?(dark?0xff73efb0:0xff13774a):(dark?0xfff4f5f7:0xff191d24);
   p.setShader(null);p.clearShadowLayer();p.setStrokeCap(Paint.Cap.ROUND);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(unit);p.setColor(line);c.drawCircle(x,y,118*unit,p);c.drawCircle(x,y,104*unit,p);
   for(int i=0;i<60;i++){double a=Math.toRadians(i*6-90);p.setColor(i%5==0?muted:line);p.setAlpha(i%5==0?120:200);p.setStrokeWidth(unit);c.drawLine(x+(i%5==0?110:112)*unit*(float)Math.cos(a),y+(i%5==0?110:112)*unit*(float)Math.sin(a),x+114*unit*(float)Math.cos(a),y+114*unit*(float)Math.sin(a),p);}p.setAlpha(255);
   if(connected&&moving){p.setColor(key);p.setAlpha((int)(34*(1-phase)));p.setStrokeWidth(2*unit);c.drawCircle(x,y,(94+24*phase)*unit,p);p.setAlpha(255);}
   p.setColor(key);p.setStrokeWidth(2.5f*unit);arc.set(x-118*unit,y-118*unit,x+118*unit,y+118*unit);float angle=working&&moving?-90+phase*360:-106;c.drawArc(arc,angle,connected?360:working?92:32,false,p);if(working){p.setAlpha(65);c.drawArc(arc,angle+180,42,false,p);p.setAlpha(255);p.setStyle(Paint.Style.FILL);double rad=Math.toRadians(angle+92);c.drawCircle(x+118*unit*(float)Math.cos(rad),y+118*unit*(float)Math.sin(rad),3.5f*unit,p);p.setStyle(Paint.Style.STROKE);}
   if(connected){p.setStyle(Paint.Style.FILL);p.setShader(haloShader);c.drawCircle(x,y,112*unit,p);p.setShader(null);}
   c.save();c.scale(squeeze,squeeze,x,y);p.setStyle(Paint.Style.FILL);p.setShader(diskShader);p.setShadowLayer(10*unit,0,7*unit,dark?0x16000000:0x33000000);c.drawCircle(x,y,diskRadius,p);p.clearShadowLayer();if(connected){p.setShader(tintShader);c.drawCircle(x,y,diskRadius,p);p.setShader(null);}p.setShader(null);
   p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(unit);p.setColor(connected?(dark?0xff73efb0:0xff4cdb93):(dark?0x55ffffff:0x33ffffff));c.drawCircle(x,y,diskRadius-1.5f*unit,p);int symbol=dark?0xff171a20:0xffffffff;p.setColor(symbol);p.setStrokeWidth(3.4f*unit);float sy=y-12*unit;arc.set(x-19*unit,sy-19*unit,x+19*unit,sy+19*unit);c.drawArc(arc,-47,274,false,p);c.drawLine(x,sy-24*unit,x,sy-3*unit,p);
   String label=connected?"Stop":state.equals("stopping")?"Stopping":busy()?"Cancel":"Connect";p.setStyle(Paint.Style.FILL);p.setTypeface(face(true));p.setTextAlign(Paint.Align.CENTER);float sp=getResources().getDisplayMetrics().scaledDensity;p.setTextSize(17*sp);while(p.measureText(label)>diskRadius*1.65f&&p.getTextSize()>14*sp)p.setTextSize(p.getTextSize()-sp);c.drawText(label,x,y+43*unit,p);c.restore();
  }
 }
}
