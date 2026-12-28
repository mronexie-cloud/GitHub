package com.zlc.kabao.nat;

import android.graphics.Bitmap;
import android.os.Handler;
import android.os.Looper;
import java.util.*;
import java.util.concurrent.*;

/** Card pictures are drawn off the main thread and kept, so screens never wait for them while moving. */
final class Faces {
    private static final Map<String, Bitmap> cache = new HashMap<>();
    private static final ExecutorService pool = Executors.newSingleThreadExecutor();
    private static final Handler main = new Handler(Looper.getMainLooper());
    interface Done { void got(Bitmap[] b); }
    static CardVault vault;

    /** the card's own photo (encrypted in the phone's secure storage), or null */
    static Bitmap photo(Card c) {
        if (!c.hasPhoto || vault == null) return null;
        try {
            String u = vault.get("photo:" + c.id); if (u == null || !u.contains(",")) return null;
            byte[] b = android.util.Base64.decode(u.substring(u.indexOf(',') + 1), android.util.Base64.DEFAULT);
            return android.graphics.BitmapFactory.decodeByteArray(b, 0, b.length);
        } catch (Throwable e) { return null; }
    }

    private static String key(Card c, int w, boolean sh) { return c.id + "|" + c.hasPhoto + "|" + c.skin + "|" + c.bank + "|" + c.prod + "|" + c.last4 + "|" + c.net + "|" + w + "|" + sh + "|" + Ui.dark; }

    static synchronized Bitmap peek(Card c, int w, boolean sh) { return cache.get(key(c, w, sh)); }

    /** pictures for these cards at this width; calls back on the main thread (at once if all are ready) */
    static void get(List<Card> cards, int w, boolean sh, Done done) {
        Bitmap[] out = new Bitmap[cards.size()]; boolean all = true;
        synchronized (Faces.class) { for (int i = 0; i < out.length; i++) { out[i] = cache.get(key(cards.get(i), w, sh)); if (out[i] == null) all = false; } }
        if (all) { done.got(out); return; }
        final List<Card> L = new ArrayList<>(cards);
        pool.execute(() -> {
            Bitmap[] r = new Bitmap[L.size()];
            for (int i = 0; i < r.length; i++) {
                String k = key(L.get(i), w, sh);
                Bitmap b; synchronized (Faces.class) { b = cache.get(k); }
                if (b == null) { b = CardFace.render(L.get(i), w, sh, photo(L.get(i))); b.prepareToDraw(); synchronized (Faces.class) { cache.put(k, b); } }
                r[i] = b;
            }
            main.post(() -> done.got(r));
        });
    }

    static synchronized void clear() { cache.clear(); }
}
