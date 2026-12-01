package com.postlain.kl7gpusystem.prism;
/** Java UI adapter retaining theme snapshots; Kotlin commonMain owns revisioned state. */
public final class PrismRuntime {
 private final com.postlain.foundation.PortableRevisionedSnapshot<PrismTheme> state=
     new com.postlain.foundation.PortableRevisionedSnapshot<>(PrismTheme.defaults());
 public synchronized PrismTheme snapshot(){return state.snapshot();}
 public synchronized long revision(){return state.revision();}
 public synchronized void activate(PrismTheme theme){
  if(theme==null)throw new IllegalArgumentException("theme");
  state.replace(theme);
 }
 public synchronized void reset(){activate(PrismTheme.defaults());}
}
