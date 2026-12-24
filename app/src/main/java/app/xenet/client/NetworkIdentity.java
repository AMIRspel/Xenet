package app.xenet.client;
import android.content.Context;
import android.net.*;
import android.net.wifi.WifiInfo;
import android.os.Build;
import android.telephony.TelephonyManager;

final class NetworkIdentity {
 static String read(Context context,ConnectionOptions o){
  if(o.disableLearning)return "";
  if(o.sharedHistory)return "shared";
  try{
   ConnectivityManager cm=(ConnectivityManager)context.getSystemService(Context.CONNECTIVITY_SERVICE);
   NetworkCapabilities caps=cm.getNetworkCapabilities(cm.getActiveNetwork());
   if(caps==null||caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)){
    caps=null;
    for(Network n:cm.getAllNetworks()){
     NetworkCapabilities c=cm.getNetworkCapabilities(n);
     if(c!=null&&c.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)&&!c.hasTransport(NetworkCapabilities.TRANSPORT_VPN)){
      caps=c;if(c.hasTransport(NetworkCapabilities.TRANSPORT_WIFI))break;
     }
    }
   }
   if(caps==null)return "";
   String type="other";
   if(caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)){
    type="wifi";
    if(Build.VERSION.SDK_INT>=29&&caps.getTransportInfo() instanceof WifiInfo){
     int id=((WifiInfo)caps.getTransportInfo()).getNetworkId();
     if(id>=0)type+=":"+id;
    }
   }else if(caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)){
    type="cellular";
    try{
     TelephonyManager tm=(TelephonyManager)context.getSystemService(Context.TELEPHONY_SERVICE);
     tm=tm.createForSubscriptionId(android.telephony.SubscriptionManager.getDefaultDataSubscriptionId());
     type+=":"+tm.getNetworkOperator();
    }catch(RuntimeException ignored){}
   }else if(caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET))type="ethernet";
   return ConnectionHistory.key(type);
  }catch(RuntimeException e){return "";}
 }
}
