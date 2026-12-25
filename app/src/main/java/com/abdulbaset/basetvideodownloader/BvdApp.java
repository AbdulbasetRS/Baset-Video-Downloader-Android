package com.abdulbaset.basetvideodownloader;

import android.app.Application;

public class BvdApp extends Application {

    @Override
    public void onCreate() {
        super.onCreate();
        AppPrefs.applySaved(this);
    }
}
