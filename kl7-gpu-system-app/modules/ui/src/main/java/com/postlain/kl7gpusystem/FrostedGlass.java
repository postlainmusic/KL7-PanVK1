package com.postlain.kl7gpusystem;
import android.content.Context;import android.graphics.*;import android.os.Build;import android.view.*;import android.widget.*;
/** True GPU-blurred sampled background. Blur affects backdrop only, never the sharp text/icons. */
public final class FrostedGlass {
 private FrostedGlass(){}
 public static Bitmap capture(View background){
  if(background==null||background.getWidth()<1||background.getHeight()<1)return null;
  Bitmap b=Bitmap.createBitmap(384,216,Bitmap.Config.ARGB_8888);
  Canvas c=new Canvas(b);
  c.scale(384f/background.getWidth(),216f/background.getHeight());
  background.draw(c);
  return b;
 }
 public static void attach(FrameLayout panel,Bitmap snapshot){
  if(snapshot==null)return;
  ImageView sample=new ImageView(panel.getContext());
  sample.setImageBitmap(snapshot);sample.setScaleType(ImageView.ScaleType.MATRIX);
  sample.setAlpha(.66f);
  if(Build.VERSION.SDK_INT>=31)
   sample.setRenderEffect(RenderEffect.createBlurEffect(19f,19f,Shader.TileMode.CLAMP));
  panel.addView(sample,0,new FrameLayout.LayoutParams(-1,-1));
  panel.setOutlineProvider(new ViewOutlineProvider(){
   public void getOutline(View view,android.graphics.Outline outline){
    outline.setRoundRect(0,0,view.getWidth(),view.getHeight(),Math.min(view.getWidth(),view.getHeight())*.08f);
   }
  });panel.setClipToOutline(true);
  sample.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,oright,ob)->{
   int[] pos=new int[2];panel.getLocationOnScreen(pos);
   int w=panel.getResources().getDisplayMetrics().widthPixels;
   int h=panel.getResources().getDisplayMetrics().heightPixels;
   Matrix matrix=new Matrix();
   matrix.setScale(w/(float)snapshot.getWidth(),h/(float)snapshot.getHeight());
   matrix.postTranslate(-pos[0],-pos[1]);
   sample.setImageMatrix(matrix);
  });
 }
}