"""Emulator check of 全能翻譯's screen translation.

usage: fanyi-screen.py <first.apk> <old.apk> <new.apk> <old x86_64.apk> <new x86_64.apk> <pages.apk> <out dir>
Installs the published version, updates to 1.1.0 and to the new build: the chosen languages must
survive. The emulator cannot run the arm64 text recognizers, so reading is checked with x86_64 builds
of the same code: an English, Japanese and Korean page with the old and the new version (they must read
the same), then Burmese pages with the new one.
"""
import os, re, subprocess, sys, time, traceback
import xml.etree.ElementTree as ET

first, old, new, old_native, native, viewer, out = (["" ] * 5 + sys.argv[1:])[-7:]
os.makedirs(out, exist_ok=True)
MODES_ONLY = os.environ.get("MODES_ONLY") == "1"  # just picked area, automatic mode and automatic source
PKG = os.environ.get("PKG", "com.zlc.fanyi")
ACT = f"{PKG}/com.gameocr.app.ui.MainActivity"
W, H = 1264, 2780  # the user's phone
report = open(f"{out}/report.txt", "w", encoding="utf-8")


def say(*parts):
    text = " ".join(str(p) for p in parts)
    print(text, flush=True)
    report.write(text + "\n")
    report.flush()


def sh(cmd, timeout=120):
    try:
        return subprocess.run(["adb", "shell", cmd], capture_output=True, text=True, errors="replace", timeout=timeout).stdout
    except subprocess.TimeoutExpired:
        return ""


def shot(name):
    with open(f"{out}/{name}.png", "wb") as f:
        subprocess.run(["adb", "exec-out", "screencap", "-p"], stdout=f, timeout=60)


def dump():
    for _ in range(4):
        sh("rm -f /sdcard/u.xml; uiautomator dump /sdcard/u.xml")
        xml = sh("cat /sdcard/u.xml")
        if "<node" in xml:
            return xml
        time.sleep(2)
    return ""


def nodes(xml):
    try:
        root = ET.fromstring(xml[xml.index("<?xml"):] if "<?xml" in xml else xml)
    except (ET.ParseError, ValueError) as e:
        say("unreadable screen dump:", e)
        return
    for node in root.iter("node"):
        box = re.match(r"\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]", node.get("bounds", ""))
        if box:
            yield node.get("text", ""), node.get("content-desc", ""), tuple(map(int, box.groups()))


def tap(*texts, wait=3, scroll=0):
    for attempt in range(scroll + 1):
        found = list(nodes(dump()))
        for wanted in texts:
            for text, desc, (x1, y1, x2, y2) in found:
                if text == wanted or desc == wanted:
                    sh(f"input tap {(x1 + x2) // 2} {(y1 + y2) // 2}")
                    time.sleep(wait)
                    return True
        if attempt < scroll:
            xs = [b for t, _, b in found if t]
            x = xs[0][0] + 60 if xs else W // 2
            sh(f"input swipe {x} 1500 {x} 900 400")
            time.sleep(1.5)
    say("not found:", texts, "on screen:", [t for t, _, _ in found if t][:30])
    return False


def app(route="Main", fresh=False, wait=5):
    if fresh:
        sh(f"am force-stop {PKG}")
    # clear top: otherwise Android only brings the open screen forward and drops the route
    sh(f"am start -f 0x14000000 -n {ACT} --es com.gameocr.app.extra.START_ROUTE {route}")
    time.sleep(wait)


def prefs(name, values):
    body = "".join(f'<boolean name="{k}" value="{str(v).lower()}" />' for k, v in values.items())
    path = f"/data/data/{PKG}/shared_prefs"
    sh(f"mkdir -p {path}; echo '<?xml version=\"1.0\" encoding=\"utf-8\" standalone=\"yes\" ?><map>{body}</map>' > {path}/{name}.xml; "
       f"chown -R $(stat -c %u:%g /data/data/{PKG}) {path}; restorecon -R {path}")


def start():
    app("Main", wait=6)
    tap_if("不分享")
    if not tap("開始", wait=5):
        shot("start-failed")
    tap_if("立即開始", "Start now", wait=7)


def tap_if(*texts, wait=2):
    found = list(nodes(dump()))
    if any(text in texts for text, _, _ in found):
        return tap(*texts, wait=wait)
    return False


def windows():
    found = []
    win = sh("dumpsys window windows")
    for m in re.finditer(r"Window #\d+ Window\{[^}]*" + re.escape(PKG) + r"\}.*?(?=Window #|\Z)", win, re.S):
        f = re.search(r"(?i)\bm?frame=\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]", m[0])
        if f:
            found.append(tuple(map(int, f.groups())))
    return found


def ball():
    for x1, y1, x2, y2 in windows():
        if 40 < x2 - x1 < 420 and 40 < y2 - y1 < 420:
            return max(20, (x1 + x2) // 2), (y1 + y2) // 2
    return None


def page(name, extra=""):
    sh(f"am start -n com.zlc.pages/.PageActivity --es page {name} {extra}")
    time.sleep(5)


def main():
    app("Main", wait=4)
    tap_if("不分享")


def engine(wanted):
    """大模型 or 在線免費 (Google); most pages use the second one to spare the shared model allowance."""
    main()
    line = next((t for t, _, _ in nodes(dump()) if t.startswith("翻譯：")), "")
    if line != f"翻譯：{wanted}":
        say("engine", line, "->", wanted, tap(line) and tap(wanted))


def log_page(kind="OCR"):
    app("Logs", wait=4)
    for t, _, (x1, y1, x2, y2) in nodes(dump()):
        if t.startswith(kind):  # the filter chips on top
            sh(f"input tap {(x1 + x2) // 2} {(y1 + y2) // 2}")
            time.sleep(2)
            break
    return [t for t, _, _ in nodes(dump()) if t]


def translate(name, tag, wait=45):
    try:
        return translate_page(name, tag, wait)
    except Exception:
        say(tag, "FAILED", traceback.format_exc())
        return []


def covered():
    """Whether a translation is lying over the screen."""
    return any(x2 - x1 > W * 0.6 and y2 - y1 > H * 0.5 for x1, y1, x2, y2 in windows())


def close_translation():
    for x, y in ((W - 8, H // 2), (W // 2, H - 40), (W // 2, 20)):  # empty spots of the test pages
        if not covered():
            return
        sh(f"input tap {x} {y}")
        time.sleep(1.5)
    if covered():
        say("translation still open", windows())


def translate_page(name, tag, wait):
    page(name)
    spot = ball()
    if not spot:
        say(tag, "NO FLOATING BALL", windows())
        shot(f"{tag}-no-ball")
        return []
    started = time.time()
    sh(f"input tap {spot[0]} {spot[1]}")
    while time.time() - started < wait and not covered():
        time.sleep(1)
    say(f"== {tag}: translation shown after {time.time() - started:.0f} s" if covered() else f"== {tag}: NO TRANSLATION")
    time.sleep(9)
    shot(tag)
    for t, _, _ in nodes(dump()):
        if t:
            say("  screen:", t.replace("\n", " / "))
    close_translation()
    texts = log_page()
    say("  log times", [t for t in texts if re.fullmatch(r"[\d.]+ ?m?s", t)][:12])
    for t in texts:
        if len(t) > 12:
            say("  log:", t.replace("\n", " / ")[:1800])
    return [t for t in texts if t.startswith("識別到")]


def source(wanted):
    """Picks the on-screen language in the home card, whatever is chosen now."""
    close_translation()
    main()
    found = [(t, box) for t, _, box in nodes(dump()) if t]
    names = [t for t, _ in found]
    if "螢幕翻譯" not in names:
        say("no home card:", names[:20])
        return False
    current, (x1, y1, x2, y2) = found[names.index("螢幕翻譯") + 1]
    if current != wanted:
        sh(f"input tap {(x1 + x2) // 2} {(y1 + y2) // 2}")
        time.sleep(2)
        if wanted == "緬甸語":
            shot("language-list")
        tap(wanted, scroll=3)
        found = [t for t, _, _ in nodes(dump()) if t]
        chosen = found[found.index("螢幕翻譯") + 1] if "螢幕翻譯" in found else "?"
        say("source", current, "->", wanted, chosen == wanted)
        return chosen == wanted
    return True


def install(apk):
    r = subprocess.run(["adb", "install", "-r", "-g", apk], capture_output=True, text=True)
    say("install", apk, r.stdout.strip(), r.stderr.strip())
    say(re.findall(r"version(?:Code|Name)=\S+", sh(f"dumpsys package {PKG}")))


subprocess.run(["adb", "root"]); time.sleep(5)
subprocess.run(["adb", "wait-for-device"])
sh("setprop persist.sys.locale zh-Hant-TW; stop; sleep 2; start")
time.sleep(20)
for _ in range(60):
    if sh("getprop sys.boot_completed").strip() == "1" and "package:" in sh("pm path android"):
        break
    time.sleep(3)
time.sleep(25)
sh(f"wm size {W}x{H}; wm density 480"); time.sleep(8)
size = re.findall(r"(\d+)x(\d+)", sh("wm size"))[-1]
W, H = int(size[0]), int(size[1])
say("screen", W, H)
sh("settings put system screen_off_timeout 1800000; settings put secure immersive_mode_confirmations confirmed; settings put global hidden_api_policy 1; svc power stayon true")
subprocess.run(["adb", "install", "-r", viewer])
subprocess.run(["adb", "logcat", "-G", "16M"])

results = {}


def others(tag):
    for name, lang in (("en", "英語"), ("ja", "日語"), ("ko", "韓語")):
        if source(lang):
            results[f"{tag}-{name}"] = translate(f"{name}.html", f"{tag}-{name}")


def fresh_start(apk):
    install(apk)
    sh(f"am start -n {ACT}"); time.sleep(12)
    sh(f"am force-stop {PKG}")
    prefs("onboarding", {"completed_v1": True, "capture_setup_pending_v1": False})
    prefs("floating_menu_tour", {"completed_v1": True})
    sh(f"appops set {PKG} SYSTEM_ALERT_WINDOW allow; appops set {PKG} PROJECT_MEDIA allow")
    app(fresh=True, wait=10)
    tap_if("不分享")


def versions_and_pages():
    # the published version first
    fresh_start(first)
    source("英語")
    for apk in (old, new):
        install(apk)
        app(fresh=True, wait=12)
        tap_if("不分享")
        shot("home-" + ("1.1.0" if apk == old else "1.2.0"))
        say("home after update:", [t for t, _, _ in nodes(dump()) if t][:20])
    # reading: x86_64 builds, from a fresh install of the old version
    sh(f"am force-stop {PKG}")
    subprocess.run(["adb", "uninstall", PKG])
    fresh_start(old_native)
    source("英語")
    start()
    engine("在線免費")
    others("old")

    install(native)
    app(fresh=True, wait=12)
    tap_if("不分享")
    start()
    others("new")
    for lang in ("en", "ja", "ko"):
        a, b = (next((t for t in results.get(f"{v}-{lang}", []) if t.startswith("識別到")), None) for v in ("old", "new"))
        say(f"SAME-READING {lang}:", a is not None and a == b)
        if a != b:
            say("   old", a)
            say("   new", b)

    # Burmese
    source("緬甸語")
    shot("burmese-chosen")
    for name in ("my.html", "wa_light.png", "ms_dark.png", "wx_mixed.png", "news_dark.png", "small_padauk.png"):
        translate(name, "burmese-" + name.split(".")[0], wait=90)

    # the large model, the app's default
    engine("大模型")
    translate("my.html", "burmese-llm", wait=60)
    say("translation log", [t[:500] for t in log_page("翻譯") if len(t) > 6][:14])
    say("error log", [t[:500] for t in log_page("錯誤") if len(t) > 6][:6])
    engine("在線免費")


def mode(wanted):
    main()
    current = next((t for t, _, _ in nodes(dump()) if t in ("全屏翻譯", "局部翻譯", "自動翻譯", "即時翻譯")), "?")
    if current != wanted:
        say("mode", current, "->", wanted, tap(current) and tap(wanted))


def picked_area(tag):
    mode("局部翻譯")
    page("my.html")
    spot = ball()
    if not spot:
        return say(tag, "NO FLOATING BALL")
    sh(f"input tap {spot[0]} {spot[1]}"); time.sleep(3)
    sh(f"input swipe {W // 20} {H * 15 // 100} {W * 95 // 100} {H * 50 // 100} 900"); time.sleep(2)
    # this window reports no button positions, so press where the picture shows 翻譯
    sh(f"input tap {W * 823 // 1000} {H * 930 // 1000}"); time.sleep(12)
    shot(tag)
    say(tag, [t for t, _, _ in nodes(dump()) if t])
    close_translation()


def automatic(name, tag):
    """The mode that translates by itself once the page stands still.

    It needs new frames to see that nothing moves. On a phone the turning ring on the ball makes them,
    so animations, off in this emulator by default, are switched on here.
    """
    sh("for s in window_animation transition_animation animator_duration; do settings put global ${s}_scale 1; done")
    mode("自動翻譯")
    # With hidden bars the emulator brings them back as soon as the translation shows, and the app
    # rightly takes that for a new page.
    page(name, "--es bars yes")
    spot = ball()
    if not spot:
        return say(tag, "NO FLOATING BALL")
    sh(f"input tap {spot[0]} {spot[1]}")
    started = time.time()
    while time.time() - started < 40 and not covered():
        time.sleep(1)
    say(f"== {tag}:", f"translation shown after {time.time() - started:.0f} s" if covered() else "NO TRANSLATION", windows())
    time.sleep(1)
    shot(f"{tag}-first")
    time.sleep(5)
    shot(tag)
    say(tag, [t for t, _, _ in nodes(dump()) if t])
    spot = ball() or spot
    sh(f"input tap {spot[0]} {spot[1]}"); time.sleep(3)  # stop
    close_translation()
    say(tag, "log", [t[:400] for t in log_page() if len(t) > 12][:3])


if os.environ.get("ONE_APK"):  # a debug build: its log says what every step did
    fresh_start(os.environ["ONE_APK"])
    start()
    engine("在線免費")
    source("英語")
    automatic("en.html", "automatic-en")
    source("緬甸語")
    automatic("my.html", "automatic-my")
    picked_area("area-my")
elif MODES_ONLY:
    # A fresh start before every one: a tap on the ball while a translation shows does not stop this mode.
    for apk, language, name, tag in (
        (native, "緬甸語", "my.html", "new-automatic-my"),
        (native, "英語", "en.html", "new-automatic-en"),
    ):
        subprocess.run(["adb", "uninstall", PKG])
        fresh_start(apk)
        start()
        engine("在線免費")
        source(language)
        if language == "緬甸語":
            for one in ("my.html", "wa_light.png", "wx_mixed.png"):
                translate(one, f"burmese-{one.split('.')[0]}")
        automatic(name, tag)
else:
    versions_and_pages()
    source("緬甸語")
    for name in ("app_chinese_1.png", "app_chinese_2.png"):  # nothing here is Burmese, nothing may be covered
        translate(name, f"no-burmese-{name[:-4]}")
    picked_area("area-my")
    automatic("my.html", "automatic-my")

log = sh("logcat -d", timeout=200)
crash = [l for l in log.splitlines() if re.search(r"FATAL EXCEPTION|F DEBUG|ANR in|has died|E AndroidRuntime|UnsatisfiedLink", l)]
with open(f"{out}/crash.txt", "w") as f:
    f.write("\n".join(crash)[:60000])
with open(f"{out}/logcat.txt", "w") as f:
    f.write("\n".join(l for l in log.splitlines() if PKG in l or "VerticalDiag" in l or "OcrMerge" in l or "MyanmarOCR" in l or "gameocr" in l.lower() or "tess" in l.lower() or "onnx" in l.lower())[-400000:])
say("crash lines", len(crash), crash[:20])
