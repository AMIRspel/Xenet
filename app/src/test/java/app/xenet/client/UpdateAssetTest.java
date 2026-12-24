package app.xenet.client;
import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;
public class UpdateAssetTest {
 @Test public void prioritizesNativeAndRejectsBadDigest()throws Exception{
  UpdateChecker.Result r=new UpdateChecker.Result(true,true,"1.0.0","v1.1.0","","");
  JSONArray a=new JSONArray();
  String hash="sha256:"+new String(new char[64]).replace((char)0,'a');
  for(String abi:new String[]{"universal","arm64-v8a"})a.put(new JSONObject().put("name","Xenet-1.1.0-"+abi+".apk").put("digest",hash).put("size",123));
  String[] abis={"arm64-v8a"};
  UpdateChecker.selectAsset(r,a,abis);
  assertEquals("Xenet-1.1.0-arm64-v8a.apk",r.asset);
  a.getJSONObject(1).put("digest","invalid");
  UpdateChecker.selectAsset(r,a,abis);
  assertEquals("Xenet-1.1.0-universal.apk",r.asset);
 }
}
