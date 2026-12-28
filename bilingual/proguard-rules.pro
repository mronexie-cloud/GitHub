# 网页里的翻译脚本通过 BT 对象调用这些方法，混淆时必须保留
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
-keepattributes JavascriptInterface
