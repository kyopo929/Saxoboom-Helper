package com.kyopo929.saxoboom;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Test builds only. adb shell am broadcast -n com.kyopo929.saxoboom/.TestReceiver --es do today */
public class TestReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        Store s = new Store(c);
        Buddy b = Buddy.self;
        long now = System.currentTimeMillis();
        String act = String.valueOf(i.getStringExtra("do"));
        if (act.equals("feed")) { // pretend Tally answered: something due in 5 seconds, and a list
            s.set("quietFrom", 0); s.set("quietTo", 0); s.set("key", "T".repeat(32)); s.set("synced", now);
            try {
                org.json.JSONArray w = new org.json.JSONArray().put(Api.obj("key", "a|" + now, "id", "", "title", "Call the crane company", "sub", "Today, Dec 29, 2026, 2pm", "at", now + 5000, "until", now + 600000, "event", false, "big", true));
                org.json.JSONArray l = new org.json.JSONArray().put(Api.obj("id", "x1", "title", "Send the pump report", "late", "Sun, Dec 27, 2026"))
                    .put(Api.obj("id", "x2", "title", "Safety meeting", "event", true, "time", "2pm")).put(Api.obj("id", "x3", "title", "Order nozzles for the next shipment, and check the price with two vendors"));
                s.p.edit().putString("feed", Api.obj("wakes", w, "list", l).toString()).apply();
            } catch (RuntimeException e) { throw e; }
            if (b != null) b.tick();
        }
        if (act.equals("state")) setResultData(b == null ? "off" : b.state());
        if (b == null) return;
        if (act.equals("today")) b.today();
        if (act.equals("solo")) b.playSolo();
        if (act.equals("away")) b.sendAway();
        if (act.equals("small")) b.demo(false);
    }
}
