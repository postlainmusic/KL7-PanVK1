package com.postlain.kl7gpusystem.corepro;
/** Versioned navigation ABI adapter; reducer and restore rules run in commonMain. */
public final class CoreProSessionState {
 public static final int SCHEMA=1;
 public enum View { HOME,LIBRARY,CINEMA,SYSTEM,PHONE }
 private final View view,consoleTab;
 private CoreProSessionState(View v,View tab){view=v;consoleTab=tab;}
 public CoreProSessionState(){this(View.HOME,View.HOME);}
 public CoreProSessionState enter(View v){
  if(v==view)return this;
  kotlin.Pair<String,String> next=com.postlain.foundation.PortableSessionPolicy.enter(
      view.name(),consoleTab.name(),v.name());
  return new CoreProSessionState(View.valueOf(next.getFirst()),View.valueOf(next.getSecond()));
 }
 public static View safeView(String value){
  return View.valueOf(com.postlain.foundation.PortableSessionPolicy.safeView(value));
 }
 public static CoreProSessionState restore(int schema,String v,String tab){
  kotlin.Pair<String,String> restored=com.postlain.foundation.PortableSessionPolicy.restore(schema,v,tab);
  return new CoreProSessionState(View.valueOf(restored.getFirst()),View.valueOf(restored.getSecond()));
 }
 public View view(){return view;}
 public View consoleTab(){return consoleTab;}
}
