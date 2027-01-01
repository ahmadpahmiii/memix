"""Apply identical probes to disposable checkouts of the two reviewed revisions."""
from pathlib import Path
import shutil
import subprocess
import sys

HERE = Path(__file__).resolve().parent
# Pins refer to the app versions under measurement, independent of the workflow PR.
REVISIONS = {
    "base": "953da223eb530476ecbbd7bbf837297bdfe86956",
    "pr40": "3b87fdc5f4e46132cb9ae7faa7f92f7c82bb054e",
}


def replace(path, before, after):
    source = path.read_text()
    if source.count(before) != 1:
        raise SystemExit(f"Unexpected source in {path}")
    path.write_text(source.replace(before, after))


def prepare(root, revision):
    if root in HERE.parents or root == Path.cwd():
        raise SystemExit("Use a separate disposable checkout")
    head = subprocess.check_output(["git", "rev-parse", "HEAD"], cwd=root, text=True).strip()
    if head != REVISIONS[revision] or subprocess.check_output(["git", "status", "--porcelain"], cwd=root):
        raise SystemExit("Expected a clean, pinned benchmark checkout")
    app = root / "androidApp/src"
    assets = app / "benchmarkRelease/assets"
    assets.mkdir(parents=True)
    subprocess.run(["bash", "docs/qa/references/P4-06-effects/make-effects-check.sh",
                    "1", "effects-check.mp4"], cwd=root, check=True)
    shutil.move(root / "effects-check.mp4", assets / "effects-check.mp4")
    (root / "effects-check.mp4.txt").unlink()
    subprocess.run(["ffmpeg", "-v", "error", "-i", str(assets / "effects-check.mp4"),
                    "-frames:v", "1", "-vf", "scale=1080:1080", str(assets / "photo.png")], check=True)
    activity = app / "main/kotlin/app/memix/android/MainActivity.kt"
    replace(activity, "        super.onCreate(savedInstanceState)", """        super.onCreate(savedInstanceState)
        val fixture = filesDir.resolve("debug-media")
        fixture.mkdirs()
        for (name in listOf("effects-check.mp4", "photo.png")) {
            val file = fixture.resolve(name)
            if (!file.exists()) assets.open(name).use { input ->
                file.outputStream().use { output -> input.copyTo(output) }
            }
        }""")
    shutil.copy(HERE / "EffectsProbe.kt", root / "core/ui/src/commonMain/kotlin/app/memix/core/ui/trace")
    shutil.copy(HERE / "EffectsBenchmark.kt", root / "baselineprofile/src/main/kotlin/app/memix/baselineprofile")
    editor = root / "feature/video-editor/src/commonMain/kotlin/app/memix/feature/videoeditor"
    screen = editor / "VideoEditorScreen.kt"
    sheet = editor / "effects/EffectsSheet.kt"
    for path in (screen, sheet):
        replace(path, "\n\nimport ", "\n\nimport app.memix.core.ui.trace.EffectsProbe\nimport ")
    anchor = "    val lookTiles = rememberLookTiles(imageTools)"
    replace(screen, anchor, anchor + """
    LaunchedEffect(state.timeline.isEmpty) {
        if (!state.timeline.isEmpty) EffectsProbe.run(
            open = { onIntent(VideoEditorIntent.EffectsTool) },
            switch = { onIntent(VideoEditorIntent.EffectsTabSelected(app.memix.core.model.project.EffectTab.RETRO)) },
        )
    }""")
    replace(sheet, "import androidx.compose.ui.draw.clip", """import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent""")
    replace(sheet, "Image(picture, null, Modifier.fillMaxWidth()", """Image(picture, null, Modifier.drawWithContent {
                drawContent()
                EffectsProbe.onDraw(def.tab, position)
            }.fillMaxWidth()""")
    replace(sheet, "            GridCells.Adaptive(MemixSize.gridTileMin),", """            GridCells.Adaptive(MemixSize.gridTileMin),
            modifier = Modifier.semantics {
                if (EffectsProbe.finished) contentDescription = "Memix effects drawn"
            },""")


if __name__ == "__main__":
    prepare(Path(sys.argv[1]).resolve(), sys.argv[2])
