package com.zlc.kabao.nat;

import org.json.JSONObject;

/** One bookkeeping record, same JSON shape as the web version. */
final class Rec {
    final JSONObject raw;
    String id, kind, cat, card, to, date, note;
    double amt;
    long ts;

    Rec(JSONObject o) {
        raw = o;
        id = o.optString("id"); kind = o.optString("kind", "expense"); cat = o.optString("cat"); card = o.optString("card");
        to = o.optString("to"); date = o.optString("date"); note = o.optString("note");
        amt = o.optDouble("amt", 0); if (Double.isNaN(amt)) amt = 0; ts = o.optLong("ts", 0);
    }

    JSONObject toJson() {
        try {
            raw.put("id", id); raw.put("kind", kind); raw.put("cat", cat); raw.put("card", card); raw.put("date", date);
            raw.put("note", note); raw.put("amt", amt); raw.put("ts", ts);
            if (to != null && !to.isEmpty()) raw.put("to", to); else raw.remove("to");
        } catch (Exception ignored) { }
        return raw;
    }
}
