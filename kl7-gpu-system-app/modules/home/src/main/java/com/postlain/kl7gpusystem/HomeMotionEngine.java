package com.postlain.kl7gpusystem;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.widget.ImageView;
/** Coordinated home-only card, hero and banner transitions. */
final class HomeMotionEngine{
 private HomeMotionEngine(){}
 static void transition(FeatureHost h,View hero,HomeCardRenderer.Tile[] tiles,int index){
  boolean animated=h.v3MotionEnabled();
  for(int i=0;i<tiles.length;i++)if(tiles[i]!=null)tiles[i].setSelected(h,i==index,animated);
  if(!animated)return;
  hero.animate().cancel();hero.setAlpha(.84f);hero.setTranslationY(h.uy(7));
  hero.animate().alpha(1f).translationY(0).setDuration(450).start();
 }
 static void banner(FeatureHost h,Drawable banner){
  ImageView target=((MainBackground)h.featureBackgroundView()).backdrop,previous=((MainBackground)h.featureBackgroundView()).previous;
  target.setTag(new Object());target.animate().cancel();previous.animate().cancel();
  previous.setImageDrawable(target.getDrawable());previous.setAlpha(target.getAlpha());
  target.setScaleType(ImageView.ScaleType.CENTER_CROP);target.setImageDrawable(banner);target.setAlpha(0f);
  target.animate().alpha(1f).setDuration(h.v3MotionEnabled()?630:0).start();
  previous.animate().alpha(0f).setDuration(h.v3MotionEnabled()?630:0).start();
 }
 static void clear(FeatureHost h){
  ImageView target=((MainBackground)h.featureBackgroundView()).backdrop,previous=((MainBackground)h.featureBackgroundView()).previous;
  target.animate().cancel();previous.animate().cancel();
  target.setImageDrawable(null);target.setAlpha(0f);
  previous.setImageDrawable(null);previous.setAlpha(0f);
 }
}