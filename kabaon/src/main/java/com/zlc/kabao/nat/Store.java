package com.zlc.kabao.nat;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.*;

/** All data: cards, records and settings, in the web version's JSON shape. */
final class Store {
    static final String KEY = "kabao.v1";
    static final List<Card> cards = new ArrayList<>();
    static final List<Rec> recs = new ArrayList<>();
    static JSONObject set = new JSONObject();
    static JSONObject root = new JSONObject();
    static int version = 1;               // goes up on every change, so pages know when to redraw
    private static SharedPreferences sp;

    static void init(Context c, boolean demoIfEmpty) {
        sp = c.getSharedPreferences("kabao_native", Context.MODE_PRIVATE);
        String s = sp.getString(KEY, null);
        if (s != null) parse(s);
        if (cards.isEmpty() && demoIfEmpty) { demo(); save(); }
    }

    static void parse(String json) {
        cards.clear(); recs.clear();
        try {
            root = new JSONObject(json);
            JSONArray a = root.optJSONArray("cards"); if (a != null) for (int i = 0; i < a.length(); i++) cards.add(new Card(a.getJSONObject(i)));
            JSONArray r = root.optJSONArray("recs"); if (r != null) for (int i = 0; i < r.length(); i++) recs.add(new Rec(r.getJSONObject(i)));
            set = root.optJSONObject("set"); if (set == null) set = new JSONObject();
        } catch (Exception e) { root = new JSONObject(); set = new JSONObject(); }
        if (!set.has("cur")) try { set.put("cur", "¥"); } catch (Exception ignored) { }
    }

    static String toJson() {
        try {
            JSONArray a = new JSONArray(); for (Card c : cards) a.put(c.toJson());
            JSONArray r = new JSONArray(); for (Rec x : recs) r.put(x.toJson());
            root.put("cards", a); root.put("recs", r); root.put("set", set);
            return root.toString();
        } catch (Exception e) { return "{}"; }
    }

    static void save() { version++; if (sp != null) sp.edit().putString(KEY, toJson()).apply(); }

    static boolean hide() { return set.optBoolean("hide", false); }
    static String cur() { return set.optString("cur", "¥"); }

    static String money(double v) {
        if (hide()) return cur() + " ****";
        v = Math.round(v * 100) / 100.0;
        return (v < 0 ? "-" : "") + cur() + Card.fmt(Math.abs(v));
    }
    static String moneySigned(double v) { return hide() ? cur() + " ****" : (v < 0 ? "-" : "+") + cur() + Card.fmt(Math.abs(v)); }

    static Card card(String id) { for (Card c : cards) if (c.id.equals(id)) return c; return null; }

    static List<Card> bankCards() { List<Card> l = new ArrayList<>(); for (Card c : cards) if (c.isCard()) l.add(c); return l; }

    /** [assets, debt, net, by kind...] */
    static double[] totals() {
        double a = 0, d = 0; double[] by = new double[Kinds.IDS.length];
        for (Card c : cards) { by[Kinds.idx(c.kind)] += c.bal; if ("credit".equals(c.kind)) d += c.bal; else a += c.bal; }
        double[] r = new double[3 + by.length]; r[0] = a; r[1] = d; r[2] = a - d; System.arraycopy(by, 0, r, 3, by.length);
        return r;
    }

    /** [income, expense, transfer] for a month "yyyy-mm" */
    static double[] month(String ym) {
        double in = 0, ex = 0, tr = 0;
        for (Rec r : recs) { if (r.date == null || !r.date.startsWith(ym)) continue;
            if ("income".equals(r.kind)) in += r.amt; else if ("expense".equals(r.kind)) ex += r.amt; else tr += r.amt; }
        return new double[]{in, ex, tr};
    }

    static String ymNow() { Calendar c = Calendar.getInstance(); return String.format(Locale.US, "%04d-%02d", c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1); }

    static int daysInMonth(int y, int m0) { Calendar c = Calendar.getInstance(); c.clear(); c.set(y, m0, 1); return c.getActualMaximum(Calendar.DAY_OF_MONTH); }

    /** days until the next given day of month (0 = today), or -1 */
    static int daysUntil(int day) {
        if (day <= 0) return -1;
        Calendar t = Calendar.getInstance(); t.set(Calendar.HOUR_OF_DAY, 0); t.set(Calendar.MINUTE, 0); t.set(Calendar.SECOND, 0); t.set(Calendar.MILLISECOND, 0);
        int y = t.get(Calendar.YEAR), m = t.get(Calendar.MONTH);
        Calendar d = (Calendar) t.clone(); d.set(Calendar.DAY_OF_MONTH, Math.min(day, daysInMonth(y, m)));
        if (d.before(t)) { d.add(Calendar.MONTH, 1); d.set(Calendar.DAY_OF_MONTH, Math.min(day, daysInMonth(d.get(Calendar.YEAR), d.get(Calendar.MONTH)))); }
        return Math.round((d.getTimeInMillis() - t.getTimeInMillis()) / 86400000f);
    }

    static String uid() { return Long.toString(System.currentTimeMillis(), 36) + Integer.toString(new Random().nextInt(1 << 24), 36); }

    /** the web version's sample data */
    static void demo() {
        cards.clear(); recs.clear();
        int k = 0;
        Card[] c = {
            Card.make(uid() + k++, "中國銀行", "財富管理", "4538", "debit", "red", 243054.86, "UnionPay"),
            Card.make(uid() + k++, "農業銀行", "鑽石卡", "7143", "debit", "green", 147112.03, "UnionPay"),
            Card.make(uid() + k++, "工商銀行", "理財金卡", "6730", "debit", "gold", 108734.98, "UnionPay"),
            Card.make(uid() + k++, "招商銀行", "私人銀行", "3342", "debit", "sun", 76754.10, "UnionPay"),
            Card.make(uid() + k++, "匯豐", "卓越理財", "2451", "debit", "silver", 102338.80, "VISA"),
            Card.make(uid() + k++, "招商銀行", "鑽石信用卡", "8821", "credit", "diamond", 12860.50, "UnionPay"),
            Card.make(uid() + k++, "廣發銀行", "白金信用卡", "5520", "credit", "black", 3268.00, "Mastercard"),
            Card.make(uid() + k++, "花旗", "百夫長黑金", "0091", "credit", "titan", 21500.00, "AMEX"),
            Card.make(uid() + k++, "支付寶", "餘額寶", "", "wallet", "sky", 18620.55, ""),
            Card.make(uid() + k++, "微信支付", "零錢", "", "wallet", "green", 2310.40, ""),
            Card.make(uid() + k++, "華泰證券", "股票", "", "invest", "red", 186500.00, ""),
        };
        c[3].note = "工資卡"; c[8].badge = "支"; c[9].badge = "微"; c[10].badge = "華泰";
        c[5].limit = 100000; c[5].bill = 5; c[5].due = 23;
        Calendar now = Calendar.getInstance(); int today = now.get(Calendar.DAY_OF_MONTH);
        Calendar in3 = Calendar.getInstance(); in3.add(Calendar.DAY_OF_MONTH, 3);
        Calendar in5 = Calendar.getInstance(); in5.add(Calendar.DAY_OF_MONTH, 5);
        c[6].limit = 50000; c[6].bill = in5.get(Calendar.DAY_OF_MONTH); c[6].due = in3.get(Calendar.DAY_OF_MONTH);
        c[7].limit = 200000; c[7].bill = 20; c[7].due = 8;
        cards.addAll(Arrays.asList(c));
        String ym = ymNow();
        Object[][] rs = {
            {"income", 16500, "工資", 3, 1, "十二月工資", -1}, {"expense", 36, "餐飲", 9, 30, "午餐", -1},
            {"expense", 12, "交通", 8, 18, "地鐵", -1}, {"expense", 128, "購物", 5, 16, "", -1},
            {"expense", 3200, "住房", 3, 5, "房租", -1}, {"expense", 268, "人情", 6, 10, "朋友生日", -1},
            {"transfer", 5000, "還款", 3, 8, "", 5},
        };
        long ts = System.currentTimeMillis(); int i = 0;
        for (Object[] r : rs) {
            try {
                JSONObject o = new JSONObject();
                int day = Math.max(1, Math.min((Integer) r[4], today));
                o.put("id", uid() + i); o.put("ts", ts + i); o.put("kind", r[0]); o.put("amt", ((Integer) r[1]).doubleValue()); o.put("cat", r[2]);
                o.put("card", c[(Integer) r[3]].id); o.put("date", ym + String.format(Locale.US, "-%02d", day)); o.put("note", r[5]);
                o.put("to", (Integer) r[6] >= 0 ? c[(Integer) r[6]].id : "");
                recs.add(new Rec(o)); i++;
            } catch (Exception ignored) { }
        }
    }
}
