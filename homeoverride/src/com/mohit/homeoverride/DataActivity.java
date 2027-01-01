package com.mohit.homeoverride;
import android.os.Bundle; import android.content.Intent;
public class DataActivity extends MainActivity{
 protected void onCreate(Bundle b){ getIntent().putExtra("page",1); super.onCreate(b); }
}
