"""Makes the app icon from big renders: python icon.py BIG RES STORE_ICON (see README for how BIG is made)."""
import sys
from PIL import Image, ImageChops, ImageDraw, ImageFilter
big, res, store = sys.argv[1:4]
N = 864  # 108 units of 8 pixels, twice the size used in the app
brick = Image.open(f"{big}/w_brick.png").convert("RGB").resize((432, 432), Image.LANCZOS)
back = Image.new("RGB", (N, N))
for i in range(2):
    for j in range(2): back.paste(brick, (i*432, j*432))
# lit from the middle, dark at the edges
glow = Image.new("L", (N, N), 0); ImageDraw.Draw(glow).ellipse((150, 110, 714, 674), fill=255); glow = glow.filter(ImageFilter.GaussianBlur(130))
back = Image.composite(ImageChops.multiply(back, Image.new("RGB", (N, N), (255, 214, 176))), back.point(lambda v: int(v*.42)), glow)
tank = Image.open(f"{big}/trackb0_0.png").convert("RGBA"); tank.alpha_composite(Image.open(f"{big}/t_hero_gold3_0.png").convert("RGBA"))
tank = tank.crop(tank.getbbox()); k = 450 / max(tank.size); tank = tank.resize((round(tank.width*k), round(tank.height*k)), Image.LANCZOS)
at = ((N-tank.width)//2, (N-tank.height)//2)
front = Image.new("RGBA", (N, N)); dark = Image.new("RGBA", (N, N)); dark.paste((0, 0, 0, 190), (at[0]+16, at[1]+22), tank.getchannel("A"))
front.alpha_composite(dark.filter(ImageFilter.GaussianBlur(14))); front.alpha_composite(tank, at)
back.resize((432, 432), Image.LANCZOS).save(f"{res}/drawable-nodpi/ic_back.png"); front.resize((432, 432), Image.LANCZOS).save(f"{res}/drawable-nodpi/ic_front.png")
full = back.convert("RGBA"); full.alpha_composite(front); m = N*18//108; full.crop((m, m, N-m, N-m)).convert("RGB").resize((512, 512), Image.LANCZOS).save(store)
