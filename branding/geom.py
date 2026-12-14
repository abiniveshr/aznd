#!/usr/bin/env python3
"""aznd logo / wordmark: parametric geometry, SVG + PNG generator.
Standalone: needs only pycairo or cairocffi, and Pillow.
Usage: python3 geom.py [--repo REPO_ROOT]   (default: the repo this file lives in, i.e. parent of branding/)
Every diagonal edge is exactly ANGLE degrees, verticals 90, horizontals 0.
"""
import math, os, sys
try:
    import cairocffi as cairo
except ImportError:
    import cairo
from PIL import Image

# ---- parameters -------------------------------------------------------
ANGLE = 30.0           # the one slant angle (degrees)
W     = 278.4          # stroke weight: perpendicular arm thickness == stem/bar width
HW    = 623.0          # chevron outer tip half-width (tip x to chevron axis)
BAR   = 611.0          # axis to outer edge of a stem (a, d: right; n: left)
YU    = 366.0          # outer apex of upper chevron / x-height line
DELTA = 743.0          # upper -> lower chevron spacing
YB    = 1634.0         # baseline (body band YU..YB is centred on y=1000)
YTOP  = 319.0          # d ascender top
# chevron axes in the 6400x2000 banner (a is placed so L/R margins are equal)
XZ, XN, XD = 2577.5, 4047.0, 5313.0
XA = 6400 - (XD + BAR) + HW
# ---- derived ----------------------------------------------------------
M  = math.tan(math.radians(ANGLE))
T  = W / math.cos(math.radians(ANGLE))      # vertical thickness of an arm
YL = YU + DELTA

def chev(X, Y):
    return [(X-HW, Y+M*HW), (X-HW+W, Y+M*HW+T/2), (X, Y+T), (X+HW-W, Y+M*HW+T/2), (X+HW, Y+M*HW), (X, Y)]

def glyph_a(X):
    XR = X + BAR
    return [(XR, YU+M*BAR), (X, YU), (X-HW, YU+M*HW), (X-HW+W, YU+M*HW+T/2), (X, YU+T),
            (XR-W, YU+T+M*(XR-W-X)), (XR-W, YL+M*(XR-W-X)), (X, YL), (X-HW, YL+M*HW),
            (X-HW+W, YL+M*HW+T/2), (X, YL+T), (X+(YB-YL-T)/M, YB), (XR, YB)]

def glyph_n(X):
    XL = X - BAR
    return [(XL, YB), (XL, YU+M*BAR), (X, YU), (X+HW, YU+M*HW), (X+HW-W, YU+M*HW+T/2),
            (X, YU+T), (XL+W, YU+T+M*(X-XL-W)), (XL+W, YB)]

def glyph_d(X):
    XR = X + BAR
    return [(X-HW, YL+M*HW), (X-HW+W, YL+M*HW+T/2), (X, YL+T), (X+(YB-YL-T)/M, YB), (XR, YB),
            (XR, YTOP), (XR-W, YTOP), (XR-W, YL+M*(XR-W-X)), (X, YL)]

def banner_polys():
    return [glyph_a(XA), chev(XZ, YU), chev(XZ, YL), glyph_n(XN), glyph_d(XD)]

def logo_polys():
    X = 1000 - (BAR - HW) / 2          # bbox centred: x in [X-HW, X+BAR]
    return [glyph_a(X)]                # y already centred (YU..YB centre = 1000)

# ---- output -----------------------------------------------------------
def svg(polys, w, h, title):
    d = ' '.join('M' + ' L'.join('%.3f,%.3f' % p for p in poly) + ' Z' for poly in polys)
    return ('<svg xmlns="http://www.w3.org/2000/svg" width="%d" height="%d" viewBox="0 0 %d %d">\n'
            '  <title>%s</title>\n  <rect width="%d" height="%d" fill="#FFFFFF"/>\n'
            '  <path fill="#000000" fill-rule="nonzero" d="%s"/>\n</svg>\n' % (w, h, w, h, title, w, h, d))

def render(polys, w, h, tx=0.0, ty=0.0, s=1.0):
    """returns bytes of an A8 coverage mask (stride==w)"""
    sf = cairo.ImageSurface(cairo.FORMAT_A8, w, h); c = cairo.Context(sf)
    c.set_antialias(cairo.ANTIALIAS_BEST)
    for poly in polys:
        c.move_to(poly[0][0]*s+tx, poly[0][1]*s+ty)
        for x, y in poly[1:]: c.line_to(x*s+tx, y*s+ty)
        c.close_path()
    c.set_source_rgba(0, 0, 0, 1); c.fill(); sf.flush()
    st = sf.get_stride(); buf = bytes(sf.get_data())
    return b''.join(buf[r*st:r*st+w] for r in range(h))

def raster(polys, w, h):
    cov = render(polys, w, h)
    return Image.frombytes('L', (w, h), bytes(255 - v for v in cov))

def main():
    here = os.path.dirname(os.path.abspath(__file__))
    repo = os.path.dirname(here)
    if '--repo' in sys.argv: repo = sys.argv[sys.argv.index('--repo') + 1]
    def P(*a): p = os.path.join(repo, *a); os.makedirs(os.path.dirname(p), exist_ok=True); return p
    lp, bp = logo_polys(), banner_polys()
    open(P('branding', 'logo.svg'), 'w').write(svg(lp, 2000, 2000, 'aznd logo'))
    open(P('branding', 'banner.svg'), 'w').write(svg(bp, 6400, 2000, 'aznd wordmark'))
    logo = raster(lp, 2000, 2000)
    logo.convert('RGB').save(P('android-app/composeApp/src/androidMain/res/drawable/logo.png'))
    raster(bp, 6400, 2000).save(P('banner.png'))
    logo.convert('RGB').resize((1024, 1024), Image.LANCZOS).save(P('iosApp/iosApp/Assets.xcassets/AppIcon.appiconset/AppIcon-1024.png'))
    logo.convert('RGB').resize((512, 512), Image.LANCZOS).convert('RGBA').save(P('android-app/androidApp/src/main/ic_launcher-playstore.png'))
    print('written under', repo)

if __name__ == '__main__':
    main()
