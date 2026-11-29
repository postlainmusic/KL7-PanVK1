package com.postlain.kl7gpusystem;
import android.graphics.*;
import android.graphics.drawable.*;
import android.content.pm.ResolveInfo;
import android.view.*;
import android.widget.*;

/** Card-first console layout with color-matched icon and artwork layering. */
final class HomeCardRenderer {
 private HomeCardRenderer(){}
 static final class Tile{
  final FrameLayout card,slot;final View ring,glow;
  Tile(FrameLayout card,FrameLayout slot,View ring,View glow){this.card=card;this.slot=slot;this.ring=ring;this.glow=glow;}
  void setSelected(ConsoleHost h,boolean focus,boolean motion){
   ring.setVisibility(focus?View.VISIBLE:View.INVISIBLE);
   glow.animate().cancel();glow.animate().alpha(focus?1f:0f).setDuration(motion?360:0).start();
   card.animate().cancel();card.setElevation(focus?h.ux(16):h.ux(2));slot.setTranslationZ(focus?h.ux(30):0);
   card.animate().scaleX(focus?1.15f:1).scaleY(focus?1.15f:1).translationY(focus?-h.uy(10):0)
    .alpha(focus?1:.91f).setDuration(motion?360:0).start();
  }
 }
 static Tile build(ConsoleHost h,ResolveInfo game,Drawable icon,Drawable banner,String art,int width,int height){
  int edge=HomeColorEngine.edge(icon),accent=HomeColorEngine.accent(edge);
  FrameLayout slot=new FrameLayout(h);slot.setClipChildren(false);slot.setClipToPadding(false);
  FrameLayout card=new FrameLayout(h);card.setClipToOutline(true);card.setClipChildren(true);
  card.setFocusable(true);card.setFocusableInTouchMode(true);card.setClickable(true);
  card.setContentDescription(game.loadLabel(h.getPackageManager()));
  boolean hasArt=(art!=null&&!art.isEmpty())||banner!=null;
  int fade=HomeColorEngine.blend(edge,HomeColorEngine.light(edge)?0xfffaf9f6:HomeColorEngine.shade(edge,.72f),.24f);
  GradientDrawable surface=new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,hasArt?
      new int[]{HomeColorEngine.shade(edge,.65f),0xff091323}:
      new int[]{edge,edge,HomeColorEngine.blend(edge,fade,.6f),fade});
  surface.setCornerRadius(h.ux(26));surface.setStroke(Math.max(1,h.ux(1)),0x33ffffff);
  card.setBackground(surface);
  slot.addView(card,new FrameLayout.LayoutParams(width,height,Gravity.CENTER));
  if(hasArt){
   ImageView cover=new ImageView(h);cover.setScaleType(ImageView.ScaleType.CENTER_CROP);
   if(art!=null&&!art.isEmpty())h.loadCover(cover,art,width*2,false);else cover.setImageDrawable(banner);
   card.addView(cover,new FrameLayout.LayoutParams(-1,-1));
   View dim=new View(h);dim.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
      new int[]{0x3307101a,0x7f101a31,0xdd080d1b}));
   card.addView(dim,new FrameLayout.LayoutParams(-1,-1));
  }
  ImageView iconView=new ImageView(h);iconView.setImageDrawable(icon);iconView.setScaleType(ImageView.ScaleType.FIT_CENTER);
  FrameLayout.LayoutParams ip=new FrameLayout.LayoutParams(width/3,width/3,Gravity.LEFT|Gravity.CENTER_VERTICAL);
  ip.leftMargin=0;card.addView(iconView,ip);
  TextView title=h.cinematicText(game.loadLabel(h.getPackageManager()).toString(),35,true);
  title.setSingleLine(false);title.setMaxLines(2);
  title.setTextColor(hasArt?Color.WHITE:(HomeColorEngine.light(edge)?0xff102039:Color.WHITE));
  FrameLayout.LayoutParams np=new FrameLayout.LayoutParams(width*5/9,-1,Gravity.RIGHT);
  np.rightMargin=h.ux(16);title.setGravity(Gravity.CENTER_VERTICAL);card.addView(title,np);
  View ring=new View(h){
   final Paint p=new Paint(3);
   @Override protected void onDraw(Canvas canvas){
    float w=getWidth(),hh=getHeight(),radius=h.ux(29);
    p.setStyle(Paint.Style.STROKE);
    for(int j=3;j>0;j--){
     p.setColor(Color.argb(10+(7-j)*5,Color.red(accent),Color.green(accent),Color.blue(accent)));
     p.setStrokeWidth(Math.max(1,h.ux(j*3)));
     canvas.drawRoundRect(h.ux(12),h.uy(10),w-h.ux(12),hh-h.uy(10),radius,radius,p);
    }
    p.setColor(0xf2eaf7ff);p.setStrokeWidth(Math.max(1,h.ux(2)));
    canvas.drawRoundRect(h.ux(6),h.uy(5),w-h.ux(6),hh-h.uy(5),radius,radius,p);
    p.setStyle(Paint.Style.FILL);
   }
  };ring.setVisibility(View.INVISIBLE);
  slot.addView(ring,new FrameLayout.LayoutParams(width+h.ux(44),height+h.uy(42),Gravity.CENTER));
  View glow=new View(h){
   final Paint p=new Paint(3);
   @Override protected void onDraw(Canvas c){
    float w=getWidth(),hh=getHeight();
    p.setShader(new RadialGradient(w*.5f,hh*.70f,w*.65f,
      new int[]{Color.argb(65,Color.red(accent),Color.green(accent),Color.blue(accent)),0x08000000,0x00000000},null,Shader.TileMode.CLAMP));
    c.drawRect(0,0,w,hh,p);p.setShader(null);
   }
  };slot.addView(glow,0,new FrameLayout.LayoutParams(-1,-1));glow.setAlpha(0f);
  return new Tile(card,slot,ring,glow);
 }
}