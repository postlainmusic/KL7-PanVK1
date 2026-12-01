package com.postlain.kl7gpusystem.corepro;
/** Stable semantic actions for controller/keyboard/touch adapters across OSs. */
public final class CoreProInputContract {
 public static final int VERSION=1;
 public enum Source { CONTROLLER,KEYBOARD,TOUCH,REMOTE }
 public enum Action { CONFIRM,BACK,UP,DOWN,LEFT,RIGHT,NEXT_SECTION,PREVIOUS_SECTION,PLAY_PAUSE,OPEN_CONTROL_CENTER }
 public static final class Command {
  public final Source source;public final Action action;public final boolean pressed;
  public Command(Source source,Action action,boolean pressed){
   if(!com.postlain.foundation.PortableInputSemantics.validCommand(
       source==null?null:source.name(),action==null?null:action.name()))
    throw new IllegalArgumentException("input");
   this.source=source;this.action=action;this.pressed=pressed;
  }
 }
 private CoreProInputContract(){}
}
