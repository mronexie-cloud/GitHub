package com.zlc.kabao.nat;

import java.util.ArrayList;
import java.util.List;

/** One card or account. Same fields as the web version's card object. */
final class Card {
    final String bank, prod, last4, kind, skin, net;
    final double bal;

    Card(String bank, String prod, String last4, String kind, String skin, double bal, String net) {
        this.bank = bank; this.prod = prod; this.last4 = last4; this.kind = kind; this.skin = skin; this.bal = bal; this.net = net;
    }

    String kindName() {
        switch (kind) {
            case "debit": return "儲蓄卡";
            case "credit": return "信用卡";
            case "wallet": return "電子錢包";
            case "invest": return "理財投資";
            case "crypto": return "加密貨幣";
            default: return "賬戶";
        }
    }

    String title() { return prod == null || prod.isEmpty() ? bank : bank + " · " + prod; }

    String money() {
        double v = "credit".equals(kind) ? -bal : bal;
        return (v < 0 ? "-¥" : "¥") + String.format(java.util.Locale.US, "%,.2f", Math.abs(v));
    }

    /** Sample data for the test build only (the same sample cards the web version's demo uses). */
    static List<Card> demo() {
        List<Card> l = new ArrayList<>();
        l.add(new Card("中國銀行", "財富管理", "4538", "debit", "red", 243054.86, "UnionPay"));
        l.add(new Card("農業銀行", "鑽石卡", "7143", "debit", "green", 147112.03, "UnionPay"));
        l.add(new Card("工商銀行", "理財金卡", "6730", "debit", "gold", 108734.98, "UnionPay"));
        l.add(new Card("招商銀行", "私人銀行", "3342", "debit", "sun", 76754.10, "UnionPay"));
        l.add(new Card("匯豐", "卓越理財", "2451", "debit", "silver", 102338.80, "VISA"));
        l.add(new Card("招商銀行", "鑽石信用卡", "8821", "credit", "diamond", 12860.50, "UnionPay"));
        l.add(new Card("廣發銀行", "白金信用卡", "5520", "credit", "black", 3268.00, "Mastercard"));
        l.add(new Card("花旗", "百夫長黑金", "0091", "credit", "titan", 21500.00, "AMEX"));
        l.add(new Card("支付寶", "餘額寶", "", "wallet", "sky", 18620.55, ""));
        l.add(new Card("微信支付", "零錢", "", "wallet", "green", 2310.40, ""));
        l.add(new Card("華泰證券", "股票", "", "invest", "red", 186500.00, ""));
        return l;
    }
}
