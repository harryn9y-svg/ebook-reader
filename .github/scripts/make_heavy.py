"""Makes a library as large as some people have, and books that ask much of a phone: python3 make_heavy.py FOLDER"""
import io, os, random, sys, zipfile

from PIL import Image, ImageDraw

out = sys.argv[1]
chance = random.Random(7)
WORDS = "mưa rơi trên mái nhà cũ người đi qua con đường dài nghe tiếng gió thổi từ phía sông về trong đêm yên lặng".split()

def text(count):
    return " ".join(chance.choice(WORDS) for _ in range(count)).capitalize() + "."

def picture(width, height, label, quality=80):
    """Shades and grain, so that it takes as long to decode as a scanned page."""
    grain = Image.effect_noise((width // 2, height // 2), 40).resize((width, height))
    image = Image.merge("RGB", [grain.point(lambda v, a=chance.randrange(-60, 60): v + a) for _ in range(3)])
    draw = ImageDraw.Draw(image)
    for _ in range(12):
        x, y = chance.randrange(width), chance.randrange(height)
        draw.ellipse((x, y, x + width // 4, y + width // 4), outline="black", width=4)
    draw.text((width // 10, height // 10), label, fill="black")
    data = io.BytesIO()
    image.save(data, "JPEG", quality=quality)
    return data.getvalue()

def epub(path, title, author, cover, chapters):
    items = "".join(f'<item id="c{i}" href="c{i}.xhtml" media-type="application/xhtml+xml"/>' for i in range(len(chapters)))
    spine = "".join(f'<itemref idref="c{i}"/>' for i in range(len(chapters)))
    with zipfile.ZipFile(path, "w", zipfile.ZIP_DEFLATED) as z:
        z.writestr("mimetype", "application/epub+zip", zipfile.ZIP_STORED)
        z.writestr("META-INF/container.xml", '<?xml version="1.0"?><container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container">'
                   '<rootfiles><rootfile full-path="content.opf" media-type="application/oebps-package+xml"/></rootfiles></container>')
        z.writestr("content.opf", '<?xml version="1.0"?><package xmlns="http://www.idpf.org/2007/opf" version="2.0" unique-identifier="id">'
                   f'<metadata xmlns:dc="http://purl.org/dc/elements/1.1/"><dc:title>{title}</dc:title><dc:creator>{author}</dc:creator>'
                   f'<dc:language>vi</dc:language><dc:identifier id="id">{title}</dc:identifier><meta name="cover" content="cover"/></metadata>'
                   f'<manifest><item id="cover" href="cover.jpg" media-type="image/jpeg"/>{items}</manifest><spine>{spine}</spine></package>')
        z.writestr("cover.jpg", cover, zipfile.ZIP_STORED)
        for i, body in enumerate(chapters):
            z.writestr(f"c{i}.xhtml", f'<html xmlns="http://www.w3.org/1999/xhtml"><head><title>{title}</title></head><body><h1>Chương {i + 1}</h1>{body}</body></html>')

def comic(path, count, width, height):
    with zipfile.ZipFile(path, "w", zipfile.ZIP_STORED) as z:
        for i in range(count):
            z.writestr(f"{i:03}.jpg", picture(width, height, f"Trang {i + 1}"))

covers = [picture(800, 1200, str(i)) for i in range(20)]
for i in range(1200):
    folder = f"{out}/Kho/Tac gia {i // 30:02}"
    os.makedirs(folder, exist_ok=True)
    epub(f"{folder}/{i:04}.epub", f"Truyen ngan {i:04}", f"Tac gia {i // 30:02}", covers[i % 20] + str(i).encode(), [f"<p>{text(200)}</p>"] * 2)
epub(f"{out}/chuong-lon.epub", "Mot chuong rat dai", "Nguoi viet", covers[0], ["".join(f"<p>{text(80)}</p>" for _ in range(8000))])
comic(f"{out}/nang.cbz", 60, 1600, 2400)
comic(f"{out}/dai.cbz", 12, 800, 12000)
