"""Reads one book of each kind on a weak old phone, saves screenshots and measurements."""
import re, sys, time

from phone import *

def scroll(times=8):
    for speed in (250, 80):
        for up in (True, False):
            for _ in range(times):
                swipe(up, speed)
    time.sleep(2)

try:
    adb("logcat", "-c")
    webview = re.search(r"Current WebView package[^:]*: \(([^)]*)\)", adb("shell", "dumpsys", "webviewupdate"))
    log(f"WebView: {webview and webview[1]}")
    m = re.search(r"TotalTime: (\d+)", adb("shell", "am", "start", "-W", "-n", f"{PKG}/.MainActivity"))
    log(f"Khởi động lạnh: {m and m[1]} ms")
    tap("Chọn thư mục", exact=True)
    tap("Download", exact=True)
    tap("Sach", exact=True)
    tap("Quét thư mục này")
    find("Đã quét xong", wait=120)
    back()
    menu("Sách chữ")
    find("Sách dài nhiều hình")
    shot("yeu-1-thu-vien")
    memory("ở thư viện")

    open_book("Sách dài nhiều hình")
    time.sleep(8)
    shot("yeu-2-doc-sach")
    scroll()
    shot("yeu-3-sau-khi-cuon")
    memory("khi đọc sách dài")

    # Every turn takes a picture of the page that is left. None of them may stay behind.
    settings()
    tap("Trang", exact=True)
    tap("Lật trang", exact=True)
    back()
    adb("shell", "dumpsys", "gfxinfo", PKG, "reset")
    for _ in range(20):
        adb("shell", "input", "swipe", str(W * 4 // 5), str(H // 2), str(W // 5), str(H // 2), "200")
        time.sleep(1)
    drawn = re.search(r"Total frames rendered: (\d+)\s+Janky frames: (.+)", adb("shell", "dumpsys", "gfxinfo", PKG))
    log(f"Lật 20 trang: {drawn[1]} khung hình, chậm {drawn[2].strip()}" if drawn else "Lật 20 trang: không đo được khung hình")
    shot("yeu-3-lat-trang")
    memory("sau khi lật 20 trang")
    back()

    for title in ("Truyen mau CBZ", "Manga MOBI", "PDF mau"):
        open_book(title)
        time.sleep(4)
        scroll(5)
        shot("yeu-" + title)
        memory(title)
        # Away and back, while the phone runs out of memory.
        adb("shell", "input", "keyevent", "HOME")
        time.sleep(2)
        adb("shell", "am", "send-trim-memory", PKG, "MODERATE")
        time.sleep(1)
        memory(f"{title}, khi ra ngoài")
        adb("shell", "am", "start", "-W", "-n", f"{PKG}/.MainActivity")
        time.sleep(2)
        scroll(1)
        show_bars()
        find("Trang ", wait=15)
        back()

    crash = crashes()
    if crash:
        log("\n".join(crash[:60]))
        sys.exit("Có crash")
    log("Không có crash")
finally:
    save_report("ket-qua-may-yeu")
