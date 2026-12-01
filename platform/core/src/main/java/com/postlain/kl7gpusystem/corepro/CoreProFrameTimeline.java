package com.postlain.kl7gpusystem.corepro;
import java.util.Arrays;
/** Statistics for host-provided frame timings. */
public final class CoreProFrameTimeline {
 private static final int WINDOW=180;
 private final long[] durations=new long[WINDOW];
 private int count,index;
 public static final class Snapshot {
  public final int samples;public final double averageMilliseconds,p95Milliseconds,p99Milliseconds;
  Snapshot(int count,double avg,double p95,double p99){
   samples=count;averageMilliseconds=avg;p95Milliseconds=p95;p99Milliseconds=p99;
  }
 }
 public synchronized void record(long durationNanos){
  if(durationNanos<=0||durationNanos>10_000_000_000L)return;
  durations[index]=durationNanos;index=(index+1)%WINDOW;if(count<WINDOW)count++;
 }
 public synchronized Snapshot snapshot(){
  if(count==0)return new Snapshot(0,Double.NaN,Double.NaN,Double.NaN);
  long[] sample=Arrays.copyOf(durations,count);Arrays.sort(sample);
  double sum=0;
  for(long v:sample)sum+=v;
  int p95=Math.max(0,(int)Math.ceil(count*0.95)-1);
  int p99=Math.max(0,(int)Math.ceil(count*0.99)-1);
  return new Snapshot(count,sum/count/1_000_000.0,sample[p95]/1_000_000.0,sample[p99]/1_000_000.0);
 }
}
