package com.zlc.kabao.nat;

/** Bookkeeping categories with colours (same as the web version). */
final class Cats {
    static final String[] EXP = {"餐飲", "購物", "交通", "住房", "娛樂", "醫療", "人情", "旅行", "停車", "養車", "充電", "話費", "教育", "日用", "其他"};
    static final int[] EXPC = {0xFFD9822B, 0xFFC25A7A, 0xFF4F7DB0, 0xFF8B6BB8, 0xFF3F8F9E, 0xFFC2452D, 0xFFC98B2E, 0xFF3F8FB5, 0xFF6E7B8B, 0xFF6E7B8B, 0xFFB5952E, 0xFF4F8A72, 0xFF7A6BB8, 0xFF3F8F9E, 0xFF8A8A92};
    static final String[] INC = {"工資", "獎金", "理財", "退款", "紅包", "兼職", "其他"};
    static final int[] INCC = {0xFF4F8A72, 0xFFC98B2E, 0xFF4F8A72, 0xFF4F7DB0, 0xFFC2452D, 0xFF8B6BB8, 0xFF8A8A92};

    static int color(String kind, String cat) {
        if ("transfer".equals(kind)) return 0xFF6E6E73;
        String[] n = "income".equals(kind) ? INC : EXP; int[] c = "income".equals(kind) ? INCC : EXPC;
        for (int i = 0; i < n.length; i++) if (n[i].equals(cat)) return c[i];
        return 0xFF8A8A92;
    }
}
