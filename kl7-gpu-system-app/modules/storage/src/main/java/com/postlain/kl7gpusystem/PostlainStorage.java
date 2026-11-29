package com.postlain.kl7gpusystem;
import android.app.*;import android.content.*;import android.net.Uri;import android.widget.Toast;import androidx.documentfile.provider.DocumentFile;
public final class PostlainStorage {
 public static final int REQUEST=4923;public static final String NAME="POSTLAIN_LAUNCHER";
 private static final String[] CHILDREN={"Artwork","Games","Cinema","Music","Themes","Drivers","Cache","Config","Updates","Backups","Logs"};
 private PostlainStorage(){}
 private static SharedPreferences prefs(Context c){return c.getSharedPreferences("postlain_storage",0);}
 public static DocumentFile root(Context c){
  String raw=prefs(c).getString("uri","");if(raw.isEmpty())return null;
  try{Uri uri=Uri.parse(raw);boolean allowed=false;
   for(UriPermission p:c.getContentResolver().getPersistedUriPermissions())if(p.getUri().equals(uri)&&p.isReadPermission()&&p.isWritePermission())allowed=true;
   if(!allowed)return null;
   DocumentFile f=DocumentFile.fromTreeUri(c,uri);return f!=null&&f.isDirectory()&&f.canWrite()?f:null;
  }catch(Exception e){return null;}
 }
 public static boolean ready(Context c){return root(c)!=null;}
 public static String status(Context c){return root(c)==null?"Not connected":"POSTLAIN_LAUNCHER · connected";}
 public static void ensure(Context c){DocumentFile f=root(c);if(f==null)return;for(String sub:CHILDREN)if(f.findFile(sub)==null)f.createDirectory(sub);}
 public static DocumentFile folder(Context c,String name){boolean ok=false;for(String s:CHILDREN)if(s.equals(name))ok=true;
  if(!ok)return null;DocumentFile f=root(c);if(f==null)return null;
  DocumentFile sub=f.findFile(name);return sub!=null?sub:f.createDirectory(name);
 }
 public static void request(Activity a){prefs(a).edit().putBoolean("asked",true).apply();
  Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
  i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
  a.startActivityForResult(i,REQUEST);
 }
 public static void firstRun(Activity a){
  if(root(a)!=null){ensure(a);return;}
  if(prefs(a).getBoolean("asked",false))return;
  new AlertDialog.Builder(a).setTitle("POSTLAIN STORAGE")
   .setMessage("Create POSTLAIN_LAUNCHER under Internal storage, then select that folder. Android grants access to your folder only.")
   .setPositiveButton("Choose folder",(d,w)->request(a))
   .setNegativeButton("Later",(d,w)->prefs(a).edit().putBoolean("asked",true).apply()).show();
 }
 public static boolean result(Activity a,int code,int result,Intent data){
  if(code!=REQUEST)return false;
  if(result!=Activity.RESULT_OK||data==null||data.getData()==null)return true;
  Uri uri=data.getData();int flags=Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION;
  try{a.getContentResolver().takePersistableUriPermission(uri,flags);
   DocumentFile f=DocumentFile.fromTreeUri(a,uri);
   if(f==null||!NAME.equals(f.getName())||!f.canWrite()){
    a.getContentResolver().releasePersistableUriPermission(uri,flags);
    Toast.makeText(a,"Choose the POSTLAIN_LAUNCHER folder itself",Toast.LENGTH_LONG).show();return true;
   }
   prefs(a).edit().putString("uri",uri.toString()).apply();ensure(a);
   Toast.makeText(a,"POSTLAIN storage ready",Toast.LENGTH_SHORT).show();
  }catch(Exception e){Toast.makeText(a,"Storage error: "+e.getMessage(),Toast.LENGTH_LONG).show();}
  return true;
 }
}