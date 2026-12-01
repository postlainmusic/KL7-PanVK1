package com.postlain.kl7gpusystem.corepro;
/** Shared section reducer: Kotlin commonMain owns semantics, Java retains stable ABI. */
public final class CoreProExperienceNavigator {
 private CoreProExperienceNavigator(){}
 public static CoreProSessionState.View reduce(CoreProSessionState.View active,CoreProInputContract.Command command){
  if(active==null||command==null||!command.pressed)return active;
  String next=com.postlain.foundation.PortableNavigationReducer.reduce(active.name(),command.action.name(),true);
  return next==null?null:CoreProSessionState.View.valueOf(next);
 }
}
