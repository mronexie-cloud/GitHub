package com.zlc.kabao.nat;

/** Account kinds, colours and names, same as the web version. */
final class Kinds {
    static final String[] IDS = {"debit", "credit", "invest", "wallet", "crypto"};
    static final String[] NAMES = {"儲蓄卡", "信用卡", "理財投資", "電子錢包", "加密貨幣"};
    static final int[] COLORS_DARK = {0xFFFFFFFF, 0xFFFFD3CB, 0xFFB9E3FF, 0xFF78C2F2, 0xFF4FA3E6};   // white and light-blue tones; credit (debt) keeps a soft red
    static final int[] COLORS_LIGHT = {0xFF12305F, 0xFFB23A2C, 0xFF3E79B8, 0xFF7FB3E0, 0xFFB7D7F2};
    static int[] COLORS = COLORS_DARK;
    static int idx(String k) { for (int i = 0; i < IDS.length; i++) if (IDS[i].equals(k)) return i; return 0; }
    static String name(String k) { return NAMES[idx(k)]; }
    static int color(String k) { return COLORS[idx(k)]; }
    static void init(boolean dark) { COLORS = dark ? COLORS_DARK : COLORS_LIGHT; }
    static boolean asset(String k) { return !"credit".equals(k); }

    /** skin -> main colour, for small swatches */
    static int skinColor(String skin) {
        switch (skin == null ? "" : skin) {
            case "red": return 0xFFB30E28; case "gold": return 0xFFC99A3A; case "black": return 0xFF1C1C20; case "diamond": return 0xFF26262C;
            case "silver": return 0xFFD9DADF; case "pearl": return 0xFFF2EEE6; case "green": return 0xFF156E48; case "teal": return 0xFF128C8C;
            case "blue": return 0xFF1C47B3; case "navy": return 0xFF142944; case "purple": return 0xFF5C25B8; case "rose": return 0xFFC94483;
            case "orange": return 0xFFE06A28; case "sun": return 0xFFF8B825; case "sky": return 0xFF4C9BF0; case "titan": return 0xFF6C7078;
            case "ink": return 0xFF6B7280; case "night": return 0xFF2A2482; default: return 0xFF1C1C20;
        }
    }
    static boolean lightSkin(String skin) { return "silver".equals(skin) || "pearl".equals(skin); }
}
