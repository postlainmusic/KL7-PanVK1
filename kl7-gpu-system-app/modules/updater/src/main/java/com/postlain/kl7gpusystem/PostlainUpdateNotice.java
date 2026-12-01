package com.postlain.kl7gpusystem;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.Window;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import org.json.JSONArray;
import org.json.JSONObject;

/** Acknowledgement is persisted until the user explicitly presses Close. */
public final class PostlainUpdateNotice {
    private static final String PREF="postlain_update_notices";
    private static final Object LOCK=new Object();
    private static Dialog showing;
    private static Activity owner;
    private PostlainUpdateNotice(){}

    private static SharedPreferences store(Context c){
        return c.getApplicationContext().getSharedPreferences(PREF,Context.MODE_PRIVATE);
    }

    private static JSONArray array(String text){
        try{return new JSONArray(text);}catch(Exception ignored){return new JSONArray();}
    }

    private static void record(Context context,String id,String title,String detail){
        synchronized(LOCK){
            SharedPreferences p=store(context);
            JSONArray known=array(p.getString("known","[]"));
            for(int i=0;i<known.length();i++)if(id.equals(known.optString(i)))return;
            JSONArray pending=array(p.getString("pending","[]"));
            try{
                JSONObject event=new JSONObject();
                event.put("id",id);event.put("title",title);
                event.put("detail",detail);event.put("timestamp",System.currentTimeMillis());
                pending.put(event);known.put(id);
                if(known.length()>100){
                    JSONArray last=new JSONArray();
                    for(int i=known.length()-100;i<known.length();i++)last.put(known.optString(i));
                    known=last;
                }
                if(!p.edit().putString("known",known.toString())
                    .putString("pending",pending.toString()).commit())
                    PostlainLogger.warn("updater","NOTICE_PERSIST_FAILED","Pending update notice was not saved");
            }catch(Exception e){PostlainLogger.error("updater","NOTICE_RECORD_FAILED",e);}
        }
    }

    public static void recordApk(Context c,int from,int target,String version,String changelog){
        if(target<=0||target<=from)return;
        String title="Core APK · "+from+" → "+target;
        if(version!=null&&!version.isEmpty())title+=" ("+version+")";
        record(c,"apk-"+target,title,changelog==null||changelog.isEmpty()?
            "POSTLAIN Launcher Core updated.":changelog);
    }

    public static void recordModule(Context c,String module,String previous,String current,String changelog){
        if(module==null||!module.matches("[a-z0-9][a-z0-9-]{0,63}")||
           current==null||!current.matches("[0-9A-Za-z][0-9A-Za-z.+-]{0,63}"))return;
        record(c,"module-"+module+"-"+current,module+" · "+previous+" → "+current,
            changelog==null||changelog.isEmpty()?"Component updated.":changelog);
    }

    private static int dp(Activity a,float value){
        return Math.round(a.getResources().getDisplayMetrics().density*value);
    }
    private static TextView text(Activity a,String content,int size,int color,boolean bold){
        TextView v=new TextView(a);
        v.setText(content);v.setTextSize(size);v.setTextColor(color);
        v.setTypeface(Typeface.create(bold?"sans-serif-medium":"sans-serif",Typeface.NORMAL));
        v.setPadding(0,dp(a,4),0,dp(a,4));return v;
    }
    private static GradientDrawable background(int top,int bottom,float radius,Activity a){
        GradientDrawable shape=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{top,bottom});
        shape.setCornerRadius(dp(a,radius));shape.setStroke(dp(a,1),0xff607eaa);
        return shape;
    }

    public static void showPending(Activity a){
        if(a==null||a.isFinishing()||a.isDestroyed())return;
        synchronized(LOCK){
            JSONArray pending=array(store(a).getString("pending","[]"));
            if(pending.length()==0)return;
            if(showing!=null&&showing.isShowing()){
                if(owner==a)return;
                showing.dismiss();
            }
            Dialog dialog=new Dialog(a);
            dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
            dialog.setCancelable(false);dialog.setCanceledOnTouchOutside(false);
            LinearLayout content=new LinearLayout(a);
            content.setOrientation(LinearLayout.VERTICAL);
            content.setPadding(dp(a,28),dp(a,20),dp(a,28),dp(a,20));
            content.setBackground(background(0xff1b2d4c,0xff080e1b,22,a));
            content.addView(text(a,"POSTLAIN  /  SYSTEM SOFTWARE",12,0xffa9c5ef,true));
            content.addView(text(a,"Update completed",28,Color.WHITE,true));
            content.addView(text(a,pending.length()+" updated component(s)",14,0xffadc2e1,false));
            ScrollView scroll=new ScrollView(a);
            LinearLayout rows=new LinearLayout(a);
            rows.setOrientation(LinearLayout.VERTICAL);
            rows.setPadding(0,dp(a,10),0,dp(a,10));
            for(int i=0;i<pending.length();i++){
                JSONObject event=pending.optJSONObject(i);if(event==null)continue;
                LinearLayout block=new LinearLayout(a);
                block.setOrientation(LinearLayout.VERTICAL);
                block.setPadding(dp(a,13),dp(a,9),dp(a,13),dp(a,9));
                block.setBackground(background(0xff273955,0xff172338,10,a));
                block.addView(text(a,event.optString("title","Update"),17,Color.WHITE,true));
                block.addView(text(a,event.optString("detail","Updated."),13,0xffbdcfe7,false));
                LinearLayout.LayoutParams box=new LinearLayout.LayoutParams(-1,-2);
                box.bottomMargin=dp(a,9);rows.addView(block,box);
            }
            scroll.addView(rows);
            content.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
            TextView close=text(a,"✕   CLOSE",18,Color.WHITE,true);
            close.setGravity(Gravity.CENTER);
            close.setFocusable(true);close.setClickable(true);
            close.setPadding(dp(a,16),dp(a,12),dp(a,16),dp(a,12));
            close.setBackground(background(0xff416baf,0xff254777,12,a));
            LinearLayout.LayoutParams action=new LinearLayout.LayoutParams(-1,-2);
            action.topMargin=dp(a,10);content.addView(close,action);
            close.setOnClickListener(v->{
                synchronized(LOCK){
                    store(a).edit().putString("pending","[]").commit();
                    dialog.dismiss();
                    if(showing==dialog){showing=null;owner=null;}
                }
            });
            dialog.setContentView(content);
            dialog.show();
            Window w=dialog.getWindow();
            if(w!=null){
                w.setBackgroundDrawableResource(android.R.color.transparent);
                w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
                WindowManager.LayoutParams p=w.getAttributes();
                p.dimAmount=0.85f;
                DisplayMetrics m=a.getResources().getDisplayMetrics();
                p.width=Math.round(m.widthPixels*.90f);
                p.height=Math.round(m.heightPixels*.90f);
                w.setAttributes(p);
            }
            showing=dialog;owner=a;
            close.requestFocus();
        }
    }
}
