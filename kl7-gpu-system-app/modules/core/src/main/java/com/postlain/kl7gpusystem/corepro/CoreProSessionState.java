package com.postlain.kl7gpusystem.corepro;
/** Schema-versioned minimal navigation state, independent of Android. */
public final class CoreProSessionState {
 public static final int SCHEMA=1;
 public enum View { HOME,LIBRARY,CINEMA,SYSTEM,PHONE }
 private final View view,consoleTab;
 private CoreProSessionState(View v,View tab){view=v;consoleTab=tab;}
 public CoreProSessionState(){this(View.HOME,View.HOME);}
 public CoreProSessionState enter(View v){if(v==view)return this;
  return new CoreProSessionState(v,v==View.PHONE?consoleTab:v);}
 public static View safeView(String value){try{return View.valueOf(value);}
  catch(IllegalArgumentException|NullPointerException e){return View.HOME;}}
 public static CoreProSessionState restore(int schema,String v,String tab){
  if(schema!=SCHEMA)return new CoreProSessionState();
  View t=safeView(tab);if(t==View.PHONE)t=View.HOME;
  return new CoreProSessionState(safeView(v),t);
 }
 public View view(){return view;}
 public View consoleTab(){return consoleTab;}
}
