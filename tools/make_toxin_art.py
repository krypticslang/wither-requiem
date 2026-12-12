"""Pixel art for the ghost abilities' effects. One palette per ability, five tones each. Everything is drawn by code.
Run: python3 -I tools/make_toxin_art.py"""
import math, os, shutil, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import pixel_png as png

def hx(s, a=255): return tuple(int(s[i:i+2], 16) for i in (0, 2, 4)) + (a,)
GREEN = dict(O=hx('235C26'), D=hx('4EA94A'), L=hx('93EB65'), H=hx('EEFFDB'), E=hx('12301A'))
ORANGE = dict(O=hx('9B461D'), D=hx('D86A20'), L=hx('FFAE3E'), H=hx('FFF3BD'), E=hx('5A2410'))
PURPLE = dict(O=hx('342347'), D=hx('9263AB'), L=hx('CAABFA'), H=hx('F5E8FF'), E=hx('1D1229'))
BLUE = dict(O=hx('2B3A78'), D=hx('6C84CE'), L=hx('A8BDF5'), H=hx('F0F5FF'), E=hx('161E40'))
CLEAR = (0, 0, 0, 0)
ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'src', 'main', 'resources', 'assets', 'witherrequiem')
TEX = os.path.join(ROOT, 'textures')

def canvas(w, h): return [[CLEAR] * w for _ in range(h)]
def save(path, px):
    full = os.path.join(TEX, path); os.makedirs(os.path.dirname(full), exist_ok=True)
    png.write(full, len(px[0]), len(px), px); print('wrote', path)
def art(rows, pal):
    for r in rows: assert len(r) == len(rows[0]), (r, len(r))
    return [[pal.get(c, CLEAR) for c in r] for r in rows]
def stack(frames): return [row for f in frames for row in f]

# ---- ground ring (32x32, 3 frames: the dashes turn a little each frame) --------------------------------------------------
def ring(frame):
    f = canvas(32, 32)
    for y in range(32):
        for x in range(32):
            dx, dy = x + .5 - 16, y + .5 - 16; d = math.hypot(dx, dy); a = (math.atan2(dy, dx) + math.pi) / (2 * math.pi)
            seg = (int(a * 24) + frame) % 3
            if 14.4 <= d < 15.6: f[y][x] = GREEN['D']
            elif 13.2 <= d < 14.4 and seg != 2: f[y][x] = GREEN['L']
    for cx, cy, ox, oy in ((16, 3, 0, 1), (16, 28, 0, -1), (3, 16, 1, 0), (28, 16, -1, 0)):
        for k in range(4):
            for j in range(-(3 - k), 4 - k):
                x, y = (cx + j, cy + k * oy) if ox == 0 else (cx + k * ox, cy + j)
                if 0 <= x < 32 and 0 <= y < 32: f[y][x] = GREEN['H'] if k == 3 else GREEN['L']
    return f
save('effect/toxin_ring.png', stack([ring(i) for i in range(3)]))

# ---- impact zone (128x128, 3 frames): rim, eight inward marks, an inner ring and a faint dotted fill so the AREA reads -----
def zone(frame):
    S = 128; c = S / 2; f = canvas(S, S)
    for y in range(S):
        for x in range(S):
            dx, dy = x + .5 - c, y + .5 - c; d = math.hypot(dx, dy); a = (math.atan2(dy, dx) + math.pi) / (2 * math.pi)
            if 61 <= d < 63.2: f[y][x] = GREEN['D']
            elif 58.2 <= d < 61 and (int(a * 48) + frame) % 3 != 2: f[y][x] = GREEN['L']
    return f
save('effect/toxin_zone.png', stack([zone(i) for i in range(3)]))

# ---- falling arrow (8x9, 3 frames: a glint slides down the shaft) -------------------------------------------------------
ARROW = ["..OHLO..", "..OLLO..", "..OLLO..", "..OLDO..", "OOOLLDOO", "OHLLLLDO", ".OLLLLO.", "..OLDO..", "...OO..."]
def arrow(frame):
    rows = [list(r) for r in ARROW]
    for i in range(4):
        rows[i] = [('H' if (ch in 'LH' and i == frame + 0) else ('L' if ch == 'H' and i != 0 else ch)) for ch in rows[i]]
    return art([''.join(r) for r in rows], GREEN)
save('effect/toxin_arrow.png', stack([arrow(i) for i in range(3)]))

# ---- aiming reticle (32x32, 2 frames): four big notched arrow heads, like the first version, breathing in and out ----------
HEAD = ["OO........OO", "OLOO....OOLO", ".OLLOOOOLLO.", "..OLLLLLLO..", "...OLLLLO...", "....OLLO....", ".....OO....."]
def reticle(inset):
    f = canvas(32, 32)
    pal = {'O': GREEN['O'], 'L': GREEN['L'], 'H': GREEN['H']}
    def put(x, y, ch):
        if 0 <= x < 32 and 0 <= y < 32 and ch != '.': f[y][x] = pal[ch]
    for r, row in enumerate(HEAD):
        for c, ch in enumerate(row):
            hi = 'H' if ch == 'L' and r == 2 and 3 <= c <= 8 else ch
            put(10 + c, inset + r, hi); put(10 + c, 31 - inset - r, hi)
            put(inset + r, 10 + c, hi); put(31 - inset - r, 10 + c, hi)
    return f
save('effect/toxin_reticle.png', stack([reticle(0), reticle(2)]))

# ---- skull (16x16) and its own pointer sheet (9x6, 4 frames) -------------------------------------------------------------
save('effect/toxin_skull.png', art([
    "................", ".....OOOOOO.....", "...OOLLHHLLOO...", "..OLLLLHLLLLDO..", "..OLLLLLLLLLDO..", ".OLLLLLLLLLLLDO.",
    ".OLEEELLLLEEELO.", ".OLEEEELLEEEEDO.", ".OLEEEELLEEEEDO.", ".OLLEEL..LEELDO.", "..OLLLLLLLLLDO..", "...OLOLOLOLDO...",
    "....OOOOOOOO....", "................", "................", "................"], GREEN))
POINTER = ["OOOOOOOOO", "OLLLLLLLO", ".OLLLLLO.", "..OLLLO..", "...OLO...", "....O...."]
def pointer(frame):
    rows = [list(r) for r in POINTER]
    spots = [(1, 2), (1, 5), (2, 3), (3, 3)]
    y, x = spots[frame]
    rows[y][x] = 'H'; rows[y][x + 1] = 'H' if rows[y][x + 1] == 'L' else rows[y][x + 1]
    return art([''.join(r) for r in rows], GREEN)
save('effect/toxin_pointer.png', stack([pointer(i) for i in range(4)]))

# ---- thrown orb (16x16, 4 frames) ---------------------------------------------------------------------------------------
def orb(frame):
    f = canvas(16, 16)
    for y in range(16):
        for x in range(16):
            d = math.hypot(x + .5 - 8, y + .5 - 8)
            if d < 3.4: f[y][x] = GREEN['H'] if d < 1.6 else GREEN['L']
            elif d < 5.4: f[y][x] = GREEN['L'] if d < 4.4 else GREEN['D']
            elif d < 6.4: f[y][x] = GREEN['O']
    for k in range(4):                                       # little tendrils that swap places every frame
        a = (k * 90 + frame * 45) * math.pi / 180
        for r in (6.9, 7.6):
            x, y = int(8 + r * math.cos(a)), int(8 + r * math.sin(a))
            if 0 <= x < 16 and 0 <= y < 16: f[y][x] = GREEN['D']
    a = frame * math.pi / 2                                  # a glint orbits the orb
    f[int(8 + 3.6 * math.sin(a))][int(8 + 3.6 * math.cos(a))] = GREEN['H']
    return f
save('effect/toxin_orb.png', stack([orb(i) for i in range(4)]))


# ---- orbiting shield (14x14, 3 frames: a glint sweeps across) --------------------------------------------------------------
w, h, icon = png.read(os.path.join(TEX, 'gui', 'ability', 'dead_hard.png'))
def shield(frame):
    f = [[icon[y + 2][x + 2] for x in range(14)] for y in range(14)]
    for y in range(14):
        for x in range(14):
            if f[y][x][3] and (x + y) in (5 + 4 * frame, 6 + 4 * frame) and f[y][x][:3] != ORANGE['O'][:3]: f[y][x] = ORANGE['H']
    return f
save('effect/shield.png', stack([shield(i) for i in range(3)]))

# ---- the status-effect icons now match the ability bar --------------------------------------------------------------------
for src, dst in (('dead_hard', 'fortified'), ('decoy', 'no_target'), ('neuralized', 'neuralized')):
    shutil.copyfile(os.path.join(TEX, 'gui', 'ability', src + '.png'), os.path.join(TEX, 'mob_effect', dst + '.png')); print('icon', dst)

# ---- particles: 8x8, 4 frames each ------------------------------------------------------------------------------------------
def blob(pal, radii, ragged=0):
    out = []
    for fr, r in enumerate(radii):
        f = canvas(8, 8)
        for y in range(8):
            for x in range(8):
                d = math.hypot(x + .5 - 4, y + .5 - 4) + ragged * (((x * 7 + y * 13 + fr * 5) % 5) - 2) * .22
                if d < r - 1.6: f[y][x] = pal['H'] if d < r - 2.4 else pal['L']
                elif d < r - .6: f[y][x] = pal['L']
                elif d < r + .3: f[y][x] = pal['D']
        out.append(f)
    return out
def star(pal, sizes):
    out = []
    for s in sizes:
        f = canvas(8, 8)
        for k in range(-s, s + 1):
            for (x, y) in ((4 + k, 3), (4 + k, 4), (3, 4 + k), (4, 4 + k)):
                if 0 <= x < 8 and 0 <= y < 8: f[y][x] = pal['L'] if abs(k) > 0 else pal['H']
        f[3][3] = f[3][4] = f[4][3] = f[4][4] = pal['H']
        if s >= 2:
            for x, y in ((2, 2), (5, 2), (2, 5), (5, 5)): f[y][x] = pal['D']
        out.append(f)
    return out
def drip(pal):
    base = ["...O....", "..OLO...", "..OLO...", ".OLLLO..", ".OLHLO..", ".OLLLO..", "..OOO...", "........"]
    out = []
    for fr in range(4):
        rows = [list(r) for r in base]
        if fr % 2: rows[4][3] = 'L'; rows[3][3] = 'H'
        if fr == 3: rows[0][3] = '.'; rows[7][3] = '.'
        out.append(art([''.join(r) for r in rows], {'O': pal['O'], 'L': pal['L'], 'H': pal['H']}))
    return out
def wisp(pal):
    shapes = [["........", "...OOO..", "..OLLLO.", ".OLHLLO.", ".OLLLO..", "..OLO...", "...O....", "........"],
              ["........", "..OOO...", ".OLLLO..", ".OLHLLO.", "..OLLLO.", "...OLO..", "....O...", "........"],
              ["........", "...OO...", "..OLLO..", ".OLHLLO.", ".OLLLLO.", "..OLLO..", "...OO...", "........"],
              ["........", "........", "..OLLO..", "..OLHO..", "..OLLO..", "...OO...", "........", "........"]]
    return [art(s, {'O': pal['D'], 'L': pal['L'], 'H': pal['H']}) for s in shapes]
def particles(name, frames):
    for i, fr in enumerate(frames): save(f'particle/{name}_{i}.png', fr)
particles('toxin_spore', blob(GREEN, [2.6, 3.4, 3.9, 2.8]))
particles('toxin_drip', drip(GREEN))
particles('toxin_burst', blob(GREEN, [3.0, 3.8, 4.2, 3.6], ragged=1))
particles('shield_spark', star(ORANGE, [3, 2, 2, 1]))
particles('spirit_wisp', wisp(PURPLE))
particles('decoy_puff', blob(BLUE, [3.0, 3.8, 4.2, 3.4], ragged=1))
pdir = os.path.join(ROOT, 'particles'); os.makedirs(pdir, exist_ok=True)
import json
for n in ('toxin_spore', 'toxin_drip', 'toxin_burst', 'shield_spark', 'spirit_wisp', 'decoy_puff'):
    json.dump({'textures': [f'witherrequiem:{n}_{i}' for i in range(4)]}, open(os.path.join(pdir, n + '.json'), 'w'))
print('particle descriptions written')

# ---- animated hearts: same layout as the vanilla icon sheet so the game can swap them in place. ----------------------------
# Three frames, 90 px apart: the game picks the frame from the clock. Fortified shimmers, the toxic ones bubble.
HEART = ["..OO.OO..", ".OHHOLLO.", "OHLLLLLLO", "OLLLLLLLO", "OLLLEELDO", ".OLLLLDO.", "..OLLDO..", "...ODO...", "....O...."]
HEART2 = ["..OO.OO..", ".OHHOLLO.", "OHLLLLLLO", "OLLHHHLLO", "OLLHLHLDO", ".OLLHLDO.", "..OLLDO..", "...ODO...", "....O...."]
def build(art, pal, blink_pal, frame, kind):
    def one(half, blink):
        p = blink_pal if blink else pal
        g = [[p[ch] if ch != '.' else CLEAR for ch in row] for row in art]
        if kind == 'shine' and frame < 2:                 # a pale band sweeps across the heart
            band = 3 + 3 * frame
            for y in range(9):
                for x in range(9):
                    if g[y][x] != CLEAR and art[y][x] in 'LD' and abs((x + y) - band - 2) < 1: g[y][x] = p['H']
        if kind == 'bubble':                              # a bubble rises inside the heart
            spots = [(3, 5), (4, 3), None][frame]
            if spots and art[spots[1]][spots[0]] in 'LDE': g[spots[1]][spots[0]] = p['H']
        return [[g[y][x] if not (half and x > 4) else CLEAR for x in range(9)] for y in range(9)]
    return one
def sheet_for(art, pal, blink_pal, kind):
    sh = canvas(256, 256)
    for f in range(3):
        one = build(art, pal, blink_pal, f, kind)
        for v in (0, 45):
            for i, (half, blink) in enumerate(((False, False), (True, False), (False, True), (True, True))):
                hh = one(half, blink)
                for y in range(9):
                    for x in range(9): sh[v + 90 * f + y][52 + 9 * i + x] = hh[y][x]
    return sh
G = {'O': GREEN['O'], 'H': GREEN['H'], 'L': GREEN['L'], 'D': GREEN['D'], 'E': GREEN['D']}
GB = {'O': hx('7BA66F'), 'H': hx('FFFFFF'), 'L': hx('EEFFDB'), 'D': hx('B8E8A0'), 'E': hx('B8E8A0')}
O2 = {'O': ORANGE['O'], 'H': ORANGE['H'], 'L': ORANGE['L'], 'D': ORANGE['D']}
OB = {'O': hx('C98A4A'), 'H': hx('FFFFFF'), 'L': hx('FFF3BD'), 'D': hx('FFD58A')}
save('gui/toxin_icons.png', sheet_for(HEART, G, GB, 'bubble'))
save('gui/fortified_icons.png', sheet_for(HEART2, O2, OB, 'shine'))

# ---- angular aim marks (replace the reticle, skull and pointer above): bright rim, deeper see-through fill ----------------
RIM, FILL, GLINT = GREEN['L'], GREEN['D'][:3] + (215,), GREEN['H']
def inside(x, y, poly):
    hit = False
    for i, (x1, y1) in enumerate(poly):
        x2, y2 = poly[(i + 1) % len(poly)]
        if (y1 > y) != (y2 > y) and x < (x2 - x1) * (y - y1) / (y2 - y1) + x1: hit = not hit
    return hit
def shape(w, h, polys, holes=(), rim=1):
    solid = [[any(inside(x + .5, y + .5, p) for p in polys) and not any(inside(x + .5, y + .5, q) for q in holes) for x in range(w)] for y in range(h)]
    def on(x, y): return 0 <= x < w and 0 <= y < h and solid[y][x]
    f = canvas(w, h)
    for y in range(h):
        for x in range(w):
            if on(x, y): f[y][x] = FILL if all(on(x + i, y + j) for i in range(-rim, rim + 1) for j in range(-rim, rim + 1) if abs(i) + abs(j) <= rim) else RIM
    return f
def darts(push):   # four swept arrow heads, each with its tip toward the middle
    one = [(24, 18 - push), (9, 3 - push), (24, 9 - push), (39, 3 - push)]
    turn = lambda p, k: p if k == 0 else turn((48 - p[1], p[0]), k - 1)
    return shape(48, 48, [[turn(p, k) for p in one] for k in range(4)], rim=2)
save('effect/toxin_reticle.png', stack([darts(0), darts(2)]))
SKULL_OUT = [(7, 0), (25, 0), (32, 9), (30, 20), (24, 22), (24, 31), (8, 31), (8, 22), (2, 20), (0, 9)]
SKULL_HOLES = [[(5, 8), (7, 6), (14, 12), (12, 14)], [(27, 8), (25, 6), (18, 12), (20, 14)],
               [(12, 22), (14, 22), (14, 28), (12, 28)], [(18, 22), (20, 22), (20, 28), (18, 28)]]
save('effect/toxin_skull.png', shape(32, 32, [SKULL_OUT], SKULL_HOLES, rim=2))
def chevron(glint):
    f = shape(24, 12, [[(0, 0), (12, 5), (24, 0), (12, 12)]], rim=1)
    for y in range(12):
        for x in range(24):
            if f[y][x] == FILL and abs(x - (3 + glint * 6)) < 2: f[y][x] = GLINT
    return f
save('effect/toxin_pointer.png', stack([chevron(i) for i in range(4)]))

# ---- fine-grained skull and pointer (replace the two above): many small pixels, so they read sharp ------------------------
def scaled(poly, k): return [(x * k, y * k) for x, y in poly]
def edged(f, colour):   # a thin dark line around the shape keeps it crisp over bright ground
    h, w = len(f), len(f[0])
    def on(x, y): return 0 <= x < w and 0 <= y < h and f[y][x] != CLEAR
    return [[f[y][x] if f[y][x] != CLEAR else (colour if any(on(x + i, y + j) for i, j in ((1, 0), (-1, 0), (0, 1), (0, -1))) else CLEAR) for x in range(w)] for y in range(h)]
def pad(f, n=1): return [[CLEAR] * (len(f[0]) + 2 * n) for _ in range(n)] + [[CLEAR] * n + row + [CLEAR] * n for row in f] + [[CLEAR] * (len(f[0]) + 2 * n) for _ in range(n)]
save('effect/toxin_skull.png', edged(pad(shape(62, 62, [scaled(SKULL_OUT, 62 / 32)], [scaled(q, 62 / 32) for q in SKULL_HOLES], rim=2)), GREEN['O']))
def fine_chevron(glint):
    f = shape(46, 22, [[(0, 0), (23, 9), (46, 0), (23, 22)]], rim=2)
    for y in range(22):
        for x in range(46):
            if f[y][x] == FILL and abs(x - (6 + glint * 11)) < 2: f[y][x] = GLINT
    return edged(pad(f), GREEN['O'])
save('effect/toxin_pointer.png', stack([fine_chevron(i) for i in range(4)]))

# ---- selection marks: white and grey, tinted in code with the colour of the armed ability -----------------------------------
RIM, FILL, GLINT = hx('FFFFFF'), hx('A8A8A8', 225), hx('FFFFFF')
save('effect/mark_floor.png', darts(0))
save('effect/mark_chevron.png', chevron(-3))
