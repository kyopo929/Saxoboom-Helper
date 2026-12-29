package com.kyopo929.saxoboom;

import android.app.Activity;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.WindowInsets;

/** Test builds only: a full-screen app, like a video. */
public class FullScreenActivity extends Activity {
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        View v = new View(this);
        v.setBackgroundColor(0xFF000000);
        setContentView(v);
        if (Build.VERSION.SDK_INT >= 30) getWindow().getDecorView().post(() -> getWindow().getInsetsController().hide(WindowInsets.Type.systemBars()));
    }
}
