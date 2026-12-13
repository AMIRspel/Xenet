package app.xenet.client;

import android.annotation.SuppressLint;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.VpnService;
import android.os.Build;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;
import org.json.JSONObject;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Android Quick Settings Tile (next to Wi-Fi & Bluetooth) for one-tap VPN toggle.
 * Uses an atomic disk file (tile.state) rather than SharedPreferences so state stays
 * 100% synchronized across the :engine service process and the main UI process.
 */
public final class XenetTileService extends TileService {
 private static final String STATE_FILE="tile.state";
 private final ExecutorService io=Executors.newSingleThreadExecutor();

 public static void saveState(Context ctx,String state,String activeName){
  if(ctx==null)return;
  Context app=ctx.getApplicationContext();
  String st=state==null?"idle":state.replace('\n',' ').trim();
  String nm=activeName==null?"":activeName.replace('\n',' ').trim();
  File target=new File(app.getFilesDir(),STATE_FILE);
  File tmp=new File(app.getFilesDir(),STATE_FILE+".tmp");
  try(FileOutputStream out=new FileOutputStream(tmp)){
   out.write((st+"\n"+nm).getBytes(StandardCharsets.UTF_8));
   out.flush();
   if(!tmp.renameTo(target)){
    try(FileOutputStream direct=new FileOutputStream(target)){
     direct.write((st+"\n"+nm).getBytes(StandardCharsets.UTF_8));
    }
    tmp.delete();
   }
  }catch(Exception ignored){tmp.delete();}
  try{
   requestListeningState(app,new ComponentName(app,XenetTileService.class));
  }catch(Exception ignored){}
 }

 static String[] readState(Context ctx){
  String[] def=new String[]{"idle",""};
  if(ctx==null)return def;
  File target=new File(ctx.getApplicationContext().getFilesDir(),STATE_FILE);
  if(!target.isFile())return def;
  try{
   String raw=new String(Store.read(target,1024),StandardCharsets.UTF_8);
   String[] lines=raw.split("\n",2);
   String st=lines.length>0&&!lines[0].trim().isEmpty()?lines[0].trim():"idle";
   String nm=lines.length>1?lines[1].trim():"";
   return new String[]{st,nm};
  }catch(Exception ignored){return def;}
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

 @Override public void onStartListening(){
  super.onStartListening();
  refreshTile();
 }

 @Override public void onTileAdded(){
  super.onTileAdded();
  refreshTile();
 }

 private void refreshTile(){
  Tile tile=getQsTile();
  if(tile==null)return;
  String[] pair=readState(this);
  String st=pair[0],name=pair[1];
  boolean vpnUp=systemVpnActive();
  if("idle".equals(st)&&vpnUp)st="connected";
  boolean active="connected".equals(st)||"starting".equals(st)||"reconnecting".equals(st)||"waiting_network".equals(st);
  tile.setState(active?Tile.STATE_ACTIVE:Tile.STATE_INACTIVE);
  tile.setLabel("Xenet");
  if(Build.VERSION.SDK_INT>=29){
   if("connected".equals(st))tile.setSubtitle(name.isEmpty()?"Connected":name);
   else if("starting".equals(st)||"reconnecting".equals(st))tile.setSubtitle("Connecting…");
   else if("waiting_network".equals(st))tile.setSubtitle("Paused");
   else if("stopping".equals(st))tile.setSubtitle("Stopping…");
   else tile.setSubtitle("Off");
  }
  tile.updateTile();
 }

 @Override public void onClick(){
  super.onClick();
  String[] pair=readState(this);
  String st=pair[0];
  boolean active=!"idle".equals(st)||systemVpnActive();
  Tile tile=getQsTile();
  if(active){
   if(tile!=null){
    tile.setState(Tile.STATE_INACTIVE);
    if(Build.VERSION.SDK_INT>=29)tile.setSubtitle("Stopping…");
    tile.updateTile();
   }
   saveState(this,"idle","");
   Intent stop=new Intent(this,EngineService.class).setAction(EngineService.STOP);
   try{startService(stop);}catch(Exception ignored){}
   return;
  }
  Intent prep=VpnService.prepare(this);
  if(prep!=null){
   openApp();
   return;
  }
  if(tile!=null){
   tile.setState(Tile.STATE_ACTIVE);
   if(Build.VERSION.SDK_INT>=29)tile.setSubtitle("Connecting…");
   tile.updateTile();
  }
  saveState(this,"starting","");
  io.execute(()->{
   try{
    JSONObject d=new Store(this).transaction(null);
    String sel=d.optString("selected","");
    if(sel.isEmpty()){saveState(this,"idle","");openApp();return;}
    Intent start=new Intent(this,EngineService.class).setAction(EngineService.VPN).putExtra("profile",sel).putExtra("scope","");
    if(Build.VERSION.SDK_INT>=26)startForegroundService(start);else startService(start);
   }catch(Exception e){saveState(this,"idle","");openApp();}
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
  io.shutdown();
  super.onDestroy();
 }
}
