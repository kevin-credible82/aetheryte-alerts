package com.kevin.aetherytealerts;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Public Lodestone character search + profile. No login, public data only. */
public class Character {
    private static final String PREF = "aetheryte_character";
    private static final String BASE = "https://na.finalfantasyxiv.com/lodestone";

    public static class Hit {
        public String id = "", name = "", world = "";
    }
    public static class Profile {
        public String id = "", name = "", world = "", race = "", guardian = "", portrait = "",
                city = "", gc = "", levelLine = "";
        public List<String> jobs = new ArrayList<>();
        public long fetchedMs = 0;
        public String url() { return BASE + "/character/" + id + "/"; }
        public String toJson() {
            try {
                JSONObject o = new JSONObject();
                o.put("id", id); o.put("name", name); o.put("world", world);
                o.put("race", race); o.put("guardian", guardian); o.put("city", city);
                o.put("gc", gc); o.put("level", levelLine); o.put("fetched", fetchedMs); o.put("portrait", portrait);
                JSONArray a = new JSONArray(); for (String j : jobs) a.put(j);
                o.put("jobs", a);
                return o.toString();
            } catch (Exception e) { return "{}"; }
        }
        public static Profile fromJson(String s) {
            try {
                JSONObject o = new JSONObject(s);
                Profile p = new Profile();
                p.id = o.optString("id"); p.name = o.optString("name");
                p.world = o.optString("world"); p.race = o.optString("race");
                p.guardian = o.optString("guardian"); p.city = o.optString("city");
                p.gc = o.optString("gc"); p.levelLine = o.optString("level"); p.portrait = o.optString("portrait");
                p.fetchedMs = o.optLong("fetched");
                JSONArray a = o.optJSONArray("jobs");
                if (a != null) for (int i = 0; i < a.length(); i++) p.jobs.add(a.optString(i));
                return p.id.isEmpty() ? null : p;
            } catch (Exception e) { return null; }
        }
    }

    public static java.util.List<Profile> savedAll(Context c) {
        java.util.List<Profile> out = new ArrayList<>();
        String s = c.getSharedPreferences(PREF, 0).getString("profiles", "");
        try {
            if (s != null && !s.isEmpty()) {
                JSONArray a = new JSONArray(s);
                for (int i = 0; i < a.length(); i++) {
                    Profile p = Profile.fromJson(a.getJSONObject(i).toString());
                    if (p != null) out.add(p);
                }
            }
        } catch (Exception ignored) { }
        if (out.isEmpty()) { // migrate single-profile save
            String old = c.getSharedPreferences(PREF, 0).getString("profile", "");
            if (old != null && !old.isEmpty()) {
                Profile p = Profile.fromJson(old);
                if (p != null) { out.add(p); saveAll(c, out); }
            }
        }
        return out;
    }
    public static void saveAll(Context c, java.util.List<Profile> list) {
        try {
            JSONArray a = new JSONArray();
            for (Profile p : list) a.put(new JSONObject(p.toJson()));
            c.getSharedPreferences(PREF, 0).edit().putString("profiles", a.toString()).apply();
        } catch (Exception ignored) { }
    }
    public static Profile saved(Context c) {
        java.util.List<Profile> all = savedAll(c);
        return all.isEmpty() ? null : all.get(0);
    }
    public static void save(Context c, Profile p) {
        java.util.List<Profile> all = savedAll(c);
        boolean replaced = false;
        for (int i = 0; i < all.size(); i++)
            if (all.get(i).id.equals(p.id)) { all.set(i, p); replaced = true; }
        if (!replaced) all.add(p);
        saveAll(c, all);
    }
    public static void remove(Context c, String id) {
        java.util.List<Profile> all = savedAll(c);
        java.util.List<Profile> keep = new ArrayList<>();
        for (Profile p : all) if (!p.id.equals(id)) keep.add(p);
        saveAll(c, keep);
    }
    public static void clear(Context c) {
        c.getSharedPreferences(PREF, 0).edit().remove("profile").remove("profiles").apply();
    }

    public static List<Hit> search(String name, String world) throws Exception {
        String u = BASE + "/character/?q=" + URLEncoder.encode(name, "UTF-8")
                + "&worldname=" + URLEncoder.encode(world == null ? "" : world, "UTF-8");
        String h = httpGet(u);
        List<Hit> out = new ArrayList<>();
        Matcher m = Pattern.compile("character/(\\d+)/\".*?entry__name\">([^<]+)</p>.*?entry__world\">.*?</i>\\s*([^<]+)",
                Pattern.DOTALL).matcher(h);
        while (m.find() && out.size() < 20) {
            Hit hit = new Hit();
            hit.id = m.group(1); hit.name = Data.clean(m.group(2)); hit.world = m.group(3).trim();
            boolean dup = false;
            for (Hit x : out) if (x.id.equals(hit.id)) dup = true;
            if (!dup) out.add(hit);
        }
        return out;
    }

    public static Profile fetch(String id) throws Exception {
        String h = httpGet(BASE + "/character/" + id + "/");
        Profile p = new Profile();
        p.id = id;
        p.name = first(h, "frame__chara__name\">([^<]+)");
        p.world = first(h, "frame__chara__world\">.*?</i>\\s*([^<]+)");
        p.levelLine = first(h, "character__class__data\"><p>([^<]+)").trim();
        p.portrait = firstRaw(h, "frame__chara__face.*?<img src=\"([^\"]+)\"");
        List<String> blocks = all(h, "character-block__name\">([^<]+)");
        if (blocks.size() > 0) p.race = blocks.get(0);
        if (blocks.size() > 1) p.guardian = blocks.get(1);
        if (blocks.size() > 2) p.city = blocks.get(2);
        if (blocks.size() > 3) p.gc = blocks.get(3);
        try {
            String j = httpGet(BASE + "/character/" + id + "/class_job/");
            Matcher m = Pattern.compile(
                "heading--lead\">(?:<img[^>]*>)?([^<]+)</h4>"
                + "|character__job__icon\"><img src=\"([^\"]+)\".*?"
                + "character__job__level\">([^<]*)</div>\\s*"
                + "<div class=\"character__job__name[^>]*>\\s*([^<]+)",
                Pattern.DOTALL).matcher(j);
            while (m.find()) {
                if (m.group(1) != null) {
                    String role = m.group(1).trim();
                    if (!role.isEmpty()) p.jobs.add("ROLE|" + role);
                } else {
                    String icon = m.group(2), lvl = m.group(3).trim(), job = m.group(4).trim();
                    if (!job.isEmpty()) p.jobs.add("JOB|" + job + "|" + lvl + "|" + icon);
                }
            }
        } catch (Exception ignored) { }
        p.fetchedMs = System.currentTimeMillis();
        if (p.name.isEmpty()) throw new Exception("Profile not found");
        return p;
    }

    private static String first(String h, String pat) {
        Matcher m = Pattern.compile(pat, Pattern.DOTALL).matcher(h);
        return m.find() ? Data.clean(m.group(1)) : "";
    }
    private static String firstRaw(String h, String pat) {
        Matcher m = Pattern.compile(pat, Pattern.DOTALL).matcher(h);
        return m.find() ? m.group(1).replace("&amp;", "&") : "";
    }
    private static List<String> all(String h, String pat) {
        List<String> out = new ArrayList<>();
        Matcher m = Pattern.compile(pat, Pattern.DOTALL).matcher(h);
        while (m.find()) out.add(Data.clean(m.group(1)));
        return out;
    }
    private static String httpGet(String u) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(u).openConnection();
        c.setConnectTimeout(10000); c.setReadTimeout(15000);
        c.setRequestProperty("User-Agent", "Mozilla/5.0 (Android) AetheryteAlerts/1.4");
        BufferedReader r = new BufferedReader(new InputStreamReader(c.getInputStream(), "UTF-8"));
        StringBuilder sb = new StringBuilder(); String line;
        while ((line = r.readLine()) != null) sb.append(line).append('\n');
        r.close();
        return sb.toString();
    }
}
