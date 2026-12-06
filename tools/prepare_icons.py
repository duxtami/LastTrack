from pathlib import Path
from PIL import Image, ImageDraw

root = Path(__file__).resolve().parents[1] / "app/src/main/res"
original = Image.open(root.parents[3] / "logo/20261030_083651.png").convert("RGBA").resize((512, 512), Image.Resampling.LANCZOS)
size = original.width
mask = Image.new("L", (size * 4, size * 4))
ImageDraw.Draw(mask).ellipse((27 * 4, 26 * 4, 483 * 4, 482 * 4), fill=255)
original.putalpha(mask.resize(original.size, Image.Resampling.LANCZOS))
original.save(root / "drawable-nodpi/ic_lasttrack_logo.png")
artwork = original.crop((28, 27, 483, 482))
foreground = Image.new("RGBA", (512, 512))
foreground.alpha_composite(artwork.resize((360, 360), Image.Resampling.LANCZOS), (76, 76))
foreground.save(root / "drawable-nodpi/ic_launcher_foreground_img.png")
for density, pixels in {"mdpi": 48, "hdpi": 72, "xhdpi": 96, "xxhdpi": 144, "xxxhdpi": 192}.items():
    icon = artwork.resize((pixels, pixels), Image.Resampling.LANCZOS)
    for filename in ("ic_launcher.png", "ic_launcher_round.png"):
        icon.save(root / f"mipmap-{density}" / filename)
