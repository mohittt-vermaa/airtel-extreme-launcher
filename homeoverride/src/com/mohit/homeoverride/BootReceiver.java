package com.mohit.homeoverride;
import android.content.*; 
public class BootReceiver extends BroadcastReceiver{public void onReceive(Context c,Intent i){HomeService.hello(c);}}
