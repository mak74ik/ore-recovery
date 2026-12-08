"""Draws the Ore Recovery icon (original pixel art): a rock block with ore, a full moon and a regrowth arrow.
Usage: python3 tools/gen_icon.py <out_dir>  -> icon_400.png, ore_recovery.png (128, for the mod list)"""
import random, sys, math
from PIL import Image, ImageDraw
N = 40; SC = 10
rnd = random.Random(7)
img = Image.new("RGBA", (N, N), (0, 0, 0, 0))
px = img.load()
# night sky background with rounded corners
for y in range(N):
    for x in range(N):
        t = y / N
        px[x, y] = (int(18 + 20 * t), int(22 + 18 * t), int(48 + 30 * t), 255)
for _ in range(14):
    px[rnd.randrange(N), rnd.randrange(0, 14)] = (200, 210, 255, 255)
# full moon
cx, cy, r = 32, 6, 4.6
for y in range(N):
    for x in range(N):
        d = math.hypot(x - cx + .5, y - cy + .5)
        if d < r:
            shade = 235 - int(25 * ((x - cx) + (y - cy)) / r)
            px[x, y] = (shade, shade, int(shade * .85), 255)
for (x, y) in [(31, 5), (33, 8), (30, 7)]:
    px[x, y] = (190, 190, 165, 255)
# rock block: flat front face with a 1px darker rim
bx0, by0, bs = 4, 9, 27
for y in range(by0, by0 + bs):
    for x in range(bx0, bx0 + bs):
        v = 118 + rnd.randint(-13, 13)
        if x in (bx0, bx0 + bs - 1) or y in (by0, by0 + bs - 1):
            v = 70
        px[x, y] = (v, v, v + 5, 255)
def cluster(cx, cy, col, hi, lo, shape):
    for i, row in enumerate(shape):
        for j, ch in enumerate(row):
            if ch == ".": continue
            c = {"o": col, "h": hi, "l": lo}[ch]
            px[cx + j, cy + i] = c + (255,)
cluster(7, 12, (240, 196, 40), (255, 244, 150), (170, 120, 20), ["hoo.", "ooll", ".ool", "..l."])  # gold
cluster(19, 12, (70, 225, 225), (200, 255, 255), (20, 140, 150), [".ho.", "hool", "ool.", ".l.."])  # diamond
cluster(8, 22, (225, 35, 35), (255, 140, 130), (130, 10, 10), ["hoo.", "oolo", ".oll", "..l."])    # redstone
cluster(15, 30, (45, 45, 50), (100, 100, 108), (20, 20, 22), ["hoo", "ool"])                         # coal
cluster(20, 19, (215, 165, 125), (245, 215, 180), (150, 100, 70), ["ho.", "ool", ".l."])            # iron
# regrowth arrow: thick green ring (270 deg) with a head, dark outline, bottom-right
ccx, ccy, rr = 29.5, 30.5, 6.2
ring = set()
for y in range(N):
    for x in range(N):
        d = math.hypot(x + .5 - ccx, y + .5 - ccy)
        ang = math.degrees(math.atan2(y + .5 - ccy, x + .5 - ccx)) % 360
        if rr - 1.6 <= d <= rr + 1.0 and not (272 <= ang <= 350):
            ring.add((x, y))
head = set()
hx, hy = 29, 24  # head on the top end of the ring, pointing right (clockwise)
for dy in range(-3, 4):
    for dx in range(0, 4 - abs(dy)):
        head.add((hx + dx, hy + dy))
shape = ring | head
for (x, y) in shape:  # outline
    for ox, oy in [(-1,0),(1,0),(0,-1),(0,1)]:
        q = (x + ox, y + oy)
        if q not in shape and 0 <= q[0] < N and 0 <= q[1] < N:
            px[q] = (10, 40, 18, 255)
for (x, y) in shape:
    if 0 <= x < N and 0 <= y < N:
        g = 225 if y < ccy else 190
        px[x, y] = (70, g, 100, 255)
big = img.resize((N * SC, N * SC), Image.NEAREST)
# rounded corners
mask = Image.new("L", big.size, 0)
ImageDraw.Draw(mask).rounded_rectangle((0, 0, big.width - 1, big.height - 1), radius=48, fill=255)
big.putalpha(mask)
out = sys.argv[1] if len(sys.argv) > 1 else "."
big.save(f"{out}/icon_400.png")
img.resize((128, 128), Image.NEAREST).save(f"{out}/ore_recovery.png")
