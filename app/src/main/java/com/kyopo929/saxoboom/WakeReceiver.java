package com.kyopo929.saxoboom;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Alarms (a reminder is due, time to check Tally), phone restarts and app updates. */
public class WakeReceiver extends BroadcastReceiver {
    static final String TICK = "com.kyopo929.saxoboom.TICK", SYNC = "com.kyopo929.saxoboom.SYNC";

    @Override public void onReceive(Context c, Intent i) {
        String a = i.getAction();
        Buddy b = Buddy.self;
        if (b == null) Buddy.start(c);
        else if (SYNC.equals(a)) b.sync(null);
        else b.tick();
    }
}
