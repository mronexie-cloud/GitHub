"""Opens the translator APK on an emulator and saves pictures of its main screens (light and dark)."""
import os, re, subprocess, sys, time

apk, pkg, out = sys.argv[1:4]
os.makedirs(out, exist_ok=True)
ACT = f"{pkg}/com.gameocr.app.ui.MainActivity"
CHAT = pkg.endswith("fanyi")


def sh(cmd, timeout=120):
    try:
        return subprocess.run(["adb", "shell", cmd], capture_output=True, text=True, timeout=timeout).stdout
    except subprocess.TimeoutExpired:
        return ""


def shot(name):
    with open(f"{out}/{name}.png", "wb") as f:
        subprocess.run(["adb", "exec-out", "screencap", "-p"], stdout=f, timeout=60)
    print("shot", name, flush=True)


def dump():
    for _ in range(3):
        sh("uiautomator dump /sdcard/u.xml")
        xml = sh("cat /sdcard/u.xml")
        if "<node" in xml:
            return xml
        time.sleep(2)
    return ""


def tap(*texts, wait=3):
    xml = dump()
    for text in texts:
        for node in re.findall(r"<node[^>]*>", xml):
            if f'text="{text}' in node or f'content-desc="{text}' in node:
                x1, y1, x2, y2 = map(int, re.search(r'bounds="\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]"', node).groups())
                sh(f"input tap {(x1 + x2) // 2} {(y1 + y2) // 2}")
                time.sleep(wait)
                return True
    print("not found:", texts, flush=True)
    return False


def swipe(n=1):
    for _ in range(n):
        sh("input swipe 540 1700 540 700 400")
        time.sleep(1.5)


def route(name, wait=7):
    sh(f"am force-stop {pkg}")
    sh(f"am start -n {ACT}" + (f" --es com.gameocr.app.extra.START_ROUTE {name}" if name else ""))
    time.sleep(wait)


def prefs(name, values):
    body = "".join(f'<boolean name="{k}" value="{str(v).lower()}" />' for k, v in values.items())
    path = f"/data/data/{pkg}/shared_prefs"
    sh(f"mkdir -p {path}; echo '<?xml version=\"1.0\" encoding=\"utf-8\" standalone=\"yes\" ?><map>{body}</map>' > {path}/{name}.xml; "
       f"chown -R $(stat -c %u:%g /data/data/{pkg}) {path}; restorecon -R {path}")


subprocess.run(["adb", "root"]); time.sleep(5)
subprocess.run(["adb", "wait-for-device"])
sh("setprop persist.sys.locale zh-Hant-TW; stop; sleep 2; start")
time.sleep(20)
for _ in range(60):
    if sh("getprop sys.boot_completed").strip() == "1" and "package:" in sh("pm path android"):
        break
    time.sleep(3)
time.sleep(25)
print(subprocess.run(["adb", "install", "-r", "-g", apk], capture_output=True, text=True), flush=True)
sh("settings put global hidden_api_policy 1")
sh("logcat -c")

# first run
sh(f"am start -n {ACT}"); time.sleep(18)
tap("關閉應用程式", "等待", "Wait", wait=2)
for i in range(1, 6):
    shot(f"onboarding-{i}")
    swipe()
    if not tap("我已瞭解", "繼續", "保存並開始使用", wait=4):
        break
sh(f"am force-stop {pkg}")
sh(f"am start -n {ACT}"); time.sleep(6)
shot("home-first-setup")

prefs("onboarding", {"completed_v1": True, "capture_setup_pending_v1": False})
prefs("floating_menu_tour", {"completed_v1": True})
sh(f"appops set {pkg} SYSTEM_ALERT_WINDOW allow")
for mode in ("light", "dark"):
    s = "" if mode == "light" else "-dark"
    sh(f"cmd uimode night {'yes' if s else 'no'}"); time.sleep(3)
    route("Main")
    tap("不分享", wait=2)
    shot(f"home{s}")
    if tap("更多功能與設置"):
        shot(f"home-more{s}")
        swipe(); shot(f"home-more2{s}")
        swipe(2); shot(f"home-more3{s}")
    route("Settings"); shot(f"settings{s}")
    swipe(2); shot(f"settings2{s}")
    swipe(3); shot(f"settings3{s}")
    route("Glossary"); shot(f"glossary{s}")
    route("ModelManagement"); shot(f"models{s}")
    route("GalleryTasks"); shot(f"gallery{s}")
    route("DictionaryLibrary"); shot(f"dictionary{s}")
    route("Logs"); shot(f"logs{s}")
    route("LegalNotices"); shot(f"legal{s}")
    if CHAT:
        route("Main")
        if tap("打開", wait=8):
            shot(f"chat{s}")

# a dialog, a menu and the floating button
sh("cmd uimode night no"); time.sleep(2)
route("Main")
tap("不分享", wait=2)
tap("更多功能與設置")
swipe()
if tap("幫助"):
    shot("dialog"); sh("input keyevent 4")
route("Main")
tap("不分享", wait=2)
if tap("開始", wait=6):
    shot("start-1")
    tap("立即開始", "Start now", wait=8)
    shot("floating")
    sh("input keyevent 3"); time.sleep(3)
    shot("floating-home")
    win = sh("dumpsys window windows")
    for m in re.finditer(r"Window #\d+ Window\{[^}]*" + re.escape(pkg) + r"\}.*?(?=Window #|\Z)", win, re.S):
        f = re.search(r"(?i)frame=\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]", m[0])
        if f:
            x1, y1, x2, y2 = map(int, f.groups())
            print("window", x1, y1, x2, y2, flush=True)
            if 40 < x2 - x1 < 400 and 40 < y2 - y1 < 400:
                x, y = (x1 + x2) // 2, (y1 + y2) // 2
                sh(f"input tap {x} {y}"); time.sleep(2)
                sh(f"input swipe {x} {y} {x} {y} 900"); time.sleep(3)
                shot("floating-menu")
                break

log = sh("logcat -d")
with open(f"{out}/crash.txt", "w") as f:
    f.write("\n".join(l for l in log.splitlines() if re.search(r"FATAL EXCEPTION|AndroidRuntime|has died", l))[:20000])
print(open(f"{out}/crash.txt").read()[:3000])
