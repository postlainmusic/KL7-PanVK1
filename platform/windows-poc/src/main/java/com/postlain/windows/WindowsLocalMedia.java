package com.postlain.windows;
import java.nio.file.*;
import java.util.concurrent.*;
import java.util.*;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;
final class WindowsLocalMedia {
 record Info(BufferedImage image,String label){}
 private static final Map<Path,Info> CACHE=new ConcurrentHashMap<>();
 private static final Set<Path> PENDING=ConcurrentHashMap.newKeySet();
 private static final ExecutorService IO=Executors.newFixedThreadPool(2,r->{Thread t=new Thread(r,"local-media-index");t.setDaemon(true);return t;});
 static Info get(Path path,Runnable repaint){
  if(Boolean.getBoolean("postlain.window.fixture"))return null;
  Info existing=CACHE.get(path);if(existing!=null)return existing;
  if(PENDING.size()<250&&PENDING.add(path))IO.execute(()->{
   Info info=new Info(null,"VIDEO");
   Path temp=null;
   try{
    Path root=Path.of(System.getenv().getOrDefault("LOCALAPPDATA",System.getProperty("user.home")),"POSTLAIN","CinemaIndex");Files.createDirectories(root);
    String identity=path.toAbsolutePath().normalize()+"|"+Files.size(path)+"|"+Files.getLastModifiedTime(path).toMillis();
    String key=java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(identity.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
    Path prefix=root.resolve(key),png=root.resolve(key+".png"),txt=root.resolve(key+".txt");
    if(!Files.exists(txt)){
      temp=Files.createTempDirectory(root,"index-");Path staged=temp.resolve("media");
      Process child=new ProcessBuilder(WindowsPlayer.executable().toString(),"--index",path.toString(),staged.toString()).redirectError(ProcessBuilder.Redirect.DISCARD).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
      if(!child.waitFor(12,TimeUnit.SECONDS))child.destroyForcibly();
      else if(child.exitValue()==0){for(String ext:List.of(".png",".txt")){Path generated=Path.of(staged+ext);if(Files.isRegularFile(generated))Files.move(generated,Path.of(prefix+ext),StandardCopyOption.REPLACE_EXISTING);}}
    }
    BufferedImage image=Files.isRegularFile(png)&&Files.size(png)<2_000_000?ImageIO.read(png.toFile()):null;
    String label="VIDEO";
    if(Files.isRegularFile(txt)&&Files.size(txt)<1000){List<String> props=Files.readAllLines(txt);if(props.size()>=3){
      long sec=Long.parseLong(props.get(0))/10_000_000,w=Long.parseLong(props.get(1)),h=Long.parseLong(props.get(2));
      label=(sec>0?String.format(Locale.ROOT,"%d:%02d",sec/60,sec%60):"VIDEO")+(w>0&&h>0?" · "+w+"×"+h:"");
    }}
    info=new Info(image,label);
   }catch(Exception ignored){}finally{if(temp!=null)try(var files=Files.walk(temp)){for(Path item:files.sorted(Comparator.reverseOrder()).toList())Files.deleteIfExists(item);}catch(Exception ignored){}}
   if(CACHE.size()>=250)CACHE.clear();CACHE.put(path,info);PENDING.remove(path);javax.swing.SwingUtilities.invokeLater(repaint);
  });
  return null;
 }
}
