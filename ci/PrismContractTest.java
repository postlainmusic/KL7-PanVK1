import com.postlain.kl7gpusystem.prism.*;
public class PrismContractTest {
 public static void main(String[] args){
  PrismRuntime r=new PrismRuntime(); PrismTheme d=r.snapshot();
  if(d.resolveLegacyColor(0xff03060c)!=0xff03060c || !d.motion)throw new AssertionError();
  PrismTheme t=new PrismTheme("test",1,2,3,4,"sans-serif","sans-serif-light","sans-serif-medium",false,false);
  r.activate(t);
  if(r.snapshot().resolveLegacyColor(0xff7ebeff)!=4 || r.snapshot().resolveLegacyColor(0xff123456)!=0xff123456 || r.revision()!=1)throw new AssertionError();
  r.reset();if(!r.snapshot().id.equals("postlain.default"))throw new AssertionError();
  System.out.println("PRISM CONTRACT PASS");
 }
}
