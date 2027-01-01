package com.mohit.homeoverride;
import android.app.Activity; import android.content.Intent; import android.content.res.AssetFileDescriptor;
import android.media.MediaPlayer; import android.os.Bundle; import android.view.*; import android.widget.*;
public class HelloActivity extends Activity implements SurfaceHolder.Callback {
 boolean done=false; MediaPlayer mp; SurfaceView sv; static HelloActivity inst=null; boolean paused=false;
 public static void restart(){ if(inst!=null) inst.runOnUiThread(()->{ try{ if(inst.mp!=null){inst.mp.seekTo(0);inst.mp.start();} }catch(Exception e){} }); }
 void go(){ if(done)return; done=true;
  Intent i=new Intent(); i.setClassName("com.gathin.tvhome","com.gathin.tvhome.MainActivity");
  i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
  try{startActivity(i);}catch(Exception e){} finish();
  overridePendingTransition(android.R.anim.fade_in,android.R.anim.fade_out); }
 protected void onCreate(Bundle b){ super.onCreate(b); inst=this;
  android.content.SharedPreferences sp=getSharedPreferences("hello",0);
  boolean pending=sp.getBoolean("pending",true);
  long lastOff=sp.getLong("offAt",0);
  if(!pending && System.currentTimeMillis()-lastOff>20000){ go(); return; }
  sp.edit().putBoolean("pending",false).apply();
  HomeService.suppressUntil=System.currentTimeMillis()+8000;
  getWindow().setFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN,WindowManager.LayoutParams.FLAG_FULLSCREEN);
  sv=new SurfaceView(this); sv.getHolder().addCallback(this);
  FrameLayout f=new FrameLayout(this); f.setBackgroundColor(0xFF1E8FE0);
  try{ ImageView poster=new ImageView(this); poster.setScaleType(ImageView.ScaleType.CENTER_CROP);
   poster.setImageBitmap(android.graphics.BitmapFactory.decodeStream(getAssets().open("hello-poster.jpg")));
   f.addView(poster,new FrameLayout.LayoutParams(-1,-1)); }catch(Exception e){}
  f.addView(sv,new FrameLayout.LayoutParams(-1,-1));
  setContentView(f);
 }
 public void surfaceCreated(SurfaceHolder h){
  try{
   mp=new MediaPlayer();
   AssetFileDescriptor afd=getAssets().openFd("hello.mp4");
   mp.setDataSource(afd.getFileDescriptor(),afd.getStartOffset(),afd.getLength()); afd.close();
   mp.setSurface(h.getSurface()); mp.setLooping(false);
   mp.setOnCompletionListener(m->{ m.seekTo(4000); m.start(); });
   mp.setOnErrorListener((m,w,x)->{ go(); return true; });
   mp.setOnPreparedListener(m->m.start()); mp.prepareAsync();
  }catch(Exception e){ go(); }
 }
 public void surfaceChanged(SurfaceHolder h,int f,int w,int ht){}
 public void surfaceDestroyed(SurfaceHolder h){ if(mp!=null){ try{mp.stop();mp.release();}catch(Exception e){} mp=null; } }
 protected void onPause(){ super.onPause(); paused=true; try{ if(mp!=null&&mp.isPlaying()) mp.pause(); }catch(Exception e){} }
 protected void onResume(){ super.onResume(); if(paused){ paused=false; try{ if(mp!=null){ mp.seekTo(0); mp.start(); } }catch(Exception e){} } }
 protected void onDestroy(){ if(inst==this) inst=null; super.onDestroy(); }
 public boolean onKeyDown(int k,KeyEvent e){ if(k==223||k==224||k==26) return true; go(); return true; }
}
