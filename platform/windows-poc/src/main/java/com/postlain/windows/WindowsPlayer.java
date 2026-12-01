package com.postlain.windows;
import java.nio.file.*;
import java.util.*;
import java.io.IOException;
final class WindowsPlayer {
 private static Process active;
 static Path executable()throws IOException{String launcher=System.getProperty("jpackage.app-path");if(launcher==null)throw new IOException("Packaged player unavailable");Path executable=Path.of(launcher).resolveSibling("app").resolve("cinema").resolve("PostlainCinema.exe");if(!Files.isRegularFile(executable))throw new IOException("Cinema player missing");return executable;}
 static synchronized void open(String mode,List<String> queue,int selected)throws IOException{
  if(selected<0||selected>=queue.size())return;
  if(active!=null&&active.isAlive())return;
  Path executable=executable();
  int from=Math.max(0,selected-12),to=Math.min(queue.size(),selected+13);
  List<String> args=new ArrayList<>(List.of(executable.toString(),mode,String.valueOf(selected-from)));
  args.addAll(queue.subList(from,to));
  active=new ProcessBuilder(args).directory(executable.getParent().toFile()).redirectOutput(ProcessBuilder.Redirect.DISCARD).redirectError(ProcessBuilder.Redirect.DISCARD).start();
  WindowsDiagnostics.updateEvent("cinema_player_started");
  active.onExit().thenAccept(process->WindowsDiagnostics.updateEvent("cinema_player_exit_"+process.exitValue()));
 }
}
