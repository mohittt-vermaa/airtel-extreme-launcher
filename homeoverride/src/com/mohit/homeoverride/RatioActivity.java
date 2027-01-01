package com.mohit.homeoverride;
import android.app.Activity; import android.os.Bundle; import android.provider.Settings;
import android.view.*; import android.widget.*; import android.graphics.*; import android.graphics.drawable.*;
public class RatioActivity extends Activity{
 int pct=96; TextView val,mode;
 GradientDrawable glass(int a,int r){GradientDrawable g=new GradientDrawable();g.setColor(Color.argb(a,20,28,40));g.setCornerRadius(r);g.setStroke(2,Color.argb(90,255,255,255));return g;}
 TextView tv(String s,int sp,int c){TextView t=new TextView(this);t.setText(s);t.setTextSize(sp);t.setTextColor(c);return t;}
 Button btn(String s){Button b=new Button(this);b.setText(s);b.setTextSize(20);b.setTextColor(Color.WHITE);b.setBackground(glass(190,36));b.setFocusable(true);return b;}
 void apply(boolean auto){
  try{
   if(auto){Settings.Global.putString(getContentResolver(),"display_size_forced","");
    Settings.Global.putInt(getContentResolver(),"display_scaling_force",0);
    mode.setText("Mode: Auto (full 1920 x 1080)");}
   else{int w=1920*pct/100,h=1080*pct/100;
    Settings.Global.putInt(getContentResolver(),"display_scaling_force",1);
    Settings.Global.putString(getContentResolver(),"display_size_forced",w+","+h);
    mode.setText("Mode: Manual "+pct+"%  ("+w+" x "+h+", black border if TV cuts edges)");}
   getSharedPreferences("ratio",0).edit().putInt("pct",pct).putBoolean("auto",auto).apply();
  }catch(Exception e){mode.setText("Could not apply: permission missing. Run setup once from computer.");}
 }
 protected void onCreate(Bundle b){super.onCreate(b);
  pct=getSharedPreferences("ratio",0).getInt("pct",96);
  LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);
  root.setPadding(120,70,120,70);root.setBackgroundColor(Color.rgb(10,16,26));
  root.addView(tv("Display Ratio",40,Color.WHITE));
  root.addView(tv("If the TV cuts the edges, shrink the picture a little. Auto is full screen.",19,Color.rgb(180,195,215)));
  mode=tv("",20,Color.rgb(140,220,170));root.addView(mode);
  LinearLayout row=new LinearLayout(this);row.setOrientation(LinearLayout.HORIZONTAL);row.setPadding(0,50,0,30);
  Button minus=btn("  -  Smaller");Button plus=btn("Bigger  +  ");Button auto=btn("Auto (full)");
  val=tv(pct+"%",44,Color.WHITE);val.setPadding(60,0,60,0);
  minus.setOnClickListener(v->{if(pct>88)pct-=2;val.setText(pct+"%");apply(false);});
  plus.setOnClickListener(v->{if(pct<100)pct+=2;val.setText(pct+"%");apply(false);});
  auto.setOnClickListener(v->apply(true));
  row.addView(minus);row.addView(val);row.addView(plus);row.addView(auto);
  root.addView(row);
  root.addView(tv("Use Left/Right to choose, OK to apply. Back to exit. Best fix is still TV Menu > Picture > Picture Size > Screen Fit.",17,Color.rgb(160,175,195)));
  setContentView(root);minus.requestFocus();
  boolean wasAuto=getSharedPreferences("ratio",0).getBoolean("auto",true);
  mode.setText(wasAuto?"Mode: Auto (full 1920 x 1080)":"Mode: Manual "+pct+"%");
 }
}
