"""Measures two builds of the app one after the other on the same weak phone, with a large library and heavy books:
python3 try_heavy.py RESULTS before.apk after.apk

The emulator has no GPU, so what counts is the time the app keeps the processor busy, and its memory."""
import statistics

from phone import *

ROUNDS = 2
seen = {}
looked = set()

def note(name, value, unit):
    seen.setdefault((name, unit), {}).setdefault(build, []).append(value)
    log(f"  {name}: {value} {unit}")

def processes():
    for line in adb("shell", "ps", "-A", "-o", "PID,NAME").splitlines():
        pid, _, name = line.strip().partition(" ")
        if name.strip().startswith(PKG) or "sandboxed_process" in name:
            yield pid

def busy():
    """Milliseconds of processor time so far."""
    total = 0
    for pid in processes():
        stat = adb("shell", "cat", f"/proc/{pid}/stat").rpartition(")")[2].split()
        if len(stat) > 13:
            total += int(stat[11]) + int(stat[12])
    return total * 10

def used(name):
    """In MB: all of it, the page's own process, and what the app itself takes for its code, pictures and graphics."""
    piled = 0
    for pid in processes():
        m = re.search(r"TOTAL(?: PSS)?:\s+(\d+)", adb("shell", "dumpsys", "meminfo", pid))
        piled += int(m[1]) if m else 0
    note(f"{name}, bộ nhớ ngay lúc đó", piled // 1024, "MB")
    # What waits to be collected differs from run to run, so the rest is counted without it.
    main = adb("shell", "pidof", PKG).split()
    if main:
        adb("shell", "su", "0", "kill", "-10", main[0])
        time.sleep(3)
    total, app, page = 0, {}, 0
    for pid in processes():
        info = adb("shell", "dumpsys", "meminfo", pid)
        m = re.search(r"TOTAL(?: PSS)?:\s+(\d+)", info)
        if not m:
            continue
        total += int(m[1])
        if "sandboxed" in info.partition("** MEMINFO")[2].partition("\n")[0]:
            page += int(m[1])
        else:
            app = {k: int(v) // 1024 for k, v in re.findall(r"^\s*(Java Heap|Native Heap|Graphics|Code|Private Other):\s+(\d+)", info, re.M)}
    note(f"{name}, bộ nhớ sau khi dọn", total // 1024, "MB")
    note(f"{name}, bộ nhớ của WebView", page // 1024, "MB")
    for kind, size in app.items():
        note(f"{name}, {kind}", size, "MB")

def measured(name, steps):
    adb("shell", "dumpsys", "gfxinfo", PKG, "reset")
    before = busy()
    steps()
    spent = busy() - before
    drawn = adb("shell", "dumpsys", "gfxinfo", PKG)
    for label, pattern in (("khung hình", r"Total frames rendered: (\d+)"), ("luồng chính chậm", r"Number Slow UI thread: (\d+)"), ("khung 90%", r"90th percentile: (\d+)ms")):
        m = re.search(pattern, drawn)
        if m:
            note(f"{name}, {label}", int(m[1]), "ms" if "%" in label else "")
    note(f"{name}, CPU", spent, "ms")
    shot(f"nang-{build}-{len(report)}")
    if drawn and "Total frames rendered: 0" in drawn:
        log("Không có khung hình nào. Đang hiện: " + " | ".join(filter(None, (n.get("text") or n.get("content-desc") for n in nodes()))))
        log("Bàn phím: " + " ".join(re.findall(r"mInputShown=\w+", adb("shell", "dumpsys", "input_method"))))
    used(name)
    note(f"{name}, ảnh trên GPU", pictures(), "MB")

def pictures():
    """Size in MB of the pictures the app shares with the screen and the GPU. Memory reports leave these out here."""
    main = adb("shell", "pidof", PKG).split()
    total, names = 0, {}
    for line in adb("shell", "su", "0", "cat", f"/proc/{main[0]}/maps").splitlines() if main else []:
        part = line.split(None, 5)
        if len(part) == 6 and ("ashmem" in part[5] or "gralloc" in part[5] or "goldfish" in part[5]):
            start, end = (int(x, 16) for x in part[0].split("-"))
            size = end - start
            name = re.sub(r"[0-9a-f]{4,}|\d+", "#", part[5].strip())
            names[name] = names.get(name, 0) + size
            total += size
    if "vùng nhớ" not in looked:
        looked.add("vùng nhớ")
        log("Vùng nhớ chung: " + ", ".join(f"{n} {s >> 20} MB" for n, s in sorted(names.items(), key=lambda x: -x[1])[:8]))
    return total >> 20

def where_time_goes(name, steps):
    """The threads and functions that kept the processor busy. Only on systems that let a check be root."""
    if build != "sau" or name in looked:
        return
    looked.add(name)
    adb("root")
    time.sleep(3)
    adb("wait-for-device")
    data = "/data/local/tmp/perf.data"
    recording = subprocess.Popen(["adb", "shell", "simpleperf", "record", "-a", "-e", "cpu-clock", "-f", "500", "--duration", "20", "-o", data],
                                 stdout=subprocess.DEVNULL, stderr=subprocess.PIPE)
    steps()
    problem = recording.communicate(timeout=120)[1].decode("utf-8", "replace")
    for sort, most in (("comm", 14), ("comm,dso", 24), ("comm,dso,symbol", 50)):
        lines = adb("shell", "simpleperf", "report", "-i", data, "--sort", sort).splitlines()
        log(f"-- {name}, theo {sort} --\n" + "\n".join(l.rstrip()[:200] for l in lines[:most + 8]) if len(lines) > 3 else f"Không ghi được: {problem[-300:]}")

def fling(times, up=True):
    for _ in range(times):
        swipe(up, 80)
        time.sleep(0.3)

def search(words, title):
    tap("Tìm tên sách")
    adb("shell", "input", "text", words.replace(" ", "%s"))
    time.sleep(3)
    tap(title)

def cold_starts():
    times = []
    for _ in range(5):
        adb("shell", "am", "force-stop", PKG)
        time.sleep(2)
        times.append(int(re.search(r"TotalTime: (\d+)", adb("shell", "am", "start", "-W", "-n", f"{PKG}/.MainActivity"))[1]))
        time.sleep(3)
    note("mở app với 1200 cuốn", round(statistics.median(times)), "ms")

def first_time(apk):
    adb("uninstall", PKG)
    adb("install", "-g", apk, check=True)
    start_app()
    time.sleep(12)
    log(adb("shell", "am", "broadcast", "-a", "androidx.profileinstaller.action.INSTALL_PROFILE",
            f"{PKG}/androidx.profileinstaller.ProfileInstallReceiver").strip().splitlines()[-1])
    time.sleep(3)
    adb("shell", "am", "force-stop", PKG)
    # What a phone does by itself during the night: compiles what the profile in the APK names.
    log(adb("shell", "cmd", "package", "compile", "-m", "speed-profile", "-f", PKG).strip())
    log(next((l.strip() for l in adb("shell", "dumpsys", "package", "dexopt").partition(f"[{PKG}]")[2].splitlines() if "status=" in l), "không rõ bản biên dịch"))
    start_app()
    tap("Chọn thư mục", exact=True)
    tap("Download", exact=True)
    tap("Nang", exact=True)
    before, start = busy(), time.time()
    tap("Quét thư mục này")
    find("Đã quét xong", wait=900)
    note("quét 1200 cuốn", round(time.time() - start), "giây")
    note("quét 1200 cuốn, CPU", busy() - before, "ms")
    back()

def big_chapter():
    menu("Sách chữ")
    search("mot chuong", "Mot chuong rat dai")
    pass_intro()
    time.sleep(8)
    measured("chương 3 MB", lambda: (fling(8), time.sleep(3)))
    start_app()
    time.sleep(3)

def heavy():
    cold_starts()
    menu("Sách chữ")
    time.sleep(3)
    measured("cuộn thư viện", lambda: (fling(12), time.sleep(3)))
    start_app()
    time.sleep(3)

    menu("Sách chữ")
    search("sach dai", "Sách dài nhiều hình")
    pass_intro()
    time.sleep(8)
    measured("cuộn sách chữ", lambda: (fling(12), time.sleep(3)))
    settings()
    tap("Trang", exact=True)
    tap("Lật trang", exact=True)
    back()
    time.sleep(2)
    def leaf():
        for _ in range(25):
            adb("shell", "input", "swipe", str(W * 4 // 5), str(H // 2), str(W // 5), str(H // 2), "150")
            time.sleep(0.8)
            if watching:
                most.append(pictures())
    watching, most = False, []
    measured("lật sách chữ", leaf)
    watching = True
    leaf()
    watching = False
    note("lật sách chữ, ảnh trên GPU nhiều nhất", max(most), "MB")
    where_time_goes("lật sách chữ", leaf)
    settings()
    tap("Trang", exact=True)
    tap("Cuộn", exact=True)
    start_app()
    time.sleep(3)

    big_chapter()
    for file, name in (("nang", "truyện trang lớn"), ("dai", "truyện dải dài")):
        menu("Truyện tranh")
        tap(file, exact=True)
        time.sleep(5)
        measured(name, lambda: (fling(20), time.sleep(4)))
        shot(f"nang-{build}-{file}")
        start_app()
        time.sleep(3)

build = ""
try:
    adb("logcat", "-c")
    # In turns, as the phone itself gets slower or faster with time.
    for number in list(range(2)) * ROUNDS:
        build = ("trước", "sau")[number]
        log(f"== Bản {build} ==")
        first_time(sys.argv[2 + number])
        part(f"bản {build}", heavy)
        # A second time in a book: it opens where it was left.
        part(f"bản {build}, mở lại", big_chapter)
        crash = crashes()
        log("\n".join(crash[:60]) if crash else f"Bản {build}: không có crash")
        if crash:
            failed.append(f"crash ở bản {build}")
            adb("logcat", "-b", "all", "-c")
    log("== So sánh, trước và sau ==")
    for (name, unit), values in seen.items():
        log(f"{name}: " + " | ".join("/".join(map(str, values.get(b, ["?"]))) for b in ("trước", "sau")) + f" {unit}")
    end_parts()
finally:
    save_report("ket-qua-tai-nang")
