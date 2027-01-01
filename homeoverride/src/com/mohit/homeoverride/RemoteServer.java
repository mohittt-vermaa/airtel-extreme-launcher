package com.mohit.homeoverride;
import android.content.*; import android.graphics.*; import android.hardware.HardwareBuffer;
import android.media.AudioManager; import android.os.*; import android.view.Display;
import android.view.accessibility.AccessibilityNodeInfo;
import java.io.*; import java.net.*; import java.util.*; import java.util.concurrent.*;

// Remote + Live TV server that runs ON the TV box itself (inside the
// HomeOverride accessibility service). No home server / computer needed:
// the phone app talks straight to the TV IP on port 8765.
// LAN only - never port-forward this.
public class RemoteServer{
 static final int PORT=8765;
 static volatile boolean started=false;
 static Context appCtx;
 public static synchronized void start(Context c){
   appCtx=c.getApplicationContext();
   if(started) return; started=true;
   Thread t=new Thread(()->{
     try{ ServerSocket ss=new ServerSocket(PORT);
       ExecutorService pool=Executors.newCachedThreadPool();
       while(true){ final Socket s=ss.accept(); pool.execute(()->handle(s)); }
     }catch(Exception e){ started=false; }
   },"matcher-remote"); t.setDaemon(true); t.start();
 }
 static String tvIp(){ try{
   for(NetworkInterface ni:Collections.list(NetworkInterface.getNetworkInterfaces()))
     for(InetAddress a:Collections.list(ni.getInetAddresses()))
       if(a instanceof Inet4Address&&!a.isLoopbackAddress()) return a.getHostAddress();
 }catch(Exception e){} return ""; }
 static void handle(Socket s){ try{
   s.setSoTimeout(15000); s.setTcpNoDelay(true);
   InputStream in=s.getInputStream(); OutputStream out=s.getOutputStream();
   // Keep-alive loop: the phone reuses one connection for Live frames,
   // instead of a fresh TCP handshake for every frame.
   while(true){
   String head=readHead(in); if(head==null){ s.close(); return; }
   String[] lines=head.split("\r\n"); String[] req=lines[0].split(" ");
   String method=req[0], path=req.length>1?req[1]:"/";
   int len=0; for(String l:lines) if(l.toLowerCase().startsWith("content-length:"))
     len=Integer.parseInt(l.substring(15).trim());
   byte[] body=new byte[len]; int got=0;
   while(got<len){ int n=in.read(body,got,len-got); if(n<0)break; got+=n; }
   if(path.startsWith("/api/status")){
     boolean acc=HomeService.inst!=null;
     json(out,"{\"ok\":"+(acc?"true":"false")+",\"box\":\""+tvIp()
       +"\",\"mode\":\"tv\",\"focus\":\""+esc(HomeService.last)+"\""
       +(acc?"":",\"err\":\"Helper needs its accessibility service on\"")+"}");
   } else if(path.startsWith("/api/device")){
     json(out,deviceJson());
   } else if(path.startsWith("/api/setup_status")){
     json(out,setupJson());
   } else if(path.startsWith("/api/screen")){
     byte[] jpg=HomeService.screenshotJpeg();
     if(jpg==null) json(out,"{\"ok\":false,\"err\":\"Screenshot failed - some screens capture blank, retrying\"}");
     else send(out,"image/jpeg",jpg);
   } else if(path.startsWith("/api")&&method.equals("POST")){
     String d=new String(body,"UTF-8");
     String act=field(d,"action");
     if(act.equals("setup")) json(out,"{\"ok\":true,\"running\":false,\"done\":true,\"box\":\""+tvIp()+"\"}");
     else if(act.equals("hold")){
       boolean ok=HomeService.remoteHold(field(d,"dir"),field(d,"phase"));
       json(out,"{\"ok\":"+ok+",\"box\":\""+tvIp()+"\",\"mode\":\"tv\"}");
     } else {
       String err=HomeService.remoteAction(act,field(d,"text"));
       json(out,err==null?"{\"ok\":true,\"box\":\""+tvIp()+"\",\"mode\":\"tv\"}"
         :"{\"ok\":false,\"box\":\""+tvIp()+"\",\"err\":\""+esc(err)+"\"}");
     }
   } else send(out,"text/html; charset=utf-8",PAGE.getBytes("UTF-8"));
   out.flush(); }
 }catch(Exception e){ try{s.close();}catch(Exception x){} } }
 // Airtel box specs for the phone app Settings > Device. No serial/MAC.
 static String deviceJson(){ try{
   android.app.ActivityManager am=(android.app.ActivityManager)
     appCtx.getSystemService(Context.ACTIVITY_SERVICE);
   android.app.ActivityManager.MemoryInfo mi=new android.app.ActivityManager.MemoryInfo();
   am.getMemoryInfo(mi);
   android.os.StatFs st=new android.os.StatFs(android.os.Environment.getDataDirectory().getPath());
   long up=android.os.SystemClock.elapsedRealtime()/1000;
   android.view.WindowManager wm=(android.view.WindowManager)
     appCtx.getSystemService(Context.WINDOW_SERVICE);
   android.util.DisplayMetrics dm=new android.util.DisplayMetrics();
   wm.getDefaultDisplay().getRealMetrics(dm);
   return "{\"ok\":true"
     +",\"name\":\"Airtel Xstream TV box\""
     +",\"model\":\""+esc(Build.MODEL)+"\""
     +",\"device\":\""+esc(Build.DEVICE)+"\""
     +",\"maker\":\""+esc(Build.MANUFACTURER)+"\""
     +",\"android\":\""+esc(Build.VERSION.RELEASE)+" (SDK "+Build.VERSION.SDK_INT+")\""
     +",\"build\":\""+esc(Build.DISPLAY)+"\""
     +",\"ram_total_mb\":"+(mi.totalMem/1048576)
     +",\"ram_free_mb\":"+(mi.availMem/1048576)
     +",\"ram_low\":"+(mi.lowMemory?"true":"false")
     +",\"storage_total_gb\":"+String.format(java.util.Locale.US,"%.1f",st.getTotalBytes()/1073741824.0)
     +",\"storage_free_gb\":"+String.format(java.util.Locale.US,"%.1f",st.getAvailableBytes()/1073741824.0)
     +",\"display\":\""+dm.widthPixels+" x "+dm.heightPixels+"\""
     +",\"cpu\":\""+Runtime.getRuntime().availableProcessors()+" cores \u00b7 "
       +esc(Build.SUPPORTED_ABIS.length>0?Build.SUPPORTED_ABIS[0]:"")+"\""
     +",\"ip\":\""+tvIp()+"\""
     +",\"uptime_h\":"+String.format(java.util.Locale.US,"%.1f",up/3600.0)
     +",\"helper\":\""+(HomeService.inst!=null?"On - direct remote, no home server":"Accessibility off")+"\""
     +",\"focus\":\""+esc(HomeService.last)+"\"}";
 }catch(Exception e){ return "{\"ok\":false,\"err\":\""+esc(String.valueOf(e.getMessage()))+"\"}"; } }
 static String setupJson(){
   boolean acc=HomeService.inst!=null;
   String steps="["
     +"{\"name\":\"Connected to your TV box\",\"ok\":true,\"detail\":\""+tvIp()+" - direct, no home server\"},"
     +"{\"name\":\"Helper running on the TV\",\"ok\":true,\"detail\":\"Remote and Live TV now run on the box itself\"},"
     +"{\"name\":\"Accessibility on (Home, mouse, remote)\",\"ok\":"+acc+",\"detail\":\""+(acc?"On":"Switch HomeOverride accessibility on in TV Settings")+"\"},"
     +"{\"name\":\"Home button opens Matcher\",\"ok\":"+acc+",\"detail\":\"Press Home on the remote to check\"}]";
   return "{\"ok\":"+acc+",\"running\":false,\"done\":true,\"box\":\""+tvIp()+"\",\"steps\":"+steps+"}";
 }
 static String readHead(InputStream in) throws Exception{
   ByteArrayOutputStream o=new ByteArrayOutputStream(); int state=0,c;
   while((c=in.read())>=0){ o.write(c);
     if(state==0&&c=='\r')state=1; else if(state==1&&c=='\n')state=2;
     else if(state==2&&c=='\r')state=3; else if(state==3&&c=='\n')break;
     else state=0;
     if(o.size()>16384) return null; }
   return o.size()==0?null:o.toString("UTF-8"); }
 static String field(String json,String k){
   int i=json.indexOf("\""+k+"\""); if(i<0) return "";
   int q1=json.indexOf('"',json.indexOf(':',i)+1); if(q1<0) return "";
   StringBuilder b=new StringBuilder();
   for(int j=q1+1;j<json.length();j++){ char c=json.charAt(j);
     if(c=='\\'&&j+1<json.length()){ char n=json.charAt(++j);
       b.append(n=='n'?'\n':n=='t'?'\t':n); }
     else if(c=='"') break; else b.append(c); }
   return b.toString(); }
 static String esc(String s){ return s==null?"":s.replace("\\","").replace("\"","'"); }
 static void json(OutputStream out,String j) throws Exception{
   send(out,"application/json",j.getBytes("UTF-8")); }
 static void send(OutputStream out,String type,byte[] b) throws Exception{
   String h="HTTP/1.1 200 OK\r\nContent-Type: "+type
     +"\r\nContent-Length: "+b.length+"\r\nCache-Control: no-store"
     +"\r\nConnection: keep-alive\r\n\r\n";
   out.write(h.getBytes("UTF-8")); out.write(b); }
 static final String PAGE="<!doctype html><meta name=viewport content='width=device-width,initial-scale=1'>"
  +"<title>Matcher Remote</title><body style='background:#05070d;color:#f2f4f8;font-family:sans-serif;text-align:center'>"
  +"<h2>Matcher Remote</h2><p style='color:#a7adba'>Running on the TV itself - no home server.</p>"
  +"<img id=live style='width:96%;border-radius:14px'><div id=st></div><div id=pad></div>"
  +"<script>const B=[['Back','back'],['Up','up'],['Home','home'],['Left','left'],['OK','ok'],['Right','right'],"
  +"['Mouse','mouse'],['Down','down'],['YouTube','youtube'],['Vol -','voldown'],['Mute','mute'],['Vol +','volup']];"
  +"for(const[l,a]of B){const b=document.createElement('button');b.textContent=l;"
  +"b.style='width:30%;margin:4px;padding:16px;border-radius:30px;border:1px solid #2a3040;background:#141824;color:#f2f4f8;font-size:16px';"
  +"b.onclick=()=>fetch('/api',{method:'POST',body:JSON.stringify({action:a})});pad.appendChild(b)}"
  +"setInterval(()=>live.src='/api/screen?t='+Date.now(),1200);live.src='/api/screen';</script>";
}
