package com.postlain.kl7gpusystem.corepro;
/** ABI-compatible timeline surface; ring buffer and percentile calculations are in commonMain. */
public final class CoreProFrameTimeline {
 private final com.postlain.foundation.PortableFrameTimeline delegate=new com.postlain.foundation.PortableFrameTimeline();
 public static final class Snapshot {
  public final int samples;
  public final double averageMilliseconds,p95Milliseconds,p99Milliseconds;
  Snapshot(int count,double avg,double p95,double p99){
   samples=count;averageMilliseconds=avg;p95Milliseconds=p95;p99Milliseconds=p99;
  }
 }
 public synchronized void record(long durationNanos){delegate.record(durationNanos);}
 public synchronized Snapshot snapshot(){
  com.postlain.foundation.PortableFrameSnapshot r=delegate.snapshot();
  return new Snapshot(r.getSamples(),r.getAverageMilliseconds(),r.getP95Milliseconds(),r.getP99Milliseconds());
 }
}
