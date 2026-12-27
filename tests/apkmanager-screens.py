"""Opens every screen of 去广告管家 on an emulator, taps through the main flows and saves pictures in shots/.
Used by .github/workflows/ui-misc.yml."""
import os, re, subprocess, time

APP = "com.zlc.apkmanager"
os.makedirs("shots", exist_ok=True)
log = open("shots/log.txt", "w")


def adb(*a):
    r = subprocess.run(["adb", *a], capture_output=True)
    return r.stdout


def note(*a):
    print(*a, flush=True)
    print(*a, file=log, flush=True)


def shot(name, wait=1.5):
    time.sleep(wait)
    open(f"shots/{name}.png", "wb").write(adb("exec-out", "screencap", "-p"))


def nodes():
    adb("shell", "uiautomator", "dump", "/sdcard/u.xml")
    x = adb("shell", "cat", "/sdcard/u.xml").decode("utf8", "replace")
    out = []
    for m in re.finditer(r"<node [^>]*>", x):
        g = lambda k: (re.search(k + r'="([^"]*)"', m[0]) or ["", ""])[1]
        b = list(map(int, re.findall(r"\d+", g("bounds"))))
        if len(b) == 4:
            out.append((g("text"), g("content-desc"), b))
    return out


def tap(text, exact=False):
    for _ in range(3):
        for t, d, b in nodes():
            if (text == t or text == d) if exact else (text in t or text in d):
                adb("shell", "input", "tap", str((b[0] + b[2]) // 2), str((b[1] + b[3]) // 2))
                note("tap", text, "ok")
                return True
        time.sleep(1)
    note("tap", text, "NOT FOUND")
    return False


def swipe(a, b):
    adb("shell", "input", "swipe", "540", str(a), "540", str(b), "400")


def back():
    adb("shell", "input", "keyevent", "KEYCODE_BACK")


def start():
    adb("shell", "am", "force-stop", APP)
    adb("shell", "am", "start", "-n", APP + "/.MainActivity")
    time.sleep(6)


note(adb("install", "-r", "apkmanager/build/outputs/apk/release/apkmanager-release.apk").decode())
adb("shell", "cmd", "uimode", "night", "no")
adb("logcat", "-c")
start()
tap("系统应用", False)
shot("01-home-system")
swipe(1900, 900); shot("02-home-scrolled")
tap("排序"); shot("03-sort")
tap("按大小"); shot("04-sorted")
tap("搜索应用名称或包名"); adb("shell", "input", "text", "settings"); shot("05-search")
back(); shot("06-search-results")
adb("shell", "input", "tap", "540", "560"); shot("07-detail", 3)
swipe(1900, 500); shot("08-detail-2")
swipe(1900, 300); swipe(1900, 300); shot("09-detail-3")
tap("展开全部"); swipe(1900, 600); shot("10-permissions")
start(); shot("00-home")
tap("com.zlc.apkmanager"); shot("11-detail-user", 3)
tap("导出"); shot("12-export", 0.4); shot("13-exported", 2)
back()
tap("去开启"); shot("14-adblock-off", 2)
swipe(1900, 700); shot("15-adblock-2")
swipe(1900, 500); swipe(1900, 500); swipe(1900, 500); tap("查看方法"); swipe(1900, 500); shot("16-adblock-3")
for _ in range(5): swipe(500, 2100)
tap("一键开启", True); shot("17-vpn-consent", 2)
(tap("OK", True) or tap("确定", True)); shot("18-adblock-on", 4)
back(); shot("19-home-on", 2)
adb("shell", "cmd", "uimode", "night", "yes"); time.sleep(3)
shot("20-dark-home", 2)
tap("管理"); shot("21-dark-adblock", 2)
swipe(1900, 700); shot("22-dark-adblock-2")
swipe(500, 2100); swipe(500, 2100)
tap("关闭去广告"); shot("23-adblock-turned-off", 4)
start(); tap("系统应用"); shot("24-dark-system")
adb("shell", "input", "tap", "540", "1300"); shot("25-dark-detail", 3)
swipe(1900, 700); shot("26-dark-detail-2")
# with the computer permission: writes the system's private DNS directly
adb("shell", "pm", "grant", APP, "android.permission.WRITE_SECURE_SETTINGS")
start(); tap("去开启"); tap("一键开启", True); shot("27-private-dns-on", 4)
note("private dns:", adb("shell", "settings", "get", "global", "private_dns_specifier").decode(), adb("shell", "settings", "get", "global", "private_dns_mode").decode())
tap("关闭去广告"); time.sleep(2)
note("after off:", adb("shell", "settings", "get", "global", "private_dns_mode").decode())
note(adb("logcat", "-d", "-s", "AndroidRuntime:E").decode("utf8", "replace")[-6000:])
