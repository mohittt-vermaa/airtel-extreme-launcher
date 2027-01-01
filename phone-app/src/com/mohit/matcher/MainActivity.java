package com.mohit.matcher;
import android.app.Activity; import android.content.*;
import android.graphics.*; import android.graphics.drawable.*;
import android.net.Uri; import android.os.*; import android.view.*; import android.widget.*;
import java.io.*; import java.net.*; import java.util.*; import java.util.concurrent.*;

// Matcher Launcher companion — layout matched to Mohit's Clean Your TV
// reference screenshots: Welcome (eyebrow, centred TV card, headline,
// status pill + white Start pill + accent link at the bottom), TV list,
// App settings, and the Step X of 3 setup flow. English everywhere.
public class MainActivity extends Activity{
 // Separate executors: live frames must never queue ahead of remote taps,
 // and a slow status/discovery probe must never block either of them.
 ExecutorService cmdIo=Executors.newSingleThreadExecutor();
 ExecutorService liveIo=Executors.newSingleThreadExecutor();
 ExecutorService statusIo=Executors.newSingleThreadExecutor();
 volatile String resolvedBase=null; volatile int liveGen=0; String guideReturn="list";
 Handler ui=new Handler(Looper.getMainLooper());
 SharedPreferences prefs; String screen="welcome"; int step=1; String brand="Airtel";
 TextView status; ImageView liveImg; volatile boolean liveOn=false;
 static final int INK=0xFFF2F4F8, SUB=0xFFA7ADBA, ACC=0xFF8B9DFF,
   CARD=0xFF10131C, BORD=0xFF2A3040, DARKTXT=0xFF0A0C12;
 int dp(int v){ return (int)(v*getResources().getDisplayMetrics().density); }

 String norm(String s){ s=s.trim();
   if(!s.startsWith("http")) s="http://"+s;
   while(s.endsWith("/")) s=s.substring(0,s.length()-1); return s; }
 String base(){ return norm(prefs.getString("server","192.168.29.97:8765")); }
 String hostOf(String b){ return b.replace("http://","").replace("https://",""); }
 // Saved address first, then the home server on Ethernet, then on Wi-Fi.
 // The server IP changes when it switches between the two, so the app
 // tries each one and saves whichever answers.
 // Direct first: the helper runs ON the TV box, phone talks to the TV IP.
 // Old home-server addresses stay only as a last fallback.
 List<String> candidates(){ LinkedHashSet<String> out=new LinkedHashSet<>();
   String box=prefs.getString("boxip","");
   if(box.length()>0) out.add("http://"+box+":8765");
   out.add(base()); out.add("http://192.168.29.97:8765");
   out.add("http://192.168.29.104:8765"); return new ArrayList<>(out); }
 // TV IP changed? Scan this Wi-Fi subnet for a TV helper (mode=tv).
 String scanTv(){ try{ String my=null;
   for(NetworkInterface ni:Collections.list(NetworkInterface.getNetworkInterfaces()))
     for(InetAddress a:Collections.list(ni.getInetAddresses()))
       if(a instanceof Inet4Address&&!a.isLoopbackAddress()) my=a.getHostAddress();
   if(my==null) return null;
   final String prefix=my.substring(0,my.lastIndexOf('.')+1);
   ExecutorService pool=Executors.newFixedThreadPool(48);
   List<Future<String>> futs=new ArrayList<>();
   for(int i=2;i<255;i++){ final String ip=prefix+i; if(ip.equals(my)) continue;
     futs.add(pool.submit(()->{ String b="http://"+ip+":8765";
       String r=probeFast(b); return (r!=null&&r.contains("\"mode\""))?b:null; })); }
   pool.shutdown();
   for(Future<String> f:futs){ try{ String b=f.get(6,TimeUnit.SECONDS);
     if(b!=null){ pool.shutdownNow(); return b; } }catch(Exception e){} }
 }catch(Exception e){} return null; }
 String probeFast(String b){ try{ HttpURLConnection c=
     (HttpURLConnection)new URL(b+"/api/status").openConnection();
   c.setConnectTimeout(350); c.setReadTimeout(600);
   if(c.getResponseCode()!=200){ c.disconnect(); return null; }
   String r=new String(readAll(c.getInputStream()),"UTF-8"); c.disconnect();
   return r.contains("\"ok\":true")?r:null;
 }catch(Exception e){ return null; } }
 String probe(String b){ try{ HttpURLConnection c=
     (HttpURLConnection)new URL(b+"/api/status").openConnection();
   c.setConnectTimeout(1800); c.setReadTimeout(3000);
   int code=c.getResponseCode();
   String r=new String(readAll(c.getInputStream()),"UTF-8"); c.disconnect();
   return (code==200&&(r.contains("\"ok\": true")||r.contains("\"ok\":true")))?r:null;
 }catch(Exception e){ return null; } }
 // Blocking: call only from a background executor. Returns base or null.
 String discover(){ for(String b:candidates()){ if(probe(b)!=null){
     resolvedBase=b; saveFound(b); return b; } }
   String tv=scanTv();
   if(tv!=null){ resolvedBase=tv; saveFound(tv); return tv; }
   resolvedBase=null; return null; }
 void saveFound(String b){ String h=hostOf(b);
   prefs.edit().putString("server",h).apply();
   // A direct TV answer also teaches the app the TV IP for next time
   String ip=h.replace(":8765","");
   if(!ip.equals("192.168.29.97")&&!ip.equals("192.168.29.104"))
     prefs.edit().putString("boxip",ip).apply(); }
 String server(){ String b=resolvedBase; return b!=null?b:discover(); }
 String triedList(){ StringBuilder t=new StringBuilder();
   for(String b:candidates()){ if(t.length()>0)t.append(", "); t.append(hostOf(b)); }
   return t.toString(); }
 void post(String json){ final String j=json;
   cmdIo.execute(()->{ for(int attempt=0;attempt<2;attempt++){
     String b=server();
     if(b==null){ msg("\u2715 No TV found (tried "+triedList()+" and scanned this Wi-Fi). TV on? Same Wi-Fi?"); return; }
     try{ HttpURLConnection c=(HttpURLConnection)new URL(b+"/api").openConnection();
       c.setRequestMethod("POST"); c.setDoOutput(true);
       c.setConnectTimeout(2500); c.setReadTimeout(5000);
       c.setRequestProperty("Content-Type","application/json");
       c.getOutputStream().write(j.getBytes("UTF-8"));
       int code=c.getResponseCode(); c.disconnect();
       if(code==200){ msg("\u25cf TV connected \u00b7 direct "+hostOf(b)+" \u00b7 no home server"); return; }
       msg("\u2715 TV "+hostOf(b)+" answered HTTP "+code+". Try again.");
       return;
     }catch(Exception e){ resolvedBase=null; /* address may have moved: rediscover + retry once */ }
   }
   msg("\u2715 Cannot reach the TV (tried "+triedList()
     +"). Check Wi-Fi, then tap Check connection in Settings."); }); }
 void send(String a){ buzz(); post("{\"action\":\""+a+"\"}"); }
 void hold(String d,String p){ post("{\"action\":\"hold\",\"dir\":\""+d+"\",\"phase\":\""+p+"\"}"); }
 void msg(String t){ ui.post(()->{ if(status!=null) status.setText(t); }); }
 void buzz(){ if(!prefs.getBoolean("haptics",true)) return;
   try{ ((Vibrator)getSystemService(VIBRATOR_SERVICE)).vibrate(12); }catch(Exception e){} }
 byte[] readAll(InputStream in) throws Exception{ ByteArrayOutputStream o=new ByteArrayOutputStream();
   byte[] buf=new byte[8192]; int n; while((n=in.read(buf))>0) o.write(buf,0,n); return o.toByteArray(); }
 void checkStatus(String looking,String ok,String off){ msg(looking);
   statusIo.execute(()->{ String found=discover();
     String body=found==null?null:probe(found);
     if(found==null){
       msg("\u2715 "+off.replace("\u25cc  ","")+" \u2014 no TV helper found on this Wi-Fi (tried "
         +triedList()+" and scanned). TV on? Same Wi-Fi?"); return; }
     String box=""; int i=body.indexOf("\"box\"");
     if(i>=0){ int q1=body.indexOf('"',body.indexOf(':',i)+1);
       int q2=q1<0?-1:body.indexOf('"',q1+1);
       if(q1>=0&&q2>q1) box=" \u00b7 box "+body.substring(q1+1,q2); }
     msg(ok+" \u00b7 direct to TV "+hostOf(found)+box+" \u00b7 no home server"); }); }
 void stopLive(){ liveOn=false; liveGen++; }

 // ---- reference-style building blocks ----
 GradientDrawable bg(){ return new GradientDrawable(
   GradientDrawable.Orientation.TOP_BOTTOM,new int[]{0xFF0A1020,0xFF05070D,0xFF020304}); }
 GradientDrawable cardBg(float r){ GradientDrawable g=new GradientDrawable();
   g.setColor(CARD); g.setCornerRadius(dp((int)r)); g.setStroke(1,BORD); return g; }
 GradientDrawable pillBg(int fill,boolean border){ GradientDrawable g=new GradientDrawable();
   g.setColor(fill); g.setCornerRadius(dp(60)); if(border) g.setStroke(1,BORD); return g; }
 TextView tv(String t,int size,int color){ TextView v=new TextView(this);
   v.setText(t); v.setTextSize(size); v.setTextColor(color); v.setLineSpacing(0,1.4f); return v; }
 TextView tvL(String t,int size,int color){ TextView v=tv(t,size,color);
   v.setTypeface(Typeface.create("sans-serif-light",Typeface.NORMAL)); return v; }
 LinearLayout col(){ LinearLayout l=new LinearLayout(this);
   l.setOrientation(LinearLayout.VERTICAL); return l; }
 LinearLayout row(){ LinearLayout l=new LinearLayout(this);
   l.setOrientation(LinearLayout.HORIZONTAL); l.setGravity(Gravity.CENTER_VERTICAL); return l; }
 void pad(View v,int l,int t,int r,int b){ v.setPadding(dp(l),dp(t),dp(r),dp(b)); }
 LinearLayout.LayoutParams lp(int w,int h,int top){ LinearLayout.LayoutParams p=
   new LinearLayout.LayoutParams(w,h); p.topMargin=dp(top); return p; }
 ScrollView page(LinearLayout body){ ScrollView s=new ScrollView(this);
   s.setBackground(bg()); s.setFillViewport(true);
   body.setPadding(dp(20),dp(18),dp(20),dp(28)); s.addView(body); return s; }
 TextView eyebrow(String t){ TextView v=tv(t,12,SUB); v.setLetterSpacing(0.28f); return v; }
 TextView backBtn(Runnable go){ TextView v=tvL("‹",32,INK); pad(v,0,0,24,4);
   v.setOnClickListener(x->go.run()); return v; }
 Button whitePill(String t){ Button b=new Button(this); b.setText(t); b.setAllCaps(false);
   b.setTextColor(DARKTXT); b.setTextSize(17); b.setBackground(pillBg(0xFFF4F6FA,false)); return b; }
 Button darkPill(String t){ Button b=new Button(this); b.setText(t); b.setAllCaps(false);
   b.setTextColor(INK); b.setTextSize(16); b.setBackground(pillBg(0xFF141824,true)); return b; }
 TextView accentLink(String t){ TextView v=tv(t,16,ACC); v.setGravity(Gravity.CENTER);
   pad(v,8,14,8,8); return v; }
 TextView statusPill(){ status=tv("◌  Looking for TVs on your Wi-Fi…",14,SUB);
   status.setBackground(pillBg(0xFF0D1017,true)); pad(status,16,9,16,9); return status; }
 View divider(){ View v=new View(this); v.setBackgroundColor(0xFF222836);
   v.setLayoutParams(new LinearLayout.LayoutParams(-1,1)); return v; }

 // Centred TV illustration, like the welcome reference: dark red screen,
 // clock top-left, small pills top-right, app tiles along the bottom, stand.
 View tvIllustration(){ View v=new View(this){
   protected void onDraw(Canvas c){ super.onDraw(c);
     float w=getWidth(),h=getHeight(); Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
     RectF tv=new RectF(dp(6),dp(4),w-dp(6),h-dp(26));
     p.setShader(new LinearGradient(tv.left,tv.top,tv.right,tv.bottom,
       0xFF3A0E14,0xFF12060C,Shader.TileMode.CLAMP));
     c.drawRoundRect(tv,dp(14),dp(14),p);
     p.setShader(null); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(2);
     p.setColor(0xFF4A2A30); c.drawRoundRect(tv,dp(14),dp(14),p);
     p.setStyle(Paint.Style.FILL); p.setColor(0xFFD8DCE6); p.setTextSize(dp(17));
     c.drawText("2:17",tv.left+dp(16),tv.top+dp(30),p);
     p.setColor(0x33FFFFFF);
     for(int i=0;i<3;i++) c.drawRoundRect(new RectF(tv.right-dp(118)+i*dp(38),
       tv.top+dp(16),tv.right-dp(88)+i*dp(38),tv.top+dp(28)),dp(6),dp(6),p);
     p.setColor(0xFFF2F4F8); p.setTextSize(dp(15));
     c.drawText("YouTube",tv.left+dp(16),tv.bottom-dp(58),p);
     int[] cols={0xFFC81E1E,0xFF1E6FD9,0xFF5A6270,0xFF0E8A7B};
     String[] names={"YouTube","prime video","",""};
     float tw=(tv.width()-dp(32)-dp(24))/4f;
     for(int i=0;i<4;i++){ float x=tv.left+dp(16)+i*(tw+dp(8));
       p.setColor(cols[i]);
       c.drawRoundRect(new RectF(x,tv.bottom-dp(48),x+tw,tv.bottom-dp(14)),dp(7),dp(7),p);
       if(names[i].length()>0){ p.setColor(0xFFFFFFFF); p.setTextSize(dp(10));
         c.drawText(names[i],x+dp(7),tv.bottom-dp(27),p); } }
     p.setColor(0xFF3A4152);
     c.drawRoundRect(new RectF(w/2-dp(34),h-dp(14),w/2+dp(34),h-dp(10)),dp(2),dp(2),p);
   }};
   v.setLayoutParams(new LinearLayout.LayoutParams(-1,dp(196))); return v; }

 // Settings-list illustration inside the setup step card.
 View stepIllustration(final int s){ View v=new View(this){
   protected void onDraw(Canvas c){ super.onDraw(c);
     float w=getWidth(),h=getHeight(); Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
     RectF box=new RectF(w*0.16f,dp(6),w*0.84f,h-dp(6));
     p.setColor(0xFF05070B); c.drawRoundRect(box,dp(14),dp(14),p);
     p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(2); p.setColor(BORD);
     c.drawRoundRect(box,dp(14),dp(14),p); p.setStyle(Paint.Style.FILL);
     float lx=box.left+dp(52), rx=box.right-dp(22);
     for(int i=0;i<4;i++){ float y=box.top+dp(26)+i*dp(30);
       boolean hot=(s==1&&i==2)||(s>=2&&i==1);
       if(hot){ p.setStyle(Paint.Style.STROKE); p.setColor(0xFF8A93A6); p.setStrokeWidth(2);
         c.drawRoundRect(new RectF(lx-dp(10),y-dp(13),rx+dp(8),y+dp(13)),dp(13),dp(13),p);
         p.setStyle(Paint.Style.FILL);
         p.setColor(ACC); c.drawCircle(rx-dp(8),y,dp(7),p);
         p.setColor(0xFF0A0C12); c.drawCircle(rx-dp(8),y,dp(3),p); }
       p.setColor(hot?0xFFD8DCE6:0xFF4A5162);
       c.drawRoundRect(new RectF(lx,y-dp(3),lx+(rx-lx)*(i%2==0?0.62f:0.45f),y+dp(3)),dp(3),dp(3),p);
     } }};
   v.setLayoutParams(new LinearLayout.LayoutParams(-1,dp(150))); return v; }

 protected void onCreate(Bundle b){ super.onCreate(b);
   prefs=getSharedPreferences("matcher",MODE_PRIVATE);
   getWindow().setStatusBarColor(0xFF05070D); getWindow().setNavigationBarColor(0xFF020304);
   showWelcome(); }
 public void onBackPressed(){
   if(screen.equals("welcome")) super.onBackPressed();
   else if(screen.equals("guide")){ if(guideReturn.equals("welcome")) showWelcome(); else showList(); }
   else showList(); }
 protected void onDestroy(){ stopLive();
   cmdIo.shutdownNow(); liveIo.shutdownNow(); statusIo.shutdownNow(); super.onDestroy(); }

 // ---- 1. Welcome (reference screen 1) ----
 void showWelcome(){ screen="welcome"; stopLive();
   LinearLayout body=col(); body.setMinimumHeight(
     getResources().getDisplayMetrics().heightPixels-dp(90));
   body.addView(eyebrow("MATCHER LAUNCHER"),lp(-1,-2,10));
   LinearLayout ill=col(); ill.setGravity(Gravity.CENTER_HORIZONTAL);
   LinearLayout illWrap=col(); illWrap.addView(tvIllustration());
   ill.addView(illWrap,new LinearLayout.LayoutParams(dp(300),-2));
   body.addView(ill,lp(-1,-2,44));
   body.addView(tvL("Your TV, calm again.",34,INK),lp(-1,-2,42));
   body.addView(tv("A soft liquid-glass home screen, your remote and live TV in one app. Five minutes to set up. Everything can be put back.",16,SUB),lp(-1,-2,14));
   View gap=new View(this);
   body.addView(gap,new LinearLayout.LayoutParams(-1,0,1f));
   LinearLayout sp=row(); sp.addView(statusPill()); body.addView(sp,lp(-1,-2,24));
   Button start=whitePill("Start");
   start.setOnClickListener(v->{ buzz(); step=1; showSetup(); });
   body.addView(start,lp(-1,dp(56),14));
   TextView link=accentLink("I've set up a TV before");
   link.setOnClickListener(v->{ buzz(); showList(); });
   body.addView(link,lp(-1,-2,4));
   TextView guide=accentLink("Setup guide \u2014 free TV, your own launcher");
   guide.setOnClickListener(v->{ buzz(); guideReturn="welcome"; showGuide(); });
   body.addView(guide,lp(-1,-2,0));
   setContentView(page(body));
   checkStatus("◌  Looking for TVs on your Wi-Fi…","●  TV connected on your Wi-Fi",
     "◌  Looking for TVs on your Wi-Fi…"); }

 // ---- 2. TV list (reference screen 2) ----
 void showList(){ screen="list"; stopLive();
   LinearLayout body=col();
   LinearLayout head=row();
   head.addView(tvL("Matcher",27,INK),new LinearLayout.LayoutParams(0,-2,1f));
   TextView gear=tv("⇄",20,SUB); pad(gear,16,8,4,8);
   gear.setOnClickListener(v->showSettings()); head.addView(gear);
   body.addView(head,lp(-1,-2,16));
   TextView setup=tv("+  Set up another TV",16,ACC);
   setup.setBackground(pillBg(0xFF0D1017,true)); pad(setup,18,15,18,15);
   setup.setOnClickListener(v->{ buzz(); step=1; showSetup(); });
   body.addView(setup,lp(-1,-2,18));
   LinearLayout sp=row(); sp.addView(statusPill()); body.addView(sp,lp(-1,-2,20));
   LinearLayout card=col(); card.setBackground(cardBg(20)); pad(card,20,6,20,6);
   card.addView(listRow("Remote","Every button, hold to move, edge scroll",()->showRemote()));
   card.addView(divider());
   card.addView(listRow("Live TV","See the TV screen here, tap to press OK",()->showLive()));
   card.addView(divider());
   card.addView(listRow("Setup guide","Run the TV free with your own launcher \u2014 what you need, what you don't, every step",
     ()->{ guideReturn="list"; showGuide(); }));
   body.addView(card,lp(-1,-2,18));
   setContentView(page(body));
   checkStatus("◌  Looking for TVs on your Wi-Fi…","●  TV connected",
     "◌  No TV yet — switch it on, same Wi-Fi"); }
 View listRow(String t,String s,Runnable go){
   LinearLayout r=row(); pad(r,0,16,0,16);
   LinearLayout mid=col(); mid.addView(tv(t,17,INK)); mid.addView(tv(s,14,SUB),lp(-1,-2,3));
   r.addView(mid,new LinearLayout.LayoutParams(0,-2,1f));
   r.addView(tv("›",22,SUB));
   r.setOnClickListener(v->{ buzz(); go.run(); }); return r; }

 // ---- 3. App settings (reference screen 3) ----
 void showSettings(){ screen="settings"; stopLive();
   LinearLayout body=col(); body.addView(backBtn(()->showList()));
   body.addView(tvL("App settings",27,INK),lp(-1,-2,6));
   LinearLayout card=col(); card.setBackground(cardBg(20)); pad(card,20,4,20,4);
   card.addView(toggleRow("Haptics","Small taps when a button is pressed.","haptics"));
   card.addView(divider());
   card.addView(toggleRow("Live preview","Show the TV screen on the Live TV page.","livepreview"));
   body.addView(card,lp(-1,-2,18));
   body.addView(eyebrow("ABOUT"),lp(-1,-2,26));
   LinearLayout about=col(); about.setBackground(cardBg(20)); pad(about,20,4,20,4);
   about.addView(infoRow("Version 1.5 - direct to TV, Device specs",null,null));
   about.addView(divider());
   about.addView(infoRow("Bundled home screen app","Matcher Launcher · liquid glass",null));
   about.addView(divider());
   about.addView(infoRow("TV address (direct, no home server)",null,prefs.getString("boxip","not set yet")+":8765"));
   about.addView(divider());
   LinearLayout sp=row(); sp.addView(statusPill()); 
   View chk=listRow("Check connection","",()->checkStatus("◌  Looking…","●  TV connected","◌  TV offline"));
   about.addView(chk);
   body.addView(about,lp(-1,-2,14));
   body.addView(sp,lp(-1,-2,14));
   body.addView(eyebrow("DEVICE"),lp(-1,-2,26));
   LinearLayout device=col(); device.setBackground(cardBg(20)); pad(device,20,4,20,4);
   device.addView(infoRow("Airtel Xstream TV box","Looking for your TV\u2026",null));
   body.addView(device,lp(-1,-2,14));
   loadDevice(device);
   LinearLayout links=col(); links.setBackground(cardBg(20)); pad(links,20,4,20,4);
   links.addView(listRow("Licences","",()->msg("●  Open source — see the GitHub guide")));
   links.addView(divider());
   links.addView(listRow("Privacy","",()->msg("●  Nothing leaves your home Wi-Fi")));
   links.addView(divider());
   links.addView(listRow("Setup guide","Free TV with your own launcher, step by step",
     ()->{ guideReturn="list"; showGuide(); }));
   links.addView(divider());
   links.addView(listRow("Report a problem","",()->msg("\u25cf  Tell Mohit what happened")));
   body.addView(links,lp(-1,-2,18));
   setContentView(page(body));
   checkStatus("◌  Looking…","●  TV connected","◌  TV offline"); }
 String jStr(String j,String k){ int i=j.indexOf("\""+k+"\""); if(i<0) return "";
   int q1=j.indexOf('"',j.indexOf(':',i)+1),q2=q1<0?-1:j.indexOf('"',q1+1);
   return (q1>=0&&q2>q1)?j.substring(q1+1,q2):""; }
 String jNum(String j,String k){ int i=j.indexOf("\""+k+"\""); if(i<0) return "";
   int c=j.indexOf(':',i)+1,e=c;
   while(e<j.length()&&"0123456789.".indexOf(j.charAt(e))>=0) e++;
   return j.substring(c,e); }
 void loadDevice(final LinearLayout card){
   statusIo.execute(()->{ String b=discover(); String body=null;
     if(b!=null) try{ HttpURLConnection c=(HttpURLConnection)
         new URL(b+"/api/device").openConnection();
       c.setConnectTimeout(2500); c.setReadTimeout(5000);
       body=new String(readAll(c.getInputStream()),"UTF-8"); c.disconnect();
     }catch(Exception e){}
     final String j=body;
     ui.post(()->{ if(!screen.equals("settings")) return; card.removeAllViews();
       if(j==null||!j.contains("\"ok\":true")){
         card.addView(infoRow("Airtel Xstream TV box",
           "TV not found - switch it on, same Wi-Fi, then reopen Settings.",null)); return; }
       String[][] rows={
         {"Device",jStr(j,"name")+" \u00b7 "+jStr(j,"maker")},
         {"Model",jStr(j,"model")+" ("+jStr(j,"device")+")"},
         {"Android",jStr(j,"android")},
         {"Build",jStr(j,"build")},
         {"RAM",jNum(j,"ram_free_mb")+" MB free of "+jNum(j,"ram_total_mb")+" MB"
           +(j.contains("\"ram_low\":true")?" \u00b7 low memory":"")},
         {"Storage",jNum(j,"storage_free_gb")+" GB free of "+jNum(j,"storage_total_gb")+" GB"},
         {"Display",jStr(j,"display")},
         {"Processor",jStr(j,"cpu")},
         {"TV IP",jStr(j,"ip")+" \u00b7 direct, no home server"},
         {"Uptime",jNum(j,"uptime_h")+" hours"},
         {"Helper",jStr(j,"helper")}};
       for(int i=0;i<rows.length;i++){ if(i>0) card.addView(divider());
         card.addView(infoRow(rows[i][0],rows[i][1],null)); }
     }); }); }
 View toggleRow(String t,String s,String key){
   LinearLayout r=row(); pad(r,0,16,0,16);
   LinearLayout mid=col(); mid.addView(tv(t,17,INK)); mid.addView(tv(s,14,SUB),lp(-1,-2,3));
   r.addView(mid,new LinearLayout.LayoutParams(0,-2,1f));
   Switch sw=new Switch(this); sw.setChecked(prefs.getBoolean(key,true));
   sw.setOnCheckedChangeListener((b,on)->prefs.edit().putBoolean(key,on).apply());
   r.addView(sw); return r; }
 View infoRow(String t,String s,String mono){
   LinearLayout c=col(); pad(c,0,16,0,16); c.addView(tv(t,17,INK));
   if(s!=null) c.addView(tv(s,14,SUB),lp(-1,-2,3));
   if(mono!=null){ TextView m=tv(mono,13,SUB);
     m.setTypeface(Typeface.MONOSPACE); m.setBackground(cardBg(10)); pad(m,14,10,14,10);
     c.addView(m,lp(-1,-2,10)); }
   return c; }

 // ---- Setup: 6 visual steps. Termux -> find IP -> enter IP -> auto setup ----
 static final String TERMUX_CMD=
   "am broadcast -a oem.intent.action.DEVELOPER_ENABLE --ez toggle_value true";
 String[] setupTitles={"Same Wi-Fi","Find your TV IP","Switch ADB on in Termux",
   "Enter the TV IP","Auto setup is working","Done"};
 String[] setupBody={
   "Connect the TV box to your home Wi-Fi (Settings, then Network). Keep this phone on the same Wi-Fi. No recharge is needed for any of this.",
   "On the TV remote open Settings, then Network. The number shown as \"IP address\" is your TV IP - for example 192.168.1.10. Write it down. You can also see it in Settings, Device Preferences, About, Status, or in your router's connected devices list.",
   "Install Termux on the TV box (Play Store or Downloader), open it and run the command below exactly. Note: the command does not show any IP - your IP is the number from the last step. After this, a popup may appear on the TV: tick \"Always allow\" and press Allow.",
   "Type the TV IP from step 2 here and press Start. That is the only thing you type - after this everything happens automatically on the TV itself - no home server. The helper already on the TV confirms it is your box and Home opens Matcher. (First time only: the launcher and helper are installed once, from the guide.)",
   "Sit back. Each line ticks green as it finishes. If a line stops, the reason is written under it - usually ADB is off, or Allow was not pressed on the TV.",
   "Press Home on the TV remote: your liquid-glass home screen should open. Remote and Live TV in this app now work direct to the TV, no home server - the app finds the TV again if its IP changes."};
 volatile boolean setupPolling=false;
 void showSetup(){ screen="setup"; stopLive(); setupPolling=false;
   LinearLayout body=col(); body.addView(backBtn(()->showList()));
   body.addView(tvL("Set up your TV",27,INK),lp(-1,-2,6));
   body.addView(tv("Six short steps. The picture in each step shows exactly what you will see.",16,SUB),lp(-1,-2,10));
   LinearLayout card=col(); card.setBackground(cardBg(20)); pad(card,20,20,20,20);
   card.addView(stepIllustration(step));
   card.addView(tvL("Step "+step+" of 6 \u00b7 "+setupTitles[step-1],21,INK),lp(-1,-2,16));
   card.addView(tv(setupBody[step-1],16,SUB),lp(-1,-2,10));
   if(step==3){
     TextView cmd=tv(TERMUX_CMD,13,ACC); cmd.setTypeface(Typeface.MONOSPACE);
     cmd.setBackground(cardBg(10)); pad(cmd,14,12,14,12); cmd.setTextIsSelectable(true);
     card.addView(cmd,lp(-1,-2,14));
     Button copy=darkPill("Copy the command");
     copy.setOnClickListener(v->{ buzz();
       ClipboardManager cm=(ClipboardManager)getSystemService(CLIPBOARD_SERVICE);
       cm.setPrimaryClip(ClipData.newPlainText("termux",TERMUX_CMD));
       msg("\u25cf  Copied - paste it in Termux on the TV"); });
     card.addView(copy,lp(-1,dp(52),12));
     card.addView(tv("No Termux? Try Settings, Device Preferences, About, press OK on Build seven times, then Developer options: switch on USB debugging and Network debugging.",14,SUB),lp(-1,-2,12));
   }
   EditText ipBox=null;
   if(step==4){
     ipBox=new EditText(this);
     ipBox.setText(prefs.getString("boxip",""));
     ipBox.setHint("192.168.1.10"); ipBox.setHintTextColor(SUB);
     ipBox.setTextColor(INK); ipBox.setTextSize(20); ipBox.setTypeface(Typeface.MONOSPACE);
     ipBox.setInputType(android.text.InputType.TYPE_CLASS_PHONE);
     ipBox.setBackground(cardBg(14)); pad(ipBox,18,16,18,16);
     card.addView(ipBox,lp(-1,-2,16));
     card.addView(tv("This is the TV box IP. No home server is used - the app talks straight to the TV, and finds it again if the IP changes.",14,SUB),lp(-1,-2,10));
   }
   final LinearLayout checks=col();
   if(step==5) card.addView(checks,lp(-1,-2,14));
   body.addView(card,lp(-1,-2,18));
   LinearLayout nav=row(); LinearLayout dots=row();
   for(int i=1;i<=6;i++){ TextView d=tv(i==step?"\u2501":"\u00b7",18,i==step?INK:SUB);
     d.setPadding(0,0,dp(7),0); dots.addView(d); }
   nav.addView(dots,new LinearLayout.LayoutParams(0,-2,1f));
   if(step>1&&step<5){ TextView prev=tv("Back",16,SUB); pad(prev,10,8,14,8);
     prev.setOnClickListener(v->{ buzz(); step--; showSetup(); }); nav.addView(prev); }
   if(step<4){ TextView next=tv("Next",17,ACC); pad(next,16,8,4,8);
     next.setOnClickListener(v->{ buzz(); step++; showSetup(); }); nav.addView(next); }
   body.addView(nav,lp(-1,-2,12));
   LinearLayout sp=row(); sp.addView(statusPill()); body.addView(sp,lp(-1,-2,8));
   if(step==4){ final EditText ipF=ipBox;
     Button start=whitePill("Start auto setup");
     start.setOnClickListener(v->{ buzz();
       String ip=ipF.getText().toString().trim();
       if(!ip.matches("(10|192\\.168|172\\.(1[6-9]|2\\d|3[01]))(\\.\\d{1,3}){2,3}")){
         msg("\u2715 That does not look like a TV IP. Example: 192.168.1.10"); return; }
       prefs.edit().putString("boxip",ip).apply();
       startSetup(ip); });
     body.addView(start,lp(-1,dp(56),16));
     TextView find=accentLink("I can't find the IP");
     find.setOnClickListener(v->{ buzz(); step=2; showSetup(); });
     body.addView(find,lp(-1,-2,2));
   }
   if(step==6){
     Button remote=whitePill("Open Remote");
     remote.setOnClickListener(v->{ buzz(); showRemote(); });
     body.addView(remote,lp(-1,dp(56),16));
     Button live=darkPill("Open Live TV");
     live.setOnClickListener(v->{ buzz(); showLive(); });
     body.addView(live,lp(-1,dp(54),12));
   }
   setContentView(page(body));
   if(step==5) pollSetup(checks);
   else checkStatus("\u25cc  Looking for TVs on your Wi-Fi\u2026","\u25cf  TV found - ready, no home server",
     "\u25cc  TV not found yet - TV on? Same Wi-Fi?");
 }
 void startSetup(final String ip){
   resolvedBase=null; step=5; showSetup();
   msg("\u25cc  Connecting direct to the TV\u2026");
   statusIo.execute(()->{ String b=server();
     if(b==null){ msg("\u2715 No TV helper found (tried "+triedList()
       +" and scanned). Is the helper installed on the TV and accessibility on? Same Wi-Fi?"); return; }
     try{ HttpURLConnection c=(HttpURLConnection)new URL(b+"/api").openConnection();
       c.setRequestMethod("POST"); c.setDoOutput(true);
       c.setConnectTimeout(3000); c.setReadTimeout(8000);
       c.setRequestProperty("Content-Type","application/json");
       c.getOutputStream().write(("{\"action\":\"setup\",\"box\":\""+ip+"\"}").getBytes("UTF-8"));
       String r=new String(readAll(c.getInputStream()),"UTF-8"); c.disconnect();
       if(r.contains("\"ok\": true")||r.contains("\"ok\":true"))
         msg("\u25cf  Auto setup started for TV "+ip+" - watch the ticks");
       else msg("\u2715 TV said: "+r);
     }catch(Exception e){ resolvedBase=null;
       msg("\u2715 Could not start setup: "+e.getMessage()); } });
 }
 void pollSetup(final LinearLayout checks){
   if(setupPolling) return; setupPolling=true;
   statusIo.execute(()->{ String last="";
     while(setupPolling&&screen.equals("setup")&&step==5){
       String b=resolvedBase; if(b==null) b=discover();
       String body=null;
       if(b!=null) try{ HttpURLConnection c=
           (HttpURLConnection)new URL(b+"/api/setup_status").openConnection();
         c.setConnectTimeout(2500); c.setReadTimeout(4000);
         body=new String(readAll(c.getInputStream()),"UTF-8"); c.disconnect();
       }catch(Exception e){ resolvedBase=null; }
       if(body!=null&&!body.equals(last)){ last=body; renderChecks(checks,body); }
       if(body!=null&&(body.contains("\"done\": true")||body.contains("\"done\":true"))){
         boolean ok=body.contains("\"ok\": true")||body.contains("\"ok\":true");
         setupPolling=false;
         ui.postDelayed(()->{ if(screen.equals("setup")&&step==5){
           if(ok){ step=6; showSetup(); }
           else msg("\u2715 Setup stopped - read the red line, fix it, then go back and start again"); } },1600);
         return; }
       try{ Thread.sleep(1200); }catch(Exception e){ return; }
     } });
 }
 void renderChecks(final LinearLayout checks,String json){
   final List<String[]> rows=new ArrayList<>();
   int i=0;
   while(true){ int n=json.indexOf("\"name\"",i); if(n<0) break;
     int q1=json.indexOf('"',json.indexOf(':',n)+1), q2=json.indexOf('"',q1+1);
     String name=json.substring(q1+1,q2);
     int okI=json.indexOf("\"ok\"",q2);
     boolean ok=json.substring(okI,Math.min(json.length(),okI+14)).contains("true");
     String detail=""; int dI=json.indexOf("\"detail\"",q2);
     if(dI>=0){ int d1=json.indexOf('"',json.indexOf(':',dI)+1), d2=json.indexOf('"',d1+1);
       if(d1>=0&&d2>d1) detail=json.substring(d1+1,d2); }
     rows.add(new String[]{name,ok?"1":"0",detail}); i=q2+1; }
   ui.post(()->{ if(!screen.equals("setup")) return; checks.removeAllViews();
     if(rows.isEmpty()) checks.addView(tv("\u25cc  Waiting for the TV\u2026",15,SUB));
     for(String[] r:rows){ boolean ok=r[1].equals("1");
       checks.addView(tv((ok?"\u2713  ":"\u2715  ")+r[0],16,ok?0xFF7EE2A0:0xFFFF8A8A),lp(-1,-2,8));
       if(r[2].length()>0) checks.addView(tv("     "+r[2],13,SUB),lp(-1,-2,2)); }
     if(status!=null) status.setText("\u25cc  Working\u2026 do not switch the TV off"); });
 }


 // ---- Setup guide: Airtel TV free with your own launcher ----
 LinearLayout guideCard(String title,String... lines){
   LinearLayout card=col(); card.setBackground(cardBg(20)); pad(card,20,18,20,18);
   card.addView(tvL(title,21,INK));
   for(String ln:lines){
     if(ln.startsWith("##")) card.addView(tv(ln.substring(2),16,INK),lp(-1,-2,16));
     else if(ln.startsWith(">>")){ TextView m=tv(ln.substring(2),13,ACC);
       m.setTypeface(Typeface.MONOSPACE); m.setBackground(cardBg(10));
       pad(m,14,10,14,10); m.setTextIsSelectable(true); card.addView(m,lp(-1,-2,10)); }
     else if(ln.startsWith("http")){ TextView m=tv(ln,15,ACC);
       pad(m,0,10,0,4); final String url=ln;
       m.setOnClickListener(v->{ try{ startActivity(new Intent(
         Intent.ACTION_VIEW,Uri.parse(url))); }catch(Exception e){
         msg("\u2715 No browser found on this phone"); } });
       card.addView(m,lp(-1,-2,4)); }
     else card.addView(tv("\u2022  "+ln,15,SUB),lp(-1,-2,9)); }
   return card; }
 void showGuide(){ screen="guide"; stopLive();
   LinearLayout body=col();
   body.addView(backBtn(()->{ if(guideReturn.equals("welcome")) showWelcome(); else showList(); }));
   body.addView(tvL("Setup guide",27,INK),lp(-1,-2,6));
   body.addView(tv("Run your Airtel Xstream TV free on your own Wi-Fi, with your own liquid-glass launcher, mouse, wellbeing, remote and live screen. Read the two lists first \u2014 most people need less than they think.",16,SUB),lp(-1,-2,12));
   LinearLayout sp=row(); sp.addView(statusPill()); body.addView(sp,lp(-1,-2,16));

   body.addView(guideCard("What you need",
     "Your own Airtel Xstream box (tested: VIP7220SIAI / Xstream4_AR, Android 12) and a TV with HDMI.",
     "Home Wi-Fi with internet \u2014 the box and this phone on the same Wi-Fi.",
     "The TV remote, for the first setup only.",
     "A Google account, for the Play Store.",
     "Nothing that stays on. Remote and Live TV run on the TV box itself (helper, port 8765) - no home server, no computer left running. A computer is only handy for the one-time first install.",
     "The Matcher launcher APK, from its official release, and the HomeOverride APK from this project.",
     "Optional: Key Mapper, if you want the remote's YouTube button to switch the mouse on and off."),
     lp(-1,-2,16));

   body.addView(guideCard("What you don't need",
     "No recharge. The box runs as a normal Android TV on your Wi-Fi: YouTube, Play Store, apps. Paid channels stay paid \u2014 this is not a recharge bypass.",
     "No root. Nothing here needs root.",
     "No factory reset \u2014 do not do one. There may be a signal-lock trap after a reset.",
     "No firmware flashing, and do not delete or disable the Airtel app or its OTA updater.",
     "No paid launcher premium \u2014 the free glass style is enough.",
     "No new TV, no new box, no USB cable \u2014 setup is over Wi-Fi (ADB).",
     "No port forwarding \u2014 never expose ADB or the TV remote helper (8765) to the internet. It is for your home Wi-Fi only."),
     lp(-1,-2,16));

   body.addView(guideCard("Step 1 \u2014 Wi-Fi",
     "Connect the box to the TV over HDMI and switch it on.",
     "If a recharge screen appears, ignore it: open Settings, then Network / Wi-Fi, and join your home Wi-Fi.",
     "The box IP can change later (DHCP). That is fine \u2014 the remote server finds the box by itself and checks it really is the Airtel box, so it never connects to a Fire Stick by mistake."),
     lp(-1,-2,16));

   body.addView(guideCard("Step 2 \u2014 Play Store, no recharge",
     "Play Store needs internet and a Google account, not a recharge.",
     "Open Play Store, sign in, and install or update apps normally.",
     "If it gets stuck: Settings, Apps, Google Play Store, Clear cache. Still stuck? Clear the Play Services cache too and restart the box.",
     "Reference video:",
     "https://youtu.be/YrA9uTGsAv0"),
     lp(-1,-2,16));

   body.addView(guideCard("Step 3 \u2014 Switch ADB on",
     "##Option A \u2014 Developer options (try first)",
     "Settings, Device Preferences, About: press OK on Build seven times. Then Developer options: switch on USB debugging, and Network / ADB debugging if it is shown.",
     "##Option B \u2014 Termux (what worked on the tested box)",
     "If Developer options are hidden, install Termux on the box and run:",
     ">>am broadcast -a oem.intent.action.DEVELOPER_ENABLE --ez toggle_value true",
     "The command does not show any IP. Your TV IP is in Settings, Network, IP address (step 2 of the visual setup). Then press Allow on the TV popup (tick Always allow). In this app: Start, step 4, type that IP, press Start auto setup - everything after that is automatic.",
     ">>adb connect <box-IP>:5555"),
     lp(-1,-2,16));

   body.addView(guideCard("Step 4 \u2014 Auto setup",
     "Easiest: in this app press Start, follow the 6 visual steps, type the TV IP once - auto setup runs by itself with live ticks. Or run the project's auto-setup script from your computer. It checks the box identity first, installs the apps, grants permissions, enables accessibility, sets Home, and verifies the launcher opened.",
     ">>python3 scripts/auto-setup.py --box <box-IP> --dry-run",
     ">>python3 scripts/auto-setup.py --box <box-IP>",
     "By hand, keep the same order: install Matcher and arrange the dock (YouTube, NetMirror, Play Store, Termux, Settings); install HomeOverride; grant usage-stats and overlay permission; battery-whitelist both apps; enable the HomeOverride accessibility service; set Home to Matcher.",
     "Never force-stop HomeOverride, and re-check accessibility after every reinstall \u2014 that is the one thing that brings the Airtel launcher back."),
     lp(-1,-2,16));

   body.addView(guideCard("Step 5 \u2014 Launcher and Hello",
     "Press Home: the liquid-glass launcher should open, with clock and Wi-Fi pills and your dock.",
     "Use the Frosted glass style at high opacity (about 85\u201390%). Lower looks nicer in photos but menu text becomes unreadable.",
     "Pick a wallpaper folder and turn on the 15-minute shuffle.",
     "On wake, the Hello writing screen appears: press any button to continue to Home."),
     lp(-1,-2,16));

   body.addView(guideCard("Step 6 \u2014 Mouse",
     "Switch the mouse on from this app's Remote page, the web remote, or the Mouse app on the TV.",
     "Hold a D-pad direction: the cursor keeps moving and speeds up. Hold it against a screen edge to scroll.",
     "OK is click. Back switches the mouse off."),
     lp(-1,-2,16));

   body.addView(guideCard("Step 7 \u2014 Wellbeing and Data",
     "Open Digital Wellbeing from the launcher: today's screen time, weekly graph, per-app time, app timers and bedtime.",
     "Data Usage is its own page: today, 7 days, 30 days, lifetime, and free storage.",
     "It needs the usage-stats permission \u2014 auto setup grants it. Without it the numbers stay empty."),
     lp(-1,-2,16));

   body.addView(guideCard("Step 8 \u2014 Remote and Live TV here (no home server)",
     "The remote helper runs on the TV box itself. Open Remote or Live TV in this app - it talks straight to the TV IP on port 8765.",
     "It finds the TV by itself: your saved TV IP first, then it scans this Wi-Fi for the TV helper - so it keeps working if the box IP changes. Old home-server addresses are only a last fallback.",
     "The status line always shows the TV address you are connected to. If nothing answers, it says exactly what it tried.",
     "Live TV is about one frame a second; tap the picture to press OK. Hold directions to keep moving.",
     "You can also open the same remote in any phone browser at http://<TV-IP>:8765"),
     lp(-1,-2,16));

   body.addView(guideCard("If something doesn't work",
     "Airtel launcher keeps opening: HomeOverride accessibility got switched off (reinstall or force-stop). Rerun auto setup.",
     "Remote buttons do nothing: check the status line \u2014 are phone and box on the same Wi-Fi, and is HomeOverride accessibility still on? Tap Check connection in Settings.",
     "Live TV blank on the Hello screen: normal. Some screens cannot be captured; the picture returns on Home.",
     "Box shows offline: check box power and Wi-Fi, then wait a little \u2014 the app re-finds it if its IP changed.",
     "Wallpaper disappears or menus are unreadable: re-grant the launcher storage permission, reselect the folder, keep glass opacity high.",
     "Volume feels low: the box maxes at 15. Raise the TV volume with the TV remote."),
     lp(-1,-2,16));

   body.addView(guideCard("Honest limits",
     "Only do this on a box you own. If the box is the provider's property, get permission first; terms and warranty may be affected.",
     "This does not make paid channels free, and it does not remove the Airtel app \u2014 Home is redirected, everything can be put back.",
     "At boot the Airtel home may flash for a second before Hello and the launcher.",
     "Brightness and real volume belong to the TV over HDMI; a box brightness slider does nothing.",
     "No home server is needed: Remote and Live TV run on the box. If the TV is off, they are off too. Live is about 1 frame/sec, not smooth video. A few physical-remote buttons (guide, rec, a/v, colour, channel numbers) have no direct equivalent and still need the real remote.",
     "Without root or device-owner, core apps can still be removed from Settings by anyone holding the remote.",
     "Lifetime data is Android's retained history; a factory reset zeroes it \u2014 another reason not to reset."),
     lp(-1,-2,16));

   Button done=whitePill("Done \u2014 open my TV");
   done.setOnClickListener(v->{ buzz(); showList(); });
   body.addView(done,lp(-1,dp(56),20));
   setContentView(page(body));
   checkStatus("\u25cc  Looking for TVs on your Wi-Fi\u2026","\u25cf  TV connected",
     "\u25cc  No TV yet \u2014 switch it on, same Wi-Fi"); }

 // ---- Remote / Live TV (same calm language) ----
 Button key(String label,String action){ Button b=new Button(this);
   b.setText(label); b.setTextColor(INK); b.setTextSize(14); b.setAllCaps(false);
   b.setBackground(pillBg(0xFF141824,true)); b.setOnClickListener(v->send(action)); return b; }
 Button holdKey(String label,String dir){ Button b=new Button(this);
   b.setText(label); b.setTextColor(INK); b.setTextSize(17); b.setAllCaps(false);
   b.setBackground(pillBg(0xFF141824,true));
   final Runnable[] beat=new Runnable[1];
   b.setOnTouchListener((v,e)->{ int a=e.getAction();
     if(a==MotionEvent.ACTION_DOWN){ buzz(); hold(dir,"start");
       beat[0]=new Runnable(){ public void run(){ hold(dir,"start"); ui.postDelayed(this,2000);} };
       ui.postDelayed(beat[0],2000); v.setPressed(true); return true; }
     if(a==MotionEvent.ACTION_UP||a==MotionEvent.ACTION_CANCEL){
       if(beat[0]!=null) ui.removeCallbacks(beat[0]); hold(dir,"stop"); v.setPressed(false); return true; }
     return false; }); return b; }
 LinearLayout keyRow(View... vs){ LinearLayout r=row();
   for(View v:vs){ LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,dp(52),1f);
     p.setMargins(dp(4),dp(4),dp(4),dp(4)); r.addView(v,p); } return r; }
 void showRemote(){ screen="remote"; stopLive();
   LinearLayout body=col(); body.addView(backBtn(()->showList()));
   body.addView(tvL("Remote",27,INK),lp(-1,-2,6));
   LinearLayout sp=row(); sp.addView(statusPill()); body.addView(sp,lp(-1,-2,14));
   LinearLayout card=col(); card.setBackground(cardBg(20)); pad(card,12,14,12,14);
   card.addView(keyRow(key("tv","tv"),key("a/v","av"),key("box","power")));
   card.addView(keyRow(key("live","live"),key("rec ●","rec"),key("guide","guide")));
   LinearLayout dpad=col(); dpad.setGravity(Gravity.CENTER_HORIZONTAL);
   LinearLayout r1=row(); r1.setGravity(Gravity.CENTER);
   r1.addView(holdKey("▲","up"),new LinearLayout.LayoutParams(dp(96),dp(62)));
   LinearLayout r2=row(); r2.setGravity(Gravity.CENTER);
   r2.addView(holdKey("◀","left"),new LinearLayout.LayoutParams(dp(96),dp(62)));
   Button ok=key("OK","ok"); ok.setTextSize(18);
   r2.addView(ok,new LinearLayout.LayoutParams(dp(96),dp(62)));
   r2.addView(holdKey("▶","right"),new LinearLayout.LayoutParams(dp(96),dp(62)));
   LinearLayout r3=row(); r3.setGravity(Gravity.CENTER);
   r3.addView(holdKey("▼","down"),new LinearLayout.LayoutParams(dp(96),dp(62)));
   dpad.addView(r1); dpad.addView(r2); dpad.addView(r3);
   card.addView(dpad,lp(-1,-2,10));
   card.addView(tv("Hold a direction — the cursor keeps moving and scrolls at the edge.",13,SUB),lp(-1,-2,6));
   card.addView(keyRow(key("↩ Back","back"),key("● Mic","mic"),key("≡ Menu","menu")));
   card.addView(keyRow(holdKey("VOL +","volup"),key("⌂ Home","home"),holdKey("CH +","chup")));
   card.addView(keyRow(holdKey("VOL −","voldown"),key("Mute","mute"),holdKey("CH −","chdown")));
   card.addView(keyRow(key("NETFLIX","netflix"),key("YouTube","youtube"),key("prime video","prime")));
   card.addView(keyRow(key("1","num1"),key("2","num2"),key("3","num3")));
   card.addView(keyRow(key("4","num4"),key("5","num5"),key("6","num6")));
   card.addView(keyRow(key("7","num7"),key("8","num8"),key("9","num9")));
   card.addView(keyRow(key("Mouse","mouse"),key("0","num0"),key("Settings","settings")));
   body.addView(card,lp(-1,-2,16));
   LinearLayout type=col(); type.setBackground(cardBg(20)); pad(type,20,18,20,18);
   type.addView(tv("Type on the TV",17,INK));
   EditText box=new EditText(this); box.setHint("Search, passwords, anything…");
   box.setHintTextColor(SUB); box.setTextColor(INK); box.setBackground(cardBg(14)); pad(box,16,12,16,12);
   type.addView(box,lp(-1,-2,12));
   Button sendBtn=whitePill("Send to TV");
   sendBtn.setOnClickListener(v->{ String t=box.getText().toString(); if(t.isEmpty())return; buzz();
     post("{\"action\":\"text\",\"text\":\""+t.replace("\\","").replace("\"","")+"\"}");
     box.setText(""); msg("●  Typed on the TV"); });
   type.addView(sendBtn,lp(-1,dp(54),12));
   body.addView(type,lp(-1,-2,14));
   setContentView(page(body));
   checkStatus("◌  Looking for TVs on your Wi-Fi…","●  TV connected","◌  TV offline"); }
 void showLive(){ screen="live";
   LinearLayout body=col(); body.addView(backBtn(()->showList()));
   body.addView(tvL("Live TV",27,INK),lp(-1,-2,6));
   body.addView(tv("The TV screen, here. Tap the picture to press OK.",15,SUB),lp(-1,-2,8));
   LinearLayout sp=row(); sp.addView(statusPill()); body.addView(sp,lp(-1,-2,14));
   liveImg=new ImageView(this); liveImg.setBackground(cardBg(16));
   liveImg.setScaleType(ImageView.ScaleType.FIT_CENTER);
   liveImg.setOnClickListener(v->send("ok"));
   body.addView(liveImg,lp(-1,dp(220),16));
   body.addView(keyRow(holdKey("◀","left"),holdKey("▲","up"),holdKey("▼","down"),holdKey("▶","right")),lp(-1,-2,10));
   body.addView(keyRow(key("Back","back"),key("Home","home"),key("Mouse","mouse"),key("YouTube","youtube")));
   body.addView(keyRow(holdKey("VOL −","voldown"),key("OK","ok"),holdKey("VOL +","volup")));
   body.addView(tv("About two frames a second, direct from the TV. Some screens, like the Hello welcome, may look blank here — that is normal.",13,SUB),lp(-1,-2,16));
   setContentView(page(body));
   checkStatus("◌  Looking for TVs on your Wi-Fi…","●  TV connected","◌  TV offline");
   liveOn=prefs.getBoolean("livepreview",true);
   if(liveOn) liveLoop();
   else msg("\u25cc Live preview is off in App settings \u2014 the remote buttons below still work"); }
 void liveLoop(){ final int gen=++liveGen; liveStep(gen); }
 void liveStep(final int gen){
   if(!liveOn||gen!=liveGen||!screen.equals("live")) return;
   liveIo.execute(()->{ Bitmap bmp=null; String err=null; String b=server();
     if(b==null) err="\u2715 Live TV: no TV found (tried "+triedList()+" and scanned). TV on? Same Wi-Fi?";
     else try{ HttpURLConnection c=(HttpURLConnection)new URL(b+"/api/screen").openConnection();
       c.setConnectTimeout(2500); c.setReadTimeout(5000);
       int code=c.getResponseCode();
       byte[] data=readAll(c.getInputStream()); c.disconnect();
       if(code!=200) err="\u2715 Live TV: TV "+hostOf(b)+" answered HTTP "+code+". Retrying\u2026";
       else { bmp=BitmapFactory.decodeByteArray(data,0,data.length);
         if(bmp==null) err="\u25cc Live TV: blank frame (Hello and some screens capture blank). Retrying\u2026"; }
     }catch(Exception e){ resolvedBase=null;
       err="\u2715 Live TV: lost the TV at "+hostOf(b)+". Looking again\u2026"; }
     final Bitmap fb=bmp; final String fe=err; final String fb2=b;
     ui.post(()->{ if(gen!=liveGen||!screen.equals("live")) return;
       if(fb!=null&&liveImg!=null){ liveImg.setImageBitmap(fb);
         if(status!=null&&!status.getText().toString().startsWith("\u25cf"))
           status.setText("\u25cf Live TV \u00b7 direct "+hostOf(fb2)+" \u00b7 no home server"); }
       else if(fe!=null&&status!=null) status.setText(fe); });
     ui.postDelayed(()->liveStep(gen),fb!=null?80:900); }); }
}
