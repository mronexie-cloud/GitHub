"""CI only (never committed as a change to the apps): lets the emulator open native screens that normally need a login form."""
import re
def edit(f, fn):
    t = open(f, encoding='utf8').read(); n = fn(t); assert n != t, f; open(f, 'w', encoding='utf8').write(n)
W = 'wallet/src/main/'
edit(W + 'java/com/zlc/wallet/UnlockActivity.java', lambda t: re.sub(
    r'        if \(st == null \|\| vault == null\) \{\s*finish\(\);\s*return;\s*\}\n', '', t).replace(
    '        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);\n', ''))
open(W + 'java/com/zlc/wallet/PreviewActivity.java', 'w', encoding='utf8').write('''package com.zlc.wallet;
public class PreviewActivity extends android.app.Activity {
    protected void onCreate(android.os.Bundle b) {
        super.onCreate(b);
        android.widget.LinearLayout l = new android.widget.LinearLayout(this);
        l.setOrientation(1);
        l.setPadding(60, 400, 60, 0);
        l.addView(Fill.row(this, "账号卡包 · 主力邮箱", "me@gmail.com  ·  账号+密码").apply(this, l));
        l.addView(Fill.row(this, "账号卡包 · 输入密码锁后填充", "选择要填的账号").apply(this, l));
        setContentView(l);
    }
}
''')
edit(W + 'AndroidManifest.xml', lambda t: re.sub(r'(android:name="\.UnlockActivity".*?)android:exported="false"', r'\1android:exported="true"', t, flags=re.S)
     .replace('    </application>', '        <activity android:name=".PreviewActivity" android:exported="true" />\n    </application>'))
edit('downloader/src/main/AndroidManifest.xml', lambda t: re.sub(r'(android:name="\.(?:Login|Grab)Activity"\s*)android:exported="false"', r'\1android:exported="true"', t))
