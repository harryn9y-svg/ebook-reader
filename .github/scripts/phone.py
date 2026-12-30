"""Touches the emulator and looks at its screen, for the checks beside this file."""
import re, subprocess, sys, time, xml.etree.ElementTree as ET

PKG = "com.harryn9y.ebookreader"
out = sys.argv[1]
report = []
failed = []

def adb(*a, binary=False, check=False):
    r = subprocess.run(["adb", *a], capture_output=True, timeout=120, check=check)
    return r.stdout if binary else r.stdout.decode("utf-8", "replace")

W, H = map(int, re.findall(r"(\d+)x(\d+)", adb("shell", "wm", "size"))[-1])

def nodes(windows=False):
    for _ in range(5):
        # While something on screen keeps moving nothing is written, and an old picture would mislead.
        adb("shell", "rm", "-f", "/sdcard/ui.xml")
        adb("shell", "uiautomator", "dump", *(["--windows"] if windows else []), "/sdcard/ui.xml")
        try:
            return list(ET.fromstring(adb("exec-out", "cat", "/sdcard/ui.xml")).iter("node"))
        except ET.ParseError:
            time.sleep(1)
    return []

def look(text, exact=False, windows=False):
    """The first thing on screen that shows or is described as this text."""
    for n in nodes(windows):
        for shown in (n.get("text", ""), n.get("content-desc", "")):
            if shown == text or (not exact and text in shown):
                x1, y1, x2, y2 = map(int, re.findall(r"\d+", n.get("bounds")))
                return (x1 + x2) // 2, (y1 + y2) // 2, shown
    return None

def find(text, wait=90, sheet=False, **kw):
    end = time.time() + wait
    while time.time() < end:
        found = look(text, **kw)
        if found:
            return found
        # The emulator's own system is slow at times and covers the app with this question.
        stuck = look("isn't responding") and look("Wait", exact=True)
        if stuck:
            adb("shell", "input", "tap", str(stuck[0]), str(stuck[1]))
        if sheet:  # further down in the settings
            adb("shell", "input", "swipe", str(W // 3), str(H * 85 // 100), str(W // 3), str(H * 68 // 100), "300")
        time.sleep(1)
    shot(f"loi-{len(failed)}")
    log("Đang hiện: " + " | ".join(filter(None, (n.get("text") or n.get("content-desc") for n in nodes()))))
    log("\n".join([l for l in adb("logcat", "-d", "*:W").splitlines() if any(w in l for w in (PKG, "AndroidRuntime", "TextReader", "ComponentDiscovery", "mlkit")) and "FrameTracker" not in l][-15:]))
    sys.exit(f"Không thấy chữ '{text}' trên màn hình")

def tap(text, **kw):
    x, y, _ = find(text, **kw)
    adb("shell", "input", "tap", str(x), str(y))

def undo(*expected):
    """Taps Hoàn tác. It is there for five seconds only, so everything is found in one look at the screen."""
    end = time.time() + 15
    while time.time() < end:
        seen = [(n.get("text") or n.get("content-desc", ""), n) for n in nodes()]
        button = next((n for text, n in seen if text == "Hoàn tác"), None)
        if button is not None:
            x1, y1, x2, y2 = map(int, re.findall(r"\d+", button.get("bounds")))
            adb("shell", "input", "tap", str((x1 + x2) // 2), str((y1 + y2) // 2))
            missing = [e for e in expected if not any(e in text for text, _ in seen)]
            if missing:
                sys.exit(f"Có nút Hoàn tác nhưng không thấy {missing}")
            return
    shot(f"loi-{len(failed)}")
    sys.exit(f"Không kịp thấy nút Hoàn tác khi chờ {expected}")

def back():
    adb("shell", "input", "keyevent", "BACK")
    time.sleep(2)

def expect_app():
    """A tap outside the app would hide where it was lost."""
    front = re.search(r"mCurrentFocus=.*", adb("shell", "dumpsys", "window"))
    if front and PKG not in front[0] and "Window{" in front[0] and "Popup" not in front[0]:
        sys.exit(f"App không còn ở trên màn hình: {front[0]}")

def menu(entry):
    """Goes somewhere from home or the library, by the menu at the right."""
    if look("Truyen mau CBR") and not look("Mở menu"):  # inside a collection, which has no menu
        back()
    tap("Mở menu", wait=20)
    time.sleep(1)
    tap(entry, exact=True, wait=10)
    time.sleep(1)

def show_bars():
    expect_app()
    if not look("Cài đặt", exact=True):
        adb("shell", "input", "tap", str(W // 2), str(H // 2))
        time.sleep(1)

def settings():
    show_bars()
    tap("Cài đặt", exact=True)
    time.sleep(1)

def choose_number(name, now, new):
    """Opens the list of a setting, which must start at the number in use, and picks another."""
    tap(name, exact=True, sheet=True)
    time.sleep(1)
    x, y, _ = find(now, exact=True, wait=5)
    for _ in range(15):
        there = look(new, exact=True)
        if there:
            adb("shell", "input", "tap", str(there[0]), str(there[1]))
            time.sleep(1)
            find(new, exact=True, wait=5)
            return
        adb("shell", "input", "swipe", str(x), str(y), str(x), str(y - H // 12), "400")
        time.sleep(1)
    shot(f"loi-{len(failed)}")
    sys.exit(f"Danh sách '{name}' không có {new}")

def pass_intro():
    """A book of text introduces itself when it is opened for the first time. Waits until the book is open."""
    end = time.time() + 60
    while time.time() < end:
        start = look("Bắt đầu đọc", exact=True)
        if start:
            shot("gioi-thieu")
            adb("shell", "input", "tap", str(start[0]), str(start[1]))
            return time.sleep(2)
        if not look("Mở menu"):  # the library is gone
            if not look("Bắt đầu đọc", exact=True):
                return
        time.sleep(1)

def open_book(title):
    comic = title.startswith(("Truyen", "Manga"))
    menu("Truyện tranh" if comic else "Sách chữ")
    if comic and not look(title) and look("Bo truyen"):  # the collection made by try_app.py
        tap("Bo truyen")
    for up in (True, True, True, False, False, False):
        found = look(title)
        if found:
            adb("shell", "input", "tap", str(found[0]), str(found[1]))
            if not comic:
                return None if "PDF" in title else pass_intro()
            time.sleep(4)
            again = look(title)
            if again and not look(" / "):
                shot("chua-mo-" + title)
                log(f"Bấm lần đầu chưa mở {title}, bấm lại ở {again[:2]}, lần đầu ở {found[:2]}")
                adb("shell", "input", "tap", str(again[0]), str(again[1]))
            return
        swipe(up, 400)
        time.sleep(1)
    tap(title, wait=5)
    if not comic and "PDF" not in title:
        pass_intro()

def page_now():
    show_bars()
    return re.search(r"\d+ / \d+", find(" / ", wait=15)[2])[0]

def choose_page(what, percent=False):
    show_bars()
    tap("Đi tới trang")
    time.sleep(2)
    if percent:
        tap("%", exact=True)
    field = next(n for n in nodes() if n.get("class") == "android.widget.EditText")
    x1, y1, x2, y2 = map(int, re.findall(r"\d+", field.get("bounds")))
    adb("shell", "input", "tap", str(x1 + 20), str((y1 + y2) // 2))
    adb("shell", "input", "keyevent", "KEYCODE_MOVE_END")
    adb("shell", "input", "keyevent", *["DEL"] * 6)
    adb("shell", "input", "text", str(what))
    time.sleep(1)
    adb("shell", "input", "keyevent", "ENTER")
    time.sleep(2)
    shot(f"xem-truoc-{what}")

def leaf_through():
    """Tapping a small picture chooses that page, scrolling them only looks; cancelling returns."""
    start = page_now()
    show_bars()
    tap("Đi tới trang")
    time.sleep(2)
    chosen = lambda: next(n.get("text") for n in nodes() if n.get("class") == "android.widget.EditText")
    before = chosen()
    # The page being read is described in other words.
    other = next(n for n in nodes() if re.fullmatch(r"Trang \d+", n.get("content-desc", "")))
    page = other.get("content-desc").split()[1]
    x1, y1, x2, y2 = map(int, re.findall(r"\d+", other.get("bounds")))
    adb("shell", "input", "tap", str((x1 + x2) // 2), str((y1 + y2) // 2))
    time.sleep(2)
    after = chosen()
    shot("chon-anh-nho")
    adb("shell", "input", "swipe", str(W // 2), str(H * 9 // 10), str(W // 2), str(H * 6 // 10), "300")
    time.sleep(2)
    scrolled = chosen()
    shot("luot-anh-nho")
    tap("Hủy")
    time.sleep(2)
    if (after, scrolled) != (page, page):
        sys.exit(f"Chạm ảnh trang {page} lại chọn {after}, lướt lưới xong thành {scrolled}")
    if page_now() != start:
        sys.exit(f"Hủy sau khi chọn không về {start}")
    log(f"Lưới ảnh nhỏ: từ {before} chạm chọn {after}, lướt không đổi, hủy thì về {start}")

def go_to(what, expect, percent=False):
    """Cancelling and going back must both return to the page being read."""
    start = page_now()
    log(f"Đang ở {start}")
    if not percent and re.search(r"(\d+) / ", start)[1] == str(what):  # there would be nothing to go back from
        sys.exit(f"Phép thử cần trang khác {what}")
    choose_page(what, percent)
    tap("Hủy")
    time.sleep(2)
    if page_now() != start:
        sys.exit(f"Hủy xem trước không về {start}")
    choose_page(what, percent)
    tap("Đi tới", exact=True)
    time.sleep(2)
    shot(f"di-toi-{what}")
    there = page_now()
    if expect not in there:
        sys.exit(f"Đi tới {what} lại hiện {there}")
    tap("Về trang")
    time.sleep(2)
    if page_now() != start:
        sys.exit(f"Nút quay lại không về {start}")
    choose_page(what, percent)
    tap("Đi tới", exact=True)
    time.sleep(2)
    log(f"Từ {start} đi tới {what}{'%' if percent else ''}: hiện {there}; hủy và quay lại đúng chỗ")

def voices():
    """What the speech engine of the check was given so far."""
    return [l.split("FakeVoices: ")[1] for l in adb("logcat", "-d", "-s", "FakeVoices:I").splitlines() if "FakeVoices: " in l]

def working():
    """Sentences that were really spoken: the first voice of the check stays silent, as some on real phones do."""
    return sum(l.startswith("vi-b-tot") for l in voices())

def translate_word(y):
    """Long presses a word around this height, a little lower when there is none, and picks Dịch."""
    for at in (y, y + 4, y - 4, y + 8):
        adb("shell", "input", "swipe", *[str(W * 2 // 5), str(H * at // 100)] * 2, "1000")
        time.sleep(2)
        if look("Dịch", exact=True, windows=True):
            break
    shot(f"8b-chon-chu-{y}")
    tap("Dịch", exact=True, windows=True, wait=15)

def shot(name):
    open(f"{out}/{name}.png", "wb").write(adb("exec-out", "screencap", "-p", binary=True))

def log(s):
    print(s, flush=True)
    report.append(s)

def save_report(name):
    open(f"{out}/{name}.txt", "w").write("\n".join(report))

def memory(label):
    total = 0
    for line in adb("shell", "ps", "-A", "-o", "PID,NAME").splitlines():
        pid, _, name = line.strip().partition(" ")
        if name.strip().startswith(PKG) or "sandboxed_process" in name:
            m = re.search(r"TOTAL(?: PSS)?:\s+(\d+)", adb("shell", "dumpsys", "meminfo", pid))
            if m:
                total += int(m[1])
                log(f"  {name.strip()}: {int(m[1]) // 1024} MB")
    log(f"RAM {label}: {total // 1024} MB")

def swipe(up, ms):
    a, b = (H * 5 // 8, H * 5 // 24) if up else (H * 5 // 24, H * 5 // 8)
    adb("shell", "input", "swipe", str(W // 2), str(a), str(W // 2), str(b), str(ms))

def start_app():
    adb("shell", "am", "force-stop", PKG)
    time.sleep(1)
    adb("shell", "am", "start", "-W", "-n", f"{PKG}/.MainActivity")

def crashes():
    """Also the times the app hung, as the system's messages about that are switched off."""
    hung = [l for l in adb("logcat", "-d", "ActivityManager:E", "*:S").splitlines() if f"ANR in {PKG}" in l]
    return hung + [l for l in adb("logcat", "-d", "-b", "crash").splitlines() if l.strip()]

def part(label, steps, *a):
    """Every part begins and ends at home or in the library. A broken one must not hide what the others would show."""
    try:
        steps(*a)
    except (SystemExit, StopIteration, IndexError) as e:
        shot(f"hong-{len(failed)}")
        log(f"KHÔNG ĐẠT, {label}: {e!r}")
        failed.append(label)
        start_app()
        time.sleep(3)

def end_parts():
    if failed:
        sys.exit("Phần không đạt: " + ", ".join(failed))
