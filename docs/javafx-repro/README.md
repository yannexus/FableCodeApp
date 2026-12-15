# Standalone GUI reproducer: JavaFX glyph-offset crash on Windows

A self-contained JavaFX application that reproduces the crash inside JavaFX's
DirectWrite text layout by performing the same gesture as the product: expand the
"agent activity" summary row, then expand a tool row's multi-line detail.

```
JFXTextRendererGetGlyphOffsets(J[FI)I          <- reads glyphOffsets[j], pointer is NULL
JFXTextRenderer.GetGlyphOffsets([FI)I
DWGlyphLayout.renderShape(...)
DWGlyphLayout.layout(...)
PrismTextLayout.shape / layout
LabeledSkinBase.computePrefHeight (-> Utils.computeTextHeight when wrapping)
```

Crash signature: `EXCEPTION_ACCESS_VIOLATION`, read at `0x0`, faulting instruction
`movss xmm0, [rdx+rax*8]` (`f3 0f 10 04 c2`) with `RDX=RAX=0`, `RSI=2`, in
`javafx_font.dll` at **RVA `0x7518`**.

Observed in two reports from the faulting machine (`hs_err_pid9848.log` 14.8 s,
`hs_err_pid26684.log` 369 s, both JavaFX 27.0.1 + JDK 25 GA, Windows 11 26100) and
in several reports from the shipped build. The register state is identical in both:
the loop faults on the first glyph, so the whole `glyphOffsets` array is NULL — not
an overrun — and the run has two glyphs.

The same instruction exists at the same RVA, and the `0x130`-byte function window
hashes identically, in `javafx_font.dll` 25.0.5+1, 27.0.1+5 and 28-ea+12. Upgrading
JavaFX does not fix this site.

## What the app does

The window is a conversation column:

```
ScrollPane (conversation)
  VBox (messages)
    VBox (message)
      Label  body            <- wrapText=true,  holds the case text
      VBox   activity group
        Button summary       <- localized CJK stats line, changes on expand
        VBox   rows          <- invisible until the group is expanded
          VBox row
            VBox detail      <- invisible until the row is expanded
              ScrollPane (fitToWidth=false, maxHeight=140, vbar NEVER)
                StackPane (maxWidth=USE_PREF_SIZE)
                  Label (wrapText=false, maxWidth=USE_PREF_SIZE, CSS mono 14px)
```

Every case walks the same four steps on the toolkit pulse — no manual `layout()`
calls in normal mode:

1. `PREPARE` — set the body text, the summary line, and a **brand-new** detail
   Label; both the rows box and the detail box stay invisible and unmanaged, so the
   label has never been laid out.
2. `EXPAND-GROUP` — the first click: rows become visible; the pulse lays the
   summary button and the row header out.
3. `EXPAND-DETAIL` — the second click: the detail box becomes visible; the pulse
   measures the multi-line Label for the first time, which is the frame in the
   crash stack (`LabeledSkinBase.computePrefHeight`).
4. `COLLAPSE` — both levels hidden again, so the next case starts from the same
   "never laid out" state.

The case text goes into the body label *and* the detail label: the two reports show
both measurement paths (`Utils.computeTextHeight` for a wrapping Label,
`LabeledSkinBase.computePrefHeight` for a non-wrapping one), and expanding the group
re-measures the message body anyway.

## Files

| File | Role |
| --- | --- |
| `Repro.java` | launcher only (`Application.launch`), so JavaFX on the class path accepts it |
| `ReproApp.java` | the GUI application, case sources, state machine, logging |
| `run-repro.ps1` | compiles both, picks JDK / JavaFX jars / bundled font, runs, reports the crash |
| `make-bundle.ps1` | builds `send\` and `javafx-glyphoffset-repro.zip` for the bug report |
| `SEND-README.md` | what the recipient reads; copied into the zip as `README.md` |
| `cases/minimal-03AA-1C7B.txt` | the two-character trigger (`\u03AA\u1C7B`), 5 / 5 crashes |
| `cases/original-341.escaped.txt` | the 303-char tool detail that crashed the session sweep, as `\n` / `\uXXXX` escapes |

## Run

```powershell
# the bundled minimal case, one fresh JVM — the reproduction (~2 s)
pwsh -File run-repro.ps1

# synthetic tool-output matrix (113 cases)
pwsh -File run-repro.ps1 -Mode matrix

# replay the newest recorded session snapshot instead
pwsh -File run-repro.ps1 -Mode session

# both, three expand cycles per case, plus direct prefHeight queries
pwsh -File run-repro.ps1 -Mode both -Burst 3 -Probe

# drive it by hand: click the summary row yourself (1 = group, 2 = detail, 3 = next case)
pwsh -File run-repro.ps1 -Mode matrix -Manual
```

On the affected machine a bare run prints `CRASH CONFIRMED` and leaves
`out\hs_err_<pid>.log`; elsewhere it prints `No crash in this run.`

Options: `-Mode both|matrix|session`, `-SessionDetail` (replay the exact
`detailLines` strings instead of all JSON strings), `-Start N` (bisect), `-Count N`
(run N cases from `-Start`; `-Count 1` = one case in a fresh JVM), `-Burst N`
(expand/collapse cycles per case), `-Dwell N` (pulses to stay expanded), `-Probe`
(also call `prefWidth`/`prefHeight` on the detail label right after expanding),
`-Manual`, `-Gc KB` (junk allocated every pulse), `-ColdFont` (empty the font
factory cache before every case), `-Font`, `-Size`, `-Smoothing`, `-FontFile`,
`-Cases file`, `-Width`, `-Out dir`.

Defaults match the product: `JetBrains Mono` 14 px, `-fx-font-smoothing-type: lcd`,
and the bundled `JetBrainsMono-Regular.ttf` loaded through `Font.loadFont`, so the
shaped family is a memory font exactly like the application's.

`Repro.java` accepts the same switches plus `--list` (print every case with its
index, length and escaped preview).

## Reading the result

Before every expansion the case text is written to `current-case.txt` and
`PREPARE` / `EXPAND-GROUP` / `EXPAND-DETAIL` lines go to `repro.log`. If the JVM
dies, the last `EXPAND-DETAIL n` line and `current-case.txt` identify the trigger;
the script prints both after exit. Bisect with `-Start n`.

Send back: `current-case.txt`, `repro.log`, the new `hs_err_pid*.log` (and the
`.mdmp` if the JVM was started with `-XX:+CreateCoredumpOnCrash`).

## Why `renderShape` is involved

On Windows `PrismFontFactory.createFont(...)` calls
`getFontResource(family, bold, italic, true)`; with `wantComp=true` the physical
font is wrapped in a `PrismCompositeFontResource`. `DWGlyphLayout.layout` sees
`composite == true` for every run and switches to `renderShape` as soon as the
selected slot font maps any character to glyph 0 — routine for CJK, emoji or
control characters in a monospace family. `renderShape` therefore runs constantly
and does not fault by itself.

The crash needs the extra condition: DirectWrite reports a run with `glyphCount > 0`
whose `glyphOffsets` pointer is NULL (legal when every offset is zero) and the
native copy loop dereferences it without a check.

Bytecode (`javap -c`) pins the gates:

- `DWGlyphLayout.layout` breaks out of its glyph loop at the first glyph index `0`
  and only then calls `renderShape` (`+429`). Text whose glyphs all exist in the
  initial slot never reaches the slow path.
- `renderShape` builds an `IDWriteTextLayout` with
  `CreateTextFormat(slotFamily, ..., size, "en-us")` at 100000×100000, draws it into
  a `JFXTextRenderer`, and per reported run calls `GetGlyphIndices` then
  `GetGlyphOffsets` — only when `getFontSlot(face, composite, fullName, slot) >= 0`.

## The font state the application actually uses

`%USERPROFILE%\.fablecode\data\settings.json` plus the generated stylesheet
`data\fonts\session-font-applied-*.css` (written by `SessionFontStyles`) put the
tool-detail label on:

```css
* { -fx-font-smoothing-type: lcd; }
.fx-conversation .f-status-detail-text {
    -fx-font-family: "JetBrains Mono";
    -fx-font-size: 14px;
}
```

That overrides the `"Consolas", "JetBrains Mono", ...` chain compiled into the
theme, so the repro defaults to the same font and size.

Two silent traps:

- A multi-word family is only honoured when quoted; `--font JetBrains Mono` used to
  reach the stylesheet unquoted and JavaFX fell back to `System`. `Repro` quotes
  such families itself, and each `EXPAND-DETAIL` logs the resolved font.
- `Font.loadFont` matters: an installed font would be a different resource object
  than the application's in-memory face, with different fallback slots.

## Case sources

- `--matrix` (default): characters missing from the primary family (ESC/control,
  CJK, emoji, ZWJ sequences, combining marks, variation selectors, RTL, lone
  surrogate, box drawing) crossed with ASCII tails and multi-line blocks, plus
  blocks shaped like `AcpSessionService.contentLines` + `String.join("\n", ...)`
  (six clips of 300 chars, CRLF inside).
- `--session`: every JSON string value of a recorded session snapshot — message
  markdown and tool details, i.e. everything the conversation view can lay out.
- `--session-detail`: the exact label text instead — every `"detailLines"` array of
  the snapshot joined with `"\n"`, which is what `ToolGroupView` hands to
  `FStatusRow.detail(String)` when the activity group expands. Use this when the
  goal is a 1:1 replay of the crashing session (the stored lines are already
  clipped and redacted, so nothing has to be reconstructed).
- `--file`: one case per line, `\n` `\t` `\\` `\uXXXX` decode.

## Status

Reproduced. On the faulting machine this folder's standalone app kills the JVM with
the same signature as the product, and the trigger is down to **two characters**.

| run | scope | crash |
| --- | --- | --- |
| `--session-detail` sweep over the recorded session `5137f22e…` | ~3.7k frames | 1 / 1 — dies at case `#341` |
| that case alone, fresh JVM (`-Start 341 -Count 1`) | 1 case | 3 / 3 |
| `cases/minimal-03AA-1C7B.txt` (2 characters) | 1 case | 5 / 5 |

Every fault is identical to the product: `EXCEPTION_ACCESS_VIOLATION`, read at
`0x0`, `pc RVA 0x7518`, `JFXTextRenderer.GetGlyphOffsets` ← `renderShape` (+301) ←
`layout` (+429), inside the pulse that lays out the detail label. Machine:
i5-13600KF, Windows 11 26100, JRE 25.0.2+10, JavaFX 27.0.1.

Earlier text-only harnesses on the same box never faulted, which is consistent:
they lacked the real window, the real pulse and the first layout of a multi-line
detail label.

## Minimal trigger (2026-12-15)

The text is `\u03AA\u1C7B` — GREEK CAPITAL LETTER IOTA WITH DIALYTIKA (U+03AA) followed
by OL CHIKI LETTER LA (U+1C7B). Two characters, no ASCII, order independent.

```powershell
pwsh -File run-repro.ps1 -Mode matrix -Cases cases\minimal-03AA-1C7B.txt -Start 113 -Count 1
```

`-Start 113` is needed because `--matrix` contributes 113 cases and `--file`
appends after them; passing both is currently the only way to reach a file case.

Bisection result (one case file per row, `-Count 1`, fresh JVM each time):

| text | crash |
| --- | --- |
| `U+03AA U+1C7B` (the minimal case) | 5 / 5 |
| `U+1C7B U+03AA` (same pair, swapped) | 2 / 2 |
| `U+1C7B U+02B6 U+03AA` | 3 / 3 |
| the original 303-char PowerShell error block (6 lines) | 2 / 2 |
| that block with every U+FFFD replaced by `?` | 2 / 2 |
| `U+03AA` alone, `U+1C7B` alone | never |
| `U+03AA` + U+02B6, `U+1C7B` + U+02B6 | never |
| `U+03AA` ×3, `U+1C7B` ×9, three Ol Chiki letters, emoji ×3 | never |
| 68 × U+FFFD, 303 × `a` | never |

So it is not length, line count, wrapping or the replacement characters: the fault
needs a specific pair of glyphs that the primary family lacks and that DirectWrite
resolves through different fallback faces.

## Sending it to Oracle

`make-bundle.ps1` assembles a self-contained folder and zip — the two sources, the
minimal case, the font and the three OpenJFX 27.0.1 jars — so the recipient needs
only a JDK and PowerShell:

```powershell
pwsh -File make-bundle.ps1
# send\                          the folder
# javafx-glyphoffset-repro.zip   8.4 MB
```

Verified from the zip: extract into an empty directory, run
`powershell -NoProfile -ExecutionPolicy Bypass -File run-repro.ps1`, and the JVM dies
in about 2 s with `out\hs_err_<pid>.log` and the faulting frame on the console.

`send\` and the zip are gitignored, rebuilt from `ReproApp.java`, `Repro.java`,
`run-repro.ps1`, `cases/`, the application's font and
`dist\FableCode\app\javafx-*-win.jar`. The text the recipient reads is
`SEND-README.md`, copied into the zip as `README.md`.

Both Windows PowerShell 5.1 and PowerShell 7 run the script; it needs no admin
rights, no network and no installed font.

## Reproduced on the product (2026-12-14, historical)


Earlier evidence that the product reproduces deterministically while a static
harness does not:

| driver | shape | crash |
| --- | --- | --- |
| `ReplaySession.java` (Scene only, layout driven synchronously) | real view, real theme, bundled fonts, all tool rows expanded, full history scrolled twice | 0 crashes over several runs |
| the shipped `dist\FableCode` (real window, real pulse, real mouse) | open the recorded session, expand the activity group, scroll | 3 / 3 runs, identical fault |

All runs fault at the same place:

```
EXCEPTION_ACCESS_VIOLATION (0xc0000005), reading address 0x0
pc RVA 0x7518  (every report; base address differs per process)
```

```text
Scene.doLayoutPass                      <- pulse
ConversationView$VirtualSkin.place
  VBox.layoutChildren -> VBox.getAreaHeights
    ScrollPaneSkin.computePrefHeight            <- the row's detail scroll pane
      StackPane / Region.getMaxAreaHeight
        LabeledSkinBase.computePrefHeight -> Utils.computeTextHeight
          PrismTextLayout.layout / shape
            DWGlyphLayout.layout (+429) -> renderShape (+301)
              JFXTextRenderer.GetGlyphOffsets   <- reads null, native AV
```

### How it was reproduced on the product

The driver (`repro-product.ps1` + `Drive.java`, a `java.awt.Robot` clicker) lived in
`crash-dumps/` and was deleted after this folder took over the job. What it did:
start the shipped build with `-Dfablecode.home` on a private copy of the data
directory, trim `sessions.json` to the crashing session, click it, expand the
activity group, scroll the conversation twice. Worth rebuilding only if the
standalone app ever stops reproducing.

### Material for the JDK report

- `hs_err_pid9848.log`, `hs_err_pid26684.log` — user reports, identical fault.
- `dist/FableCode/hs_err_pid2180.mdmp` / `hs_err_pid20068.mdmp` — minidumps from the
  product runs, written because that launcher passed `-XX:+CreateCoredumpOnCrash`.
- `hs_err` from any run of this folder — `out\hs_err_<pid>.log`; nothing is kept in
  the repo, `out\` is gitignored.
- `cases/minimal-03AA-1C7B.txt` — the two-character trigger.
- The session snapshot `5137f22e…json` (CJK tool output in JetBrains Mono, LCD,
  14 px) and `fonts/jetbrains-mono/*.ttf` from the app jar.
- This folder — the standalone GUI app that reproduces the same gesture.
