import java.util.*;
import com.postlain.kl7gpusystem.lingua.LinguaRuntime;
public final class LinguaContractTest {
 static void ok(boolean condition){if(!condition)throw new AssertionError("LINGUA contract");}
 public static void main(String[] args){
  LinguaRuntime r=new LinguaRuntime();
  r.register("en",Map.of("nav.home","HOME","nav.system","SYSTEM","greeting","Hello {0}"));
  r.register("vi",Map.of("nav.home","TRANG CHỦ","greeting","Chào {0}"));
  ok("HOME".equals(r.text("nav.home")));
  r.select("vi-VN");
  ok("TRANG CHỦ".equals(r.text("nav.home")));
  ok("SYSTEM".equals(r.text("nav.system")));
  ok("TRANG CHỦ".equals(r.visible("HOME")));
  ok("A game".equals(r.visible("A game")));
  ok("Chào Player".equals(r.format("greeting","Player")));
  r.select("ar-EG");ok("HOME".equals(r.text("nav.home")));
  r.select("zh-Hant-TW");ok("SYSTEM".equals(r.text("nav.system")));
  ok("en".equals(LinguaRuntime.canonical("EN")));
  try{LinguaRuntime.canonical("en_US");throw new AssertionError();}catch(IllegalArgumentException expected){}
  System.out.println("LINGUA CONTRACT PASS");
 }
}
