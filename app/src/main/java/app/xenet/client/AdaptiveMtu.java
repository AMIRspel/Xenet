package app.xenet.client;

import android.net.*;
import java.net.NetworkInterface;

final class AdaptiveMtu {
 // Reserve space for outer IP, transport and tunnel framing.
 static int choose(int link,boolean ssh){
  if(link<=0)return 1360;
  return Math.max(1280,Math.min(1400,link-(ssh?120:100)));
 }
 static int detect(ConnectivityManager cm,boolean ssh){
  try{
   Network active=cm.getActiveNetwork();
   NetworkCapabilities caps=cm.getNetworkCapabilities(active);
   if(caps==null||caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)){
    active=null;
    for(Network n:cm.getAllNetworks()){
     NetworkCapabilities c=cm.getNetworkCapabilities(n);
     if(c==null||!c.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)||c.hasTransport(NetworkCapabilities.TRANSPORT_VPN))continue;
     active=n;
     if(c.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED))break;
    }
   }
   LinkProperties lp=active==null?null:cm.getLinkProperties(active);
   if(lp!=null){
    int mtu=android.os.Build.VERSION.SDK_INT>=29?lp.getMtu():0;
    if(mtu<=0&&lp.getInterfaceName()!=null)mtu=NetworkInterface.getByName(lp.getInterfaceName()).getMTU();
    return choose(mtu,ssh);
   }
  }catch(Exception ignored){}
  return choose(0,ssh);
 }
}
