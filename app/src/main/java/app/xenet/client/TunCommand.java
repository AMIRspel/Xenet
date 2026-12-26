package app.xenet.client;

import java.util.Arrays;
import java.util.List;

final class TunCommand {
 private TunCommand(){}
 static List<String> build(String binary,String path,int socks,int mtu){
  // Android BadVPN selects its legacy UDP gateway ahead of SOCKS5 if both
  // are enabled. The local Xray inbound speaks only SOCKS5 UDP ASSOCIATE.
  return Arrays.asList(binary,
    "--netif-ipaddr","172.19.0.1","--netif-netmask","255.255.255.252",
    "--netif-ip6addr","fdfe:dcba:9876::1",
    "--socks-server-addr","127.0.0.1:"+socks,"--tunmtu",Integer.toString(mtu),
    "--sock-path",path,"--socks5-udp","--loglevel","error");
 }
}
