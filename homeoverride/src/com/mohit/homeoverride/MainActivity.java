package com.mohit.homeoverride;
import android.app.*; import android.app.usage.*; import android.content.pm.*; import android.graphics.*;
import android.graphics.drawable.GradientDrawable; import android.os.Bundle; import android.view.*; import android.widget.*;
import java.util.*; import android.app.usage.NetworkStatsManager; import android.net.ConnectivityManager; import android.os.StatFs; import java.io.File;
public class MainActivity extends Activity{
 int page=0; LinearLayout content; TextView tabW,tabD,title,sub;
 String fmtB(long b){ if(b<1024) return b+" B"; double v=b; String[] u={"KB","MB","GB","TB"}; int i=-1;
   while(v>=1024&&i<3){v/=1024;i++;} return String.format("%.1f %s",v,u[i]); }
 long dataBetween(long a,long b){ try{ NetworkStatsManager nsm=(NetworkStatsManager)getSystemService(NETWORK_STATS_SERVICE);
   android.app.usage.NetworkStats.Bucket bk=nsm.querySummaryForDevice(ConnectivityManager.TYPE_WIFI,null,a,b);
   return bk.getRxBytes()+bk.getTxBytes(); }catch(Exception e){ return -1; } }
 String fmt(long ms){ long m=ms/60000; if(m<60) return m+" min"; return (m/60)+" hr "+(m%60)+" min"; }
 GradientDrawable glass(int alpha,int radius){ GradientDrawable g=new GradientDrawable(
   GradientDrawable.Orientation.TL_BR,new int[]{Color.argb(alpha,255,255,255),Color.argb(alpha/2,180,220,255)});
   g.setCornerRadius(radius); g.setStroke(2,Color.argb(110,255,255,255)); return g; }
 GradientDrawable glassSel(int radius){ GradientDrawable g=new GradientDrawable(
   GradientDrawable.Orientation.TL_BR,new int[]{Color.argb(235,90,200,255),Color.argb(220,40,120,255)});
   g.setCornerRadius(radius); g.setStroke(3,Color.argb(220,255,255,255)); return g; }
 TextView tv(String s,int size,int color,String font){ TextView t=new TextView(this); t.setText(s);
   t.setTextSize(size); t.setTextColor(color); t.setTypeface(Typeface.create(font,Typeface.NORMAL)); return t; }
 TextView tab(String s,final int p){ TextView t=tv(s,20,Color.WHITE,"sans-serif-medium");
   t.setPadding(38,16,38,16); t.setFocusable(true); t.setGravity(Gravity.CENTER);
   t.setOnClickListener(v->show(p)); return t; }
 void styleTabs(){ tabW.setBackground(page==0?glassSel(60):glass(56,60));
   tabD.setBackground(page==1?glassSel(60):glass(56,60)); }
 public boolean onKeyDown(int code,KeyEvent e){
   if(code==KeyEvent.KEYCODE_DPAD_RIGHT&&page==0){ show(1); return true; }
   if(code==KeyEvent.KEYCODE_DPAD_LEFT&&page==1){ show(0); return true; }
   return super.onKeyDown(code,e); }
 void show(int p){ page=p; styleTabs(); content.removeAllViews();
   if(p==0){ title.setText("Digital Wellbeing"); sub.setText("Screen time  •  Today's apps"); buildWellbeing(); }
   else { title.setText("Data Usage"); sub.setText("Wi-Fi data  •  Storage"); buildData(); }
   (p==0?tabW:tabD).requestFocus(); }
 LinearLayout card(String label,String value,int vsize){ LinearLayout c=new LinearLayout(this);
   c.setOrientation(LinearLayout.VERTICAL); c.setPadding(40,30,40,30); c.setBackground(glass(64,44));
   c.addView(tv(label,14,Color.argb(200,170,220,255),"sans-serif-medium"));
   c.addView(tv(value,vsize,Color.WHITE,"sans-serif-thin")); return c; }
 void addCard(View v,int top,int bottom){ LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);
   lp.setMargins(0,top,0,bottom); content.addView(v,lp); }
 // phone-style donut chart
 static class Donut extends View{
  java.util.List<Long> vals; long total; int[] cols;
  Donut(android.content.Context c,java.util.List<Long> v,long t,int[] col){super(c);vals=v;total=t;cols=col;}
  protected void onDraw(Canvas cv){ int w=getWidth(),h=getHeight(); int d=Math.min(w,h);
   RectF r=new RectF((w-d)/2f+18,(h-d)/2f+18,(w+d)/2f-18,(h+d)/2f-18);
   Paint p=new Paint(Paint.ANTI_ALIAS_FLAG); p.setStyle(Paint.Style.STROKE);
   p.setStrokeWidth(34); p.setStrokeCap(Paint.Cap.ROUND);
   p.setColor(Color.argb(60,255,255,255)); cv.drawArc(r,0,360,false,p);
   float ang=-90;
   for(int i=0;i<vals.size()&&total>0;i++){ float sweep=vals.get(i)*360f/total;
     if(sweep<2) continue; p.setColor(cols[i%cols.length]);
     cv.drawArc(r,ang+2,Math.max(2,sweep-4),false,p); ang+=sweep; }
  }
 }
 static class WeekBars extends View{
  long[] days; String[] labels;
  WeekBars(android.content.Context c,long[] d,String[] l){super(c);days=d;labels=l;}
  protected void onDraw(Canvas cv){ int w=getWidth(),h=getHeight();
   long max=1; for(long v:days) max=Math.max(max,v);
   Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
   float slot=w/7f, bw=slot*0.52f;
   for(int i=0;i<7;i++){ float bh=(h-64)*(days[i]/(float)max); if(days[i]>0) bh=Math.max(14,bh);
     float x=slot*i+(slot-bw)/2f, y=h-40-bh;
     p.setShader(new LinearGradient(0,y,0,h-40,Color.rgb(90,210,255),Color.rgb(40,110,255),Shader.TileMode.CLAMP));
     cv.drawRoundRect(new RectF(x,y,x+bw,h-40),16,16,p); p.setShader(null);
     p.setColor(Color.argb(210,210,235,255)); p.setTextSize(19); p.setTextAlign(Paint.Align.CENTER);
     p.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
     cv.drawText(labels[i],slot*i+slot/2f,h-12,p);
     if(days[i]>0){ p.setColor(Color.WHITE); p.setTextSize(17);
       long m=days[i]/60000; cv.drawText(m>=60?(m/60)+"h":m+"m",slot*i+slot/2f,y-10,p); }
   }
  }
 }
 void buildWellbeing(){
  long now=System.currentTimeMillis(); Calendar cal=Calendar.getInstance();
  cal.set(Calendar.HOUR_OF_DAY,0); cal.set(Calendar.MINUTE,0); cal.set(Calendar.SECOND,0); cal.set(Calendar.MILLISECOND,0);
  UsageStatsManager usm=(UsageStatsManager)getSystemService(USAGE_STATS_SERVICE);
  List<UsageStats> stats=usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY,cal.getTimeInMillis(),now);
  Map<String,Long> map=new HashMap<>(); long total=0;
  if(stats!=null) for(UsageStats s:stats){ long t=s.getTotalTimeInForeground();
    if(t>60000){ map.put(s.getPackageName(),map.getOrDefault(s.getPackageName(),0L)+t); total+=t; } }
  List<Map.Entry<String,Long>> list=new ArrayList<>(map.entrySet());
  list.sort((a,c)->Long.compare(c.getValue(),a.getValue()));
  int[] dots={Color.rgb(80,200,255),Color.rgb(255,120,160),Color.rgb(120,255,190),Color.rgb(255,200,90),Color.rgb(180,140,255),Color.rgb(255,150,90)};
  // top row: donut (Today) + weekly bars (App activity)
  LinearLayout top=new LinearLayout(this); top.setOrientation(LinearLayout.HORIZONTAL);
  LinearLayout donutCard=new LinearLayout(this); donutCard.setOrientation(LinearLayout.VERTICAL);
  donutCard.setPadding(28,22,28,22); donutCard.setBackground(glass(64,44)); donutCard.setGravity(Gravity.CENTER_HORIZONTAL);
  donutCard.addView(tv("Today",22,Color.WHITE,"sans-serif-medium"));
  FrameLayout df=new FrameLayout(this);
  java.util.List<Long> vals=new ArrayList<>(); for(int i=0;i<Math.min(6,list.size());i++) vals.add(list.get(i).getValue());
  df.addView(new Donut(this,vals,total,dots),new FrameLayout.LayoutParams(240,240));
  LinearLayout dc=new LinearLayout(this); dc.setOrientation(LinearLayout.VERTICAL); dc.setGravity(Gravity.CENTER);
  TextView dt=tv(fmt(total),40,Color.WHITE,"sans-serif-light"); dt.setGravity(Gravity.CENTER); dc.addView(dt);
  TextView ds=tv(list.size()+" apps",16,Color.argb(200,200,230,255),"sans-serif"); ds.setGravity(Gravity.CENTER); dc.addView(ds);
  df.addView(dc,new FrameLayout.LayoutParams(-1,-1,Gravity.CENTER));
  donutCard.addView(df);
  top.addView(donutCard,new LinearLayout.LayoutParams(430,-1));
  // weekly
  long[] days=new long[7]; String[] labels=new String[7];
  String[] dn={"Sun","Mon","Tue","Wed","Thu","Fri","Sat"};
  for(int i=6;i>=0;i--){ Calendar c2=(Calendar)cal.clone(); c2.add(Calendar.DAY_OF_YEAR,-i);
    long a=c2.getTimeInMillis(), b2=(i==0)?now:a+86400000L;
    long sum=0; try{ Map<String,UsageStats> agg=usm.queryAndAggregateUsageStats(a,b2);
      if(agg!=null) for(UsageStats u:agg.values()) sum+=u.getTotalTimeInForeground(); }catch(Exception e){}
    days[6-i]=sum; labels[6-i]=(i==0)?"Today":dn[c2.get(Calendar.DAY_OF_WEEK)-1]; }
  LinearLayout weekCard=new LinearLayout(this); weekCard.setOrientation(LinearLayout.VERTICAL);
  weekCard.setPadding(36,24,36,20); weekCard.setBackground(glass(64,44));
  weekCard.addView(tv("App activity",24,Color.WHITE,"sans-serif-medium"));
  weekCard.addView(tv("Screen time, last 7 days",15,Color.argb(190,200,230,255),"sans-serif"));
  weekCard.addView(new WeekBars(this,days,labels),new LinearLayout.LayoutParams(-1,240));
  LinearLayout.LayoutParams wlp=new LinearLayout.LayoutParams(0,-1,1); wlp.setMargins(20,0,0,0);
  top.addView(weekCard,wlp);
  addCard(top,8,20);
  // app list compact (top 3) + timers/bedtime side cards
  LinearLayout bottom=new LinearLayout(this); bottom.setOrientation(LinearLayout.HORIZONTAL);
  LinearLayout appsCol=new LinearLayout(this); appsCol.setOrientation(LinearLayout.VERTICAL);
  PackageManager pm=getPackageManager(); int shown=0;
  for(Map.Entry<String,Long> e:list){ if(shown>=3)break;
    String name=e.getKey();
    try{ name=pm.getApplicationLabel(pm.getApplicationInfo(e.getKey(),0)).toString(); }catch(Exception ex){}
    if(name.contains(".")){ Map<String,String> known=new HashMap<>();
      known.put("com.gathin.tvhome","Home Screen"); known.put("com.google.android.backdrop","Screensaver");
      known.put("com.google.android.youtube.tv","YouTube"); known.put("app.netmirror.newtv","NetMirror");
      known.put("com.android.vending","Play Store"); known.put("com.termux","Termux");
      known.put("com.airtel.tv","Airtel Xstream"); known.put("me.efesser.flauncher","FLauncher");
      known.put("com.mohit.homeoverride","Digital Wellbeing");
      if(known.containsKey(name)) name=known.get(name); }
    LinearLayout c=new LinearLayout(this); c.setOrientation(LinearLayout.HORIZONTAL); c.setGravity(Gravity.CENTER_VERTICAL);
    c.setPadding(30,18,30,18); c.setBackground(glass(56,36));
    TextView dot=tv("●",18,dots[shown%dots.length],"sans-serif"); dot.setPadding(0,0,18,0); c.addView(dot);
    TextView n=tv(name,23,Color.WHITE,"sans-serif-medium");
    n.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1)); c.addView(n);
    c.addView(tv(fmt(e.getValue()),23,Color.argb(235,180,230,255),"sans-serif-light"));
    LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2); lp.setMargins(0,0,0,14);
    appsCol.addView(c,lp); shown++;
  }
  if(shown==0) appsCol.addView(tv("No data yet.",20,Color.WHITE,"sans-serif"));
  bottom.addView(appsCol,new LinearLayout.LayoutParams(0,-2,1.5f));
  // timers + bedtime (press OK to change; the setting is saved)
  android.content.SharedPreferences sp=getSharedPreferences("wb",MODE_PRIVATE);
  LinearLayout side=new LinearLayout(this); side.setOrientation(LinearLayout.VERTICAL);
  final String[] limits={"Off","1 hr","2 hr","3 hr","4 hr"};
  LinearLayout timer=new LinearLayout(this); timer.setOrientation(LinearLayout.VERTICAL);
  timer.setPadding(32,24,32,24); timer.setBackground(glass(64,40)); timer.setFocusable(true);
  timer.addView(tv("⏱  App timers",23,Color.WHITE,"sans-serif-medium"));
  final TextView timerVal=tv("Daily limit: "+limits[sp.getInt("limit",0)]+"  •  Press OK",17,Color.argb(220,190,230,255),"sans-serif");
  timer.addView(timerVal);
  timer.setOnClickListener(v->{ int n=(sp.getInt("limit",0)+1)%limits.length;
    sp.edit().putInt("limit",n).apply(); timerVal.setText("Daily limit: "+limits[n]+"  •  Press OK"); });
  side.addView(timer,new LinearLayout.LayoutParams(-1,-2));
  LinearLayout bed=new LinearLayout(this); bed.setOrientation(LinearLayout.VERTICAL);
  bed.setPadding(32,24,32,24); bed.setBackground(glass(64,40)); bed.setFocusable(true);
  bed.addView(tv("☾  Bedtime mode",23,Color.WHITE,"sans-serif-medium"));
  final TextView bedVal=tv(sp.getBoolean("bed",false)?"On  •  11 PM – 7 AM  •  Press OK":"Off  •  Press OK to turn on",17,Color.argb(220,190,230,255),"sans-serif");
  bed.addView(bedVal);
  bed.setOnClickListener(v->{ boolean n=!sp.getBoolean("bed",false);
    sp.edit().putBoolean("bed",n).apply();
    bedVal.setText(n?"On  •  11 PM – 7 AM  •  Press OK":"Off  •  Press OK to turn on"); });
  LinearLayout.LayoutParams blp2=new LinearLayout.LayoutParams(-1,-2); blp2.setMargins(0,16,0,0);
  side.addView(bed,blp2);
  LinearLayout.LayoutParams slp=new LinearLayout.LayoutParams(0,-2,1); slp.setMargins(20,0,0,0);
  bottom.addView(side,slp);
  addCard(bottom,0,8);
 }
 void buildData(){
  long now=System.currentTimeMillis(); Calendar cal=Calendar.getInstance();
  cal.set(Calendar.HOUR_OF_DAY,0); cal.set(Calendar.MINUTE,0); cal.set(Calendar.SECOND,0);
  long today=dataBetween(cal.getTimeInMillis(),now);
  cal.add(Calendar.DAY_OF_YEAR,-7); long week=dataBetween(cal.getTimeInMillis(),now);
  cal.add(Calendar.DAY_OF_YEAR,-23); long month=dataBetween(cal.getTimeInMillis(),now);
  long life=dataBetween(0,now);
  long free=0,totalSt=0; try{ StatFs sf=new StatFs(new File("/data").getPath());
    free=sf.getAvailableBytes(); totalSt=sf.getTotalBytes(); }catch(Exception e){}
  addCard(card("TODAY  •  WI-FI DATA",today<0?"—":fmtB(today),72),8,22);
  LinearLayout row=new LinearLayout(this); row.setOrientation(LinearLayout.HORIZONTAL);
  String[][] cs={{"LAST 7 DAYS",week<0?"—":fmtB(week)},{"LAST 30 DAYS",month<0?"—":fmtB(month)},{"LIFETIME DATA",life<0?"—":fmtB(life)}};
  for(int i=0;i<3;i++){ LinearLayout c=card(cs[i][0],cs[i][1],40);
    LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);
    if(i<2) lp.setMargins(0,0,18,0); row.addView(c,lp); }
  addCard(row,0,22);
  LinearLayout st=card("STORAGE FREE",fmtB(free)+"  /  "+fmtB(totalSt),44);
  FrameLayout barBg=new FrameLayout(this); GradientDrawable bb=new GradientDrawable();
  bb.setCornerRadius(10); bb.setColor(Color.argb(50,255,255,255)); barBg.setBackground(bb);
  View bar=new View(this); GradientDrawable bf=new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
    new int[]{Color.rgb(60,255,190),Color.rgb(140,230,255)}); bf.setCornerRadius(10); bar.setBackground(bf);
  int pct=totalSt>0?(int)(free*100/totalSt):0;
  barBg.addView(bar,new FrameLayout.LayoutParams(0,14));
  final View barF=bar; final int pctF=Math.max(3,pct);
  barBg.post(()->{ ViewGroup.LayoutParams lp=barF.getLayoutParams();
    lp.width=barBg.getWidth()*pctF/100; barF.setLayoutParams(lp); });
  LinearLayout.LayoutParams blp=new LinearLayout.LayoutParams(-1,14); blp.setMargins(0,18,0,4);
  st.addView(barBg,blp); addCard(st,0,16);
  content.addView(tv("Lifetime is the box's saved data history. A factory reset resets it to zero.",15,Color.argb(180,220,240,255),"sans-serif"));
 }
 protected void onCreate(Bundle b){ super.onCreate(b);
  getWindow().setFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN,WindowManager.LayoutParams.FLAG_FULLSCREEN);
  FrameLayout frame=new FrameLayout(this);
  View bg=new View(this){ protected void onDraw(Canvas c){ int w=getWidth(),h=getHeight();
    Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    p.setShader(new LinearGradient(0,0,w,h,new int[]{Color.rgb(7,14,34),Color.rgb(12,32,72),Color.rgb(6,58,96)},null,Shader.TileMode.CLAMP));
    c.drawRect(0,0,w,h,p);
    p.setShader(new RadialGradient(w*0.82f,h*0.12f,w*0.42f,Color.argb(120,40,170,255),Color.TRANSPARENT,Shader.TileMode.CLAMP));
    c.drawRect(0,0,w,h,p);
    p.setShader(new RadialGradient(w*0.08f,h*0.95f,w*0.38f,Color.argb(90,150,80,255),Color.TRANSPARENT,Shader.TileMode.CLAMP));
    c.drawRect(0,0,w,h,p); } };
  frame.addView(bg,new FrameLayout.LayoutParams(-1,-1));
  LinearLayout root=new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL);
  root.setPadding(96,48,96,40); frame.addView(root,new FrameLayout.LayoutParams(-1,-1));
  LinearLayout head=new LinearLayout(this); head.setOrientation(LinearLayout.HORIZONTAL); head.setGravity(Gravity.CENTER_VERTICAL);
  LinearLayout titles=new LinearLayout(this); titles.setOrientation(LinearLayout.VERTICAL);
  title=tv("Digital Wellbeing",38,Color.WHITE,"sans-serif-light"); titles.addView(title);
  sub=tv("Screen time  •  Today's apps",16,Color.argb(190,200,230,255),"sans-serif"); titles.addView(sub);
  titles.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1)); head.addView(titles);
  tabW=tab("◐  Wellbeing",0); tabD=tab("⇅  Data Usage",1);
  head.addView(tabW);
  LinearLayout.LayoutParams tlp=new LinearLayout.LayoutParams(-2,-2); tlp.setMargins(18,0,0,0);
  head.addView(tabD,tlp); root.addView(head);
  content=new LinearLayout(this); content.setOrientation(LinearLayout.VERTICAL);
  LinearLayout.LayoutParams clp=new LinearLayout.LayoutParams(-1,0,1); clp.setMargins(0,26,0,0);
  root.addView(content,clp);
  TextView hint=tv("◀ ▶  Switch page  •  Back to close",15,Color.argb(170,220,240,255),"sans-serif");
  root.addView(hint);
  setContentView(frame);
  show(getIntent()!=null?getIntent().getIntExtra("page",0):0);
 }
}
