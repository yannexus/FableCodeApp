# Standalone reproducer: JavaFX glyph-offset crash on Windows

This folder holds a self-contained reproducer for a JVM crash inside JavaFX's
DirectWrite text layout:

```
JFXTextRendererGetGlyphOffsets(J[FI)I          <- reads glyphOffsets[j], pointer is NULL
JFXTextRenderer.GetGlyphOffsets([FI)I
DWGlyphLayout.renderShape(...)
DWGlyphLayout.layout(...)
PrismTextLayout.shape / layout
LabeledSkinBase.computePrefHeight
```

Crash signature: `EXCEPTION_ACCESS_VIOLATION`, read at `0x0`, faulting
instruction `movss xmm0, [rdx+rax*8]` with `RDX=0`, in `javafx_font.dll`
(JavaFX 27.0.1, RVA `0x7518`). Observed twice on one machine (JavaFX 27.0.1 +
JDK 25 GA, Windows 11 26100); not reproduced on two other JDK 25 builds.

## Why `renderShape` is involved

On Windows `PrismFontFactory.createFont(...)` calls
`getFontResource(family, bold, italic, true)`; with `wantComp=true` the physical
font is wrapped in a `PrismCompositeFontResource`. `DWGlyphLayout.layout` then
sees `composite == true` for every run, and switches to `renderShape` as soon as
the selected slot font maps any character to glyph 0 — routine for CJK, emoji or
control characters inside a monospace family. So the slow path runs constantly;
it does not fault by itself.

The crash needs the additional condition inside `renderShape`: DirectWrite
reports a run with `glyphCount > 0` whose `glyphOffsets` pointer is NULL (the
contract allows NULL when every offset is zero), and the native copy loop
dereferences it without a check.

## Requirements

- JDK 25 with `javac` (the app-image runtime is trimmed and has no compiler).
- The JavaFX 27.0.1 jars: `javafx-{base,graphics,controls}-27.0.1-win.jar`, found
  in any jpackage app-image of the application (`...\app`), or in a local Maven
  repository.

## Run

```powershell
# synthetic matrix + the newest session snapshot
pwsh -File run-repro.ps1

# only the synthetic matrix, three renders per case
pwsh -File run-repro.ps1 -Mode matrix -Repeat 3

# point at a specific install and session
pwsh -File run-repro.ps1 -Jdk "C:\Program Files\Java\jdk-25" `
  -FxDir "C:\Program Files\FableCode\app" `
  -Session "$env:USERPROFILE\.fablecode\data\sessions\<id>.json"
```

Options: `-Mode both|matrix|session`, `-Start N` (bisect), `-Repeat N`,
`-Width px`, `-Cases file` (one case per line, `\n` `\t` `\\` `\uXXXX` decode),
`-Out dir`.

## Reading the result

Before each render the text is written to `current-case.txt` and a line is
appended to `repro.log`. If the JVM dies, the last `CASE n` line and
`current-case.txt` identify the trigger; the script prints both after exit.
Bisect with `-Start n` if needed.

Send back: `current-case.txt`, `repro.log`, the new `hs_err_pid*.log`.

## What it renders

The node chain of the application's tool-detail row, built with plain JavaFX:

```
Label (wrapText=false, maxWidth=USE_PREF_SIZE)
  -fx-font-family: "Consolas", "JetBrains Mono", "Courier New", monospace
  -fx-font-size: 12px
  -> StackPane (maxWidth=USE_PREF_SIZE, TOP_LEFT)
    -> ScrollPane (fitToWidth=false, maxHeight=140)
      -> VBox ("f-status-detail" padding)
        -> VBox row -> VBox column -> ScrollPane (conversation)
```

Each case: `setText`, then `applyCss`, root `layout()`, and the same queries the
crash stack makes — `Label.prefWidth/prefHeight`, `StackPane.prefHeight`,
`ScrollPane.prefHeight`, `ScrollPane.layout()`.

The text is the tool output the application shows verbatim: multi-line command
results containing raw ANSI escapes (`ESC[32;1m`) and CJK. Case sources:

- `--matrix`: characters missing from the primary family (ESC/control, CJK,
  emoji, ZWJ sequences, combining marks, variation selectors, RTL, lone
  surrogate, box drawing) crossed with ASCII tails and multi-line blocks.
- `--session`: every JSON string value of a recorded session snapshot
  (message markdown and tool details), i.e. exactly what the conversation view
  can lay out. Message markdown normally goes through the markdown view, so some
  of these cases are deliberately rendered in the detail geometry as well — the
  widest net for the same native fault.

## Status

Not reproducible on the two development machines used for the analysis
(JDK 25.0.4.1 and JDK 25 GA): 110 synthetic cases and 2776 recorded strings all
render without a crash. The crash therefore also depends on the affected
machine's font/DirectWrite state, not only on the text. This harness exists to
capture the exact string on that machine.