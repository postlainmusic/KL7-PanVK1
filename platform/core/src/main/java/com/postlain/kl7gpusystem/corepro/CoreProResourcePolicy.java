package com.postlain.kl7gpusystem.corepro;
import java.util.Objects;
/** ABI-compatible Java adapter; portable decisions live in Kotlin commonMain. */
public final class CoreProResourcePolicy {
 public enum Experience { ESSENTIAL,CINEMA,MUSIC,GAMING,CONNECTED }
 public enum Pressure { NORMAL,CONSTRAINED,CRITICAL }
 public static final class Signals {
  public final boolean lowMemory,powerSave,networkValidated,networkMetered;
  public final int thermalStatus,batteryPercent;
  public Signals(boolean lowMemory,int thermalStatus,boolean powerSave,int batteryPercent,
                 boolean networkValidated,boolean networkMetered){
   this.lowMemory=lowMemory;this.thermalStatus=thermalStatus;this.powerSave=powerSave;
   this.batteryPercent=batteryPercent;this.networkValidated=networkValidated;this.networkMetered=networkMetered;
  }
  public static Signals unknown(){return new Signals(false,-1,false,-1,false,true);}
 }
 public static final class Budget {
  public final Experience experience;public final Pressure pressure;
  public final boolean optionalAnimationAllowed,backgroundSyncAllowed,autoAssetDownloadAllowed;
  public final int maximumOwnedIoJobs;
  Budget(Experience x,Pressure p,boolean a,boolean s,boolean d,int jobs){
   experience=x;pressure=p;optionalAnimationAllowed=a;backgroundSyncAllowed=s;
   autoAssetDownloadAllowed=d;maximumOwnedIoJobs=jobs;
  }
 }
 private final com.postlain.foundation.PortableResourceSession session =
     new com.postlain.foundation.PortableResourceSession();
 public synchronized void setExperience(Experience next){
  session.setExperience(Objects.requireNonNull(next).name());
 }
 public synchronized void updateSignals(Signals next){
  Signals s=Objects.requireNonNull(next);
  session.updateSignals(s.lowMemory,s.thermalStatus,s.powerSave,s.batteryPercent,
     s.networkValidated,s.networkMetered);
 }
 public synchronized Budget snapshot(){
  com.postlain.foundation.PortableResourceBudget result=session.snapshot();
  return new Budget(Experience.valueOf(session.experience()),Pressure.valueOf(result.getPressure()),
      result.getOptionalAnimationAllowed(),result.getBackgroundSyncAllowed(),
      result.getAutoAssetDownloadAllowed(),result.getMaximumOwnedIoJobs());
 }
 public static Budget evaluate(Experience x,Signals s){
  Objects.requireNonNull(x);Objects.requireNonNull(s);
  com.postlain.foundation.PortableResourceBudget result =
      com.postlain.foundation.PortableResourcePolicy.evaluate(x.name(),s.lowMemory,
         s.thermalStatus,s.powerSave,s.batteryPercent,s.networkValidated,s.networkMetered);
  return new Budget(x,Pressure.valueOf(result.getPressure()),
      result.getOptionalAnimationAllowed(),result.getBackgroundSyncAllowed(),
      result.getAutoAssetDownloadAllowed(),result.getMaximumOwnedIoJobs());
 }
}
