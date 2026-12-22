"""KMS : icône « Vidéos KMS » = l'icône de KMS avec une pastille turquoise « télécharger » à la place du bouton rouge."""
from pathlib import Path

from PIL import Image, ImageDraw

RES = Path(__file__).resolve().parent.parent / "app/src/main/res"
NAVY, TURQUOISE = (11, 20, 36, 255), (94, 224, 208, 255)


def pastille(img, cx, cy, r):
    """Dessine la pastille 8 fois plus grande, puis la réduit, pour des bords nets."""
    k = 8
    n = int(r * 2.4) + 2
    b = Image.new("RGBA", (n * k, n * k), (0, 0, 0, 0))
    d = ImageDraw.Draw(b)
    c, R = n * k / 2, r * k
    d.ellipse([c - R * 1.16, c - R * 1.16, c + R * 1.16, c + R * 1.16], fill=NAVY)
    d.ellipse([c - R, c - R, c + R, c + R], fill=TURQUOISE)
    d.rectangle([c - R * .13, c - R * .58, c + R * .13, c + R * .05], fill=NAVY)
    d.polygon([(c - R * .42, c - R * .06), (c + R * .42, c - R * .06), (c, c + R * .36)], fill=NAVY)
    d.rectangle([c - R * .46, c + R * .46, c + R * .46, c + R * .62], fill=NAVY)
    b = b.resize((n, n), Image.LANCZOS)
    img.alpha_composite(b, (round(cx - n / 2), round(cy - n / 2)))


for densite in ("mdpi", "hdpi", "xhdpi", "xxhdpi", "xxxhdpi"):
    d = RES / f"mipmap-{densite}"
    avant = Image.open(d / "ic_launcher_foreground.png").convert("RGBA")
    s = avant.width
    pastille(avant, s * .700, s * .622, s * .084)
    avant.save(d / "ic_launcher_downloads_foreground.png")
    simple = Image.open(d / "ic_launcher.png").convert("RGBA")
    s = simple.width
    pastille(simple, s * .813, s * .698, s * .133)
    simple.save(d / "ic_launcher_downloads.png")
