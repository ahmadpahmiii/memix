#!/bin/bash
# The framing-check clip (P4-16): 1920 x 1080, 30 fps, 4 s, no sound. A 12 x 12 grid of 160 x 90 cells; each cell names its column (A to L) and its row (1 to 12), so a
# mirror, a turn or a crop reads at a glance (letters mirror too). An orange triangle in the top-left corner, a blue circle in the bottom-right. Desktop only (ffmpeg).
# usage: make-framing-check.sh <out.mp4>   then push it to files/debug-media/framing-check.mp4 (see engineer-hand-checks.md → P4-16)
set -e
OUT=${1:-framing-check.mp4}
FONT=/usr/share/fonts/truetype/dejavu/DejaVuSansMono-Bold.ttf
SYMBOLS=/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf
python3 - "$OUT" <<'PY'
import sys
out = sys.argv[1]
# A cell is 160 px: at font size 53 the monospace font is about 32 px a character, so five characters per cell; one line per grid row.
rows = ["".join(f"{chr(65 + c)}{r + 1}".ljust(5) for c in range(12)) for r in range(12)]
open(out + ".txt", "w").write("\n".join(rows))
PY
ffmpeg -v error -y -f lavfi -i "color=c=0x1c1c24:s=1920x1080:r=30:d=4" -vf "\
drawgrid=w=160:h=90:t=2:c=white@0.55,\
drawtext=textfile=$OUT.txt:fontfile=$FONT:fontsize=53:fontcolor=white@0.9:x=12:y=14:line_spacing=28,\
drawtext=text='▲':fontfile=$SYMBOLS:fontsize=170:fontcolor=0xE78E40:x=-5:y=-30,\
drawtext=text='●':fontfile=$SYMBOLS:fontsize=170:fontcolor=0x2BB3F3:x=1745:y=905" \
  -c:v libx264 -crf 12 -preset slow -pix_fmt yuv420p -r 30 -an "$OUT"
rm -f "$OUT.txt"
