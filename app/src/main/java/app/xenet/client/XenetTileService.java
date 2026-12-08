package app.xenet.client;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.VpnService;
import android.os.Build;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;
import org.json.JSONObject;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Android Quick Settings Tile (next to Wi-Fi & Bluetooth) for one-tap VPN toggle. */
public final class XenetTileService extends TileService {
 private static final String PREF="xenet_tile_state";
 private final ExecutorService io=Executors.newSingleThreadExecutor();

 public static void saveState(Context ctx,String state,String activeName){
  if(ctx==null)return;
  try{
   ctx.getApplicationContext().getSharedPreferences(PREF,Context.MODE_PRIVATE).edit()
    .putString("state",state==null?"idle":state)
    .putString("name",activeName==null?"":activeName)
    .apply();
   requestListeningState(ctx.getApplicationContext(),new ComponentName(ctx.getApplicationContext(),XenetTileService.class));
  }catch(Exception ignored){}
 }

 @Override public void onStartListening(){
  super.onStartListening();
  refreshTile();
 }

 private void refreshTile(){
  Tile tile=getQsTile();
  if(tile==null)return;
  SharedPreferences sp=getSharedPreferences(PREF,Context.MODE_PRIVATE);
  String st=sp.getString("state","idle");
  String name=sp.getString("name","");
  boolean active="connected".equals(st)||"starting".equals(st)||"reconnecting".equals(st)||"waiting_network".equals(st);
  tile.setState(active?Tile.STATE_ACTIVE:Tile.STATE_INACTIVE);
  tile.setLabel("Xenet");
  if(Build.VERSION.SDK_INT>=29){
   if("connected".equals(st))tile.setSubtitle(name.isEmpty()?"Connected":name);
   else if("starting".equals(st)||"reconnecting".equals(st))tile.setSubtitle("Connecting…");
   else if("waiting_network".equals(st))tile.setSubtitle("Paused");
   else tile.setSubtitle("Off");
  }
  tile.updateTile();
 }

 @Override public void onClick(){
  super.onClick();
  SharedPreferences sp=getSharedPreferences(PREF,Context.MODE_PRIVATE);
  String st=sp.getString("state","idle");
  boolean busy=!"idle".equals(st);
  if(busy){
   Intent stop=new Intent(this,EngineService.class).setAction(EngineService.STOP);
   try{startService(stop);}catch(Exception ignored){}
   saveState(this,"idle","");
   refreshTile();
   return;
  }
  Intent prep=VpnService.prepare(this);
  if(prep!=null){
   openApp();
   return;
  }
  io.execute(()->{
   try{
    JSONObject d=new Store(this).transaction(null);
    String sel=d.optString("selected","");
    if(sel.isEmpty()){openApp();return;}
    Intent start=new Intent(this,EngineService.class).setAction(EngineService.VPN).putExtra("profile",sel).putExtra("scope","");
    if(Build.VERSION.SDK_INT>=26)startForegroundService(start);else startService(start);
   }catch(Exception e){openApp();}
  });
 }

 @android.annotation.SuppressLint("StartActivityAndCollapseDeprecated")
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
  io.shutdown();
  super.onDestroy();
 }
}
