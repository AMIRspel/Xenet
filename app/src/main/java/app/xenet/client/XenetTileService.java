package app.xenet.client;

import android.annotation.SuppressLint;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.VpnService;
import android.os.Build;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Android Quick Settings Tile (next to Wi-Fi & Bluetooth) for reliable one-tap VPN toggle.
 * Combines:
 *  1. Atomic disk file (tile.state) with timestamp for cross-process sync (:engine <-> UI).
 *  2. Explicit app-scoped BroadcastReceiver for instant live updates while the shade is open.
 *  3. requestListeningState fallback + stale-state & stopping-grace protection.
 */
public final class XenetTileService extends TileService {
 public static final String ACTION_TILE_STATE="app.xenet.client.TILE_STATE";
 private static final String STATE_FILE="tile.state";
 private static final long STOPPING_GRACE_MS=4000L;
 private static final long STARTING_STALE_MS=18000L;
 private static final ExecutorService IO=Executors.newSingleThreadExecutor();
 private volatile boolean receiverRegistered=false;

 private final BroadcastReceiver stateReceiver=new BroadcastReceiver(){
  @Override public void onReceive(Context context,Intent intent){
   if(intent==null||!ACTION_TILE_STATE.equals(intent.getAction()))return;
   String st=intent.getStringExtra("state");
   String nm=intent.getStringExtra("name");
   long ts=intent.getLongExtra("ts",System.currentTimeMillis());
   renderTile(st==null?"idle":st,nm==null?"":nm,ts);
  }
 };

 private static final class TileState {
  final String state,name;final long ts;
  TileState(String state,String name,long ts){this.state=state;this.name=name;this.ts=ts;}
 }

 public static void saveState(Context ctx,String state,String activeName){
  if(ctx==null)return;
  Context app=ctx.getApplicationContext();
  String st=(state==null||state.trim().isEmpty())?"idle":state.replace('\n',' ').trim();
  String nm=activeName==null?"":activeName.replace('\n',' ').trim();
  long ts=System.currentTimeMillis();
  File target=new File(app.getFilesDir(),STATE_FILE);
  File tmp=new File(app.getFilesDir(),STATE_FILE+".tmp");
  try(FileOutputStream out=new FileOutputStream(tmp)){
   out.write((st+"\n"+nm+"\n"+ts).getBytes(StandardCharsets.UTF_8));
   out.flush();
   if(!tmp.renameTo(target)){
    try(FileOutputStream direct=new FileOutputStream(target)){
     direct.write((st+"\n"+nm+"\n"+ts).getBytes(StandardCharsets.UTF_8));
    }
    tmp.delete();
   }
  }catch(Exception ignored){tmp.delete();}
  try{
   Intent b=new Intent(ACTION_TILE_STATE)
    .setPackage(app.getPackageName())
    .putExtra("state",st)
    .putExtra("name",nm)
    .putExtra("ts",ts);
   app.sendBroadcast(b);
  }catch(Exception ignored){}
  try{
   requestListeningState(app,new ComponentName(app,XenetTileService.class));
  }catch(Exception ignored){}
 }

 private static TileState readState(Context ctx){
  if(ctx==null)return new TileState("idle","",0L);
  File target=new File(ctx.getApplicationContext().getFilesDir(),STATE_FILE);
  if(!target.isFile())return new TileState("idle","",0L);
  try{
   String raw=new String(Store.read(target,1024),StandardCharsets.UTF_8);
   String[] lines=raw.split("\n",3);
   String st=lines.length>0&&!lines[0].trim().isEmpty()?lines[0].trim():"idle";
   String nm=lines.length>1?lines[1].trim():"";
   long ts=0L;
   if(lines.length>2){try{ts=Long.parseLong(lines[2].trim());}catch(Exception ignored){}}
   return new TileState(st,nm,ts);
  }catch(Exception ignored){return new TileState("idle","",0L);}
 }

 private boolean systemVpnActive(){
  try{
   ConnectivityManager cm=(ConnectivityManager)getSystemService(CONNECTIVITY_SERVICE);
   if(cm==null)return false;
   for(Network n:cm.getAllNetworks()){
    NetworkCapabilities c=cm.getNetworkCapabilities(n);
    if(c!=null&&c.hasTransport(NetworkCapabilities.TRANSPORT_VPN))return true;
   }
  }catch(Exception ignored){}
  return false;
 }

 @SuppressLint("UnspecifiedRegisterReceiverFlag")
 private void registerReceiverSafe(){
  if(receiverRegistered)return;
  try{
   IntentFilter filter=new IntentFilter(ACTION_TILE_STATE);
   if(Build.VERSION.SDK_INT>=33){
    registerReceiver(stateReceiver,filter,Context.RECEIVER_NOT_EXPORTED);
   }else{
    registerReceiver(stateReceiver,filter);
   }
   receiverRegistered=true;
  }catch(Exception ignored){}
 }

 private void unregisterReceiverSafe(){
  if(!receiverRegistered)return;
  try{unregisterReceiver(stateReceiver);}catch(Exception ignored){}
  receiverRegistered=false;
 }

 @Override public void onStartListening(){
  super.onStartListening();
  registerReceiverSafe();
  refreshTile();
 }

 @Override public void onStopListening(){
  unregisterReceiverSafe();
  super.onStopListening();
 }

 @Override public void onTileAdded(){
  super.onTileAdded();
  refreshTile();
 }

 private void refreshTile(){
  TileState cur=readState(this);
  renderTile(cur.state,cur.name,cur.ts);
 }

 private String effectiveState(String rawState,long ts){
  long now=System.currentTimeMillis();
  long age=ts>0?Math.max(0L,now-ts):Long.MAX_VALUE;
  String st=rawState==null?"idle":rawState;
  boolean vpnUp=systemVpnActive();

  if("stopping".equals(st)){
   if(age<STOPPING_GRACE_MS)return "stopping";
   return vpnUp?"connected":"idle";
  }
  if("starting".equals(st)||"reconnecting".equals(st)){
   if(age>STARTING_STALE_MS&&!vpnUp)return "idle";
   return st;
  }
  if("idle".equals(st)&&vpnUp){
   return "connected";
  }
  if("connected".equals(st)&&!vpnUp&&age>STOPPING_GRACE_MS){
   return "idle";
  }
  return st;
 }

 private void renderTile(String rawState,String name,long ts){
  Tile tile=getQsTile();
  if(tile==null)return;
  String st=effectiveState(rawState,ts);
  boolean active="connected".equals(st)||"starting".equals(st)||"reconnecting".equals(st)||"waiting_network".equals(st);
  tile.setState(active?Tile.STATE_ACTIVE:Tile.STATE_INACTIVE);
  tile.setLabel("Xenet");
  if(Build.VERSION.SDK_INT>=29){
   if("connected".equals(st))tile.setSubtitle(name==null||name.isEmpty()?"Connected":name);
   else if("starting".equals(st)||"reconnecting".equals(st))tile.setSubtitle("Connecting…");
   else if("waiting_network".equals(st))tile.setSubtitle("Paused");
   else if("stopping".equals(st))tile.setSubtitle("Stopping…");
   else tile.setSubtitle("Off");
  }
  try{tile.updateTile();}catch(Exception ignored){}
 }

 @Override public void onClick(){
  super.onClick();
  TileState cur=readState(this);
  String st=effectiveState(cur.state,cur.ts);
  boolean active="connected".equals(st)||"starting".equals(st)||"reconnecting".equals(st)||"waiting_network".equals(st);

  if(active){
   renderTile("stopping","",System.currentTimeMillis());
   saveState(this,"stopping","");
   Intent stop=new Intent(this,EngineService.class).setAction(EngineService.STOP);
   try{
    startService(stop);
   }catch(Exception e){
    saveState(this,"idle","");
    renderTile("idle","",System.currentTimeMillis());
   }
   return;
  }

  Intent prep=VpnService.prepare(this);
  if(prep!=null){
   saveState(this,"idle","");
   openApp();
   return;
  }

  renderTile("starting","",System.currentTimeMillis());
  saveState(this,"starting","");
  final Context app=getApplicationContext();
  IO.execute(()->{
   try{
    JSONObject d=new Store(app).transaction(null);
    String sel=d.optString("selected","");
    if(sel.isEmpty()){
     JSONArray arr=d.optJSONArray("profiles");
     if(arr!=null&&arr.length()>0)sel=arr.getJSONObject(0).optString("id","");
    }
    if(sel.isEmpty()){
     saveState(app,"idle","");
     openApp();
     return;
    }
    Intent start=new Intent(app,EngineService.class)
     .setAction(EngineService.VPN)
     .putExtra("profile",sel)
     .putExtra("scope","");
    if(Build.VERSION.SDK_INT>=26)app.startForegroundService(start);
    else app.startService(start);
   }catch(Exception e){
    saveState(app,"idle","");
    openApp();
   }
  });
 }

 @SuppressLint("StartActivityAndCollapseDeprecated")
 private void openApp(){
  Intent open=new Intent(this,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
  try{
   if(Build.VERSION.SDK_INT>=34){
    android.app.PendingIntent pi=android.app.PendingIntent.getActivity(this,42,open,android.app.PendingIntent.FLAG_IMMUTABLE);
    startActivityAndCollapse(pi);
   }else{
    startActivityAndCollapse(open);
   }
  }catch(Exception ignored){}
 }

 @Override public void onDestroy(){
  unregisterReceiverSafe();
  super.onDestroy();
 }
}
