package com.mohit.homeoverride;
import android.accessibilityservice.*; import android.content.*; import android.view.accessibility.AccessibilityEvent; import android.view.*; import android.graphics.*; import android.os.*;
public class HomeService extends AccessibilityService{
 static String last=""; public static volatile long suppressUntil=0;
 public static void launch(Context c){long wait=suppressUntil-System.currentTimeMillis(); if(wait>0){ new Handler(android.os.Looper.getMainLooper()).postDelayed(()->{suppressUntil=0;launch(c);},wait+300); return; }try{Intent i=new Intent();i.setClassName("com.gathin.tvhome","com.gathin.tvhome.MainActivity");i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP);c.startActivity(i);}catch(Exception e){try{Intent j=new Intent();j.setClassName("me.efesser.flauncher","me.efesser.flauncher.MainActivity");j.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);c.startActivity(j);}catch(Exception e2){}}}
 android.content.BroadcastReceiver rcv;
 protected void onServiceConnected(){inst=this;mouseOn=false;cursor=null;RemoteServer.start(this);launch(this);
  rcv=new android.content.BroadcastReceiver(){public void onReceive(android.content.Context c,Intent i){
    // Pre-launch Hello while the screen is OFF so it is already foreground
    // the instant the TV turns on (no seconds-late pop-in). No turn-screen-on
    // flag is set, so this does not wake the box by itself.
    if(Intent.ACTION_SCREEN_OFF.equals(i.getAction())){ hello(); }
    else hello();
  }};
  IntentFilter f=new IntentFilter(); f.addAction(Intent.ACTION_SCREEN_ON);
  f.addAction(Intent.ACTION_SCREEN_OFF); f.addAction(Intent.ACTION_USER_PRESENT);
  registerReceiver(rcv,f);
  // Poll power state: SCREEN_ON broadcast can arrive seconds late on this box.
  final android.os.PowerManager pm=(android.os.PowerManager)getSystemService(POWER_SERVICE);
  final boolean[] wasOn={pm.isInteractive()};
  Handler ph=new Handler(android.os.Looper.getMainLooper());
  Runnable poll=new Runnable(){ public void run(){
    boolean on=pm.isInteractive();
    if(on&&!wasOn[0]){ hello(); }
    if(!on&&wasOn[0]){ hello(); } // pre-launch while off
    wasOn[0]=on; ph.postDelayed(this,400);
  }};
  ph.post(poll);
 }
 public static void hello(android.content.Context c){suppressUntil=System.currentTimeMillis()+6000;c.getSharedPreferences("hello",0).edit().putBoolean("pending",true).putLong("offAt",System.currentTimeMillis()).apply();try{Intent i=new Intent(c,HelloActivity.class);i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);c.startActivity(i);}catch(Exception e){launch(c);}}
 void hello(){hello(this);}
 public void onAccessibilityEvent(AccessibilityEvent e){if(e==null||e.getPackageName()==null)return;String p=e.getPackageName().toString();
  if(p.equals("com.airtel.tv")){ if(System.currentTimeMillis()<suppressUntil){ if(HelloActivity.inst==null) hello(); } else launch(this); }
  if(!p.equals("com.android.systemui")) last=p;
  if(p.equals("com.google.android.inputmethod.latin")&&mouseOn){
    // TV keyboard open: mouse would steal D-pad/OK and typing fails.
    mouseOn=false; applyMouse();
    android.widget.Toast.makeText(this,"Mouse paused for keyboard",android.widget.Toast.LENGTH_SHORT).show();
  }
  else if(mouseOn&&cursor!=null) mh.postDelayed(()->restoreCursor(),350);
 }

 // ---- Mouse cursor mode ----
 static HomeService inst=null; static boolean mouseOn=false;
 View cursor=null; WindowManager wm=null; WindowManager.LayoutParams lp=null;
 int cx=960, cy=540;
 final java.util.HashSet<Integer> held=new java.util.HashSet<>();
 Handler mh=new Handler(android.os.Looper.getMainLooper());
 long holdStart=0, lastScroll=0;
 Runnable mover=new Runnable(){ public void run(){
   if(!mouseOn||held.isEmpty()) return;
   long t=System.currentTimeMillis()-holdStart;
   int sp=t<300?10:(t<900?18:30);
   int dx=0,dy=0;
   if(held.contains(KeyEvent.KEYCODE_DPAD_LEFT))dx-=sp;
   if(held.contains(KeyEvent.KEYCODE_DPAD_RIGHT))dx+=sp;
   if(held.contains(KeyEvent.KEYCODE_DPAD_UP))dy-=sp;
   if(held.contains(KeyEvent.KEYCODE_DPAD_DOWN))dy+=sp;
   // edge scroll: cursor at an edge + hold that direction = page scroll
   long now=System.currentTimeMillis();
   if(now-lastScroll>450){
     int sx=Math.max(300,Math.min(1620,cx));
     if(dy>0&&cy>=860){scrollWheel(1);lastScroll=now;}
     else if(dy<0&&cy<=140){scrollWheel(-1);lastScroll=now;}
     else if(dx>0&&cx>=1700){scrollGesture(1600,540,400,540);lastScroll=now;}
     else if(dx<0&&cx<=140){scrollGesture(400,540,1600,540);lastScroll=now;}
   }
   moveCursor(dx,dy);
   mh.postDelayed(this,16);
 }};
 public static boolean toggleMouse(){ if(inst==null){mouseOn=false;return false;} mouseOn=(inst.cursor==null); inst.applyMouse(); return mouseOn; }
 // Virtual remote hold: the same mover/edge-scroll as a physical remote hold.
 // The virtual remote used to send one input keyevent per tap (down+up at once), so
 // a hold never formed - the cursor did not move on hold, and there was no edge scroll.
 // Now the client sends down=true on pointerdown and down=false on pointerup,
 // and a heartbeat during the hold (down=true again) refreshes the watchdog.
 Runnable holdWatchdog=new Runnable(){ public void run(){ held.clear(); mh.removeCallbacks(mover); } };
 public static boolean mouseHold(int k,boolean down){
   if(inst==null||!mouseOn||inst.cursor==null) return false;
   inst.pressDir(k,down);
   inst.mh.removeCallbacks(inst.holdWatchdog);
   if(down) inst.mh.postDelayed(inst.holdWatchdog,4000); // if a stop is missed, the cursor must not run away
   return true;
 }
 void pressDir(int k,boolean down){
   if(down&&mouseOn){ // a tap must move visibly, and a tap near an edge scrolls the page
     int st=30;
     if(k==KeyEvent.KEYCODE_DPAD_LEFT)moveCursor(-st,0);
     else if(k==KeyEvent.KEYCODE_DPAD_RIGHT)moveCursor(st,0);
     else if(k==KeyEvent.KEYCODE_DPAD_UP){moveCursor(0,-st); if(cy<=140)scrollWheel(-1);}
     else if(k==KeyEvent.KEYCODE_DPAD_DOWN){moveCursor(0,st); if(cy>=860)scrollWheel(1);}
   }
   if(down){ if(held.isEmpty()){holdStart=System.currentTimeMillis(); mh.removeCallbacks(mover); mh.post(mover);} held.add(k); }
   else { held.remove(k); if(held.isEmpty()) mh.removeCallbacks(mover); }
 }
 void applyMouse(){ try{
   if(wm==null) wm=(WindowManager)getSystemService(WINDOW_SERVICE);
   if(mouseOn && cursor==null){
     cursor=new View(this){ protected void onDraw(Canvas c){ Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
       Path path=new Path(); path.moveTo(4,2); path.lineTo(4,44); path.lineTo(16,34); path.lineTo(24,52); path.lineTo(32,48); path.lineTo(24,31); path.lineTo(40,31); path.close();
       p.setColor(Color.WHITE); p.setStyle(Paint.Style.FILL); c.drawPath(path,p);
       p.setColor(Color.BLACK); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(3); c.drawPath(path,p); } };
     lp=new WindowManager.LayoutParams(56,64,WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
       WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE|WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
       PixelFormat.TRANSLUCENT);
     cursor.setFocusable(true); cursor.setFocusableInTouchMode(true);
     cursor.setOnKeyListener(new View.OnKeyListener(){ public boolean onKey(View v,int k,KeyEvent e){ return handleMouseKey(k,e); } });
     lp.gravity=Gravity.TOP|Gravity.LEFT; lp.x=cx; lp.y=cy;
     wm.addView(cursor,lp); cursor.requestFocus();
   } else if(!mouseOn && cursor!=null){ held.clear(); mh.removeCallbacks(mover); mh.removeCallbacks(holdWatchdog); wm.removeView(cursor); cursor=null; }
 }catch(Exception e){} }
 void moveCursor(int dx,int dy){ cx=Math.max(0,Math.min(1864,cx+dx)); cy=Math.max(0,Math.min(1016,cy+dy));
   if(cursor!=null&&lp!=null){ lp.x=cx; lp.y=cy; try{wm.updateViewLayout(cursor,lp);}catch(Exception e){} } }

 android.view.accessibility.AccessibilityNodeInfo findClickable(android.view.accessibility.AccessibilityNodeInfo n,int x,int y){
   if(n==null) return null;
   android.graphics.Rect r=new android.graphics.Rect(); n.getBoundsInScreen(r);
   if(!r.contains(x,y)) return null;
   for(int i=0;i<n.getChildCount();i++){ android.view.accessibility.AccessibilityNodeInfo c=findClickable(n.getChild(i),x,y); if(c!=null) return c; }
   return n.isClickable()?n:null;
 }
 boolean nodeClick(int x,int y){ try{
   java.util.List<android.view.accessibility.AccessibilityWindowInfo> wins=getWindows();
   if(wins!=null) for(android.view.accessibility.AccessibilityWindowInfo w: wins){
     android.view.accessibility.AccessibilityNodeInfo root=w.getRoot();
     if(root==null||"com.mohit.homeoverride".equals(String.valueOf(root.getPackageName()))) continue;
     android.view.accessibility.AccessibilityNodeInfo n=findClickable(root,x,y);
     while(n!=null){ if(n.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK)) return true; n=n.getParent(); }
   }
 }catch(Exception e){} return false; }
 void restoreCursor(){ if(mouseOn&&cursor!=null){ cursor.setVisibility(View.VISIBLE); cursor.requestFocus(); } }
 void clickCursor(){ final int x=cx+4,y=cy+2;
   if(cursor!=null) cursor.setVisibility(View.INVISIBLE);
   // BUG FIX: nodeClick success used to return with cursor INVISIBLE forever
   // (ek click ke baad gayab). Always restore + refocus, mouse stays ON.
   boolean nodeOk=false;
   try{ nodeOk=nodeClick(x,y); }catch(Exception e){}
   if(nodeOk){ mh.postDelayed(()->restoreCursor(),300); return; }
   mh.postDelayed(new Runnable(){ public void run(){ try{ Path path=new Path(); path.moveTo(x,y); path.lineTo(x+1,y+1);
   GestureDescription g=new GestureDescription.Builder()
     .addStroke(new GestureDescription.StrokeDescription(path,0,90)).build();
   boolean ok=dispatchGesture(g,new GestureResultCallback(){
     public void onCompleted(GestureDescription gd){ mh.postDelayed(()->restoreCursor(),200); }
     public void onCancelled(GestureDescription gd){ restoreCursor(); }
   },null);
   if(!ok) restoreCursor();
 }catch(Exception e){ restoreCursor(); } }},60);
   // Safety net: whatever happens, cursor must come back
   mh.postDelayed(()->restoreCursor(),900);
 }
 void scrollGesture(int x1,int y1,int x2,int y2){ try{ Path path=new Path(); path.moveTo(x1,y1); path.lineTo(x2,y2);
   GestureDescription g=new GestureDescription.Builder()
     .addStroke(new GestureDescription.StrokeDescription(path,0,450)).build();
   dispatchGesture(g,null,null); }catch(Exception e){} }
 // Real scroll: accessibility ACTION_SCROLL on the scrollable node under the
 // cursor (Chromium/Brave exposes the web page as scrollable). A plain touch
 // swipe gesture was ignored by Brave, so the page never moved.
 android.view.accessibility.AccessibilityNodeInfo findScrollable(android.view.accessibility.AccessibilityNodeInfo n,int x,int y){
   if(n==null) return null;
   Rect r=new Rect(); n.getBoundsInScreen(r);
   if(!r.contains(x,y)) return null;
   for(int i=0;i<n.getChildCount();i++){ android.view.accessibility.AccessibilityNodeInfo c=findScrollable(n.getChild(i),x,y); if(c!=null) return c; }
   return n.isScrollable()?n:null;
 }
 boolean scrollWheel(int dir){ // dir 1 = page down, -1 = page up
   int act=dir>0?android.view.accessibility.AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
                :android.view.accessibility.AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD;
   try{
     java.util.List<android.view.accessibility.AccessibilityWindowInfo> wins=getWindows();
     if(wins!=null) for(android.view.accessibility.AccessibilityWindowInfo w: wins){
       android.view.accessibility.AccessibilityNodeInfo root=w.getRoot();
       if(root==null||"com.mohit.homeoverride".equals(String.valueOf(root.getPackageName()))) continue;
       android.view.accessibility.AccessibilityNodeInfo n=findScrollable(root,Math.max(60,Math.min(1860,cx)),Math.max(60,Math.min(1020,cy)));
       if(n==null) n=findScrollable(root,960,540);
       while(n!=null){ if(n.isScrollable()&&n.performAction(act)) return true; n=n.getParent(); }
     }
   }catch(Exception e){}
   // Fallback: long multi-point swipe through the middle of the page
   try{ int x=Math.max(300,Math.min(1620,cx));
     Path path=new Path();
     if(dir>0){ path.moveTo(x,880); path.lineTo(x,640); path.lineTo(x,400); path.lineTo(x,180); }
     else { path.moveTo(x,200); path.lineTo(x,440); path.lineTo(x,680); path.lineTo(x,900); }
     GestureDescription g=new GestureDescription.Builder()
       .addStroke(new GestureDescription.StrokeDescription(path,0,650)).build();
     return dispatchGesture(g,null,null);
   }catch(Exception e){ return false; }
 }
 protected boolean onKeyEvent(KeyEvent e){ return handleMouseKey(e.getKeyCode(),e); }
 boolean handleMouseKey(int k,KeyEvent e){
   // Physical remote YouTube button: keylayout Vendor_06e7_Product_8126 maps it
   // to BUTTON_4 = keycode 191 (208-211 was a wrong guess, never fired).
   if(e.getAction()==KeyEvent.ACTION_DOWN && e.getRepeatCount()==0 && (k==191||k==194||k==195||k==197||k==198||k==199)){
     toggleMouse();
     android.widget.Toast.makeText(this,mouseOn?"Mouse ON - D-pad moves, OK clicks, hold Down at bottom to scroll, Back closes":"Mouse OFF",android.widget.Toast.LENGTH_SHORT).show();
     return true;
   }
   if(!mouseOn) return false;
   boolean down=e.getAction()==KeyEvent.ACTION_DOWN;
   switch(k){
     case KeyEvent.KEYCODE_DPAD_LEFT: case KeyEvent.KEYCODE_DPAD_RIGHT:
     case KeyEvent.KEYCODE_DPAD_UP: case KeyEvent.KEYCODE_DPAD_DOWN:
       pressDir(k,down);
       return true;
     case KeyEvent.KEYCODE_DPAD_CENTER: case KeyEvent.KEYCODE_ENTER:
       if(down&&e.getRepeatCount()==0) clickCursor(); return true;
     case KeyEvent.KEYCODE_CHANNEL_UP: case KeyEvent.KEYCODE_PAGE_UP:
       if(down) scrollWheel(-1); return true;
     case KeyEvent.KEYCODE_CHANNEL_DOWN: case KeyEvent.KEYCODE_PAGE_DOWN:
       if(down) scrollWheel(1); return true;
     case KeyEvent.KEYCODE_BACK:
       if(down){mouseOn=false; applyMouse();} return true;
     default: return false;
   }
 }
 public void onInterrupt(){}

 // ---- Direct remote (phone -> TV IP, no home server) ----
 // Runs in this accessibility service: global actions, focus navigation,
 // node clicks, volume, app launches, text, mouse, and takeScreenshot
 // for Live TV. Honest limits: vendor keys (guide/rec/av/colour) and
 // channel numbers have no accessibility equivalent.
 static final java.util.concurrent.ExecutorService shotIo=
   java.util.concurrent.Executors.newSingleThreadExecutor();
 static volatile byte[] lastShot=null; static volatile long lastShotAt=0;
 public static byte[] screenshotJpeg(){
   if(inst==null) return null;
   long now=System.currentTimeMillis();
   if(lastShot!=null&&now-lastShotAt<150) return lastShot; // API rate limit guard
   final java.util.concurrent.CountDownLatch latch=new java.util.concurrent.CountDownLatch(1);
   final byte[][] out=new byte[1][];
   try{ inst.takeScreenshot(android.view.Display.DEFAULT_DISPLAY,shotIo,
     new TakeScreenshotCallback(){
       public void onSuccess(ScreenshotResult r){ try{
         Bitmap hw=Bitmap.wrapHardwareBuffer(r.getHardwareBuffer(),r.getColorSpace());
         // Scale first (small), only then copy to software: copying the full
         // 1920x1080 frame first was most of the Live TV latency.
         Bitmap scaled=Bitmap.createScaledBitmap(hw,640,360,true);
         Bitmap sw=scaled.copy(Bitmap.Config.ARGB_8888,false);
         java.io.ByteArrayOutputStream o=new java.io.ByteArrayOutputStream();
         sw.compress(Bitmap.CompressFormat.JPEG,60,o); out[0]=o.toByteArray();
       }catch(Exception e){} latch.countDown(); }
       public void onFailure(int code){ latch.countDown(); }
     });
     latch.await(4,java.util.concurrent.TimeUnit.SECONDS);
   }catch(Exception e){}
   if(out[0]!=null){ lastShot=out[0]; lastShotAt=System.currentTimeMillis(); return out[0]; }
   return (lastShot!=null&&now-lastShotAt<4000)?lastShot:null;
 }
 android.view.accessibility.AccessibilityNodeInfo focusedNode(){
   try{ android.view.accessibility.AccessibilityNodeInfo root=getRootInActiveWindow();
     if(root==null) return null;
     android.view.accessibility.AccessibilityNodeInfo n=
       root.findFocus(android.view.accessibility.AccessibilityNodeInfo.FOCUS_INPUT);
     if(n==null) n=root.findFocus(android.view.accessibility.AccessibilityNodeInfo.FOCUS_ACCESSIBILITY);
     return n;
   }catch(Exception e){ return null; } }
 boolean navDir(int dir){ // View.FOCUS_* direction
   if(mouseOn&&cursor!=null){ int k=dir==View.FOCUS_LEFT?KeyEvent.KEYCODE_DPAD_LEFT
     :dir==View.FOCUS_RIGHT?KeyEvent.KEYCODE_DPAD_RIGHT
     :dir==View.FOCUS_UP?KeyEvent.KEYCODE_DPAD_UP:KeyEvent.KEYCODE_DPAD_DOWN;
     pressDir(k,true); mh.postDelayed(()->pressDir(k,false),140); return true; }
   try{ android.view.accessibility.AccessibilityNodeInfo n=focusedNode();
     if(n!=null){ android.view.accessibility.AccessibilityNodeInfo t=n.focusSearch(dir);
       if(t!=null&&t!=n){
         if(t.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_FOCUS)) return true;
         if(t.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS)) return true;
       }
       // At a list edge: scroll the scrollable ancestor instead
       android.view.accessibility.AccessibilityNodeInfo a=n;
       while(a!=null){ if(a.isScrollable()){
           int act=(dir==View.FOCUS_DOWN||dir==View.FOCUS_RIGHT)
             ?android.view.accessibility.AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
             :android.view.accessibility.AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD;
           if(a.performAction(act)) return true; }
         a=a.getParent(); }
     }
   }catch(Exception e){}
   // Last resort: a swipe in the direction (some apps page on swipe)
   int cxp=960,cyp=540,d=420;
   if(dir==View.FOCUS_LEFT) scrollGesture(cxp-d,cyp,cxp+d,cyp);
   else if(dir==View.FOCUS_RIGHT) scrollGesture(cxp+d,cyp,cxp-d,cyp);
   else if(dir==View.FOCUS_UP) scrollGesture(cxp,cyp-d,cxp,cyp+d);
   else scrollGesture(cxp,cyp+d,cxp,cyp-d);
   return true;
 }
 boolean clickFocused(){
   if(mouseOn&&cursor!=null){ clickCursor(); return true; }
   try{ android.view.accessibility.AccessibilityNodeInfo n=focusedNode();
     android.view.accessibility.AccessibilityNodeInfo a=n;
     while(a!=null){ if(a.isClickable()&&a.performAction(
         android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK)) return true;
       a=a.getParent(); }
     if(n!=null){ Rect r=new Rect(); n.getBoundsInScreen(r);
       if(!r.isEmpty()){ int x=r.centerX(),y=r.centerY();
         Path p=new Path(); p.moveTo(x,y); p.lineTo(x+1,y+1);
         return dispatchGesture(new GestureDescription.Builder()
           .addStroke(new GestureDescription.StrokeDescription(p,0,120)).build(),null,null); } }
   }catch(Exception e){}
   return false;
 }
 boolean typeText(String text,boolean append){
   try{ android.view.accessibility.AccessibilityNodeInfo n=focusedNode();
     if(n!=null&&n.isEditable()){
       CharSequence cur=n.getText(); String base=(append&&cur!=null)?cur.toString():"";
       if(base.endsWith(text)&&append) return true;
       Bundle b=new Bundle();
       b.putCharSequence(android.view.accessibility.AccessibilityNodeInfo
         .ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,base+text);
       if(n.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_SET_TEXT,b)){
         Bundle sel=new Bundle();
         sel.putInt(android.view.accessibility.AccessibilityNodeInfo
           .ACTION_ARGUMENT_SELECTION_START_INT,(base+text).length());
         sel.putInt(android.view.accessibility.AccessibilityNodeInfo
           .ACTION_ARGUMENT_SELECTION_END_INT,(base+text).length());
         n.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_SET_SELECTION,sel);
         return true; } }
     // Fallback: clipboard + paste into the focused field
     android.content.ClipboardManager cm=(android.content.ClipboardManager)
       getSystemService(CLIPBOARD_SERVICE);
     cm.setPrimaryClip(android.content.ClipData.newPlainText("matcher",text));
     if(n!=null) return n.performAction(
       android.view.accessibility.AccessibilityNodeInfo.ACTION_PASTE);
   }catch(Exception e){}
   return false;
 }
 boolean launchPkg(String pkg){ try{
   Intent i=getPackageManager().getLeanbackLaunchIntentForPackage(pkg);
   if(i==null) i=getPackageManager().getLaunchIntentForPackage(pkg);
   if(i==null) return false;
   i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); startActivity(i); return true;
 }catch(Exception e){ return false; } }
 void volume(int adj){ try{
   android.media.AudioManager am=(android.media.AudioManager)getSystemService(AUDIO_SERVICE);
   am.adjustStreamVolume(android.media.AudioManager.STREAM_MUSIC,adj,
     android.media.AudioManager.FLAG_SHOW_UI);
 }catch(Exception e){} }
 // Returns null on success, or an honest error string.
 public static String remoteAction(String act,String text){
   if(inst==null) return "Helper accessibility is off on the TV";
   final String a=act==null?"":act; final String t=text==null?"":text;
   final String[] err=new String[1];
   final java.util.concurrent.CountDownLatch latch=new java.util.concurrent.CountDownLatch(1);
   inst.mh.post(()->{ try{
     switch(a){
       case "back": if(mouseOn){mouseOn=false;inst.applyMouse();}
         else inst.performGlobalAction(GLOBAL_ACTION_BACK); break;
       case "home": launch(inst); break;
       case "menu": inst.performGlobalAction(GLOBAL_ACTION_RECENTS); break;
       case "power": case "tv": inst.performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN); break;
       case "ok": case "enter": if(!inst.clickFocused()) err[0]="Nothing focused to press OK on"; break;
       case "up": inst.navDir(View.FOCUS_UP); break;
       case "down": inst.navDir(View.FOCUS_DOWN); break;
       case "left": inst.navDir(View.FOCUS_LEFT); break;
       case "right": inst.navDir(View.FOCUS_RIGHT); break;
       case "volup": inst.volume(android.media.AudioManager.ADJUST_RAISE); break;
       case "voldown": inst.volume(android.media.AudioManager.ADJUST_LOWER); break;
       case "mute": inst.volume(android.media.AudioManager.ADJUST_TOGGLE_MUTE); break;
       case "chup": inst.scrollGesture(960,320,960,820); break;
       case "chdown": inst.scrollGesture(960,820,960,320); break;
       case "mouse": toggleMouse(); break;
       case "youtube": if(!inst.launchPkg("com.google.android.youtube.tv")) err[0]="YouTube not found on TV"; break;
       case "netflix": if(!inst.launchPkg("com.netflix.ninja")) err[0]="Netflix not found on TV"; break;
       case "prime": if(!inst.launchPkg("com.amazon.amazonvideo.livingroom")) err[0]="Prime Video not found on TV"; break;
       case "playstore": if(!inst.launchPkg("com.android.vending")) err[0]="Play Store not found"; break;
       case "settings": try{ Intent i=new Intent(); i.setClassName(
           "com.android.tv.settings","com.android.tv.settings.MainSettings");
           i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); inst.startActivity(i);
         }catch(Exception e){ err[0]="TV Settings did not open"; } break;
       case "mic": case "search": try{
           Intent i=new Intent("android.intent.action.VOICE_SEARCH");
           i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); inst.startActivity(i);
         }catch(Exception e){ try{ Intent i=new Intent(Intent.ACTION_ASSIST);
           i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); inst.startActivity(i);
         }catch(Exception e2){ err[0]="Voice search is not available on this box"; } } break;
       case "text": if(!inst.typeText(t,true)) err[0]="Tap a text box on the TV first, then send"; break;
       case "del": try{ android.view.accessibility.AccessibilityNodeInfo n=inst.focusedNode();
           CharSequence cur=n!=null?n.getText():null;
           if(cur!=null&&cur.length()>0) inst.typeText(cur.subSequence(0,cur.length()-1).toString(),false);
           else err[0]="Nothing to delete";
         }catch(Exception e){ err[0]="Delete failed"; } break;
       default:
         if(a.startsWith("num")&&a.length()==4){
           if(!inst.typeText(a.substring(3),true))
             err[0]="Numbers type into a text box - channel numbers need the physical remote";
         } else err[0]="The "+a+" button needs the physical remote (no direct equivalent)";
     }
   }catch(Exception e){ err[0]=String.valueOf(e.getMessage()); }
   latch.countDown(); });
   try{ latch.await(3,java.util.concurrent.TimeUnit.SECONDS); }catch(Exception e){}
   return err[0];
 }
 static final java.util.Map<String,Long> holdExpiry=new java.util.HashMap<>();
 static final java.util.Set<String> holdRunning=new java.util.HashSet<>();
 public static boolean remoteHold(String dir,String phase){
   if(inst==null||dir==null) return false;
   int k=dir.equals("left")?KeyEvent.KEYCODE_DPAD_LEFT:dir.equals("right")?KeyEvent.KEYCODE_DPAD_RIGHT
     :dir.equals("up")?KeyEvent.KEYCODE_DPAD_UP:dir.equals("down")?KeyEvent.KEYCODE_DPAD_DOWN:-1;
   if(k>0&&mouseOn) return mouseHold(k,!"stop".equals(phase));
   synchronized(holdExpiry){
     if("stop".equals(phase)){ holdExpiry.remove(dir); return true; }
     holdExpiry.put(dir,System.currentTimeMillis()+15000);
     if(holdRunning.contains(dir)) return true;
     holdRunning.add(dir);
   }
   Thread th=new Thread(()->{ long delay=0;
     while(true){ synchronized(holdExpiry){
         Long exp=holdExpiry.get(dir);
         if(exp==null||System.currentTimeMillis()>exp){
           holdExpiry.remove(dir); holdRunning.remove(dir); return; } }
       if(delay>0) try{ Thread.sleep(delay); }catch(Exception e){ return; }
       remoteAction(dir,""); delay=delay==0?380:170;
     } },"matcher-hold-"+dir); th.setDaemon(true); th.start();
   return true;
 }
}
