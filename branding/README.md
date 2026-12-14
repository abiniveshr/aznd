# aznd branding masters
Logo and wordmark are generated from `geom.py` with exact lines (no traced pixels). `logo.svg` (2000x2000) and `banner.svg` (6400x2000) are the SVG masters.
Parameters: every diagonal edge is 30.000 deg (verticals 90, horizontals 0); stroke weight 278.4 px everywhere (arm thickness measured perpendicular = stem/bar width; 321.47 px vertical); chevron outer tip half-width 623; stem offset from chevron axis 611.
Metrics (banner frame): upper apex y=366, chevron spacing 743, baseline y=1634 (body band centred on y=1000), d ascender top y=319; axes x: a 1099, z 2577.5, n 4047, d 5313 (L/R margins 476).
Regenerate the SVGs, logo.png, banner.png, AppIcon-1024.png and ic_launcher-playstore.png (needs pycairo or cairocffi + Pillow): `python3 branding/geom.py`. The Android mipmap webps (plates/shadows untouched, mark redrawn at each file's scale) are not produced by this script.
