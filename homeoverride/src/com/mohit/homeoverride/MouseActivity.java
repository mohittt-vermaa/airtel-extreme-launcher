package com.mohit.homeoverride;
import android.app.Activity; import android.os.Bundle; import android.widget.Toast;
public class MouseActivity extends Activity{
 protected void onCreate(Bundle b){ super.onCreate(b);
  boolean on=HomeService.toggleMouse();
  Toast.makeText(this,on?"Mouse ON - D-pad moves the cursor, OK clicks, Back closes":"Mouse OFF",Toast.LENGTH_SHORT).show();
  finish();
 }
}
