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
   ring.animate().scaleX(focused?1.12f:1f).scaleY(focused?1.12f:1f)
      .translationY(focused?-h.uy(5):0).alpha(focused?1f:0f).setDuration(duration).start();
   glow.animate().cancel();glow.animate().alpha(focused?1f:0f).setDuration(duration).start();
   reflection.animate().cancel();reflection.animate().alpha(focused?.52f:0f).setDuration(duration).start();
   slot.setTranslationZ(focused?h.ux(32):0);
   card.animate().cancel();
   card.animate().scaleX(focused?1.12f:1f).scaleY(focused?1.12f:1f)
     .translationY(focused?-h.uy(5):0).alpha(focused?1f:.94f)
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
   int end=HomeColorEngine.light(edge)?HomeColorEngine.blend(edge,0xfff8fafc,.08f):
     HomeColorEngine.blend(edge,0xff12192c,.22f);
   p.setShader(new LinearGradient(0,0,w,hh*.5f,new int[]{
       edge,HomeColorEngine.blend(edge,end,.08f),end},new float[]{0,.35f,1},Shader.TileMode.CLAMP));
   c.drawRect(0,0,w,hh,p);p.setShader(null);
   // Controlled localized color bloom: glass has a light source, not a flat gradient.
   int bloom=Color.argb(22,Color.red(accent),Color.green(accent),Color.blue(accent));
   p.setShader(new RadialGradient(w*.72f,hh*1.04f,w*.78f,
       new int[]{bloom,0x08000000,0x00000000},null,Shader.TileMode.CLAMP));
   c.drawRect(0,0,w,hh,p);p.setShader(null);
   p.setShader(new LinearGradient(0,0,0,hh,new int[]{0x2affffff,0x05ffffff,0x00ffffff,0x0cffffff},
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
  // Focus energy is a rounded stroke, never a rectangular radial-gradient View.
  View reflection=new View(h){
   final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
   @Override protected void onDraw(Canvas c){
    float w=getWidth(),hh=getHeight();if(w<2||hh<2)return;
    p.setShader(new RadialGradient(w*.5f,hh*.5f,w*.48f,
      new int[]{Color.argb(72,Color.red(accent),Color.green(accent),Color.blue(accent)),0x00000000},null,Shader.TileMode.CLAMP));
    c.drawOval(new RectF(w*.12f,hh*.32f,w*.88f,hh*.69f),p);p.setShader(null);
   }
  };
  FrameLayout.LayoutParams refl=new FrameLayout.LayoutParams(width,h.uy(98),Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL);
  refl.bottomMargin=-h.uy(27);slot.addView(reflection,refl);reflection.setAlpha(0f);
  View glow=new View(h){
   final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
   @Override protected void onDraw(Canvas c){
    float w=getWidth(),hh=getHeight();if(w<2||hh<2)return;
    p.setStyle(Paint.Style.STROKE);
    RectF bounds=new RectF(h.ux(11),h.uy(11),w-h.ux(11),hh-h.uy(11));
    float rad=h.ux(26);
    for(int i=3;i>=1;i--){
      p.setColor(Color.argb(13+i*5,Color.red(accent),Color.green(accent),Color.blue(accent)));
      p.setStrokeWidth(h.ux(2+i*4));c.drawRoundRect(bounds,rad,rad,p);
    }
    p.setShader(null);p.setStyle(Paint.Style.FILL);
   }
  };
  slot.addView(glow,new FrameLayout.LayoutParams(width+h.ux(18),height+h.uy(18),Gravity.CENTER));
  glow.setAlpha(0f);
  FrameLayout card=new FrameLayout(h);card.setClipToOutline(true);card.setClipChildren(true);
  card.setFocusable(true);card.setFocusableInTouchMode(true);card.setClickable(true);
  card.setContentDescription(game.loadLabel(h.getPackageManager()));
  // A single rounded surface draws the card; no second flat rectangular fill behind it.
  GradientDrawable surface=new GradientDrawable();
  surface.setColor(android.graphics.Color.TRANSPARENT);surface.setCornerRadius(h.ux(24));
  card.setBackground(surface);
  card.addView(new GlassSurface(h,edge,accent),new FrameLayout.LayoutParams(-1,-1));
  if(hasArt){
   ImageView cover=new ImageView(h);cover.setScaleType(ImageView.ScaleType.CENTER_CROP);
   if(art!=null&&!art.isEmpty())h.loadCover(cover,art,width*2,false);else cover.setImageDrawable(banner);
   card.addView(cover,new FrameLayout.LayoutParams(-1,-1));
   View veil=new View(h);
   veil.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
    new int[]{0x06ffffff,0x00000000,0x3a08142b}));
   card.addView(veil,new FrameLayout.LayoutParams(-1,-1));
  }
  // Visual-only content: genuine game artwork takes precedence; labels live in the hero.
  if(!hasArt){
   ImageView iconView=new ImageView(h);
   iconView.setImageDrawable(icon);
   iconView.setScaleType(ImageView.ScaleType.FIT_CENTER);
   GradientDrawable iconFrame=new GradientDrawable();
   iconFrame.setColor(0x08000000);iconFrame.setCornerRadius(h.ux(34));
   iconView.setBackground(iconFrame);
   iconView.setClipToOutline(true);
   FrameLayout.LayoutParams ip=new FrameLayout.LayoutParams(width/3,height*3/5,Gravity.CENTER);
   card.addView(iconView,ip);
  }
  slot.addView(card,new FrameLayout.LayoutParams(width,height,Gravity.CENTER));
  // Sharp vector focus border sits outside clipped artwork and scales with the tile.
  View ring=new View(h){
   final Paint p=new Paint(3);
   @Override protected void onDraw(Canvas c){
    float w=getWidth(),hh=getHeight(),rad=h.ux(34);
    p.setStyle(Paint.Style.STROKE);
    p.setColor(0xffdcecff);p.setStrokeWidth(Math.max(1,h.ux(2f)));
    c.drawRoundRect(new RectF(h.ux(10),h.uy(10),w-h.ux(10),hh-h.uy(10)),rad,rad,p);
    p.setStyle(Paint.Style.FILL);
   }
  };
  ring.setVisibility(View.INVISIBLE);
  slot.addView(ring,new FrameLayout.LayoutParams(width+h.ux(18),height+h.uy(18),Gravity.CENTER));
  return new Tile(card,slot,ring,glow,reflection);
 }
}
