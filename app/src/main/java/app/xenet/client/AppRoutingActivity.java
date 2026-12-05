package app.xenet.client;
import android.app.*;import android.os.*;import android.content.*;import android.content.pm.*;import android.content.res.ColorStateList;import android.graphics.*;import android.graphics.drawable.*;import android.text.*;import android.view.*;import android.widget.*;import java.util.*;import java.util.concurrent.*;import org.json.*;
/** Modern searchable launcher-app routing screen with real app icons, segmented mode selector, and chosen-first sorting. */
public final class AppRoutingActivity extends Activity {
 private final ExecutorService io=Executors.newSingleThreadExecutor();private final Handler main=new Handler(Looper.getMainLooper());
 private final List<Entry> all=new ArrayList<>(),visible=new ArrayList<>();private final Set<String> chosen=new HashSet<>();
 private String mode="all",query="",initialMode="all";private Set<String> initialChosen=new HashSet<>();
 private int ink,paper,card,muted,line,accentBg;private boolean dark,ready,saving,onlyChosen;
 private InlineNotice feedback;private TextView modeHint,summary,save,filterPill,clearBtn,empty;
 private TextView[] modeTabs=new TextView[3];
 private LinearLayout controls;private ListView list;private AppAdapter adapter;private Typeface regular,bold;
 private static final String[] MODES={"all","exclude","include"};
 private static final String[] MODE_LABELS={"All apps","Bypass VPN","Only VPN"};
 private static final class Entry {final String id,name;final Drawable icon;Entry(String i,String n,Drawable ic){id=i;name=n;icon=ic;}}
 private int dp(int n){return (int)(n*getResources().getDisplayMetrics().density+.5f);}
 private TextView text(String value,int size,boolean strong){TextView t=new TextView(this);t.setText(value);t.setTextSize(size);t.setTextColor(ink);t.setTypeface(strong?bold:regular);t.setIncludeFontPadding(false);t.setLineSpacing(0,1.18f);t.setGravity(Gravity.CENTER_VERTICAL);return t;}
 private LinearLayout column(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
 private LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
 private void add(LinearLayout p,View v,int height){p.addView(v,new LinearLayout.LayoutParams(-1,height<0?height:dp(height)));}
 private GradientDrawable bg(int fill,int stroke,int radius){GradientDrawable d=new GradientDrawable();d.setColor(fill);d.setCornerRadius(dp(radius));d.setStroke(dp(1),stroke);return d;}
 @Override public void onCreate(Bundle state){
  super.onCreate(state);
  dark=getSharedPreferences("xenet-ui",0).getBoolean("dark",false);
  ink=Color.parseColor(dark?"#f5f6f8":"#171a20");paper=Color.parseColor(dark?"#101214":"#f7f8fa");
  card=Color.parseColor(dark?"#1b1e22":"#ffffff");muted=Color.parseColor(dark?"#b2b8c2":"#626b78");
  line=Color.parseColor(dark?"#343b44":"#dfe4eb");accentBg=dark?0xff242b34:0xffedf1f7;
  regular=Typeface.createFromAsset(getAssets(),"fonts/Manrope-400.ttf");bold=Typeface.createFromAsset(getAssets(),"fonts/Manrope-650.ttf");
  LinearLayout root=column();root.setBackgroundColor(paper);root.setPadding(dp(20),0,dp(20),dp(12));setContentView(root);
  if(Build.VERSION.SDK_INT>=30)getWindow().setDecorFitsSystemWindows(false);else getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE|View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);
  root.setOnApplyWindowInsetsListener((v,i)->{v.setPadding(dp(20)+i.getSystemWindowInsetLeft(),i.getSystemWindowInsetTop(),dp(20)+i.getSystemWindowInsetRight(),dp(12)+i.getSystemWindowInsetBottom());return i;});
  root.requestApplyInsets();
  getWindow().setStatusBarColor(Build.VERSION.SDK_INT<23?Color.BLACK:paper);getWindow().setNavigationBarColor(Build.VERSION.SDK_INT<26?Color.BLACK:paper);
  if(!dark){int flags=getWindow().getDecorView().getSystemUiVisibility();if(Build.VERSION.SDK_INT>=23)flags|=View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;if(Build.VERSION.SDK_INT>=26)flags|=View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;getWindow().getDecorView().setSystemUiVisibility(flags);}

  LinearLayout header=row();
  ImageButton back=new ImageButton(this);back.setImageResource(R.drawable.ic_left);back.setColorFilter(ink);back.setBackground(bg(card,line,14));back.setPadding(dp(12),dp(12),dp(12),dp(12));back.setContentDescription("Back");back.setOnClickListener(v->leave());
  header.addView(back,new LinearLayout.LayoutParams(dp(44),dp(44)));
  TextView title=text("App routing",22,true);title.setPadding(dp(12),0,0,0);
  header.addView(title,new LinearLayout.LayoutParams(0,-2,1));
  add(root,header,70);

  // Segmented 3-tab mode selector
  LinearLayout seg=row();seg.setPadding(dp(4),dp(4),dp(4),dp(4));seg.setBackground(bg(card,line,16));
  for(int i=0;i<3;i++){
   final String value=MODES[i];
   TextView tab=text(MODE_LABELS[i],13,true);tab.setGravity(Gravity.CENTER);tab.setPadding(dp(8),dp(11),dp(8),dp(11));tab.setMaxLines(1);
   tab.setOnClickListener(v->{if(!ready||saving)return;mode=value;onlyChosen=false;counts();filter();});
   modeTabs[i]=tab;
   seg.addView(tab,new LinearLayout.LayoutParams(0,-2,1));
  }
  add(root,seg,-2);

  modeHint=text("Loading…",13,false);modeHint.setTextColor(muted);modeHint.setPadding(dp(4),dp(10),dp(4),dp(10));
  add(root,modeHint,-2);

  controls=column();add(root,controls,-2);
  EditText search=new EditText(this);search.setTextSize(15);search.setTypeface(regular);search.setTextColor(ink);search.setHintTextColor(muted);search.setHint("Search apps or package name…");search.setSingleLine(true);search.setPadding(dp(14),dp(12),dp(14),dp(12));search.setBackground(bg(card,line,14));
  if(Build.VERSION.SDK_INT>=26)search.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
  add(controls,search,48);

  LinearLayout filterBar=row();filterBar.setPadding(0,dp(10),0,dp(8));
  summary=text("Loading apps…",13,true);summary.setTextColor(muted);
  filterBar.addView(summary,new LinearLayout.LayoutParams(0,-2,1));
  filterPill=text("Selected only",13,true);filterPill.setPadding(dp(12),dp(7),dp(12),dp(7));filterPill.setOnClickListener(v->{onlyChosen=!onlyChosen;updateFilterPill();filter();});
  filterBar.addView(filterPill,new LinearLayout.LayoutParams(-2,-2));
  View sp=new View(this);filterBar.addView(sp,new LinearLayout.LayoutParams(dp(8),1));
  clearBtn=text("Clear",13,true);clearBtn.setTextColor(muted);clearBtn.setPadding(dp(10),dp(7),dp(6),dp(7));clearBtn.setOnClickListener(v->{chosen.clear();onlyChosen=false;updateFilterPill();filter();counts();});
  filterBar.addView(clearBtn,new LinearLayout.LayoutParams(-2,-2));
  add(controls,filterBar,-2);

  search.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int a,int c,int f){}public void onTextChanged(CharSequence s,int a,int before,int count){query=s.toString().toLowerCase(Locale.ROOT).trim();filter();}public void afterTextChanged(Editable e){}});

  list=new ListView(this);list.setDivider(null);list.setVerticalScrollBarEnabled(false);list.setOverScrollMode(View.OVER_SCROLL_NEVER);adapter=new AppAdapter();list.setAdapter(adapter);
  root.addView(list,new LinearLayout.LayoutParams(-1,0,1));

  empty=text("",15,false);empty.setGravity(Gravity.CENTER);empty.setTextColor(muted);empty.setPadding(dp(16),dp(24),dp(16),dp(24));
  root.addView(empty,new LinearLayout.LayoutParams(-1,0,1));

  feedback=new InlineNotice(this,ink,card,line,regular,false);add(root,feedback,-2);

  save=text("Save & apply",16,true);save.setGravity(Gravity.CENTER);save.setBackground(bg(ink,ink,16));save.setTextColor(paper);save.setPadding(dp(14),dp(14),dp(14),dp(14));save.setMinHeight(dp(54));
  LinearLayout.LayoutParams saveLp=new LinearLayout.LayoutParams(-1,-2);saveLp.topMargin=dp(8);
  root.addView(save,saveLp);save.setEnabled(false);save.setAlpha(.5f);save.setOnClickListener(v->save());

  updateFilterPill();
  io.execute(()->{
   try{
    JSONObject d=new Store(this).transaction(null);
    ConnectionOptions o=new ConnectionOptions(d.optJSONObject("options"));
    Map<String,Entry> map=new HashMap<>();
    PackageManager pm=getPackageManager();
    Intent intent=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
    for(ResolveInfo r:pm.queryIntentActivities(intent,0)){
     String id=r.activityInfo.packageName;
     if(!id.equals(getPackageName())){
      Drawable ic=null;try{ic=r.loadIcon(pm);}catch(Exception ignored){}
      map.put(id,new Entry(id,r.loadLabel(pm).toString(),ic));
     }
    }
    for(String id:o.packages)if(!map.containsKey(id)&&!id.equals(getPackageName())){
     try{
      ApplicationInfo a=pm.getApplicationInfo(id,0);
      Drawable ic=null;try{ic=pm.getApplicationIcon(a);}catch(Exception ignored){}
      map.put(id,new Entry(id,pm.getApplicationLabel(a).toString(),ic));
     }catch(PackageManager.NameNotFoundException ignored){}
    }
    List<Entry> apps=new ArrayList<>(map.values());
    Collections.sort(apps,(a,b)->a.name.compareToIgnoreCase(b.name));
    main.post(()->{
     if(isDestroyed())return;
     all.addAll(apps);
     for(Entry app:apps)if(o.packages.contains(app.id))chosen.add(app.id);
     mode=o.appMode;initialMode=mode;initialChosen=new HashSet<>(chosen);
     if(state!=null){
      ArrayList<String> restored=state.getStringArrayList("chosen");
      if(restored!=null){chosen.clear();chosen.addAll(restored);}
      mode=state.getString("mode",mode);
      query=state.getString("query","");
      search.setText(query);
      onlyChosen=state.getBoolean("selectedOnly",false);
     }
     ready=true;updateFilterPill();counts();filter();
    });
   }catch(Exception e){
    main.post(()->{if(!isDestroyed())modeHint.setText("Could not load apps. No changes were made.");});
   }
  });
 }
 private void updateFilterPill(){
  if(filterPill==null)return;
  filterPill.setBackground(bg(onlyChosen?ink:card,onlyChosen?ink:line,12));
  filterPill.setTextColor(onlyChosen?paper:ink);
 }
 private void filter(){
  visible.clear();
  for(Entry e:all){
   if(onlyChosen&&!chosen.contains(e.id))continue;
   if(query.isEmpty()||e.name.toLowerCase(Locale.ROOT).contains(query)||e.id.toLowerCase(Locale.ROOT).contains(query))visible.add(e);
  }
  Collections.sort(visible,(a,b)->{
   boolean ca=chosen.contains(a.id),cb=chosen.contains(b.id);
   if(ca!=cb)return ca?-1:1;
   return a.name.compareToIgnoreCase(b.name);
  });
  if(adapter!=null)adapter.notifyDataSetChanged();
  renderEmpty();
 }
 private void renderEmpty(){
  if(empty==null)return;
  boolean allMode=mode.equals("all"),none=visible.isEmpty();
  list.setVisibility(allMode||none?View.GONE:View.VISIBLE);
  empty.setVisibility(allMode||none?View.VISIBLE:View.GONE);
  empty.setText(allMode?"All apps on your device use the VPN.\nSwitch to Bypass VPN or Only VPN above to pick specific apps.":"No matching apps.\nTry another search or turn off Selected only.");
 }
 private void counts(){
  for(int i=0;i<3;i++){
   boolean active=mode.equals(MODES[i]);
   modeTabs[i].setBackground(active?bg(ink,ink,12):null);
   modeTabs[i].setTextColor(active?paper:muted);
  }
  boolean allMode=mode.equals("all");
  modeHint.setText(allMode?"Every app routes through the VPN. Xenet itself always stays outside the tunnel.":mode.equals("exclude")?"Selected apps bypass the VPN and use your direct internet. Note: some banking apps still check Android's system VPN indicator.":"Only selected apps use the VPN. All other apps use your direct internet.");
  controls.setVisibility(allMode?View.GONE:View.VISIBLE);
  summary.setText(chosen.size()+" selected");
  clearBtn.setVisibility(chosen.isEmpty()?View.GONE:View.VISIBLE);
  boolean valid=ready&&!saving&&(!mode.equals("include")||!chosen.isEmpty());
  save.setEnabled(valid);save.setAlpha(valid?1f:.45f);
  renderEmpty();
 }
 private void leave(){if(saving)return;if(ready&&(!mode.equals(initialMode)||!chosen.equals(initialChosen)))new AlertDialog.Builder(this).setTitle("Discard changes?").setMessage("Your app choices have not been saved.").setNegativeButton("Keep editing",null).setPositiveButton("Discard",(d,w)->finish()).show();else finish();}
 private void save(){
  if(!ready||saving)return;saving=true;save.setEnabled(false);
  final String selectedMode=mode;final Set<String> selected=new TreeSet<>(chosen);
  final Set<String> shown=new HashSet<>();for(Entry e:all)shown.add(e.id);
  io.execute(()->{
   try{
    new Store(this).transaction(d->{
     ConnectionOptions old=new ConnectionOptions(d.optJSONObject("options"));
     JSONObject updated=old.json().put("appMode",selectedMode).put("packages",new JSONArray(selected));
     ConnectionOptions next=new ConnectionOptions(updated);
     AppRoutePolicy.resolve(next,getPackageName(),shown);
     d.put("options",updated);
    });
    main.post(()->{if(isDestroyed())return;setResult(RESULT_OK);finish();});
   }catch(Exception e){
    main.post(()->{if(isDestroyed())return;saving=false;save.setEnabled(true);feedback.showMessage("NO_APPS_SELECTED".equals(e.getMessage())?"Select at least one installed app, or choose All apps.":"Could not save app routing. Your previous choices are unchanged.");});
   }
  });
 }
 private final class AppAdapter extends BaseAdapter {
  public int getCount(){return visible.size();}public Object getItem(int n){return visible.get(n);}public long getItemId(int n){return n;}
  public View getView(int n,View old,ViewGroup parent){
   LinearLayout outer,cardRow;ImageView appIcon;TextView name,id;Switch toggle;
   if(old==null){
    outer=column();outer.setPadding(0,dp(4),0,dp(4));
    cardRow=row();cardRow.setPadding(dp(12),dp(11),dp(12),dp(11));
    appIcon=new ImageView(AppRoutingActivity.this);appIcon.setScaleType(ImageView.ScaleType.FIT_CENTER);appIcon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
    cardRow.addView(appIcon,new LinearLayout.LayoutParams(dp(38),dp(38)));
    View gap=new View(AppRoutingActivity.this);cardRow.addView(gap,new LinearLayout.LayoutParams(dp(12),1));
    LinearLayout texts=column();
    name=text("",15,true);name.setMaxLines(1);name.setEllipsize(TextUtils.TruncateAt.END);
    id=text("",12,false);id.setTextColor(muted);id.setMaxLines(1);id.setEllipsize(TextUtils.TruncateAt.END);
    texts.addView(name);texts.addView(id);
    cardRow.addView(texts,new LinearLayout.LayoutParams(0,-2,1));
    toggle=new Switch(AppRoutingActivity.this);toggle.setFocusable(false);toggle.setClickable(false);
    if(toggle.getThumbDrawable()!=null)toggle.getThumbDrawable().mutate().setColorFilter(ink,PorterDuff.Mode.SRC_IN);
    if(toggle.getTrackDrawable()!=null)toggle.getTrackDrawable().mutate().setColorFilter(line,PorterDuff.Mode.SRC_IN);
    cardRow.addView(toggle,new LinearLayout.LayoutParams(-2,-2));
    outer.addView(cardRow,new LinearLayout.LayoutParams(-1,-2));
    outer.setTag(new Object[]{cardRow,appIcon,name,id,toggle});
   }else outer=(LinearLayout)old;
   Object[] h=(Object[])outer.getTag();
   cardRow=(LinearLayout)h[0];appIcon=(ImageView)h[1];name=(TextView)h[2];id=(TextView)h[3];toggle=(Switch)h[4];
   Entry e=visible.get(n);
   boolean selected=chosen.contains(e.id);
   if(e.icon!=null)appIcon.setImageDrawable(e.icon);else appIcon.setImageResource(R.drawable.ic_grid);
   name.setText(e.name);id.setText(e.id);
   toggle.setChecked(selected);
   cardRow.setBackground(bg(selected?accentBg:card,selected?muted:line,14));
   cardRow.setOnClickListener(v->{
    if(chosen.contains(e.id))chosen.remove(e.id);else chosen.add(e.id);
    counts();
    if(onlyChosen)filter();else notifyDataSetChanged();
   });
   return outer;
  }
 }
 @Override protected void onSaveInstanceState(Bundle b){super.onSaveInstanceState(b);if(ready){b.putStringArrayList("chosen",new ArrayList<>(chosen));b.putString("mode",mode);b.putString("query",query);b.putBoolean("selectedOnly",onlyChosen);}}
 @Override public void onBackPressed(){leave();}
 @Override protected void onDestroy(){io.shutdown();super.onDestroy();}
}
