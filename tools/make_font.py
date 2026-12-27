"""Draws the Nova typeface: one line of even width, bent into softly squared letters. Usage: make_font.py <folder>"""
import math, struct, sys, os

CAP, XH, ASC, DSC = 700, 510, 740, -190

def bend(points, closed=False):
    """A path of (x, y[, radius]) corners, as short straight pieces."""
    n, out = len(points), []
    for i, p in enumerate(points):
        x, y, r = (*p, 0)[:3]
        if r == 0 or (not closed and i in (0, n - 1)): out.append((x, y, 1)); continue
        ax, ay = points[i - 1][:2]; bx, by = points[(i + 1) % n][:2]
        la, lb = math.hypot(ax - x, ay - y), math.hypot(bx - x, by - y)
        ua, ub = ((ax - x) / la, (ay - y) / la), ((bx - x) / lb, (by - y) / lb)
        half = math.acos(max(-1, min(1, ua[0] * ub[0] + ua[1] * ub[1]))) / 2
        t = min(r / math.tan(half), la * (0.5 if len((*points[i - 1], 0)[:3]) and (*points[i - 1], 0)[2] else 1), lb * (0.5 if (*points[(i + 1) % n], 0)[2] else 1))
        s, e = (x + ua[0] * t, y + ua[1] * t), (x + ub[0] * t, y + ub[1] * t)
        # Slightly squarer than a circle, which is what gives the letters their character.
        k = 0.60; c1 = (s[0] + (x - s[0]) * k, s[1] + (y - s[1]) * k); c2 = (e[0] + (x - e[0]) * k, e[1] + (y - e[1]) * k)
        for j in range(11):
            u = j / 10; v = 1 - u
            out.append(tuple(v**3 * s[m] + 3 * v * v * u * c1[m] + 3 * v * u * u * c2[m] + u**3 * e[m] for m in (0, 1)) + (0,))
    clean = []
    for p in out:
        if not clean or math.hypot(p[0] - clean[-1][0], p[1] - clean[-1][1]) > 0.8: clean.append(p)
    if closed and math.hypot(clean[0][0] - clean[-1][0], clean[0][1] - clean[-1][1]) < 0.8: clean.pop()
    return clean

def stroke(points, w, closed=False):
    p, n, h = bend(points, closed), 0, w / 2
    n = len(p); left, right = [], []
    for i in range(n):
        a = p[i - 1] if closed or i else None; b = p[(i + 1) % n] if closed or i < n - 1 else None
        d = []
        for q, s in ((a, 1), (b, -1)):
            if q: l = math.hypot(p[i][0] - q[0], p[i][1] - q[1]); d.append(((p[i][0] - q[0]) / l * s, (p[i][1] - q[1]) / l * s))
        if len(d) == 1: d *= 2
        n1, n2 = (-d[0][1], d[0][0]), (-d[1][1], d[1][0]); m = (n1[0] + n2[0], n1[1] + n2[1]); l2 = m[0]**2 + m[1]**2
        f = 2 * h / max(l2, 0.35); m = (m[0] * f, m[1] * f)
        left.append((p[i][0] + m[0], p[i][1] + m[1])); right.append((p[i][0] - m[0], p[i][1] - m[1]))
    return [left, right[::-1]] if closed else [left + right[::-1]]

def dot(x, y, r): return [[(x + r * math.cos(-i * math.pi / 14), y + r * math.sin(-i * math.pi / 14)) for i in range(28)]]

def area(c): return sum(c[i - 1][0] * c[i][1] - c[i][0] * c[i - 1][1] for i in range(len(c))) / 2

def letters(s):
    h = s / 2; b, C, X, A, D = h, CAP - h, XH - h, ASC, DSC + h
    W, w = 440 - s * 0.2, 372 - s * 0.2; R, r = 190, 168; m = (C + b) / 2; xm = X * 0.54; q = 150; dr = s * 0.68
    G = {}
    def g(ch, *paths, dots=(), lsb=64, rsb=None, width=None): G[ch] = (paths, dots, lsb, lsb if rsb is None else rsb, width)
    O = lambda x0, y0, x1, y1, rr: ("c", [(x0, y0, rr), (x0, y1, rr), (x1, y1, rr), (x1, y0, rr)])
    # capitals
    g("A", [(0, 0), (W * .42, C), (W * .60, C), (W * 1.02, 0)], [(W * .15, 195), (W * .87, 195)], lsb=30)
    g("B", [(0, m + 15), (W * .94, m + 15, 150), (W * .94, C, 150), (0, C), (0, b), (W, b, 160), (W, m + 15, 160), (0, m + 15)], rsb=50)
    g("C", [(W, C - q), (W, C, R), (0, C, R), (0, b, R), (W, b, R), (W, b + q)], lsb=54, rsb=48)
    g("D", ("c", [(0, b), (0, C), (W, C, R + 20), (W, b, R + 20)]), rsb=54)
    g("E", [(W * .86, C), (0, C), (0, b), (W * .86, b)], [(0, m + 10), (W * .76, m + 10)], rsb=42)
    g("F", [(W * .84, C), (0, C), (0, 0)], [(0, m), (W * .72, m)], rsb=34)
    g("G", [(W, C - q), (W, C, R), (0, C, R), (0, b, R), (W, b, R), (W, m - 10), (W * .52, m - 10)], lsb=54, rsb=54)
    g("H", [(0, 0), (0, CAP)], [(W, 0), (W, CAP)], [(0, m + 5), (W, m + 5)])
    g("I", [(0, 0), (0, CAP)], lsb=70)
    g("J", [(W * .72, CAP), (W * .72, b, R), (0, b, R), (0, b + 130)], lsb=36)
    g("K", [(0, 0), (0, CAP)], [(W * .96, CAP), (h, m - 20)], [(W * .26, m + 40), (W, 0)], rsb=30)
    g("L", [(0, CAP), (0, b), (W * .8, b)], rsb=34)
    g("M", [(0, 0), (0, C), (W * .22, C), (W * .62, 190), (W * 1.02, C), (W * 1.24, C), (W * 1.24, 0)])
    g("N", [(0, 0), (0, C), (W * .2, C), (W * .82, b), (W * 1.02, b), (W * 1.02, CAP)])
    g("O", O(0, b, W + 14, C, R + 10), lsb=54)
    g("P", [(0, 0), (0, C), (W, C, 180), (W, m - 35, 180), (0, m - 35)], rsb=42)
    g("Q", O(0, b, W + 14, C, R + 10), [(W * .62, 150), (W * 1.06, -30)], lsb=54)
    g("R", [(0, 0), (0, C), (W, C, 180), (W, m - 15, 180), (0, m - 15)], [(W * .5, m - 15), (W * 1.0, 0)], rsb=44)
    g("S", [(W, C - 125), (W, C, 165), (0, C, 165), (0, m + 8, 165), (W, m + 8, 165), (W, b, 165), (0, b, 165), (0, b + 125)], lsb=50)
    g("T", [(0, C), (W * 1.04, C)], [(W * .52, C), (W * .52, 0)], lsb=28)
    g("U", [(0, CAP), (0, b, R), (W, b, R), (W, CAP)], lsb=60)
    g("V", [(0, CAP), (W * .44, b), (W * .60, b), (W * 1.04, CAP)], lsb=28)
    g("W", [(0, CAP), (W * .30, b), (W * .42, b), (W * .72, C * .82), (W * 1.02, b), (W * 1.14, b), (W * 1.44, CAP)], lsb=30)
    g("X", [(0, CAP), (W, 0)], [(W, CAP), (0, 0)], lsb=30)
    g("Y", [(0, CAP), (W * .5, m - 25), (W, CAP)], [(W * .5, m - 20), (W * .5, 0)], lsb=26)
    g("Z", [(0, C), (W * .96, C), (0, b), (W * .98, b)], lsb=42)
    # small letters
    g("a", [(w * .06, X), (w, X, r), (w, 0)], [(w, xm), (0, xm, 118), (0, b, 118), (w, b)], lsb=46, rsb=60)
    g("b", [(0, A), (0, b), (w, b, r), (w, X, r), (0, X)], rsb=48)
    g("c", [(w * .96, X - 105), (w * .96, X, r), (0, X, r), (0, b, r), (w * .96, b, r), (w * .96, b + 105)], lsb=48, rsb=36)
    g("d", [(w, A), (w, b), (0, b, r), (0, X, r), (w, X)], lsb=48, rsb=62)
    g("e", [(0, xm - 12), (w, xm - 12), (w, X, r), (0, X, r), (0, b, r), (w * .94, b)], lsb=48, rsb=44)
    g("f", [(w * .72, ASC - h), (w * .22, ASC - h, r), (w * .22, 0)], [(0, X), (w * .66, X)], lsb=26, rsb=18)
    g("g", [(w, X), (0, X, r), (0, b, r), (w, b)], [(w, XH), (w, D, r), (w * .08, D)], lsb=48, rsb=62)
    g("h", [(0, A), (0, 0)], [(0, X), (w, X, r), (w, 0)], rsb=58)
    g("i", [(0, XH), (0, 0)], dots=[(0, 660, dr)], lsb=64)
    g("j", [(w * .26, XH), (w * .26, D, 130), (-w * .06, D)], dots=[(w * .26, 660, dr)], lsb=14, rsb=64)
    g("k", [(0, A), (0, 0)], [(w * .92, XH), (h, xm - 20)], [(w * .30, xm + 42), (w * .98, 0)], rsb=26)
    g("l", [(0, A), (0, b, 130), (w * .32, b)], rsb=24)
    g("m", [(0, 0), (0, X), (w * 1.62, X, r), (w * 1.62, 0)], [(w * .81, X), (w * .81, 0)], rsb=58)
    g("n", [(0, 0), (0, X), (w, X, r), (w, 0)], rsb=58)
    g("o", O(0, b, w + 8, X, r + 4), lsb=48)
    g("p", [(0, DSC), (0, X), (w, X, r), (w, b, r), (0, b)], rsb=48)
    g("q", [(w, DSC), (w, X), (0, X, r), (0, b, r), (w, b)], lsb=48, rsb=62)
    g("r", [(0, 0), (0, X), (w * .60, X)], rsb=16)
    g("s", [(w * .88, X - 78), (w * .88, X, 118), (0, X, 118), (0, X / 2 + h / 2 + 4, 118), (w * .88, X / 2 + h / 2 + 4, 118), (w * .88, b, 118), (0, b, 118), (0, b + 78)], lsb=42)
    g("t", [(w * .22, XH + 135), (w * .22, b, 140), (w * .74, b)], [(0, X), (w * .70, X)], lsb=24, rsb=26)
    g("u", [(0, XH), (0, b, r), (w, b), (w, XH)], lsb=58, rsb=62)
    g("v", [(0, XH), (w * .43, b), (w * .59, b), (w * 1.02, XH)], lsb=24)
    g("w", [(0, XH), (w * .30, b), (w * .42, b), (w * .72, X * .84), (w * 1.02, b), (w * 1.14, b), (w * 1.44, XH)], lsb=26)
    g("x", [(0, XH), (w * .94, 0)], [(w * .94, XH), (0, 0)], lsb=26)
    g("y", [(0, XH), (0, b, r), (w, b)], [(w, XH), (w, D, r), (w * .08, D)], lsb=58, rsb=62)
    g("z", [(0, X), (w * .86, X), (0, b), (w * .88, b)], lsb=38)
    # figures share one width, so a changing clock does not jump
    F = 392 - s * 0.2; N = F + 2 * 54 + s; f = lambda ch, *p: g(ch, *p, width=N)
    f("0", O(0, b, F, C, R)); f("1", [(F * .16, C - 120), (F * .56, C), (F * .56, 0)])
    f("2", [(0, C - 125), (0, C, 165), (F, C, 165), (F, m + 20, 165), (0, b + 8), (0, b), (F, b)])
    f("3", [(0, C - 115), (0, C, 160), (F * .97, C, 160), (F * .97, m + 18, 150), (F * .34, m + 18)], [(F * .34, m + 18), (F, m + 18, 160), (F, b, 160), (0, b, 160), (0, b + 115)])
    f("4", [(F * .76, 0), (F * .76, C), (F * .60, C), (0, b + 165), (F * 1.06, b + 165)])
    f("5", [(F * .94, C), (F * .06, C), (F * .02, m + 45), (F, m + 45, 175), (F, b, 175), (0, b, 175), (0, b + 110)])
    f("6", [(F * .96, C - 105), (F * .96, C, 175), (0, C, 175), (0, b, 175), (F, b, 175), (F, m + 45, 175), (0, m + 45)])
    f("7", [(0, C), (F, C), (F * .34, 0)])
    f("8", O(F * .04, m + 12, F * .96, C, 150), O(0, b, F, m + 12, 155))
    f("9", [(F * .04, b + 105), (F * .04, b, 175), (F, b, 175), (F, C, 175), (0, C, 175), (0, m - 45, 175), (F, m - 45)])
    # signs
    g(" ", width=250); g("\u00a0", width=250)
    g(".", dots=[(0, dr, dr)], lsb=58); g(":", dots=[(0, dr, dr), (0, X - 40, dr)], lsb=62); g("·", dots=[(0, 300, dr)], lsb=60)
    g("…", dots=[(0, dr, dr), (190, dr, dr), (380, dr, dr)], lsb=58)
    comma = lambda y: [(24, y + 70), (-18, y - 92)]
    g(",", comma(22), lsb=46); g(";", comma(22), dots=[(8, X - 40, dr)], lsb=46)
    g("!", [(0, CAP), (0, 210)], dots=[(0, dr, dr)], lsb=66)
    g("?", [(0, C - 110), (0, C, 155), (w, C, 155), (w, m + 25, 150), (w * .48, m + 25, 90), (w * .48, 205)], dots=[(w * .48, dr, dr)], lsb=40)
    tick = lambda x: [(x, CAP + 10), (x, CAP - 185)]
    g("'", tick(0), lsb=56); g('"', tick(0), tick(150), lsb=56)
    up = lambda x: [(x + 34, CAP + 20), (x - 8, CAP - 145)]; dn = lambda x: [(x - 8, CAP + 20), (x + 34, CAP - 145)]
    g("’", up(0), lsb=46); g("‘", dn(0), lsb=46); g("”", up(0), up(145), lsb=46); g("“", dn(0), dn(145), lsb=46)
    g("-", [(0, 262), (230, 262)], lsb=52); g("–", [(0, 262), (400, 262)], lsb=40); g("—", [(0, 262), (700, 262)], lsb=40); g("_", [(0, -70), (440, -70)], lsb=0)
    g("(", [(150, ASC + 30), (0, ASC - 130, 260), (0, -20, 260), (150, -180)], lsb=52, rsb=26); g(")", [(0, ASC + 30), (150, ASC - 130, 260), (150, -20, 260), (0, -180)], lsb=26, rsb=52)
    g("[", [(140, ASC), (0, ASC), (0, -150), (140, -150)], lsb=70, rsb=30); g("]", [(0, ASC), (140, ASC), (140, -150), (0, -150)], lsb=30, rsb=70)
    g("{", [(170, ASC), (70, ASC, 70), (70, 300, 60), (0, 295), (70, 290, 60), (70, -150, 70), (170, -150)], lsb=40, rsb=26); g("}", [(0, ASC), (100, ASC, 70), (100, 300, 60), (170, 295), (100, 290, 60), (100, -150, 70), (0, -150)], lsb=26, rsb=40)
    g("/", [(0, -90), (300, ASC + 30)], lsb=20); g("\\", [(0, ASC + 30), (300, -90)], lsb=20); g("|", [(0, -180), (0, ASC + 40)], lsb=90)
    g("+", [(0, 300), (400, 300)], [(200, 100), (200, 500)], lsb=46); g("=", [(0, 390), (400, 390)], [(0, 210), (400, 210)], lsb=46); g("×", [(0, 130), (330, 460)], [(330, 130), (0, 460)], lsb=50)
    g("<", [(380, 530), (0, 300), (380, 70)], lsb=46); g(">", [(0, 530), (380, 300), (0, 70)], lsb=46); g("~", [(0, 250), (0, 350, 90), (205, 350, 90), (205, 250, 90), (410, 250, 90), (410, 350)], lsb=46)
    g("*", [(130, CAP + 10), (130, CAP - 250)], [(18, CAP - 55), (242, CAP - 185)], [(242, CAP - 55), (18, CAP - 185)], lsb=36); g("^", [(0, 400), (170, CAP), (340, 400)], lsb=40); g("`", [(0, CAP + 20), (90, CAP - 110)], lsb=46)
    g("°", O(0, CAP - 210, 190, C, 95), lsb=40)
    g("%", O(0, C - 230, 190, C, 90), O(390, b, 580, b + 230, 90), [(470, CAP), (110, 0)], lsb=44)
    g("#", [(110, 0), (190, CAP)], [(330, 0), (410, CAP)], [(0, 225), (500, 225)], [(20, 475), (520, 475)], lsb=30)
    g("$", [(W, C - 125), (W, C, 165), (0, C, 165), (0, m + 8, 165), (W, m + 8, 165), (W, b, 165), (0, b, 165), (0, b + 125)], [(W / 2, CAP + 95), (W / 2, C)], [(W / 2, b), (W / 2, -95)], lsb=50)
    g("&", [(W * 1.12, 0), (W * .16, m + 110), (W * .16, C, 130), (W * .82, C, 130), (W * .82, m + 90, 90), (0, m - 80, 90), (0, b, 160), (W * .92, b, 170), (W * 1.04, 330)], lsb=46, rsb=30)
    g("@", [(520, 170), (520, 470, 90), (250, 470, 110), (250, 170, 110), (520, 170)], [(520, 480), (520, 165, 60), (720, 165, 130), (720, 640, 230), (0, 640, 230), (0, -40, 230), (600, -40)], lsb=50)
    return G

KERN = {k: v for a, b, v in (("T", "acdegmnopqrsuvwxyz.,", -55), ("V", "aceogdq.,", -34), ("W", "aceogdq.,", -22), ("Y", "acdegmnopqrsuv.,", -52), ("L", "TVY'’”", -60), ("P", ".,aeo", -40), ("F", ".,aeo", -34), ("A", "TVYWv'’”", -34), ("r", ".,aceodgq", -22), ("f", ".,aceodgq", -14), ("y", ".,", -8), ("v", ".,", -36), ("w", ".,", -30), ("k", "eocadgq", -14), ("K", "eocadgqOCG", -20)) for k, v in (((a, c), v) for c in b)}

def build(path, name, weight, s):
    G = letters(s); order = [None] + sorted(G); glyphs, adv, lsbs = [], [], []
    for ch in order:
        if ch is None: cs, left, right, width = stroke([(40, 40), (40, 660), (400, 660), (400, 40)], 50, True), 60, 60, None
        else:
            paths, dots, left, right, width = G[ch]; cs = []
            for p in paths: cs += stroke(p[1], s, True) if p[0] == "c" else stroke(p, s)
            for d in dots: cs += dot(*d)
        fixed = []
        groups = []
        for c in cs: fixed.append([(round(x), round(y)) for x, y in c])
        if not fixed: glyphs.append(b""); adv.append(width); lsbs.append(0); continue
        x0, x1 = min(p[0] for c in fixed for p in c), max(p[0] for c in fixed for p in c)
        if width is None: dx, a = left - x0, x1 - x0 + left + right
        else: a = round(width); dx = round((a - (x1 - x0)) / 2) - x0
        fixed = [[(x + dx, y) for x, y in c] for c in fixed]
        # Outlines run clockwise; the inside of a closed ring runs the other way.
        done, i = [], 0
        rings = [p[0] == "c" for p in (G[ch][0] if ch else [("c",)])]
        for ring in rings:
            if ring:
                o, n = sorted(fixed[i:i + 2], key=lambda c: -abs(area(c))); i += 2
                done += [o if area(o) < 0 else o[::-1], n if area(n) > 0 else n[::-1]]
            else: done.append(fixed[i] if area(fixed[i]) < 0 else fixed[i][::-1]); i += 1
        done += [c if area(c) < 0 else c[::-1] for c in fixed[i:]]
        pts = [p for c in done for p in c]; xs, ys = [p[0] for p in pts], [p[1] for p in pts]
        ends, e = [], -1
        for c in done: e += len(c); ends.append(e)
        d = struct.pack(">hhhhh", len(done), min(xs), min(ys), max(xs), max(ys)) + struct.pack(f">{len(ends)}HH", *ends, 0)
        d += bytes([0x41] + [0x01] * (len(pts) - 1))
        for v in (xs, ys): d += struct.pack(f">{len(v)}h", *(v[k] - (v[k - 1] if k else 0) for k in range(len(v))))
        glyphs.append(d + b"\0" * (-len(d) % 4)); adv.append(round(a)); lsbs.append(min(xs))
    boxes = [struct.unpack(">hhhhh", g[:10]) for g in glyphs if g]; n = len(order)
    loca, off = [0], 0
    for x in glyphs: off += len(x); loca.append(off)
    codes = [ord(c) for c in order[1:]]; segs = []
    for i, c in enumerate(codes):
        if segs and segs[-1][1] == c - 1: segs[-1][1] = c
        else: segs.append([c, c, i + 1])
    segs.append([0xFFFF, 0xFFFF, 0]); k = len(segs); es = int(math.log2(k)); sr = 2 * 2**es
    sub = struct.pack(">HHHHHHH", 4, 16 + 8 * k, 0, 2 * k, sr, es, 2 * k - sr) + b"".join(struct.pack(">H", x[1]) for x in segs) + b"\0\0" + b"".join(struct.pack(">H", x[0]) for x in segs) + b"".join(struct.pack(">H", (x[2] - x[0]) & 0xFFFF if x[0] != 0xFFFF else 1) for x in segs) + b"\0\0" * k
    cmap = struct.pack(">HHHHI", 0, 1, 3, 1, 12) + sub
    pairs = sorted((order.index(a), order.index(b), v) for (a, b), v in KERN.items()); np = len(pairs); ek = int(math.log2(np)); sk = 6 * 2**ek
    kern = struct.pack(">HHHHHHHHH", 0, 1, 0, 14 + 6 * np, 1, np, sk, ek, 6 * np - sk) + b"".join(struct.pack(">HHh", *p) for p in pairs)
    top, bottom = 930, -250; full = f"Nova Line {name}"
    names = [(1, "Nova Line" if weight == 400 else full), (2, "Regular"), (3, full + " 1.0"), (4, full), (5, "Version 1.0"), (6, "NovaLine-" + name)]
    rec, data = b"", b""
    for i, t in names: e = t.encode("utf-16-be"); rec += struct.pack(">HHHHHH", 3, 1, 0x409, i, len(e), len(data)); data += e
    T = {"OS/2": struct.pack(">HhHHHhhhhhhhhhhh10sIIII4sHHHhhhHHIIhhHHH", 4, sum(adv) // n, weight, 5, 0, 650, 600, 0, 75, 650, 600, 0, 350, 50, 260, 0, bytes(10), 1, 0, 0, 0, b"NOVA", 0x40, min(codes), max(codes), top, bottom, 0, 960, 260, 1, 0, XH, CAP, 0, 32, 2),
        "cmap": cmap, "glyf": b"".join(glyphs), "head": struct.pack(">IIIIHHQQhhhhHHhhh", 0x10000, 0x10000, 0, 0x5F0F3CF5, 3, 1000, 3850000000, 3850000000, min(b[1] for b in boxes), min(b[2] for b in boxes), max(b[3] for b in boxes), max(b[4] for b in boxes), 0, 8, 2, 1, 0),
        "hhea": struct.pack(">IhhhHhhhhhhhhhhhH", 0x10000, top, bottom, 0, max(adv), min(lsbs), 0, max(b[3] for b in boxes), 1, 0, 0, 0, 0, 0, 0, 0, n), "hmtx": b"".join(struct.pack(">Hh", a, l) for a, l in zip(adv, lsbs)),
        "kern": kern, "loca": struct.pack(f">{len(loca)}I", *loca), "maxp": struct.pack(">IHHHHHHHHHHHHHH", 0x10000, n, max(len([0]) if not g else struct.unpack(">" + "H" * struct.unpack(">h", g[:2])[0], g[10:10 + 2 * struct.unpack(">h", g[:2])[0]])[-1] + 1 for g in glyphs), max(b[0] for b in boxes), 0, 0, 1, 0, 0, 0, 0, 0, 0, 0, 0),
        "name": struct.pack(">HHH", 0, len(names), 6 + len(rec)) + rec + data, "post": struct.pack(">IIhhIIIII", 0x30000, 0, -100, 50, 0, 0, 0, 0, 0)}
    total = lambda d: sum(struct.unpack(f">{(len(d) + 3) // 4}I", d + b"\0" * (-len(d) % 4))) & 0xFFFFFFFF
    k = len(T); e = int(math.log2(k)); out = struct.pack(">IHHHH", 0x10000, k, 16 * 2**e, e, 16 * k - 16 * 2**e); at = 12 + 16 * k; body = b""
    for t in sorted(T): d = T[t]; out += t.encode() + struct.pack(">III", total(d), at + len(body), len(d)); body += d + b"\0" * (-len(d) % 4)
    font = bytearray(out + body); hd = 12 + 16 * sorted(T).index("head"); pos = struct.unpack(">I", font[hd + 8:hd + 12])[0]
    font[pos + 8:pos + 12] = struct.pack(">I", (0xB1B0AFBA - total(bytes(font))) & 0xFFFFFFFF); open(path, "wb").write(font); return len(font)

if __name__ == "__main__":
    for name, weight, s in (("Light", 300, 50), ("Regular", 400, 68), ("Medium", 500, 88)):
        print(name, build(os.path.join(sys.argv[1], f"nova_{name.lower()}.ttf"), name, weight, s), "bytes")
