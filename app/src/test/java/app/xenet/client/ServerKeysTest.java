package app.xenet.client;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import static org.junit.Assert.*;

public class ServerKeysTest {
 @Rule public TemporaryFolder folder=new TemporaryFolder();
 @Test public void keysSurviveReopenAndCannotBeReplaced()throws Exception{
  ServerKeys first=new ServerKeys(folder.getRoot(),"Example.org",22,"");
  assertEquals(ServerKeys.OK,first.check("",new byte[]{1}));
  ServerKeys second=new ServerKeys(folder.getRoot(),"example.org",22,"");
  assertEquals(ServerKeys.CHANGED,second.check("",new byte[]{2}));
  assertEquals("SSH_HOST_KEY_CHANGED",second.failure);
  assertEquals(ServerKeys.OK,first.check("",new byte[]{1}));
  assertEquals(ServerKeys.OK,new ServerKeys(folder.getRoot(),"example.org",23,"").check("",new byte[]{2}));
 }
}
