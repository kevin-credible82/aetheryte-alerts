package com.kevin.aetherytealerts;

import android.app.Activity;
import android.content.Intent;
import android.content.res.Configuration;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ArrayAdapter;
import android.widget.ImageView;
import android.widget.Spinner;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import java.io.InputStream;
import java.net.URL;
import java.util.HashMap;
import java.util.Map;
import android.widget.CompoundButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

public class MainActivity extends Activity {
    private LinearLayout root;
    private LinearLayout tabBar;
    private TextView status;
    private int currentTab = 0; // 0 Events, 1 Fashion, 2 Resets, 3 More
    private List<Data.Item> items;
    private Character.Profile profile;
    private List<Character.Profile> profiles;
    private boolean addingChar = false;
    private List<Character.Hit> hits;
    private String charStatus = "";
    private final Map<String, Bitmap> imgCache = new HashMap<>();
    private final Handler handler = new Handler();
    private Runnable ticker;

    // Theme C (Crystal) in dark, Theme B (Clean Modern) in light, auto-switching
    // with the system. Colors are set in applyTheme() before any view is built.
    static int BG, CARD, CARD_STROKE, GOLD, TEXT, MUTED, RED, GREEN, TAB_BG, TAB_SEL, BTN_TEXT;
    static boolean dark;
    private void applyTheme() {
        dark = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
        if (dark) { // Crystal
            BG = Color.rgb(8, 26, 38); CARD = Color.rgb(12, 42, 60);
            CARD_STROKE = Color.rgb(40, 110, 150); GOLD = Color.rgb(120, 230, 255);
            TEXT = Color.rgb(240, 252, 255); MUTED = Color.rgb(150, 205, 225);
            RED = Color.rgb(255, 210, 130); GREEN = Color.rgb(120, 230, 255);
            TAB_BG = Color.rgb(8, 32, 48); TAB_SEL = Color.rgb(16, 70, 95);
            BTN_TEXT = Color.rgb(8, 26, 38);
        } else { // Clean Modern
            BG = Color.rgb(246, 247, 250); CARD = Color.rgb(255, 255, 255);
            CARD_STROKE = Color.rgb(228, 230, 238); GOLD = Color.rgb(70, 110, 220);
            TEXT = Color.rgb(25, 28, 38); MUTED = Color.rgb(120, 128, 145);
            RED = Color.rgb(220, 60, 70); GREEN = Color.rgb(30, 150, 90);
            TAB_BG = Color.rgb(255, 255, 255); TAB_SEL = Color.rgb(235, 240, 255);
            BTN_TEXT = Color.rgb(255, 255, 255);
        }
    }

    protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission("android.permission.POST_NOTIFICATIONS")
                        != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 1);
        }
        applyTheme();
        if (b != null) currentTab = b.getInt("tab", 0);
        LinearLayout shell = new LinearLayout(this);
        shell.setOrientation(LinearLayout.VERTICAL);
        shell.setBackgroundColor(BG);
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(BG);
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(16);
        root.setPadding(pad, pad, pad, pad);
        sv.addView(root);
        shell.addView(sv, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        tabBar = new LinearLayout(this);
        tabBar.setOrientation(LinearLayout.HORIZONTAL);
        tabBar.setBackgroundColor(TAB_BG);
        tabBar.setPadding(dp(6), dp(6), dp(6), dp(10));
        shell.addView(tabBar, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        setContentView(shell);

        items = Data.load(this);
        profiles = Character.savedAll(this);
        profile = profiles.isEmpty() ? null : profiles.get(0);
        refreshAllProfiles();
        render();
        refresh(false);
        ticker = new Runnable() {
            public void run() { render(); handler.postDelayed(this, 60000); }
        };
        handler.postDelayed(ticker, 60000);
    }

    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt("tab", currentTab);
    }

    protected void onDestroy() {
        if (ticker != null) handler.removeCallbacks(ticker);
        super.onDestroy();
    }

    private void refresh(final boolean manual) {
        if (status != null) status.setText("Updating from Lodestone…");
        new Thread(new Runnable() {
            public void run() {
                final List<Data.Item> fresh = Data.fetchAndCache(MainActivity.this);
                runOnUiThread(new Runnable() {
                    public void run() {
                        items = fresh;
                        Alerts.scheduleAll(MainActivity.this, items);
                        render();
                    }
                });
            }
        }).start();
    }

    private void render() {
        root.removeAllViews();
        renderTabBar();
        long now = System.currentTimeMillis();

        String[] titles = {"◆ Events & Maintenance", "🎰 Gold Saucer", "⏰ Resets", "🧑 Character", "⚙ More"};
        String[] subs = {
            "So you never miss a reward.",
            "Cactpot, GATEs and Fashion Report timers.",
            "Countdowns in your local time.",
            "Your saved Lodestone character.",
            "Alerts, refresh and about."};
        root.addView(tv(titles[currentTab], 24, GOLD, true));
        root.addView(tv(subs[currentTab], 14, MUTED, false));

        status = tv("", 12, MUTED, false);
        long fetched = Data.lastFetchMs(this);
        status.setText(fetched > 0 ? "Updated " + Alerts.fmt(fetched) + " · tap a card to open Lodestone"
                                   : "Showing bundled data · tap Refresh in More");
        root.addView(status);

        if (currentTab == 0) {
        // Maintenance
        root.addView(header("🔧 Maintenance"));
        boolean anyMaint = false;
        for (Data.Item i : items) {
            if (!"maintenance".equals(i.kind)) continue;
            anyMaint = true;
            String when;
            int color = RED;
            if (i.startMs > now) when = "Starts " + Alerts.fmt(i.startMs) + "  (in " + Alerts.countdown(i.startMs) + ")"
                    + (i.endMs > 0 ? "\nEnds " + Alerts.fmt(i.endMs) : "");
            else if (i.endMs > now) when = "HAPPENING NOW — ends " + Alerts.fmt(i.endMs)
                    + " (in " + Alerts.countdown(i.endMs) + ")";
            else when = i.endMs > 0 ? "Ended " + Alerts.fmt(i.endMs) : "See notice for times";
            root.addView(card(i.title, when + (i.summary.isEmpty() ? "" : "\n\n" + trim(i.summary, 260)), color, i.link));
        }
        if (!anyMaint) root.addView(card("No maintenance announced", "All clear right now.", GREEN, null));

        // Events
        root.addView(header("🎉 Current events"));
        boolean anyEvent = false;
        for (Data.Item i : items) {
            if (!"event".equals(i.kind)) continue;
            anyEvent = true;
            String when = "";
            if (i.startMs > 0) when += Alerts.fmt(i.startMs);
            if (i.endMs > 0) {
                long days = (i.endMs - now) / 86400000L;
                when += "  →  " + Alerts.fmt(i.endMs)
                        + "\n⏳ " + (days >= 1 ? days + " days left" : "ends in " + Alerts.countdown(i.endMs));
            }
            root.addView(eventCard(i, when, now));
        }
        if (!anyEvent) root.addView(card("No events listed", "Pull Refresh to check Lodestone.", MUTED, null));

        }
        if (currentTab == 99) {
        // Fashion Report (moved into Gold Saucer tab)
        root.addView(header("👗 Fashion Report"));
        long judging = Alerts.nextUtcWeekday(Calendar.FRIDAY, 8);
        long themeReset = Alerts.nextUtcWeekday(Calendar.TUESDAY, 8);
        // Week 464 (verified 2026-12-21): judging Fri Dec 18 – Tue Dec 22 08:00 UTC
        String fashion;
        if (now < Data.utc(2026, 12, 22, 8, 0)) {
            fashion = "Week 464 — “Majestic Jester”\nJudging open now, closes " + Alerts.fmt(Data.utc(2026, 12, 22, 8, 0))
                    + " (in " + Alerts.countdown(Data.utc(2026, 12, 22, 8, 0)) + ")\n\n"
                    + "100-point outfit (also clears 80):\n"
                    + "• Head: Paragon's Crown (undyed)\n"
                    + "• Body: Linen Bliaud (undyed)\n"
                    + "• Hands: Claws of the Beast (undyed)\n"
                    + "• Legs: Genji Tsutsu-hakama of Healing (undyed)\n"
                    + "• Weapon/feet: any, undyed\n"
                    + "Fill every slot except off-hand.";
        } else {
            fashion = "New theme drops " + Alerts.fmt(themeReset)
                    + ". Judging opens " + Alerts.fmt(judging)
                    + " (in " + Alerts.countdown(judging) + ").\n\n"
                    + "80+ points = 60,000 MGP. Outfit for the new week lands in the next data update.";
        }
        root.addView(card("Masked Rose, Gold Saucer", fashion, dark ? Color.rgb(240, 170, 220) : Color.rgb(180, 80, 160), null));

        }
        if (currentTab == 1) renderSaucer(now);
        if (currentTab == 2) {
        // Resets
        root.addView(header("⏰ Resets"));
        long judging = Alerts.nextUtcWeekday(Calendar.FRIDAY, 8);
        String resets =
            "Daily reset: " + Alerts.fmt(Alerts.nextDailyUtc(15, 0))
                + "  (in " + Alerts.countdown(Alerts.nextDailyUtc(15, 0)) + ")\n"
            + "Grand Company turn-ins: " + Alerts.fmt(Alerts.nextDailyUtc(20, 0))
                + "  (in " + Alerts.countdown(Alerts.nextDailyUtc(20, 0)) + ")\n"
            + "Weekly reset (Tue): " + Alerts.fmt(Alerts.nextUtcWeekday(Calendar.TUESDAY, 8))
                + "  (in " + Alerts.countdown(Alerts.nextUtcWeekday(Calendar.TUESDAY, 8)) + ")\n"
            + "Fashion Report judging (Fri): " + Alerts.fmt(judging)
                + "  (in " + Alerts.countdown(judging) + ")";
        root.addView(card("Countdowns (your local time)", resets, GREEN, null));

        }
        if (currentTab == 3) renderCharacter();
        if (currentTab == 4) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        Button refreshBtn = btn("↻ Refresh data");
        refreshBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { refresh(true); }
        });
        Button testBtn = btn("Test alert");
        testBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                Alerts.notifyNow(MainActivity.this, 42, "Aetheryte Alerts",
                        "Notifications work! Event, maintenance and Fashion Report alerts are on.");
            }
        });
        row.addView(refreshBtn); row.addView(testBtn);
        root.addView(row);
        root.addView(header("🔔 Notify me about"));
        root.addView(notifyToggle("events", "Events ending (3 days + 1 day before)"));
        root.addView(notifyToggle("maintenance", "Maintenance (1 hour before + at start)"));
        root.addView(notifyToggle("fashion", "Fashion Report judging opens (Friday)"));
        // Alerts info + About
        root.addView(header("🔔 Armed alerts"));
        root.addView(card("Scheduled on this phone", Alerts.armedSummary(this), MUTED, null));
        LinearLayout row2 = new LinearLayout(this);
        row2.setOrientation(LinearLayout.HORIZONTAL);
        Button exactBtn = btn("Allow exact alarms");
        exactBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                try {
                    android.content.Intent i = new android.content.Intent(
                        "android.settings.REQUEST_SCHEDULE_EXACT_ALARM",
                        android.net.Uri.parse("package:" + getPackageName()));
                    startActivity(i);
                } catch (Exception e) { }
            }
        });
        Button test1Btn = btn("Test in 1 min");
        test1Btn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                long when = System.currentTimeMillis() + 60000L;
                android.content.Intent in = new android.content.Intent(
                    MainActivity.this, NotifyReceiver.class).setAction("SHOW")
                    .putExtra("id", 4242).putExtra("title", "Aetheryte Alerts test")
                    .putExtra("body", "Scheduled alerts work — this was armed 1 minute ago.");
                android.app.PendingIntent pi = android.app.PendingIntent.getBroadcast(
                    MainActivity.this, 4242, in,
                    android.app.PendingIntent.FLAG_UPDATE_CURRENT
                        | android.app.PendingIntent.FLAG_IMMUTABLE);
                android.app.AlarmManager am = (android.app.AlarmManager)
                    getSystemService(ALARM_SERVICE);
                if (am != null) Alerts.arm(am, when, pi);
            }
        });
        row2.addView(exactBtn); row2.addView(test1Btn);
        root.addView(row2);
        root.addView(header("🔔 Alerts"));
        root.addView(card("Automatic reminders",
                "• Event ending in 3 days and 1 day\n"
                + "• Maintenance 1 hour before and at start\n"
                + "• Fashion Report judging opens (Friday)\n"
                + "Data refreshes daily around 9:40 a.m. and whenever you open the app.",
                MUTED, null));

        TextView about = tv("About\nUnofficial fan app, not affiliated with Square Enix. "
                + "Event and maintenance info from The Lodestone. FINAL FANTASY XIV is a trademark of Square Enix. "
                + "No game assets are used in this app.\n\nAetheryte Alerts v1.7.1 — made for Kevin, by Kevin & Muse.",
                12, MUTED, false);
        about.setPadding(0, dp(18), 0, dp(8));
        root.addView(about);
        }
    }

    private void renderTabBar() {
        tabBar.removeAllViews();
        String[] icons = {"🎉", "🎰", "⏰", "🧑", "⚙"};
        String[] labels = {"Events", "Saucer", "Resets", "Character", "More"};
        for (int i = 0; i < 5; i++) {
            final int idx = i;
            boolean selected = i == currentTab;
            LinearLayout tab = new LinearLayout(this);
            tab.setOrientation(LinearLayout.VERTICAL);
            tab.setGravity(Gravity.CENTER);
            tab.setPadding(dp(4), dp(7), dp(4), dp(7));
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(dp(14));
            bg.setColor(selected ? TAB_SEL : Color.TRANSPARENT);
            if (selected) bg.setStroke(dp(1), GOLD);
            tab.setBackground(bg);
            TextView icon = tv(icons[i], 20, selected ? GOLD : MUTED, false);
            icon.setGravity(Gravity.CENTER);
            TextView label = tv(labels[i], 12, selected ? GOLD : MUTED, selected);
            label.setGravity(Gravity.CENTER);
            tab.addView(icon);
            tab.addView(label);
            tab.setContentDescription(labels[i] + " tab");
            tab.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    if (currentTab != idx) { currentTab = idx; render(); }
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                    LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            lp.setMargins(dp(3), 0, dp(3), 0);
            tabBar.addView(tab, lp);
        }
    }

    private View eventCard(Data.Item i, String when, long now) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(CARD); bg.setCornerRadius(dp(14));
        bg.setStroke(dp(1), CARD_STROKE);
        c.setBackground(bg);
        int p = dp(14);
        c.setPadding(p, p, p, p);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, dp(5), 0, dp(5));
        c.setLayoutParams(lp);
        c.addView(tv(i.title, 16, GOLD, true));
        TextView b = tv(when + (i.summary.isEmpty() ? "" : "\n\n" + trim(i.summary, 220)), 14, TEXT, false);
        b.setPadding(0, dp(4), 0, 0);
        c.addView(b);
        if (i.startMs > 0 && i.endMs > i.startMs) {
            double frac = (double) (now - i.startMs) / (i.endMs - i.startMs);
            if (frac < 0) frac = 0; if (frac > 1) frac = 1;
            LinearLayout track = new LinearLayout(this);
            track.setOrientation(LinearLayout.HORIZONTAL);
            GradientDrawable tb = new GradientDrawable();
            tb.setColor(dark ? Color.rgb(20, 70, 95) : Color.rgb(228, 232, 240));
            tb.setCornerRadius(dp(4));
            track.setBackground(tb);
            LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, dp(8));
            tp.setMargins(0, dp(10), 0, 0);
            track.setLayoutParams(tp);
            View fill = new View(this);
            GradientDrawable fb = new GradientDrawable();
            fb.setColor(GOLD); fb.setCornerRadius(dp(4));
            fill.setBackground(fb);
            track.addView(fill, new LinearLayout.LayoutParams(0, dp(8), (float) frac));
            View rest = new View(this);
            track.addView(rest, new LinearLayout.LayoutParams(0, dp(8), (float) (1 - frac)));
            c.addView(track);
        }
        if (i.link != null && !i.link.isEmpty()) {
            final String link = i.link;
            c.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(link))); }
                    catch (Exception ignored) { }
                }
            });
        }
        return c;
    }

    private CheckBox notifyToggle(final String key, String label) {
        CheckBox cb = new CheckBox(this);
        cb.setText(label);
        cb.setTextSize(15);
        cb.setTextColor(TEXT);
        cb.setChecked(Alerts.pref(this, key));
        cb.setPadding(dp(4), dp(6), dp(4), dp(6));
        cb.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            public void onCheckedChanged(CompoundButton b, boolean checked) {
                Alerts.setPref(MainActivity.this, key, checked);
                Alerts.scheduleAll(MainActivity.this, items);
            }
        });
        return cb;
    }

    private void renderCharacter() {
        if (!charStatus.isEmpty()) root.addView(tv(charStatus, 13, MUTED, false));
        if (profiles == null) profiles = Character.savedAll(this);
        boolean first = true;
        for (final Character.Profile prof : profiles) {
            if (!first) root.addView(divider());
            first = false;
            StringBuilder b = new StringBuilder();
            b.append(prof.world);
            if (!prof.levelLine.isEmpty()) b.append("\n").append(prof.levelLine);
            if (!prof.race.isEmpty()) b.append("\n").append(prof.race);
            if (!prof.city.isEmpty()) b.append(" · ").append(prof.city);
            if (!prof.gc.isEmpty()) b.append("\n").append(prof.gc);
            if (!prof.guardian.isEmpty()) b.append("\nGuardian: ").append(prof.guardian);
            if (prof.fetchedMs > 0) b.append("\nUpdated ").append(Alerts.fmt(prof.fetchedMs));
            root.addView(profileCard(prof, b.toString()));
            if (!prof.jobs.isEmpty()) {
                LinearLayout jobBox = null;
                for (String j : prof.jobs) {
                    if (j.startsWith("ROLE|")) {
                        TextView rt = tv(j.substring(5), 15, GOLD, true);
                        rt.setPadding(0, dp(12), 0, dp(4));
                        root.addView(rt);
                        jobBox = new LinearLayout(this);
                        jobBox.setOrientation(LinearLayout.VERTICAL);
                        root.addView(jobBox);
                    } else if (j.startsWith("JOB|")) {
                        String[] parts = j.split("\\|", -1);
                        if (jobBox == null) { jobBox = new LinearLayout(this); jobBox.setOrientation(LinearLayout.VERTICAL); root.addView(jobBox); }
                        jobBox.addView(jobRow(parts.length > 1 ? parts[1] : "",
                                parts.length > 2 ? parts[2] : "",
                                parts.length > 3 ? parts[3] : ""));
                    } else {
                        root.addView(tv(j, 14, TEXT, false));
                    }
                }
            }
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            Button rb = btn("↻ Refresh");
            rb.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { refreshOne(prof.id); }
            });
            Button cb = btn("Remove");
            cb.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    Character.remove(MainActivity.this, prof.id);
                    profiles = Character.savedAll(MainActivity.this);
                    profile = profiles.isEmpty() ? null : profiles.get(0);
                    charStatus = prof.name + " removed."; render();
                }
            });
            row.addView(rb); row.addView(cb);
            root.addView(row);
        }
        if (!profiles.isEmpty() && !addingChar) {
            root.addView(divider());
            Button ab = btn("+ Add another character");
            ab.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { addingChar = true; hits = null; charStatus = ""; render(); }
            });
            root.addView(ab);
            return;
        }
        root.addView(header(profiles.isEmpty() ? "Find your character" : "Add another character"));
        final EditText nameIn = input("Character name");
        root.addView(nameIn);
        root.addView(tv("Server", 13, MUTED, false));
        final Spinner worldSpin = new Spinner(this);
        ArrayAdapter<String> wa = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_item, SERVERS);
        wa.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        worldSpin.setAdapter(wa);
        root.addView(worldSpin);
        Button sb = btn("Search Lodestone");
        sb.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                final String n = nameIn.getText().toString().trim();
                String sel = String.valueOf(worldSpin.getSelectedItem());
                final String w = sel.startsWith("Any") ? "" : sel.split(" ")[0];
                if (n.isEmpty()) { charStatus = "Enter a character name."; render(); return; }
                charStatus = "Searching…"; render();
                new Thread(new Runnable() { public void run() {
                    try {
                        final List<Character.Hit> found = Character.search(n, w);
                        runOnUiThread(new Runnable() { public void run() {
                            hits = found;
                            charStatus = found.isEmpty() ? "No matches — check spelling/server."
                                    : found.size() + " match(es) — tap yours to save.";
                            render();
                        }});
                    } catch (final Exception e) {
                        runOnUiThread(new Runnable() { public void run() {
                            charStatus = "Search failed — check connection and retry."; render();
                        }});
                    }
                }}).start();
            }
        });
        root.addView(sb);
        if (addingChar) {
            Button cancel = btn("Cancel");
            cancel.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { addingChar = false; hits = null; charStatus = ""; render(); }
            });
            root.addView(cancel);
        }
        if (hits != null) for (final Character.Hit hit : hits) {
            View c = card(hit.name, hit.world + "\nTap to save this character", GOLD, null);
            c.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { saveHit(hit); }
            });
            root.addView(c);
        }
    }

    private void renderSaucer(long now) {
        // GATEs every 20 min at :00 :20 :40
        java.util.Calendar cal = java.util.Calendar.getInstance();
        long nextGate = nextMinuteMark(now, 20);
        root.addView(header("🎪 GATEs"));
        root.addView(card("Next GATE in " + Alerts.countdown(nextGate),
                "Starts " + Alerts.fmt(nextGate) + ". GATEs run every 20 minutes (:00, :20, :40).",
                GOLD, null));
        // Mini Cactpot daily reset 15:00 UTC
        long mini = Alerts.nextDailyUtc(15, 0);
        root.addView(header("🎟 Mini Cactpot"));
        root.addView(card("3 tickets refresh in " + Alerts.countdown(mini),
                "Daily reset " + Alerts.fmt(mini) + ". Scratch all 3 before then.",
                GOLD, null));
        // Jumbo Cactpot Saturday 19:00 UTC ticket close, drawing ~20:00 UTC
        long close = Alerts.nextUtcWeekday(java.util.Calendar.SATURDAY, 19);
        long draw = Alerts.nextUtcWeekday(java.util.Calendar.SATURDAY, 20);
        root.addView(header("🌵 Jumbo Cactpot"));
        root.addView(card("Drawing in " + Alerts.countdown(draw),
                "Ticket sales close " + Alerts.fmt(close) + " (in " + Alerts.countdown(close) + ")."
                + "\nDrawing " + Alerts.fmt(draw) + ". Claim prizes within the following week.",
                GOLD, null));
        // Fashion Report (moved here)
        root.addView(header("👗 Fashion Report"));
        long judging = Alerts.nextUtcWeekday(java.util.Calendar.FRIDAY, 8);
        long themeReset = Alerts.nextUtcWeekday(java.util.Calendar.TUESDAY, 8);
        String fashion;
        if (now < Data.utc(2026, 12, 22, 8, 0)) {
            fashion = "Week 464 — “Majestic Jester”\nJudging open now, closes "
                    + Alerts.fmt(Data.utc(2026, 12, 22, 8, 0))
                    + " (in " + Alerts.countdown(Data.utc(2026, 12, 22, 8, 0)) + ")\n\n"
                    + "100-point outfit (also clears 80):\n"
                    + "• Head: Paragon's Crown (undyed)\n"
                    + "• Body: Linen Bliaud (undyed)\n"
                    + "• Hands: Claws of the Beast (undyed)\n"
                    + "• Legs: Genji Tsutsu-hakama of Healing (undyed)\n"
                    + "• Weapon/feet: any, undyed\n"
                    + "Fill every slot except off-hand.";
        } else {
            fashion = "New theme drops " + Alerts.fmt(themeReset)
                    + ". Judging opens " + Alerts.fmt(judging)
                    + " (in " + Alerts.countdown(judging) + ").\n\n"
                    + "80+ points = 60,000 MGP. Outfit for the new week lands in the next data update.";
        }
        root.addView(card("Masked Rose, Gold Saucer", fashion,
                dark ? android.graphics.Color.rgb(240, 170, 220) : android.graphics.Color.rgb(180, 80, 160), null));
    }

    private long nextMinuteMark(long now, int stepMin) {
        long step = stepMin * 60000L;
        return ((now / step) + 1) * step;
    }

    private View divider() {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.HORIZONTAL);
        wrap.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams wp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        wp.setMargins(dp(8), dp(18), dp(8), dp(14));
        wrap.setLayoutParams(wp);
        View left = new View(this);
        left.setBackgroundColor(CARD_STROKE);
        wrap.addView(left, new LinearLayout.LayoutParams(0, dp(1), 1f));
        TextView diamond = tv("◆", 10, GOLD, false);
        diamond.setPadding(dp(10), 0, dp(10), 0);
        wrap.addView(diamond);
        View right = new View(this);
        right.setBackgroundColor(CARD_STROKE);
        wrap.addView(right, new LinearLayout.LayoutParams(0, dp(1), 1f));
        return wrap;
    }

    private EditText input(String hint) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setTextColor(TEXT);
        e.setHintTextColor(MUTED);
        e.setSingleLine(true);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, dp(4), 0, dp(4));
        e.setLayoutParams(lp);
        return e;
    }

    private void saveHit(final Character.Hit hit) {
        charStatus = "Saving " + hit.name + "…"; render();
        new Thread(new Runnable() { public void run() {
            try {
                final Character.Profile p = Character.fetch(hit.id);
                Character.save(MainActivity.this, p);
                runOnUiThread(new Runnable() { public void run() {
                    profiles = Character.savedAll(MainActivity.this);
                    profile = profiles.isEmpty() ? null : profiles.get(0);
                    hits = null; addingChar = false;
                    charStatus = "Saved — updates every time you open the app.";
                    render();
                }});
            } catch (Exception e) {
                runOnUiThread(new Runnable() { public void run() {
                    charStatus = "Could not load that profile — retry."; render();
                }});
            }
        }}).start();
    }

    private void refreshOne(final String id) {
        new Thread(new Runnable() { public void run() {
            try {
                final Character.Profile p = Character.fetch(id);
                Character.save(MainActivity.this, p);
                runOnUiThread(new Runnable() { public void run() {
                    profiles = Character.savedAll(MainActivity.this);
                    profile = profiles.isEmpty() ? null : profiles.get(0);
                    if (currentTab == 3) render();
                }});
            } catch (Exception ignored) { }
        }}).start();
    }

    private void refreshAllProfiles() {
        if (profiles == null) return;
        for (Character.Profile p : profiles) refreshOne(p.id);
    }

    static final String[] SERVERS = {
        "Any server",
        "Adamantoise [Aether]", "Cactuar [Aether]", "Faerie [Aether]", "Gilgamesh [Aether]",
        "Jenova [Aether]", "Midgardsormr [Aether]", "Sargatanas [Aether]", "Siren [Aether]",
        "Balmung [Crystal]", "Brynhildr [Crystal]", "Coeurl [Crystal]", "Diabolos [Crystal]",
        "Goblin [Crystal]", "Malboro [Crystal]", "Mateus [Crystal]", "Zalera [Crystal]",
        "Halicarnassus [Dynamis]", "Maduin [Dynamis]", "Marilith [Dynamis]", "Seraph [Dynamis]",
        "Behemoth [Primal]", "Excalibur [Primal]", "Exodus [Primal]", "Famfrit [Primal]",
        "Hyperion [Primal]", "Lamia [Primal]", "Leviathan [Primal]", "Ultros [Primal]",
        "Cerberus [Chaos]", "Louisoix [Chaos]", "Moogle [Chaos]", "Omega [Chaos]",
        "Phantom [Chaos]", "Ragnarok [Chaos]", "Sagittarius [Chaos]", "Spriggan [Chaos]",
        "Alpha [Light]", "Lich [Light]", "Odin [Light]", "Phoenix [Light]",
        "Raiden [Light]", "Shiva [Light]", "Twintania [Light]", "Zodiark [Light]",
        "Bismarck [Materia]", "Ravana [Materia]", "Sephirot [Materia]", "Sophia [Materia]",
        "Zurvan [Materia]",
        "Aegis [Elemental]", "Atomos [Elemental]", "Carbuncle [Elemental]", "Garuda [Elemental]",
        "Gungnir [Elemental]", "Kujata [Elemental]", "Tonberry [Elemental]", "Typhon [Elemental]",
        "Alexander [Gaia]", "Bahamut [Gaia]", "Durandal [Gaia]", "Fenrir [Gaia]",
        "Ifrit [Gaia]", "Ridill [Gaia]", "Tiamat [Gaia]", "Ultima [Gaia]",
        "Anima [Mana]", "Asura [Mana]", "Chocobo [Mana]", "Hades [Mana]",
        "Ixion [Mana]", "Masamune [Mana]", "Pandaemonium [Mana]", "Titan [Mana]",
        "Belias [Meteor]", "Mandragora [Meteor]", "Ramuh [Meteor]", "Shinryu [Meteor]",
        "Unicorn [Meteor]", "Valefor [Meteor]", "Yojimbo [Meteor]", "Zeromus [Meteor]"};

    private View profileCard(final Character.Profile prof, String body) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.HORIZONTAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(CARD); bg.setCornerRadius(dp(14)); bg.setStroke(dp(1), CARD_STROKE);
        c.setBackground(bg);
        int pad = dp(14); c.setPadding(pad, pad, pad, pad);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, dp(5), 0, dp(5)); c.setLayoutParams(lp);
        if (prof.portrait != null && !prof.portrait.isEmpty()) {
            ImageView iv = new ImageView(this);
            iv.setLayoutParams(new LinearLayout.LayoutParams(dp(96), dp(96)));
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            loadImage(iv, prof.portrait);
            c.addView(iv);
        }
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(12), 0, 0, 0);
        col.addView(tv(prof.name, 18, GOLD, true));
        col.addView(tv(body, 14, TEXT, false));
        c.addView(col);
        final String link = prof.url();
        c.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(link))); }
                catch (Exception ignored) { }
            }
        });
        return c;
    }

    private View jobRow(String job, String lvl, String icon) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(dp(4), dp(3), dp(4), dp(3));
        if (icon != null && !icon.isEmpty()) {
            ImageView iv = new ImageView(this);
            iv.setLayoutParams(new LinearLayout.LayoutParams(dp(26), dp(26)));
            loadImage(iv, icon);
            r.addView(iv);
        }
        TextView name = tv(job, 15, TEXT, false);
        name.setPadding(dp(10), 0, 0, 0);
        r.addView(name, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        boolean unlocked = lvl != null && !lvl.isEmpty() && !"-".equals(lvl);
        r.addView(tv(unlocked ? "Lv " + lvl : "—", 15, unlocked ? GOLD : MUTED, unlocked));
        return r;
    }

    private void loadImage(final ImageView iv, final String url) {
        Bitmap cached = imgCache.get(url);
        if (cached != null) { iv.setImageBitmap(cached); return; }
        new Thread(new Runnable() { public void run() {
            try {
                InputStream in = new URL(url).openStream();
                final Bitmap bmp = BitmapFactory.decodeStream(in);
                in.close();
                if (bmp != null) {
                    imgCache.put(url, bmp);
                    runOnUiThread(new Runnable() { public void run() { iv.setImageBitmap(bmp); }});
                }
            } catch (Exception ignored) { }
        }}).start();
    }

    private String trim(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max - 1) + "…";
    }

    private TextView header(String s) {
        TextView t = tv(s, 19, TEXT, true);
        t.setPadding(0, dp(20), 0, dp(6));
        return t;
    }

    private View card(String title, String body, int accent, final String link) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(CARD); bg.setCornerRadius(dp(14));
        bg.setStroke(dp(1), CARD_STROKE);
        c.setBackground(bg);
        int p = dp(14);
        c.setPadding(p, p, p, p);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, dp(5), 0, dp(5));
        c.setLayoutParams(lp);
        c.addView(tv(title, 16, accent, true));
        TextView b = tv(body, 14, TEXT, false);
        b.setPadding(0, dp(4), 0, 0);
        c.addView(b);
        if (link != null && !link.isEmpty()) {
            c.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(link))); }
                    catch (Exception ignored) { }
                }
            });
        }
        return c;
    }

    private Button btn(String s) {
        Button b = new Button(this);
        b.setText(s);
        b.setTextColor(BTN_TEXT);
        b.setBackgroundColor(GOLD);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, dp(8), dp(10), dp(4));
        b.setLayoutParams(lp);
        return b;
    }

    private TextView tv(String s, int sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setLineSpacing(0, 1.15f);
        return t;
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }
}
