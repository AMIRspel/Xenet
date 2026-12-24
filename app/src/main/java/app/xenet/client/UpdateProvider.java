package app.xenet.client;

import android.content.*;
import android.content.pm.*;
import android.database.*;
import android.net.Uri;
import android.os.*;
import android.provider.OpenableColumns;
import java.io.*;

/** Grants the system installer read access to a single verified APK. */
public final class UpdateProvider extends ContentProvider {
 private static final String MIME="application/vnd.android.package-archive";
 static File apk(Context c){return new File(c.getCacheDir(),"Xenet.apk");}
 static Uri uri(Context c){return Uri.parse("content://"+c.getPackageName()+".updates/Xenet.apk");}
 public boolean onCreate(){return true;}
 public String getType(Uri u){return MIME;}
 public ParcelFileDescriptor openFile(Uri u,String mode)throws FileNotFoundException{
  if(!uri(getContext()).equals(u)||!"r".equals(mode))throw new FileNotFoundException();
  return ParcelFileDescriptor.open(apk(getContext()),ParcelFileDescriptor.MODE_READ_ONLY);
 }
 public Cursor query(Uri u,String[] p,String s,String[] args,String order){
  if(!uri(getContext()).equals(u))return null;
  if(p==null)p=new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE};
  MatrixCursor cursor=new MatrixCursor(p);
  MatrixCursor.RowBuilder row=cursor.newRow();
  for(String col:p){
   if(OpenableColumns.SIZE.equals(col))row.add(apk(getContext()).length());
   else row.add(OpenableColumns.DISPLAY_NAME.equals(col)?"Xenet.apk":null);
  }
  return cursor;
 }
 public Uri insert(Uri u,ContentValues v){throw new UnsupportedOperationException();}
 public int update(Uri u,ContentValues v,String s,String[] a){throw new UnsupportedOperationException();}
 public int delete(Uri u,String s,String[] a){throw new UnsupportedOperationException();}

 @SuppressWarnings("deprecation")
 static void verify(Context c,File file,String tag)throws IOException,PackageManager.NameNotFoundException{
  PackageManager pm=c.getPackageManager();
  PackageInfo old=pm.getPackageInfo(c.getPackageName(),PackageManager.GET_SIGNATURES);
  PackageInfo next=pm.getPackageArchiveInfo(file.getPath(),PackageManager.GET_SIGNATURES);
  if(next==null||!old.packageName.equals(next.packageName)||next.versionCode<=old.versionCode||
     !tag.replaceFirst("^v","").equals(next.versionName)||old.signatures==null||old.signatures.length==0||
     !java.util.Arrays.equals(old.signatures,next.signatures))throw new IOException("Package or signing key mismatch");
 }
 static boolean install(Context c){
  if(Build.VERSION.SDK_INT>=26&&!c.getPackageManager().canRequestPackageInstalls()){
   c.startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+c.getPackageName())));
   return false;
  }
  c.startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(uri(c),MIME).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
  return true;
 }
}
