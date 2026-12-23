#!/bin/sh
# Makes the P4-13 hand-check clips from nothing but code (no third-party footage; desktop only, ffmpeg and Python 3 with Pillow):
#   cutout-check.mp4  10 s, 1080 x 1920, 30 fps, AAC tone. A flat green wall (#00B140) and one stylized person (head, neck, shoulders, arms) who
#                     sways left and right, with a white square on the wall that stays still (a check that only the person is kept).
#   cutout-leaves.mp4 10 s, same picture, but the person walks out of the shot at 4 s and does not come back (the gap rule: more than 0.3 s with
#                     nobody empties the frame).
#   cutout-empty.mp4  4 s, the wall and the square only (nobody in the shot: the "We couldn't find a person" card).
# A cartoon is a weak stand-in for the model: it may find it only in part. For the numbers that matter (the 98% checks) film one real 10 s clip of
# yourself or a friend in front of a plain wall, and use it instead (push it as cutout-check.mp4). Usage: make-cutout-check.sh <output dir>
set -eu
OUT="${1:?usage: make-cutout-check.sh <output dir>}"
mkdir -p "$OUT"
PY="$(mktemp)"
trap 'rm -f "$PY"' EXIT
cat > "$PY" <<'PYEOF'
import math, sys
from PIL import Image, ImageDraw
W, H, FPS = 1080, 1920, 30
kind, seconds = sys.argv[1], int(sys.argv[2])
WALL = (0x00, 0xB1, 0x40)
for frame in range(seconds * FPS):
    t = frame / FPS
    img = Image.new("RGB", (W, H), WALL)
    d = ImageDraw.Draw(img)
    d.rectangle((90, 120, 250, 280), fill=(255, 255, 255))  # a still marker on the wall
    present = kind == "person" or (kind == "leaves" and t < 4.0)
    if present:
        sway = 120 * math.sin(t * 1.3)
        cx = W / 2 + sway
        if kind == "leaves" and t > 2.5:
            cx += (t - 2.5) * 600  # walks right, out of the shot
        skin, shirt, hair = (224, 172, 140), (52, 86, 160), (40, 28, 24)
        d.ellipse((cx - 150, 560, cx + 150, 900), fill=skin)        # head
        d.pieslice((cx - 150, 540, cx + 150, 760), 180, 360, fill=hair)
        d.rectangle((cx - 55, 880, cx + 55, 1000), fill=skin)       # neck
        d.rounded_rectangle((cx - 330, 980, cx + 330, 1920), radius=140, fill=shirt)  # shoulders and torso
        d.line((cx - 300, 1100, cx - 420, 1500), fill=shirt, width=150)  # arms
        d.line((cx + 300, 1100, cx + 420, 1500), fill=shirt, width=150)
    sys.stdout.buffer.write(img.tobytes())
PYEOF
render() {  # name kind seconds
  python3 "$PY" "$2" "$3" | ffmpeg -y -loglevel error -f rawvideo -pix_fmt rgb24 -s 1080x1920 -r 30 -i - \
    -f lavfi -i "sine=frequency=440:sample_rate=48000" -t "$3" -c:v libx264 -preset medium -crf 20 -pix_fmt yuv420p -c:a aac -b:a 96k -shortest "$OUT/$1"
}
render cutout-check.mp4 person 10
render cutout-leaves.mp4 leaves 10
render cutout-empty.mp4 empty 4
echo "wrote $OUT/cutout-check.mp4 cutout-leaves.mp4 cutout-empty.mp4"
