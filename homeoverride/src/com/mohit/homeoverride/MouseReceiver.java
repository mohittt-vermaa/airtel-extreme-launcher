package com.mohit.homeoverride;
import android.content.*;
// D-pad hold from the virtual remote (phone): am broadcast -a com.mohit.homeoverride.MOUSE_HOLD --ei key 20 --ez down true
// result=1 means mouse was ON and took the hold; result=0 means mouse is OFF,
// so the virtual-remote server runs keyevent repeat instead (navigation keeps working).
public class MouseReceiver extends BroadcastReceiver{
 public void onReceive(Context c,Intent i){
  int k=i.getIntExtra("key",0);
  boolean down=i.getBooleanExtra("down",false);
  boolean ok=(k==19||k==20||k==21||k==22)&&HomeService.mouseHold(k,down);
  setResultCode(ok?1:0);
 }
}
