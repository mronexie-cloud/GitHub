package com.zlc.kabao.nat;

import org.json.JSONObject;
import java.util.Locale;

/**
 * One card or account, in the same JSON shape the web version stores (key "kabao.v1"), so data moves over
 * unchanged. Fields this version doesn't know are kept in raw and written back as they were.
 */
final class Card {
    final JSONObject raw;
    String id, bank, prod, last4, kind, skin, net, note, badge;
    double bal, limit;
    int bill, due;
    boolean hasPhoto;

    Card(JSONObject o) {
        raw = o;
        id = o.optString("id"); bank = o.optString("bank"); prod = o.optString("prod"); last4 = o.optString("last4");
        kind = o.optString("kind", "debit"); skin = o.optString("skin", "black"); net = o.optString("net"); note = o.optString("note");
        badge = o.optString("badge");
        bal = o.optDouble("bal", 0); if (Double.isNaN(bal)) bal = 0;
        limit = o.optDouble("limit", 0); if (Double.isNaN(limit)) limit = 0;
        bill = o.optInt("bill", 0); due = o.optInt("due", 0);
        hasPhoto = o.optBoolean("hasPhoto", false);
    }

    JSONObject toJson() {
        try {
            raw.put("id", id); raw.put("bank", bank); raw.put("prod", prod); raw.put("last4", last4); raw.put("kind", kind);
            raw.put("skin", skin); raw.put("net", net); raw.put("note", note); raw.put("bal", bal); raw.put("limit", limit);
            raw.put("bill", bill); raw.put("due", due); raw.put("hasPhoto", hasPhoto);
            if (badge != null && !badge.isEmpty()) raw.put("badge", badge);
        } catch (Exception ignored) { }
        return raw;
    }

    static Card make(String id, String bank, String prod, String last4, String kind, String skin, double bal, String net) {
        try {
            JSONObject o = new JSONObject();
            o.put("id", id); o.put("ts", System.currentTimeMillis()); o.put("bank", bank); o.put("prod", prod); o.put("last4", last4);
            o.put("kind", kind); o.put("skin", skin); o.put("bal", bal); o.put("limit", 0); o.put("bill", 0); o.put("due", 0); o.put("net", net); o.put("note", "");
            return new Card(o);
        } catch (Exception e) { throw new RuntimeException(e); }
    }

    boolean isCard() { return "debit".equals(kind) || "credit".equals(kind); }
    boolean isAsset() { return !"credit".equals(kind); }

    String kindName() { return Kinds.name(kind); }

    String title() { return prod == null || prod.isEmpty() ? bank : bank + " · " + prod; }

    /** balance as shown: credit card debt is negative */
    double shown() { return "credit".equals(kind) ? -bal : bal; }

    String money() { return Store.money(shown()); }

    String badgeText() {
        if (badge != null && !badge.isEmpty()) return badge;
        String n = bank == null ? "" : bank.trim();
        if (n.isEmpty()) return "";
        if (n.charAt(0) < 128) { String a = n.replaceAll("[^A-Za-z0-9+]", ""); return a.substring(0, Math.min(4, a.length())); }
        return n.substring(0, Math.min(2, n.length()));
    }

    static String fmt(double v) { return String.format(Locale.US, "%,.2f", v); }
}
