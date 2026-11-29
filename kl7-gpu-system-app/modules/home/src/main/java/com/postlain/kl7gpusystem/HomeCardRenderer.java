package com.postlain.kl7gpusystem;
import android.graphics.*;
import android.graphics.drawable.*;
import android.content.pm.ResolveInfo;
import android.view.*;
import android.widget.*;

/** HOME REBORN: artwork-first, icon-edge matched glass cards. No enlarged-icon backgrounds. */
final class HomeCardRenderer {
 private HomeCardRenderer(){}
 static final class Tile {
  final FrameLayout card,slot; final View ring,glow,reflection;
  Tile(FrameLayout card,FrameLayout slot,View ring,View glow,View reflection){
   this.card=card;this.slot=slot;this.ring=ring;this.glow=glow;this.reflection=reflection;
  }
  void setSelected(ConsoleHost h,boolean focused,boolean motion){
   long duration=motion?380:0;
   ring.setVisibility(focused?View.VISIBLE:View.INVISIBLE);
   ring.animate().cancel();
   ring.animate().scaleX(focused?1.25f:1f).scaleY(focused?1.25f:1f)
      .translationY(focused?-h.uy(14):0).setDuration(duration).start();
   glow.animate().cancel();glow.animate().alpha(focused?1f:0f).setDuration(duration).start();
   reflection.animate().cancel();reflection.animate().alpha(focused?.72f:.18f).setDuration(duration).start();
   slot.setTranslationZ(focused?h.ux(32):0);
   card.animate().cancel();
   card.animate().scaleX(focused?1.25f:1f).scaleY(focused?1.25f:1f)
     .translationY(focused?-h.uy(14):0).alpha(focused?1f:.94f)
     .setDuration(duration).setInterpolator(new android.view.animation.DecelerateInterpolator(1.7f)).start();
  }
 }
 static final class GlassSurface extends View {
  final int edge,accent; final Paint p=new Paint(3);
  GlassSurface(ConsoleHost h,int e,int a){super(h);edge=e;accent=a;setLayerType(View.LAYER_TYPE_HARDWARE,null);}
  @Override protected void onDraw(Canvas c){
   float w=getWidth(),hh=getHeight(),r=Math.min(w,hh)*.13f;
   if(w<1||hh<1)return;
   Path rounded=new Path();rounded.addRoundRect(new RectF(0,0,w,hh),r,r,Path.Direction.CW);
   c.save();c.clipPath(rounded);
   int end=HomeColorEngine.light(edge)?HomeColorEngine.blend(edge,0xffd8ddeb,.11f):
     HomeColorEngine.blend(edge,0xff111a38,.48f);
   p.setShader(new LinearGradient(0,0,w,hh*.5f,new int[]{
       edge,HomeColorEngine.blend(edge,end,.12f),end},new float[]{0,.35f,1},Shader.TileMode.CLAMP));
   c.drawRect(0,0,w,hh,p);p.setShader(null);
   // Controlled localized color bloom: glass has a light source, not a flat gradient.
   int bloom=Color.argb(105,Color.red(accent),Color.green(accent),Color.blue(accent));
   p.setShader(new RadialGradient(w*.72f,hh*1.04f,w*.78f,
       new int[]{bloom,0x20000000,0x00000000},null,Shader.TileMode.CLAMP));
   c.drawRect(0,0,w,hh,p);p.setShader(null);
   p.setShader(new LinearGradient(0,0,0,hh,new int[]{0x55ffffff,0x07ffffff,0x00ffffff,0x2affffff},
       new float[]{0,.24f,.72f,1},Shader.TileMode.CLAMP));
   c.drawRect(0,0,w,hh,p);p.setShader(null);
   p.setColor(0x26ffffff);p.setStrokeWidth(Math.max(1f,w*.004f));p.setStyle(Paint.Style.STROKE);
   c.drawRoundRect(new RectF(1,1,w-1,hh-1),r,r,p);p.setStyle(Paint.Style.FILL);
   c.restore();
  }
 }
 static Tile build(ConsoleHost h,ResolveInfo game,Drawable icon,Drawable banner,String art,int width,int height){
  int edge=HomeColorEngine.edge(icon),accent=HomeColorEngine.accent(edge);
  boolean hasArt=(art!=null&&!art.isEmpty())||banner!=null;
  FrameLayout slot=new FrameLayout(h);slot.setClipChildren(false);slot.setClipToPadding(false);
  View reflection=new View(h){
   final Paint p=new Paint(3);
   @Override protected void onDraw(Canvas c){
    float w=getWidth(),hh=getHeight();if(w<=0||hh<=0)return;
    p.setShader(new RadialGradient(w*.5f,hh*.18f,w*.52f,
     new int[]{Color.argb(85,Color.red(accent),Color.green(accent),Color.blue(accent)),
     0x160b1633,0x00000000},null,Shader.TileMode.CLAMP));
    c.drawRect(0,0,w,hh,p);p.setShader(null);
   }
  };
  FrameLayout.LayoutParams refl=new FrameLayout.LayoutParams(width+h.ux(56),h.uy(125),Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL);
  refl.bottomMargin=-h.uy(37);slot.addView(reflection,refl);reflection.setAlpha(.18f);
  View glow=new View(h){
   final Paint p=new Paint(3);
   @Override protected void onDraw(Canvas c){
    float w=getWidth(),hh=getHeight();if(w<=0||hh<=0)return;
    p.setShader(new RadialGradient(w*.5f,hh*.56f,w*.60f,
      new int[]{Color.argb(120,Color.red(accent),Color.green(accent),Color.blue(accent)),
      0x2e7355cf,0x00000000},null,Shader.TileMode.CLAMP));
    c.drawRect(0,0,w,hh,p);p.setShader(null);
   }
  };
  slot.addView(glow,new FrameLayout.LayoutParams(width+h.ux(100),height+h.uy(82),Gravity.CENTER));
  glow.setAlpha(0f);
  FrameLayout card=new FrameLayout(h);card.setClipToOutline(true);card.setClipChildren(true);
  card.setFocusable(true);card.setFocusableInTouchMode(true);card.setClickable(true);
  card.setContentDescription(game.loadLabel(h.getPackageManager()));
  GradientDrawable surface=new GradientDrawable();
  surface.setColor(edge);surface.setCornerRadius(h.ux(30));card.setBackground(surface);
  card.addView(new GlassSurface(h,edge,accent),new FrameLayout.LayoutParams(-1,-1));
  if(hasArt){
   ImageView cover=new ImageView(h);cover.setScaleType(ImageView.ScaleType.CENTER_CROP);
   if(art!=null&&!art.isEmpty())h.loadCover(cover,art,width*2,false);else cover.setImageDrawable(banner);
   card.addView(cover,new FrameLayout.LayoutParams(-1,-1));
   View veil=new View(h);
   veil.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
    new int[]{0x20091024,0x65111b38,0xc40b1125}));
   card.addView(veil,new FrameLayout.LayoutParams(-1,-1));
  }
  ImageView iconView=new ImageView(h);
  GradientDrawable iconFrame=new GradientDrawable();iconFrame.setColor(0x13ffffff);iconFrame.setCornerRadius(h.ux(24));
  iconView.setBackground(iconFrame);iconView.setClipToOutline(true);
  iconView.setImageDrawable(icon);iconView.setScaleType(ImageView.ScaleType.FIT_CENTER);
  int iconSize=width/3;
  FrameLayout.LayoutParams ip=new FrameLayout.LayoutParams(iconSize,iconSize,Gravity.LEFT|Gravity.CENTER_VERTICAL);
  ip.leftMargin=h.ux(24);card.addView(iconView,ip);
  TextView title=h.cinematicText(game.loadLabel(h.getPackageManager()).toString(),34,true);
  title.setSingleLine(false);title.setMaxLines(2);
  title.setTextColor(hasArt?Color.WHITE:(HomeColorEngine.light(edge)?0xff182237:Color.WHITE));
  title.setShadowLayer(h.ux(10),0,h.uy(2),hasArt?0x99000000:0x27000000);
  FrameLayout.LayoutParams np=new FrameLayout.LayoutParams(width*5/9,-1,Gravity.RIGHT);
  np.rightMargin=h.ux(12);title.setGravity(Gravity.CENTER_VERTICAL);card.addView(title,np);
  slot.addView(card,new FrameLayout.LayoutParams(width,height,Gravity.CENTER));
  View ring=new View(h){
   final Paint p=new Paint(3);
   @Override protected void onDraw(Canvas c){
    float w=getWidth(),hh=getHeight(),rad=h.ux(34);
    p.setStyle(Paint.Style.STROKE);
    for(int i=7;i>=1;i--){
     p.setColor(Color.argb(8+(8-i)*7,Color.red(accent),Color.green(accent),Color.blue(accent)));
     p.setStrokeWidth(Math.max(1,h.ux(i*3)));
     c.drawRoundRect(new RectF(h.ux(15),h.uy(14),w-h.ux(15),hh-h.uy(14)),rad,rad,p);
    }
    p.setColor(0xffe8f2ff);p.setStrokeWidth(Math.max(1,h.ux(2.5f)));
    c.drawRoundRect(new RectF(h.ux(10),h.uy(10),w-h.ux(10),hh-h.uy(10)),rad,rad,p);
    p.setStyle(Paint.Style.FILL);
   }
  };
  ring.setVisibility(View.INVISIBLE);
  slot.addView(ring,new FrameLayout.LayoutParams(width+h.ux(22),height+h.uy(20),Gravity.CENTER));
  return new Tile(card,slot,ring,glow,reflection);
 }
}
