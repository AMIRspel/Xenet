package app.xenet.client;

import org.junit.Test;
import org.json.*;
import static org.junit.Assert.*;

public class SubscriptionPrivacyTest {
 @Test public void staleBackgroundUpdatesAreDiscarded()throws Exception{
  JSONObject old=new JSONObject().put("id","a").put("url","https://example.org/a").put("updated",1);
  JSONObject current=new JSONObject(old.toString());
  JSONArray groups=new JSONArray().put(current);
  assertTrue(SubAutoUpdater.stillCurrent(groups,old));
  assertFalse(SubAutoUpdater.stillCurrent(new JSONArray(),old));
  current.put("updated",2);
  assertFalse(SubAutoUpdater.stillCurrent(groups,old));
  current.put("updated",1).put("url","https://example.org/b");
  assertFalse(SubAutoUpdater.stillCurrent(groups,old));
 }
 @Test public void listHidesPrivateParts(){
  assertEquals("example.org",Net.subscriptionHost("https://example.org/key?token=secret#label"));
  assertEquals("Private link",Net.subscriptionHost("invalid secret"));
 }
 @Test public void titleLimitsKeepUnicodeCharacters(){
  StringBuilder title=new StringBuilder();
  for(int i=0;i<65;i++)title.append("🌐");
  assertEquals(title.substring(0,128),Net.decodeProfileTitle(title.toString()));
  assertEquals(title.substring(0,96),Net.autoSubscriptionName("https://example.org/#"+title));
 }
}
