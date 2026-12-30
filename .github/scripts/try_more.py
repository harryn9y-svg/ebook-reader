"""Goes on after try_app.py, with its books and words: marks, search, turning pages, timer, fonts, study, backup."""
import os, random, re, shutil, struct, sys, tempfile, time, zipfile, zlib

from phone import *

BOOK = "Sách dài nhiều hình"
FILES = "/sdcard/Download/Sach"

def page():
    return int(page_now().split(" / ")[0])

def drag(x1, x2):
    adb("shell", "input", "swipe", str(int(W * x1)), str(H // 2), str(int(W * x2)), str(H // 2), "150")
    time.sleep(1.5)

def bounds(n):
    return list(map(int, re.findall(r"\d+", n.get("bounds"))))

def listed(name):
    """Where a file is in the picker. The button beside it that only previews the file is described with the same name."""
    for n in nodes():
        if n.get("text", "").startswith(name):
            x1, y1, x2, y2 = bounds(n)
            return str((x1 + x2) // 2), str((y1 + y2) // 2)
    return None

def pick_file(name):
    """In the system's file picker, which may start somewhere else."""
    time.sleep(3)
    if not listed(name):
        tap("Show roots", wait=15)
        time.sleep(1)
        tap("Downloads", wait=15)
        time.sleep(2)
    find(name, wait=20)
    spot = listed(name)
    expect(spot, f"Trình chọn file không có {name}")
    adb("shell", "input", "tap", *spot)
    time.sleep(3)

def paragraph():
    """Number of the first paragraph on the page; every paragraph of the long book begins with its own."""
    for _ in range(3):
        for n in nodes():
            number = re.match(r"\[(\d+)\]", n.get("text", ""))
            _, top, _, bottom = bounds(n)
            # The page also tells of paragraphs of the chapter that are above or below the screen.
            if number and bottom > max(top, H // 12) and top < H * 9 // 10:
                return int(number[1])
        # A book just opened tells of its text only after it was asked once.
        time.sleep(2)
    return None

def laid_out():
    """Which paragraphs are where on the page. Tells two pages apart that begin with the same number: the end of a
    chapter covers the beginning of the next one, which is still among the things on screen."""
    for _ in range(3):
        there = [(int(number[1]), bounds(n)[1]) for n in nodes() if (number := re.match(r"\[(\d+)\]", n.get("text", "")))]
        if there:
            return there
        time.sleep(2)
    return []

def is_same(page, other):
    return [n for n, _ in page] == [n for n, _ in other] and all(abs(a - b) <= 2 for (_, a), (_, b) in zip(page, other))

def is_further(page, other):
    """[other] comes after [page]: nothing went down, and something went up or away."""
    before = dict(page)
    return bool(page and other) and not is_same(page, other) and other[-1][0] >= page[-1][0] and all(top <= before.get(n, top) + 2 for n, top in other)

def tap_cell(column, row):
    """One of the nine parts of the page, counted from the top left."""
    adb("shell", "input", "tap", str(W * (2 * column + 1) // 6), str(H * (2 * row + 1) // 6))
    time.sleep(2)

def allow_files():
    adb("shell", "appops", "set", PKG, "MANAGE_EXTERNAL_STORAGE", "allow")

def push_comic(path):
    """The sample comic with a note inside, which makes it another book for the app."""
    copy = os.path.join(tempfile.mkdtemp(), "comic.cbz")
    shutil.copy("app/src/samples/assets/samples/Truyen mau CBZ.cbz", copy)
    with zipfile.ZipFile(copy, "a") as z:
        z.comment = path.encode()
    adb("shell", f"mkdir -p '{os.path.dirname(path)}'")
    adb("push", copy, path, check=True)

def push_scan(path):
    """A comic on grey, uneven paper: a dark picture on each page, with a margin of 15% around it."""
    width, height = 600, 900
    noise = random.Random(1)
    rows = bytearray()
    for y in range(height):
        rows.append(0)
        inside = height * 0.15 <= y < height * 0.85
        rows += bytes(30 if inside and width * 0.15 <= x < width * 0.85 else 205 + noise.randrange(16) for x in range(width))
    def chunk(name, data):
        return struct.pack(">I", len(data)) + name + data + struct.pack(">I", zlib.crc32(name + data))
    png = b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", width, height, 8, 0, 0, 0, 0)) + chunk(b"IDAT", zlib.compress(bytes(rows))) + chunk(b"IEND", b"")
    copy = os.path.join(tempfile.mkdtemp(), "scan.cbz")
    with zipfile.ZipFile(copy, "w") as z:
        for page in range(1, 9):
            z.writestr(f"{page}.png", png)
    adb("push", copy, path, check=True)

def left_edge():
    """Where the first dark spot of the page is, from 0 at the left of the screen to 1."""
    raw = adb("exec-out", "screencap", binary=True)
    width, height = struct.unpack("<II", raw[:8])
    pixels = raw[len(raw) - width * height * 4:]
    for x in range(0, width, 2):
        if any(max(pixels[(y * width + x) * 4:(y * width + x) * 4 + 3]) < 110 for y in range(height * 3 // 10, height * 6 // 10, 2)):
            return x / width
    return 1.0

def set_crop(on, inside=True):
    """Its choices are called like those of another row, so the ones next to its name are taken. [inside] a book."""
    if inside:
        settings()
    _, line, _ = find("Cắt viền trắng", exact=True, wait=10, sheet=not inside)
    spots = [((x1 + x2) // 2, (y1 + y2) // 2) for x1, y1, x2, y2 in map(bounds, (n for n in nodes() if n.get("text") == ("Bật" if on else "Tắt")))]
    x, y = min((spot for spot in spots if spot[1] > line - H // 100), key=lambda spot: spot[1])
    adb("shell", "input", "tap", str(x), str(y))
    time.sleep(1)
    if inside:
        back()

def expect(ok, problem):
    if not ok:
        sys.exit(problem)

try:
    adb("logcat", "-c")
    adb("logcat", "-b", "crash", "-c")
    start_app()

    def book():
        """A text book: mark, search, turn pages, and be found again after the app was killed."""
        open_book(BOOK)
        time.sleep(5)
        # The check before made the letters huge.
        settings()
        tap("Về cài đặt chung")
        time.sleep(2)
        back()
        show_bars()
        tap("Đánh dấu trang")
        find("Xóa đánh dấu", wait=10)
        marked = page()
        settings()
        tap("Trang", exact=True)
        tap("Lật trang", exact=True)
        time.sleep(2)
        back()
        shot("20-lat-trang")
        turned = page()
        expect(abs(turned - marked) <= 1, f"Đổi sang lật trang bị nhảy từ {marked} tới {turned}")
        # Pages are counted by the amount of text, so several turns may show the same number.
        seen, pages = [paragraph()], [laid_out()]
        for _ in range(4):
            drag(0.8, 0.2)
            seen.append(paragraph())
            pages.append(laid_out())
        shot("20-da-lat")
        drag(0.2, 0.8)
        again = laid_out()
        log(f"Lật trang: đoạn đầu mỗi trang {seen}, lùi một trang về {paragraph()}")
        expect(all(map(is_further, pages, pages[1:])), f"Lật trang không sang trang mới: {pages}")
        expect(is_same(again, pages[-2]), f"Lật lùi không đúng 1 trang: {again} thay vì {pages[-2]}")
        adb("shell", "input", "swipe", str(W * 7 // 10), str(H // 2), str(W * 6 // 10), str(H // 2), "800")
        time.sleep(2)
        expect(is_same(laid_out(), again), "Kéo một chút rồi thả mà trang không trở về")
        tap_cell(2, 1)
        expect(is_same(laid_out(), pages[-1]), "Chạm bên phải không sang trang sau")
        tap_cell(0, 1)
        expect(is_same(laid_out(), again), "Chạm bên trái không về trang trước")

        show_bars()
        tap("Mục lục")
        tap("Tìm", exact=True)
        time.sleep(2)
        adb("shell", "input", "text", "canh%sdong")
        hits = find(" chỗ", wait=60)[2]
        shot("21-tim-trong-sach")
        tap("Dấu trang", exact=True)
        tap(f"trang {marked}" if look(f"trang {marked}") else "Trang ", wait=15)
        time.sleep(3)
        expect(abs(page() - marked) <= 1, f"Mở đánh dấu ở trang {marked} lại tới {page()}")
        log(f"Tìm không dấu trong sách: {hits}; mở đánh dấu: đúng trang")

        for _ in range(4):
            drag(0.8, 0.2)
        top, before = paragraph(), page_now()
        start_app()
        open_book(BOOK)
        time.sleep(5)
        after = page_now()
        expect(top == paragraph(), f"Mở lại thấy đoạn {paragraph()} thay vì {top}")
        expect(before == after, f"App bị tắt hẳn ở {before}, mở lại hiện {after}")
        log(f"Tắt hẳn app rồi mở lại: vẫn ở {after}")
        back()
    part("Đánh dấu, tìm, lật trang", book)

    def taps():
        """The cells of the page get other actions in the settings."""
        def change(choose):
            menu("Cài đặt")
            tap("Chạm và vuốt để lật trang", sheet=True)
            choose()
            time.sleep(1)
            shot("29-cham-va-vuot")
            back()
            back()

        def arrange():
            for cell, action in (("Ô trên, bên phải", "Chương sau"), ("Ô dưới, bên trái", "Đánh dấu trang")):
                tap(cell, exact=True)
                time.sleep(1)
                tap(action, exact=True)
                time.sleep(1)

        change(arrange)
        open_book(BOOK)
        time.sleep(5)
        start = paragraph()
        tap_cell(2, 0)
        there = paragraph()
        expect(None not in (start, there) and there > start, f"Ô Chương sau đi từ đoạn {start} tới {there}")
        # The message about it is gone too soon to be looked for, the button in the bar stays.
        for shown in ("Xóa đánh dấu", "Đánh dấu trang"):
            tap_cell(0, 2)
            show_bars()
            find(shown, wait=10, exact=True)
            tap_cell(1, 1)
        back()
        change(lambda: tap("Về mặc định", sheet=True))
        log(f"Lưới 9 ô: chương sau từ đoạn {start} tới {there}, đánh dấu và bỏ đánh dấu: đúng")
    part("Chạm và vuốt", taps)

    def holds():
        """A finger that stays for two seconds has a grid of its own."""
        menu("Cài đặt")
        tap("Chạm và vuốt để lật trang", sheet=True)
        tap("Giữ 2 giây", exact=True)
        tap("Ô chính giữa", exact=True)
        time.sleep(1)
        tap("Đánh dấu trang", exact=True)
        time.sleep(1)
        shot("29-giu-2-giay")
        back()
        back()
        open_book("Truyen mau CBZ")
        time.sleep(4)
        for shown in ("Xóa đánh dấu", "Đánh dấu trang"):
            adb("shell", "input", "swipe", *[str(W // 2), str(H // 2)] * 2, "2600")
            time.sleep(1)
            show_bars()
            find(shown, wait=10, exact=True)
            adb("shell", "input", "tap", str(W // 2), str(H // 2))
            time.sleep(1)
        back()
        if not look("Mở menu"):  # inside a collection
            back()
        menu("Cài đặt")
        tap("Chạm và vuốt để lật trang", sheet=True)
        tap("Về mặc định", sheet=True)
        back()
        back()
        log("Giữ 2 giây ở giữa trang truyện: đánh dấu rồi bỏ đánh dấu: đúng")
    part("Giữ 2 giây", holds)

    def fonts():
        """Fonts."""
        open_book(BOOK)
        time.sleep(5)
        after = page_now()
        adb("push", "app/src/main/assets/fonts/inter.ttf", "/sdcard/Download/chu-moi.ttf")
        adb("shell", "echo hong > /sdcard/Download/chu-hong.ttf")
        settings()
        tap("Chữ", exact=True)
        tap("Font", exact=True)
        find("Font của máy", wait=20)
        time.sleep(3)
        shot("22-font")
        tap("Thêm font")
        pick_file("chu-moi.ttf")
        find("Đã thêm Inter Variable", wait=20)
        shot("22-them-font")
        tap("Thêm font")
        pick_file("chu-hong.ttf")
        find("Không đọc được: chu-hong.ttf", wait=20)
        tap("Inter Variable", exact=True)
        time.sleep(3)
        shot("22-dung-font")
        tap("Xóa font Inter Variable")
        undo("Đã xóa Inter Variable")
        find("Xóa font Inter Variable", wait=10)
        phone = [n.get("text") for n in nodes() if n.get("text")]
        log(f"Font: thêm, file hỏng, dùng, xóa, hoàn tác: đúng. Đang hiện: {phone}")
        tap("Đóng", exact=True)
        find("Inter Variable", wait=10)
        back()
        shot("22-doc-font-moi")
        expect(abs(page() * int(after.split(" / ")[1]) / int(page_now().split(" / ")[1]) - int(after.split(" / ")[0])) <= 3, "Đổi font bị mất chỗ đọc")
        if [l for l in adb("logcat", "-d", "*:W").splitlines() if "chromium" in l and "font" in l.lower()]:
            sys.exit("Trang đọc không tải được font")
        back()
    part("Font", fonts)

    def listening():
        """Listening: timer and a dark screen."""
        open_book(BOOK)
        time.sleep(5)
        choose_page(50, percent=True)
        tap("Đi tới", exact=True)
        time.sleep(2)
        show_bars()
        tap("Nghe", exact=True)
        # The screen can only be looked at while the time left stands still.
        x, y, _ = find("Tạm dừng", wait=30)
        adb("shell", "input", "tap", str(x), str(y))
        time.sleep(1)
        tap("Hẹn giờ tắt")
        time.sleep(1)
        shot("23-hen-gio")
        tap("15 phút", exact=True)
        find("15:00", wait=10)
        adb("shell", "input", "tap", str(x), str(y))
        time.sleep(6)
        adb("shell", "input", "tap", str(x), str(y))
        time.sleep(2)
        stopped = find("14:", wait=5)[2]
        time.sleep(4)
        expect(find("14:", wait=5)[2] == stopped, "Tạm dừng mà hẹn giờ vẫn chạy")
        tap("14:")
        time.sleep(1)
        tap("Hết chương", exact=True)
        tap("Đọc tiếp câu này")
        time.sleep(1)
        shot("23-het-chuong")
        find("Đã hết giờ hẹn", wait=180)
        shot("23-da-het-gio")
        heard = working()
        time.sleep(5)
        expect(working() == heard, "Hết giờ hẹn mà vẫn đọc")
        log(f"Hẹn giờ: tạm dừng thì đứng ở {stopped}; Hết chương dừng sau câu: {voices()[-1][:80]}")
        tap("Đọc tiếp câu này")
        time.sleep(3)
        adb("shell", "input", "keyevent", "223")
        time.sleep(3)
        heard = working()
        time.sleep(12)
        dark = working() - heard
        adb("shell", "input", "keyevent", "224")
        adb("shell", "wm", "dismiss-keyguard")
        time.sleep(2)
        expect(dark >= 2, f"Tắt màn hình 12 giây chỉ đọc thêm {dark} câu")
        log(f"Tắt màn hình vẫn đọc: {dark} câu trong 12 giây")
        tap("Dừng đọc")
        time.sleep(1)
        back()
    part("Hẹn giờ, tắt màn hình", listening)

    def comic():
        """A comic from right to left."""
        open_book("Truyen mau CBZ")
        time.sleep(4)
        settings()
        tap("Lật trang", exact=True)
        tap("Phải sang trái")
        time.sleep(1)
        shot("24-cai-dat-truyen")
        back()
        first = page()
        drag(0.2, 0.8)
        drag(0.2, 0.8)
        expect(page() == first + 2, f"Kéo sang phải 2 lần từ trang {first} lại tới {page()}")
        spot = f"input tap {W // 2} {H // 2}"
        adb("shell", f"{spot}; {spot}")
        time.sleep(2)
        shot("24-phong-to")
        adb("shell", f"{spot}; {spot}")
        time.sleep(2)
        expect(page() == first + 2, "Phóng to rồi thu lại bị nhảy trang")
        log(f"Truyện phải sang trái: từ trang {first} tới {first + 2}")
        settings()
        choose_number("Tỷ lệ trang", "Gốc", "9:20")
        back()
        expect(page() == first + 2, "Đổi tỷ lệ trang bị nhảy trang")
        adb("shell", "input", "tap", str(W // 2), str(H // 2))  # the bars
        time.sleep(2)
        shot("24-ty-le")
        # The next page is at the left here.
        tap_cell(0, 1)
        expect(page() == first + 3, f"Tỷ lệ 9:20: chạm một lần từ trang {first + 2} lại tới {page()}")
        back()
        if not look("Mở menu"):  # inside a collection
            back()
    part("Truyện", comic)

    def next_volume():
        """From the end of one volume to the next, both in the collection made by try_app.py."""
        menu("Truyện tranh")
        expect(look("Bo truyen"), "Không có bộ sưu tập Bo truyen, nên không có tập sau")
        for turned in (True, False):
            open_book("Truyen mau CBR")
            time.sleep(4)
            settings()
            tap("Lật trang" if turned else "Cuộn", exact=True)
            back()
            last = page_now().split(" / ")[1]
            choose_page(last)
            tap("Đi tới", exact=True)
            time.sleep(2)
            expect(not (turned and look("Đã hết")), "Lời mời đọc tiếp che trang cuối")
            drag(0.8, 0.2) if turned else swipe(True, 400)
            find("Đã hết Truyen mau CBR", wait=10)
            find("Truyen mau CBZ", wait=5)
            shot(f"26-het-tap-{'lat' if turned else 'cuon'}")
            tap("Đóng", exact=True)
            time.sleep(2)
            expect(not look("Đã hết"), "Đóng rồi mà lời mời đọc tiếp vẫn hiện")
            expect(page_now() == f"{last} / {last}", f"Đóng lời mời thì tới {page_now()}")
            if turned:
                drag(0.8, 0.2)
                tap("Đọc tiếp", exact=True)
                time.sleep(4)
                show_bars()
                find("Truyen mau CBZ", wait=10)
                log(f"Đọc tiếp tập sau: mở Truyen mau CBZ ở {page_now()}")
            back()
            if not look("Mở menu"):
                back()
    part("Tập kế", next_volume)

    def crop():
        """Margins of a scanned comic and of a PDF: below each other and turned, for one book and for all."""
        path = "/sdcard/Download/Truyen co vien.cbz"
        push_scan(path)
        adb("shell", f"am start -W -a android.intent.action.VIEW -t application/x-cbz -d 'file://{path.replace(' ', '%20')}' -n {PKG}/.MainActivity")
        time.sleep(5)
        for mode in ("Cuộn", "Lật trang"):
            settings()
            tap(mode, exact=True)
            back()
            time.sleep(2)
            before, first = left_edge(), page()
            set_crop(True)
            time.sleep(4)
            shot(f"26-cat-vien-{'cuon' if mode == 'Cuộn' else 'lat'}")
            after = left_edge()
            expect(before > 0.1 and after < 0.04, f"Cắt viền truyện, {mode}: mép trái từ {before:.0%} thành {after:.0%}")
            expect(page() == first, f"Cắt viền truyện, {mode}: từ trang {first} tới {page()}")
            back()
            if mode == "Lật trang":
                settings()
                choose_number("Tỷ lệ trang", "Gốc", "9:20")
                back()
                time.sleep(2)
                shot("26-cat-vien-ty-le")
                expect(left_edge() < 0.04, "Cắt viền không còn khi đổi Tỷ lệ trang")
            set_crop(False)
            time.sleep(2)
            expect(left_edge() > 0.1, f"Tắt cắt viền mà trang chưa về như cũ, {mode}")
            log(f"Cắt viền truyện, {mode}: mép trái từ {before:.0%} thành {after:.0%}, tắt thì về như cũ")
        back()
        for on in (False, True):
            if on:
                menu("Cài đặt")
                tap("Truyện tranh", exact=True)
                set_crop(True, inside=False)
                back()
            open_book("PDF mau")
            time.sleep(5)
            shot(f"26-pdf-{'cat' if on else 'con'}-vien")
            edge = left_edge()
            log(f"PDF, Cắt viền trắng trong Cài đặt {'bật' if on else 'tắt'}: mép trái {edge:.0%}")
            expect(edge < 0.04 if on else edge > 0.05, "Cắt viền trong Cài đặt chung không đúng với PDF")
            back()
        menu("Cài đặt")
        tap("Truyện tranh", exact=True)
        set_crop(False, inside=False)
        back()
    part("Cắt viền", crop)

    def progress():
        """Progress at home."""
        start_app()
        find("tổng sách", wait=20)
        shot("25-tien-trinh")
        log("Tiến trình đọc: " + " | ".join(n.get("text") for n in nodes() if n.get("text")))
    part("Tiến trình", progress)

    def backup():
        """Everything into a file, the app emptied, and back."""
        menu("Cài đặt")
        tap("Sao lưu và khôi phục", sheet=True)
        tap("Tạo file sao lưu")
        time.sleep(3)
        shot("27-luu-file")
        find("sao-luu-doc-sach", wait=20)
        tap("SAVE" if look("SAVE") else "Save")
        find("Vừa sao lưu xong", wait=20)
        adb("shell", "pm", "clear", PKG)
        allow_files()
        adb("shell", "am", "start", "-W", "-n", f"{PKG}/.MainActivity")
        find("Chưa có sách", wait=30)
        menu("Cài đặt")
        tap("Sao lưu và khôi phục", sheet=True)
        tap("Chọn file để khôi phục")
        pick_file("sao-luu-doc-sach")
        tap("Khôi phục", exact=True)
        log("Khôi phục sau khi xóa sạch app: " + find("Đã thêm", wait=20)[2])
        shot("27-khoi-phuc")
    part("Sao lưu", backup)

    def other_app():
        """A book from a file manager."""
        adb("shell", "am", "force-stop", PKG)
        adb("shell", f"am start -W -a android.intent.action.VIEW -t application/epub+zip -d 'file://{FILES}/Sach%20dai.epub' -n {PKG}/.MainActivity")
        time.sleep(8)
        pass_intro()
        shot("28-mo-tu-app-khac")
        now = page()
        expect(now > 1, "Mở sách sau khi khôi phục không về chỗ đang đọc")
        show_bars()
        tap("Mục lục")
        tap("Dấu trang", exact=True)
        find("Xóa đánh dấu", wait=15)
        log(f"Mở từ app khác sau khi khôi phục: ở trang {now}, còn đánh dấu")
    part("Mở từ app khác", other_app)

    def single_files():
        """A picked file is read where it lies, also when the app may read nothing else."""
        for name, allowed in (("Truyen le mot", True), ("Truyen le hai", False)):
            push_comic(f"/sdcard/Download/{name}.cbz")
            adb("shell", "appops", "set", PKG, "MANAGE_EXTERNAL_STORAGE", "allow" if allowed else "deny")
            start_app()
            menu("Nhập sách, quét lại")
            tap("Chọn từng file", sheet=True)
            pick_file(name)
            find("Mở menu", wait=30)
            menu("Truyện tranh")
            tap(name, wait=20)
            time.sleep(4)
            shot(f"29-file-le-{'toan-bo' if allowed else 'rieng'}")
            expect(not look("Mở menu"), f"Không mở được {name} vừa chọn")
            back()
            adb("shell", f"rm '/sdcard/Download/{name}.cbz'")
            tap(name, wait=20)
            time.sleep(4)
            find("file không còn ở chỗ cũ", wait=10)
            tap("Đóng", exact=True)
        allow_files()
        log("Chọn từng file: có hay không có quyền toàn bộ đều đọc tại chỗ")
    part("Chọn từng file", single_files)

    def chosen_folder():
        """Only one folder is opened for the app, in Android's own picker."""
        push_comic("/sdcard/Download/Kho rieng/Tap rieng.cbz")
        adb("shell", "appops", "set", PKG, "MANAGE_EXTERNAL_STORAGE", "deny")
        try:
            start_app()
            menu("Nhập sách, quét lại")
            tap("Thêm thư mục", exact=True)
            find("Quyền đọc sách", wait=10)
            shot("29-quyen-doc-sach")
            tap("Chọn thư mục", exact=True)
            time.sleep(4)
            tap("Kho rieng", wait=20)
            time.sleep(2)
            shot("29-man-chon-android")
            tap("Use this folder", wait=15)
            tap("Allow", exact=True, wait=15)
            result = find("Đã quét xong", wait=30)[2]
            shot("29-mot-thu-muc")
            expect("1 cuốn" in result, f"Quét thư mục được cấp riêng: {result}")
            start_app()
            menu("Truyện tranh")
            tap("Tap rieng", wait=20)
            time.sleep(4)
            shot("29-doc-trong-thu-muc")
            expect(not look("Mở menu"), "Không mở được truyện trong thư mục được cấp riêng")
            back()
            log("Chỉ cấp một thư mục: quét, đọc và mở lại app vẫn đọc được")
        finally:
            allow_files()
    part("Chỉ vài thư mục", chosen_folder)

    def folders():
        """A folder inside a scanned one becomes a collection, and its later volumes join it."""
        for name in ("Tap mot", "Tap hai"):
            push_comic(f"/sdcard/Download/Kho/Bo con/{name}.cbz")
        start_app()
        menu("Nhập sách, quét lại")
        tap("Đổi", exact=True)
        tap("Toàn bộ bộ nhớ", exact=True)
        tap("Mở cài đặt Android", exact=True)
        find("Nhập sách", wait=10)
        tap("Thêm thư mục", exact=True)
        tap("Download", exact=True)
        tap("Kho", exact=True)
        tap("Quét thư mục này")
        result = find("Đã quét xong", wait=30)[2]
        shot("30-quet-thu-muc-con")
        expect("2 cuốn, 1 bộ sưu tập" in result, f"Quét thư mục con: {result}")
        push_comic("/sdcard/Download/Kho/Bo con/Tap ba.cbz")
        tap("Quét lại", exact=True)
        time.sleep(3)
        result = find("Đã quét xong", wait=30)[2]
        expect("1 cuốn" in result and "bộ" not in result, f"Quét lại thư mục con: {result}")
        back()
        menu("Truyện tranh")
        tap("Bo con", wait=20)
        find("Tap ba", wait=10)
        shot("30-bo-theo-thu-muc")
        back()
        log("Thư mục con thành bộ sưu tập, tập mới tự vào bộ: đúng")
    part("Bộ theo thư mục", folders)

    def reading_menu():
        """The menu of an open book: its arrows, its lists, and what is switched right there while the menu stays."""
        def is_dark():
            """The paper beside the text, at half the height."""
            raw = adb("exec-out", "screencap", binary=True)
            width, height = struct.unpack("<II", raw[:8])
            at = len(raw) - width * height * 4 + (height * 2 // 5 * width + 4) * 4
            return max(raw[at:at + 3]) < 60

        def switch(name, dark=None):
            tap(name, exact=True)
            time.sleep(2)
            expect(look("Cài đặt", exact=True), f"Bấm {name} mà menu đóng lại")
            if dark is not None:
                expect(is_dark() == dark, f"Bấm {name} mà nền {'không tối' if dark else 'vẫn tối'}")

        open_book(BOOK)
        time.sleep(5)
        show_bars()
        shot("32-menu-sach")
        switch("Nền tối", dark=True)
        shot("32-menu-sach-toi")
        switch("Nền tối", dark=False)
        switch("Toàn màn hình")
        switch("Toàn màn hình")
        start = page()
        for _ in range(2):
            tap("Chương sau", exact=True)
            time.sleep(3)
        later = page()
        tap("Chương trước", exact=True)
        time.sleep(3)
        expect(start < later and page() < later, f"Mũi tên chương: từ trang {start} tới {later} rồi về {page()}")
        tap("Tìm", exact=True)
        find("Tìm trong sách", wait=10)
        shot("32-tim")
        # The first time closes the keyboard.
        while not look("Dấu trang", exact=True) and look("Tìm trong sách"):
            back()
        show_bars()
        tap("Dấu trang", exact=True)
        time.sleep(2)
        shot("32-dau-trang")
        expect(not look("Cài đặt", exact=True), "Bấm Dấu trang mà danh sách không mở")
        back()
        back()
        log(f"Menu sách chữ: nền tối, toàn màn hình, chương từ trang {start} tới {later}, Tìm, Dấu trang: đúng")

        open_book("Truyen mau CBZ")
        time.sleep(4)
        for mode in ("Cuộn", "Lật trang"):
            settings()
            tap(mode, exact=True)
            back()
            choose_page(3)
            tap("Đi tới", exact=True)
            time.sleep(2)
            show_bars()
            shot(f"32-menu-truyen-{'cuon' if mode == 'Cuộn' else 'lat'}")
            tap("Trang sau", exact=True)
            time.sleep(2)
            after = page()
            tap("Trang trước", exact=True)
            time.sleep(2)
            expect((after, page()) == (4, 3), f"Mũi tên trang, {mode}: từ 3 tới {after} rồi về {page()}")
        arrows = lambda: [look(name, exact=True)[0] for name in ("Trang trước", "Trang sau")]
        left, right = arrows()
        switch("Phải sang trái")
        turned = arrows()
        switch("Phải sang trái")
        expect(left < right and turned == [right, left], f"Phải sang trái mà mũi tên không đổi bên: {[left, right]} thành {turned}")
        back()
        log("Menu truyện: mũi tên sang đúng trang khi cuộn và khi lật, đổi bên khi đọc phải sang trái")
    part("Menu khi đọc", reading_menu)

    def on_its_side():
        """The phone laid on its side shows two pages, and lies upright everywhere but in a book. Full screen by a tap."""
        def numbers():
            """The page numbers that stand below the pages, from left to right, with the height they stand at."""
            found = [(bounds(n), n.get("text", "")) for n in nodes()]
            return [(text.split(" / ")[0], at[3]) for at, text in sorted(found) if re.fullmatch(r"\d+ / \d+", text)]

        def lay(on):
            adb("shell", "settings", "put", "system", "accelerometer_rotation", "0")
            adb("shell", "settings", "put", "system", "user_rotation", "1" if on else "0")
            time.sleep(4)

        def tap_side(right):
            adb("shell", "input", "tap", str((H * 5 if right else H) // 6), str(W // 2))
            time.sleep(2)

        try:
            open_book("Truyen mau CBZ")
            time.sleep(4)
            settings()
            tap("Lật trang", exact=True)
            back()
            tap_cell(1, 1)
            time.sleep(1)
            if look("Cài đặt", exact=True):
                tap_cell(1, 1)
            upright = numbers()
            expect(len(upright) == 1, f"Truyện để dọc phải có một số trang, thấy {upright}")
            lay(True)
            for turn in range(3):
                shot(f"31-truyen-ngang-{turn}")
                pair = numbers()
                if len(pair) == 2:
                    break
                tap_side(right=True)
            expect(len(pair) == 2 and pair[0][0] != pair[1][0], f"Truyện xoay ngang phải có hai trang, thấy {pair}")
            tap_side(right=False)
            tap_side(right=True)
            expect(numbers() == pair, f"Lật lui rồi lật tới phải về {pair}, lại thấy {numbers()}")
            lay(False)
            expect(len(numbers()) == 1, "Xoay dọc lại vẫn còn hai trang")
            log(f"Truyện xoay ngang: trang {pair[0][0]} và {pair[1][0]}, xoay lại còn một trang")
            back()
            if not look("Mở menu"):  # inside a collection
                back()

            lay(True)
            shot("31-thu-vien-van-doc")
            wide = [n for n in nodes() if bounds(n)[2] > W]
            expect(not wide, "Ngoài màn đọc mà app vẫn xoay ngang")
            lay(False)

            open_book(BOOK)
            time.sleep(5)
            settings()
            tap("Trang", exact=True)
            tap("Lật trang", exact=True, sheet=True)
            back()
            time.sleep(1)
            if look("Cài đặt", exact=True):
                tap_cell(1, 1)
            before = paragraph()
            lay(True)
            shot("31-sach-ngang")
            tap_side(right=True)
            shot("31-sach-ngang-lat")
            tap_side(right=False)
            lay(False)
            shot("31-sach-doc-lai")
            after = paragraph()
            expect(None not in (before, after) and abs(after - before) <= 1, f"Xoay ngang, lật, xoay lại: từ đoạn {before} tới {after}")
            log(f"Sách chữ xoay ngang rồi xoay lại: từ đoạn {before} về {after}")
            back()

            menu("Cài đặt")
            tap("Chạm và vuốt để lật trang", sheet=True)
            tap("Ô trên, bên phải", exact=True)
            time.sleep(1)
            tap("Toàn màn hình", exact=True)
            time.sleep(1)
            shot("31-toan-man-hinh-cai-dat")
            back()
            back()
            open_book(BOOK)
            time.sleep(5)
            low = numbers()[0][1]
            tap_cell(2, 0)
            shot("31-toan-man-hinh")
            full = numbers()[0][1]
            expect(full > low, f"Toàn màn hình mà số trang không xuống thấp hơn: {low} và {full}")
            show_bars()
            shot("31-toan-man-hinh-menu")
            tap_cell(1, 1)
            tap_cell(2, 0)
            expect(numbers()[0][1] == low, "Chạm lần nữa không thoát Toàn màn hình")
            back()
            log(f"Toàn màn hình: số trang từ {low} xuống {full} trên {H}, chạm lần nữa thì về như cũ")

            open_book("Truyen mau CBZ")
            time.sleep(4)
            expect(numbers(), "Truyện chưa toàn màn hình phải có số trang")
            tap_cell(2, 0)
            shot("31-truyen-toan-man-hinh")
            expect(not numbers(), f"Truyện toàn màn hình mà vẫn có số trang {numbers()}")
            tap_cell(2, 0)
            expect(numbers(), "Truyện thoát toàn màn hình mà không có lại số trang")
            back()
            log("Truyện toàn màn hình: không còn tên chương, số trang")
        finally:
            lay(False)
    part("Xoay ngang, toàn màn hình", on_its_side)

    app_errors = [l for l in adb("logcat", "-d", "*:W").splitlines() if "BookPage" in l or "chromium" in l]
    log("Lỗi trong trang đọc:\n" + "\n".join(app_errors[:20]) if app_errors else "Không có lỗi trong trang đọc")
    if any(PKG in l for l in crashes()):
        log("\n".join(crashes()[:60]))
        sys.exit("App bị crash")
    log("Không có crash")
    end_parts()
finally:
    save_report("ket-qua-them")
