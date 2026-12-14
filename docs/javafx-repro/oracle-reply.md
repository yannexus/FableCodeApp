Subject: Re: JavaFX DirectWrite crash in JFXTextRendererGetGlyphOffsets (steps, control, font, harness)

Hello Andrew,

Thanks for looking at this. Two honest caveats up front: (1) I cannot yet give
you a case that crashes on my machines, and (2) the shortest trigger sequence is
narrower than the stack might suggest. Details below, plus a standalone harness
that runs the recorded texts through the same controls.

## Shortest sequence that triggers it in the application

1. Open a chat session whose transcript contains an expanded-capable tool group
   (several tool calls rendered as status rows). At least one row carries command
   output; that output is displayed verbatim and often contains raw ANSI escapes
   (`ESC[32;1m`) and CJK text.
2. Click the group's summary row so that the previously unmanaged detail rows
   become managed and get their first layout pass.
3. The JVM dies inside that layout pass, in `computePrefHeight` for the detail
   label. No message is sent, no tool runs; the click alone is enough.

The second crash report came from the same action a couple of minutes later.

## Control, font and text

- Control: `javafx.scene.control.Label` (not `Text`, not `TextFlow`).
  `wrapText=false`, `maxWidth=Region.USE_PREF_SIZE`, text = multi-line command
  output joined with `\n` (typically 10-60 lines).
- Font: `Consolas`, regular, `12px`. Declared as a CSS family list on the label:
  `-fx-font-family: "Consolas", "JetBrains Mono", "Courier New", monospace;`.
- Container: `Label -> StackPane (TOP_LEFT) -> ScrollPane (fitToWidth=false,
  maxHeight=140) -> VBox -> VBox column -> ScrollPane (chat transcript)`.
- Sanitized text sample (ESC shown as `<ESC>`; the real string contains `0x1B`):

```
<ESC>[32;1mPath<ESC>[0m
<ESC>[32;1m----<ESC>[0m
D:\IdeaProjects\FableCode
```

```
del permission_test.txt
<ESC>[31;1mif: <ESC>[31;1m删除失败，文件仍存在<ESC>[0m
<ESC>[31;1m<ESC>[31;1m请检查命令名称的拼写<ESC>[0m
```

## Where the crash comes from

On Windows `PrismFontFactory.createFont(...)` always wraps the physical font in a
`PrismCompositeFontResource` (`getFontResource(family, bold, italic, true)`), so
`DWGlyphLayout.layout` takes the `renderShape` branch as soon as the slot font
maps any character to glyph 0 — routine for CJK, emoji and control characters in
a monospace family. That branch runs constantly in this application; it does not
fault by itself.

What faults is the copy inside it: `renderShape` iterates the runs produced by
`IDWriteTextLayout::Draw` and copies each run's `glyphOffsets`. The DirectWrite
contract allows that pointer to be NULL when every offset is zero; the native
loop has no check. Our crash reads `[rdx+rax*8]` with `RDX=0`, i.e. exactly that.
So the failing condition is a run with `glyphCount > 0` and `glyphOffsets == NULL`
— the run split and that pointer come from DirectWrite, not from our code.

## Reproducer

Not reproducible on either of my machines (JDK 25.0.4.1 and JDK 25 GA, same
JavaFX 27.0.1): 110 synthetic cases (ESC/control, CJK, emoji, ZWJ, combining
marks, variation selectors, RTL, lone surrogate, long lines) and 2776 strings
harvested from the recorded session all render without a crash. So the trigger
also depends on the affected machine's font/DirectWrite state.

Attached is `Repro.java` (single file, no dependencies beyond JavaFX) plus a
PowerShell launcher. It builds the node chain above, sets the font through CSS,
and for every case performs the same pref-height queries as the crash stack. It
writes the current text to disk before each render, so a crash leaves the
offending string behind. I am running it on the affected machine and will follow
up with the exact text and a matching `hs_err` as soon as it reproduces.

If it is more useful to you, I can also run a locally built `javafx_font.dll`
with the NULL guard (our proposed one-liner) against the same corpus and report
whether the crash disappears.

Best regards,
Yan