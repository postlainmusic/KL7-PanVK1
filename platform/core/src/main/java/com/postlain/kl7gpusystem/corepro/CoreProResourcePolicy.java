package com.postlain.kl7gpusystem.corepro;
import java.util.Objects;
/** Advisory budgets for POSTLAIN-owned tasks, not control of other applications. */
public final class CoreProResourcePolicy {
 public enum Experience { ESSENTIAL, CINEMA, MUSIC, GAMING, CONNECTED }
 public enum Pressure { NORMAL, CONSTRAINED, CRITICAL }
 public static final class Signals {
  public final boolean lowMemory, powerSave, networkValidated, networkMetered;
  public final int thermalStatus, batteryPercent;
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
 private Experience experience=Experience.ESSENTIAL;
 private Signals signals=Signals.unknown();
 private Budget budget=evaluate(experience,signals);
 public synchronized void setExperience(Experience next){
  experience=Objects.requireNonNull(next);budget=evaluate(experience,signals);
 }
 public synchronized void updateSignals(Signals next){
  signals=Objects.requireNonNull(next);budget=evaluate(experience,signals);
 }
 public synchronized Budget snapshot(){return budget;}
 public static Budget evaluate(Experience x,Signals s){
  Objects.requireNonNull(x);Objects.requireNonNull(s);
  boolean batteryLow=s.batteryPercent>=0&&s.batteryPercent<=15;
  Pressure p=s.thermalStatus>=4||(s.lowMemory&&s.powerSave)?Pressure.CRITICAL:
   (s.lowMemory||s.thermalStatus>=2||s.powerSave||batteryLow)?Pressure.CONSTRAINED:Pressure.NORMAL;
  boolean effects=p==Pressure.NORMAL&&x!=Experience.GAMING;
  boolean sync=s.networkValidated&&!s.networkMetered&&p!=Pressure.CRITICAL&&x!=Experience.GAMING;
  boolean assets=sync&&p==Pressure.NORMAL&&x!=Experience.CINEMA;
  return new Budget(x,p,effects,sync,assets,p==Pressure.NORMAL&&x!=Experience.GAMING?2:1);
 }
}
