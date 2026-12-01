import java.util.*;
import com.postlain.kl7gpusystem.lingua.LinguaRuntime;
public final class LinguaContractTest {
    static void ok(boolean x){if(!x)throw new AssertionError("LINGUA contract");}
    public static void main(String[] args){
        LinguaRuntime r=new LinguaRuntime();
        r.register("en",Map.of("nav.home","HOME","nav.system","SYSTEM","greeting","Hello {0}","count","{0} items"));
        r.register("vi",Map.of("nav.home","TRANG CHỦ","greeting","Chào {0}"));
        ok("HOME".equals(r.text("nav.home")));
        r.select("vi-VN");
        ok("TRANG CHỦ".equals(r.text("nav.home")));
        ok("SYSTEM".equals(r.text("nav.system")));
        ok("HOME".equals(r.visible("HOME"))); // Never reverse-translate arbitrary app/user text.
        ok("A game".equals(r.visible("A game")));
        ok("Chào Player".equals(r.format("greeting","Player")));
        r.select("ar-EG");ok("HOME".equals(r.text("nav.home")));
        r.select("zh-Hant-TW");ok("SYSTEM".equals(r.text("nav.system")));
        ok("en".equals(LinguaRuntime.canonical("EN")));
        ok("zh-Hant-TW".equals(LinguaRuntime.canonical("zh-hant-tw")));
        for(String invalid:new String[]{"en_US","en--US","123","en-abcdefghi","a","", "en-!"}){
            try{LinguaRuntime.canonical(invalid);throw new AssertionError("accepted "+invalid);}
            catch(IllegalArgumentException expected){}
        }
        Map<String,String> immutable=new HashMap<>();
        immutable.put("x","GOOD");
        r.register("en-US",immutable);immutable.put("x","CORRUPTED");
        r.select("en-US");ok("GOOD".equals(r.text("x")));
        r.register("en-US",Map.of("bad","{0,broken}"));
        ok("Hello World".equals(r.format("greeting","World"))); // fallback to English before UI failure
        long initial=r.revision();
        final int[] updates={0};
        LinguaRuntime.Listener observer=(tag,rev)->updates[0]++;
        r.addListener(observer);
        r.select("en");
        ok(updates[0]==1 && r.revision()>initial);
        r.select("en");ok(updates[0]==1);
        r.notifyChanged();ok(updates[0]==2);
        r.removeListener(observer);
        r.select("ar");ok(r.isRtl());
        r.select("he-IL");ok(r.isRtl());
        r.select("vi");ok(!r.isRtl());
        r.registerBundledMessages("en",Map.of("system.close","Close"));
        r.registerBundledMessages("vi",Map.of("system.close","Đóng"));
        r.register("vi",Map.of("nav.home","TRANG CHỦ"));
        ok("Đóng".equals(r.text("system.close")));
        r.register("vi",Map.of("system.close","Đóng cửa sổ"));
        ok("Đóng cửa sổ".equals(r.text("system.close")));
        r.select("fr");ok("Close".equals(r.text("system.close")));
        System.out.println("LINGUA CONTRACT PASS");
    }
}
