package com.kevin.aetherytealerts;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Fetch + parse Lodestone Atom feeds, merge with bundled seed, cache offline. */
public class Data {
    public static class Item {
        public String title = "", link = "", summary = "", kind = "news"; // event|maintenance|news
        public long startMs = 0, endMs = 0, publishedMs = 0;
        public boolean seed = false;
        JSONObject toJson() throws Exception {
            JSONObject o = new JSONObject();
            o.put("t", title); o.put("l", link); o.put("s", summary); o.put("k", kind);
            o.put("st", startMs); o.put("en", endMs); o.put("p", publishedMs); o.put("seed", seed);
            return o;
        }
        static Item fromJson(JSONObject o) {
            Item i = new Item();
            i.title = o.optString("t"); i.link = o.optString("l");
            if (i.link.contains("/special/2026/Starlight")) i.link = "https://na.finalfantasyxiv.com/lodestone/topics/detail/e49cb16993867b4bea7624e0ffe3a94a7fd3aca8";
            else if (i.link.contains("/special/2026/moogle")) i.link = "https://na.finalfantasyxiv.com/lodestone/topics/detail/ff9a765a27236b66f516cac46a8eb33fab7930a3";
            else if (i.link.contains("lds-img") || i.link.contains("img.finalfantasyxiv") || i.link.endsWith(".png") || i.link.endsWith(".jpg")) i.link = "https://na.finalfantasyxiv.com/lodestone/"; i.summary = clean(o.optString("s"));
            i.kind = o.optString("k", "news"); i.startMs = o.optLong("st"); i.endMs = o.optLong("en");
            i.publishedMs = o.optLong("p"); i.seed = o.optBoolean("seed");
            return i;
        }
    }

    static final String[] FEEDS = {
        "https://na.finalfantasyxiv.com/lodestone/news/news.xml",
        "https://na.finalfantasyxiv.com/lodestone/news/topics.xml"
    };
    private static final String PREF = "aetheryte";
    public static long lastFetchMs(Context c) {
        return c.getSharedPreferences(PREF, 0).getLong("fetched", 0);
    }

    /** Bundled known-current entries so the app is useful offline / first run.
     *  Verified 2026-12-21. Live feed entries with same title replace seeds. */
    static List<Item> seed() {
        List<Item> out = new ArrayList<>();
        Item m = new Item();
        m.kind = "maintenance"; m.seed = true;
        m.title = "Account Management System Maintenance (Dec. 21)";
        m.link = "https://na.finalfantasyxiv.com/lodestone/news/detail/2ef0fba41f8caf096c41076364ea37e060fb1266";
        m.summary = "Square Enix Account Management System maintenance. An error may be displayed when logging in to the game, Lodestone, Mog Station, Online Store, forums or Companion App.";
        m.startMs = utc(2026, 12, 22, 5, 0);   // Dec 21 9:00 p.m. PST
        m.endMs = utc(2026, 12, 22, 7, 0);     // Dec 21 11:00 p.m. PST
        out.add(m);

        Item e1 = new Item();
        e1.kind = "event"; e1.seed = true;
        e1.title = "Starlight Celebration";
        e1.link = "https://na.finalfantasyxiv.com/lodestone/topics/detail/e49cb16993867b4bea7624e0ffe3a94a7fd3aca8";
        e1.summary = "Seasonal event in Gridania. Grab the rewards before it ends!";
        e1.startMs = utc(2026, 12, 17, 8, 0);
        e1.endMs = utc(2026, 12, 31, 14, 59);  // Dec 31 9:59 a.m. EST
        out.add(e1);

        Item e2 = new Item();
        e2.kind = "event"; e2.seed = true;
        e2.title = "Moogle Treasure Trove — The Second Hunt for Astronomy";
        e2.link = "https://na.finalfantasyxiv.com/lodestone/topics/detail/ff9a765a27236b66f516cac46a8eb33fab7930a3";
        e2.summary = "Earn irregular tomestones from duties and trade them for rewards.";
        e2.startMs = utc(2026, 12, 1, 8, 0);
        e2.endMs = utc(2027, 1, 12, 14, 59);
        out.add(e2);
        return out;
    }

    static long utc(int y, int mo, int d, int h, int mi) {
        Calendar c = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
        c.set(y, mo - 1, d, h, mi, 0); c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }

    /** Blocking network fetch; call off UI thread. Returns merged list, caches it. */
    public static List<Item> fetchAndCache(Context ctx) {
        Map<String, Item> byTitle = new HashMap<>();
        for (Item s : seed()) byTitle.put(norm(s.title), s);
        boolean gotAny = false;
        for (String feed : FEEDS) {
            try {
                String xml = httpGet(feed);
                for (Item it : parseAtom(xml)) {
                    gotAny = true;
                    String k = norm(it.title);
                    Item old = byTitle.get(k);
                    if (old == null) old = seedMatch(byTitle, it);
                    if (old != null && old.seed) { // seed keeps dates; live gives real link + summary
                        if (it.link != null && it.link.contains("/detail/")) old.link = it.link;
                        if (it.summary.length() > old.summary.length()) old.summary = it.summary;
                        old.publishedMs = it.publishedMs;
                    } else if (old == null) {
                        byTitle.put(k, it);
                    }
                }
            } catch (Exception ignored) { }
        }
        List<Item> all = new ArrayList<>(byTitle.values());
        pruneAndSort(all);
        if (gotAny) save(ctx, all);
        else {
            List<Item> cached = load(ctx);
            if (!cached.isEmpty()) { pruneAndSort(cached); return cached; }
        }
        return all;
    }

    private static Item seedMatch(Map<String, Item> byTitle, Item it) {
        String t = it.title.toLowerCase(Locale.US);
        for (Item s : byTitle.values()) {
            if (!s.seed) continue;
            String st = s.title.toLowerCase(Locale.US);
            if (st.contains("starlight") && t.contains("starlight")) return s;
            if (st.contains("moogle treasure") && t.contains("moogle treasure")) return s;
            if (st.contains("maintenance") && t.contains("maintenance")) return s;
        }
        return null;
    }

    public static List<Item> load(Context ctx) {
        List<Item> out = new ArrayList<>();
        try {
            String s = ctx.getSharedPreferences(PREF, 0).getString("items", "");
            if (s != null && !s.isEmpty()) {
                JSONArray a = new JSONArray(s);
                for (int i = 0; i < a.length(); i++) out.add(Item.fromJson(a.getJSONObject(i)));
            }
        } catch (Exception ignored) { }
        if (out.isEmpty()) out = seed();
        pruneAndSort(out);
        return out;
    }

    private static void save(Context ctx, List<Item> items) {
        try {
            JSONArray a = new JSONArray();
            for (Item i : items) a.put(i.toJson());
            SharedPreferences.Editor e = ctx.getSharedPreferences(PREF, 0).edit();
            e.putString("items", a.toString());
            e.putLong("fetched", System.currentTimeMillis());
            e.apply();
        } catch (Exception ignored) { }
    }

    static void pruneAndSort(List<Item> all) {
        long now = System.currentTimeMillis();
        List<Item> keep = new ArrayList<>();
        for (Item i : all) {
            if ("maintenance".equals(i.kind)) {
                if (i.endMs > 0 && i.endMs < now - 86400000L) continue;
                if (i.endMs == 0 && i.publishedMs > 0 && i.publishedMs < now - 14 * 86400000L) continue;
                keep.add(i);
            } else if ("event".equals(i.kind)) {
                if (i.endMs > 0 && i.endMs < now) continue;
                keep.add(i);
            }
        }
        all.clear(); all.addAll(keep);
        Collections.sort(all, new Comparator<Item>() {
            public int compare(Item a, Item b) {
                long av = a.endMs > 0 ? a.endMs : (a.startMs > 0 ? a.startMs : Long.MAX_VALUE);
                long bv = b.endMs > 0 ? b.endMs : (b.startMs > 0 ? b.startMs : Long.MAX_VALUE);
                return Long.compare(av, bv);
            }
        });
    }

    private static String norm(String t) {
        return t.toLowerCase(Locale.US).replaceAll("[^a-z0-9]", "");
    }

    private static String httpGet(String url) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(10000); c.setReadTimeout(15000);
        c.setRequestProperty("User-Agent", "AetheryteAlerts/1.0 (unofficial fan app)");
        BufferedReader r = new BufferedReader(new InputStreamReader(c.getInputStream(), "UTF-8"));
        StringBuilder sb = new StringBuilder(); String line;
        while ((line = r.readLine()) != null) sb.append(line).append('\n');
        r.close();
        return sb.toString();
    }

    static List<Item> parseAtom(String xml) {
        List<Item> out = new ArrayList<>();
        Matcher em = Pattern.compile("<entry>(.*?)</entry>", Pattern.DOTALL).matcher(xml);
        while (em.find()) {
            String e = em.group(1);
            Item i = new Item();
            i.title = clean(tag(e, "title"));
            i.summary = clean(tag(e, "summary"));
            if (i.summary.isEmpty()) i.summary = clean(tag(e, "content"));
            // First <link> is rel=enclosure (banner image); the page is rel=alternate.
            Matcher lm = Pattern.compile("<link[^>]*rel=\"alternate\"[^>]*href=\"([^\"]+)\"").matcher(e);
            if (!lm.find()) lm = Pattern.compile("<link[^>]*href=\"([^\"]+)\"[^>]*rel=\"alternate\"").matcher(e);
            if (lm.find()) i.link = lm.group(1);
            i.publishedMs = parseIso(tag(e, "published"));
            if (i.publishedMs == 0) i.publishedMs = parseIso(tag(e, "updated"));
            classify(i);
            if (!i.title.isEmpty()) out.add(i);
        }
        return out;
    }

    private static String tag(String xml, String name) {
        Matcher m = Pattern.compile("<" + name + "[^>]*>(.*?)</" + name + ">", Pattern.DOTALL).matcher(xml);
        return m.find() ? m.group(1) : "";
    }

    static String clean(String s) {
        // Lodestone double-encodes HTML: decode entities first, then strip tags,
        // twice, so &lt;p class=...&gt; becomes real markup and gets removed.
        for (int pass = 0; pass < 2; pass++) {
            s = s.replaceAll("<!\\[CDATA\\[(.*?)\\]\\]>", "$1");
            s = s.replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"")
                 .replace("&#39;", "'").replace("&apos;", "'").replace("&nbsp;", " ")
                 .replace("&amp;", "&");
            s = s.replaceAll("<[^>]+>", " ");
        }
        return s.replaceAll("\\s+", " ").trim();
    }

    private static long parseIso(String s) {
        s = s.trim();
        String[] fmts = {"yyyy-MM-dd'T'HH:mm:ssXXX", "yyyy-MM-dd'T'HH:mm:ss'Z'", "yyyy-MM-dd'T'HH:mm:ss"};
        for (String f : fmts) {
            try {
                SimpleDateFormat df = new SimpleDateFormat(f, Locale.US);
                if (f.endsWith("'Z'")) df.setTimeZone(TimeZone.getTimeZone("UTC"));
                Date d = df.parse(s);
                if (d != null) return d.getTime();
            } catch (Exception ignored) { }
        }
        return 0;
    }

    private static void classify(Item i) {
        String t = i.title.toLowerCase(Locale.US);
        if (t.contains("maintenance")) i.kind = "maintenance";
        else if (t.contains("merchandise") || t.contains("pre-order") || t.contains("sale")
                || t.contains("optional items") || t.contains("vinyl"))
            i.kind = "news";
        else if (t.contains("celebration") || t.contains("treasure trove") || t.contains("event")
                || t.contains("campaign") || t.contains("seasonal"))
            i.kind = "event";
        else i.kind = "news";
        parseWindow(i);
    }

    /** Best-effort date extraction from notice text, e.g.
     *  "Dec. 21, 2026 9:00 p.m. to 11:00 p.m. (PST)" or
     *  "from December 17, 2026 ... to December 31, 2026". */
    static void parseWindow(Item i) {
        String s = i.title + " " + i.summary;
        try {
            Matcher m = Pattern.compile(
                "([A-Z][a-z]{2,8})\\.? (\\d{1,2}), (\\d{4}) (\\d{1,2}):(\\d{2}) ?([ap])\\.?m\\.? to (?:([A-Z][a-z]{2,8})\\.? (\\d{1,2}), (\\d{4}) )?(\\d{1,2}):(\\d{2}) ?([ap])\\.?m\\.? \\(([A-Z]{3,4})\\)")
                .matcher(s);
            if (m.find()) {
                // groups: 1 mon 2 day 3 yr 4 hr 5 min 6 ampm | 7 emon 8 eday 9 eyr 10 ehr 11 emin 12 eampm 13 tz
                TimeZone tz = tzFor(m.group(13));
                i.startMs = makeMs(m.group(1), m.group(2), m.group(3), m.group(4), m.group(5), m.group(6), tz);
                String em = m.group(7) != null ? m.group(7) : m.group(1);
                String ed = m.group(8) != null ? m.group(8) : m.group(2);
                String ey = m.group(9) != null ? m.group(9) : m.group(3);
                i.endMs = makeMs(em, ed, ey, m.group(10), m.group(11), m.group(12), tz);
                if (i.endMs <= i.startMs) i.endMs += 86400000L;
                return;
            }
            // Event style: Month D, YYYY ... to/until Month D, YYYY
            Matcher e = Pattern.compile(
                "([A-Z][a-z]{2,8})\\.? (\\d{1,2})(?:, (\\d{4}))?[^.]{0,80}?(?:to|until|through) ([A-Z][a-z]{2,8})\\.? (\\d{1,2}), (\\d{4})")
                .matcher(s);
            if (e.find() && "event".equals(i.kind)) {
                String y1 = e.group(3) != null ? e.group(3) : e.group(6);
                i.startMs = makeMs(e.group(1), e.group(2), y1, "8", "00", "a", TimeZone.getTimeZone("UTC"));
                i.endMs = makeMs(e.group(4), e.group(5), e.group(6), "14", "59", "p", TimeZone.getTimeZone("UTC"));
            }
        } catch (Exception ignored) { }
    }

    private static TimeZone tzFor(String abbr) {
        if (abbr == null) return TimeZone.getTimeZone("UTC");
        switch (abbr) {
            case "PST": return TimeZone.getTimeZone("America/Los_Angeles");
            case "PDT": return TimeZone.getTimeZone("America/Los_Angeles");
            case "EST": case "EDT": return TimeZone.getTimeZone("America/New_York");
            case "CST": case "CDT": return TimeZone.getTimeZone("America/Chicago");
            case "MST": case "MDT": return TimeZone.getTimeZone("America/Denver");
            case "GMT": case "UTC": return TimeZone.getTimeZone("UTC");
            default: return TimeZone.getTimeZone("UTC");
        }
    }

    private static final String[] MONTHS = {"jan","feb","mar","apr","may","jun","jul","aug","sep","oct","nov","dec"};
    private static long makeMs(String mon, String day, String yr, String hr, String min, String ampm, TimeZone tz) {
        int mo = 0;
        String m3 = mon.substring(0, 3).toLowerCase(Locale.US);
        for (int k = 0; k < 12; k++) if (MONTHS[k].equals(m3)) mo = k;
        int h = Integer.parseInt(hr);
        if (ampm != null) {
            boolean pm = ampm.toLowerCase(Locale.US).startsWith("p");
            if (pm && h < 12) h += 12;
            if (!pm && h == 12) h = 0;
        }
        Calendar c = Calendar.getInstance(tz);
        c.set(Integer.parseInt(yr), mo, Integer.parseInt(day), h, Integer.parseInt(min), 0);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }
}
