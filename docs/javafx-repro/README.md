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

Bytecode (`javap -c` on `javafx-graphics-27.0.1-win.jar`) pins the gates:

- `DWGlyphLayout.layout` breaks out of its glyph loop at the first glyph index
  `0` and only then calls `renderShape` (`+429`). A text whose glyphs all exist
  in the initial slot never reaches the slow path.
- `renderShape` builds an `IDWriteTextLayout` with
  `CreateTextFormat(slotFamily, ..., size, "en-us")` at width and height
  `100000`, draws it into a `JFXTextRenderer`, and per reported run calls
  `GetGlyphIndices` followed by `GetGlyphOffsets` — but only when
  `getFontSlot(face, composite, fullName, slot) >= 0`, i.e. when DirectWrite's
  face for that run is one of the composite's known slots.
- `GetGlyphOffsets` is the only caller of the crashing native, so both gates
  are satisfied tens of thousands of times per session. The fault is the
  per-call state of the reported glyph run, not the text.

## Status

Not reproducible on the development machine. Everything below ran on the
packaged app runtime (JRE 25.0.2+10) with JavaFX 27.0.1 from the app-image,
`-Xms128m -Xmx768m --enable-native-access=ALL-UNNAMED`:

| Attempt | Result |
| --- | --- |
| 862 session strings + 110 matrix cases, one JVM, `--repeat 2` | no crash |
| same corpus, `--font 'JetBrains Mono' --size 14` (production font) | no crash |
| same corpus, `--gc 4000` (garbage before every layout pass) | no crash |
| 110 matrix cases, one **fresh JVM per case** (`--start N --count 1`) | no crash |
| single lines of 8k / 12k / 15k / 20k / 40k / 80k chars (the `100000` layout width) | no crash |
| same corpus, `--cold-font` (font factory cache emptied + new label per case, i.e. a just-instantiated `PrismFontFile` for every shape) | no crash |
| same corpus, `--cold-font --smoothing lcd` (production smoothing too) | no crash |

The longest single line anywhere in the crashing session is 800 characters, so
the width theory is out as well.

The crash log also shows what the JVM was doing 2 ms before the fault:

```
44.365 Uncommon trap: reason=unstable_if ... ScriptMapper.isComplexCharCode(I)Z   <- first complex char
44.366 C1 compiles com.sun.javafx.font.FontFileReader::readFromFile (39 bytes)
44.367 C1 compiles java.nio.charset.CharsetDecoder::decode (275 bytes)
44.375 EXCEPTION_ACCESS_VIOLATION
```

`FontFileReader.readFromFile` runs when a `PrismFontFile` is instantiated for the
first time in the JVM, so the shape that crashed was also the first one to
instantiate a fallback font in that process, and the first to take the
"complex character" branch. Both are one-shot per JVM state, which is what a
text-replay harness cannot recreate: it has been running for a while by the
time it renders the case, and it never creates fonts.

Remaining hypotheses worth a harness change (none of them verified yet):

1. Reproduce the layout driver: the app crashes inside
   `VirtualSkin.layoutChildren -> layoutViewport -> place()`, not inside a plain
   scene layout. Drive `place()` over a real `ConversationView` instead of
   laying out a static mimic.
2. Reproduce the concurrency: the crashing JVM had a live `Prism Font Disposer`
   thread and a second thread inside native code, and the fault needs a glyph
   run handed back without offsets — a lifetime/timing state that a
   single-threaded harness cannot create.
3. Catch it on the application itself: replay the session in the release build
   with `-XX:+CreateCoredumpOnCrash` and `-Dprism.verbose=true`, and attach the
   core; the hs_err frame is a bare `C 0x00007ffd69247518` with no module
   attribution, so a core (or Oracle's symbols) is needed to name the exact
   instruction.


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

Options: `-Mode both|matrix|session`, `-Start N` (bisect), `-Count N` (run only N
cases from `-Start`; `-Count 1` = one case in a fresh JVM), `-Repeat N`,
`-Width px`, `-Font 'JetBrains Mono'`, `-Size 14`, `-Smoothing lcd`,
`-ColdFont` (empty the font cache and rebuild the label per case), `-Gc KB`
(allocate that much short-lived junk before every layout pass, to reproduce the
application's collection rate), `-Cases file` (one case per line, `\n` `\t` `\\`
`\uXXXX` decode), `-Out dir`.

`Repro.java` also accepts the same switches plus `--list` (print every case with
its index, length and escaped preview).

## The font state the application actually uses

`%USERPROFILE%\.fablecode\data\settings.json` plus the generated stylesheet in
`data\fonts\session-font-applied-*.css` (written by `SessionFontStyles`) put the
tool-detail label on:

```css
* { -fx-font-smoothing-type: lcd; }
.fx-conversation .f-status-detail-text {
    -fx-font-family: "JetBrains Mono";
    -fx-font-size: 14px;
}
```

That overrides the `"Consolas", "JetBrains Mono", "Courier New", monospace`
chain compiled into the CSS theme, so a reproduction has to pass
`--font 'JetBrains Mono' --size 14` to render the same font.

Two traps, both silent:

- A multi-word family is only honoured when it is quoted. `--font JetBrains
  Mono` used to reach the stylesheet unquoted and JavaFX fell back to the
  default `System` font, so the harness tested a different font while looking
  correct in the log. `Repro` now quotes such families itself; the resolved
  font is printed as `resolved-font=` on every run, check it.
- `Font.font("JetBrains Mono", 14)` resolves, so only the CSS text was at
  fault, not the font installation.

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

See the attempt table above; the earlier note about "two development
machines" is superseded. The harness still exists to capture the exact string
(and the exact font state) on the machine that faults.

## Reproduced on the product (2026-12-14, definitive)

The standalone reproducer cannot show this fault because the fault does not live in a
string or in a font file: it appears only while the application's own conversation view
is laid out **on the toolkit pulse inside a shown window**. That was confirmed by
running the real `ConversationView` two ways:

| driver | shape | crash |
| --- | --- | --- |
| `crash-dumps/ReplaySession.java` (Scene only, layout driven synchronously) | real view, real theme, bundled fonts, all 26 tool rows expanded, full history scrolled twice | 0 crashes over several runs |
| the shipped `dist\FableCode` (real window, real pulse, real mouse) | open the recorded session, scroll the conversation | **3 / 3 runs, identical fault** |

Every run faults at the same place, so this is not a timing race:

```
EXCEPTION_ACCESS_VIOLATION (0xc0000005), reading address 0x0
pc RVA 0x7518  (all four reports; base address differs per process)
```

```text
Scene.doLayoutPass              <- pulse
ConversationView$VirtualSkin.place
  VBox.layoutChildren -> VBox.getAreaHeights
    ScrollPaneSkin.computePrefHeight          <- the row's detail scroll pane
      StackPane / Region.getMaxAreaHeight
        LabeledSkinBase.computePrefHeight -> Utils.computeTextHeight
          PrismTextLayout.layout / shape
            DWGlyphLayout.layout (+429) -> renderShape (+301)
              JFXTextRenderer.GetGlyphOffsets  <- reads null, native AV
```

`Utils.computeTextHeight` is the key frame: the fault is triggered while a **Label's
preferred text height is measured for layout**, not while painting, and the label is the
`wrapText=false` detail label inside the tool row's `ScrollPane`. Reported crashes:
`hs_err_pid16956.log` (18:52:20, 35 s), `hs_err_pid11224.log` (18:53:08, 44 s),
plus three reproduced ones (`crash-dumps/hs_err_8236.log`, `hs_err_2180.log`,
`hs_err_20068.log`, 158 s / 20 s / 15.7 s).

### How to reproduce on demand

```powershell
pwsh -File crash-dumps\repro-product.ps1 -Runs 3
```

It starts the shipped build with `-Dfablecode.home` on a private copy of the data
directory (the user's running instance is never touched), trims `sessions.json` to the
crashing session so the sidebar holds exactly one row, clicks it, scrolls the
conversation twice, and reports the `hs_err` and `.mdmp` files it produced.

Coordinates are window-relative (`+109,+175` session row, `+640,+420` conversation), so
the script keeps working if the window is not maximized. It refuses to click when the
window at that point belongs to another process.

### Material for the JDK report

- `crash-dumps/hs_err_20068.log` — newest report, same RVA as the user's two.
- `dist/FableCode/hs_err_pid20068.mdmp` — full minidump (~857 MB), written because the
  launcher passes `-XX:+CreateCoredumpOnCrash`. One dump is enough.
- `crash-dumps/repro-product.ps1`, `crash-dumps/Drive.java` — the gesture driver.
- The session snapshot `5137f22e...json` (CJK tool output rendered in JetBrains Mono,
  LCD smoothing, 14 px) and `fonts/jetbrains-mono/*.ttf` from the app jar.

Note for the report: the eight bundled faces are registered through `Font.loadFont`, so
the shaped family is a memory font, and CJK/missing glyphs fall back inside DirectWrite's
composite collection. A classpath-only harness that never shows a window never faults —
include the real window and the pulse when building a minimal case.
