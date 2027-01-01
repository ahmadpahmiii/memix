"""Report measurements only when both pinned runs covered the same journey."""
import json
import math
from pathlib import Path
import statistics
import sys

from prepare import REVISIONS

ITERATIONS = 10


def samples(values, positive=False):
    if not values or any(not math.isfinite(v) or (positive and v <= 0) for v in values):
        raise ValueError("Empty, non-finite or incomplete metric")
    return values


def read(path, api):
    data = json.loads(Path(path).read_text())
    build = data["context"]["build"]
    if build["version"]["sdk"] != api or not build["fingerprint"]:
        raise ValueError("Missing or unexpected Android build")
    result, = data["benchmarks"]
    if not result["className"].endswith(".EffectsBenchmark") or "motionToRetro" not in result["name"]:
        raise ValueError("Wrong benchmark")
    metrics = result["metrics"]
    if metrics["MemixDoneCount"]["runs"] != [1] * ITERATIONS:
        raise ValueError("Both sets of draws must complete in every iteration")
    rows = {}
    for tab in ("Motion", "Retro"):
        if metrics[f"Memix{tab}Count"]["runs"] != [1] * ITERATIONS:
            raise ValueError(f"Missing or duplicate {tab} samples")
        times = samples(metrics[f"Memix{tab}SumMs"]["runs"], positive=True)
        if len(times) != ITERATIONS:
            raise ValueError(f"Incomplete {tab} measurements")
        rows[tab + " intent to three draws (ms)"] = times
    frames = result["sampledMetrics"]["frameOverrunMs"]["runs"]
    if len(frames) != ITERATIONS:
        raise ValueError("Incomplete frame timing")
    rows["Full journey late frames per iteration (%)"] = [
        100 * sum(value > 0 for value in samples(run)) / len(run) for run in frames
    ]
    return build["fingerprint"], rows


def summary(values):
    p95 = sorted(values)[math.ceil(0.95 * len(values)) - 1]
    return f"{statistics.median(values):.2f} / {p95:.2f} / {max(values):.2f}"


if __name__ == "__main__":
    api_level = int(sys.argv[1])
    build_id, base = read(sys.argv[2], api_level)
    if len(sys.argv) == 4:
        other, candidate = read(sys.argv[3], api_level)
        if build_id != other:
            raise ValueError("Android builds differ. Do not compare these samples.")
        print("\n## PR #40 · Effects on physical Android\n")
        print("10 iterations each. Median / nearest-rank P95 / worst. P95 equals worst at n=10.\n")
        print(f"| Measurement | Base {REVISIONS['base'][:7]} | PR #40 {REVISIONS['pr40'][:7]} |")
        print("| --- | ---: | ---: |")
        for key, values in base.items():
            print(f"| {key} | {summary(values)} | {summary(candidate[key])} |")
        print("\nDraw callbacks precede display. Frame overruns include opening the editor. "
              "Different physical units or thermal states are possible. Inspect private traces in Test Lab.")
