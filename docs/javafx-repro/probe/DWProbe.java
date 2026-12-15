package com.sun.javafx.font.directwrite;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Diagnostic probe: replays exactly what DWGlyphLayout.renderShape does on the
 * DirectWrite side (CreateTextFormat + 100000x100000 CreateTextLayout + Draw into
 * a JFXTextRenderer) and prints how DirectWrite splits the text into glyph runs:
 * per run start/length, glyph count, the font face family, and the glyph ids.
 *
 * Usage: DWProbe [-o] <family> <hex[,hex...]> [more specs]
 *   -o  also call GetGlyphOffsets per run (the call that faults when the run
 *       comes back with NULL offsets).
 * Code points are given in hex, never as literal characters, so the triggering
 * pair never appears in console output or logs.
 */
public final class DWProbe {

    private static boolean withOffsets;

    public static void main(String[] args) {
        if (args.length < 2) {
            System.out.println("usage: DWProbe [-o] <family> <hex[,hex...]> [more specs]");
            return;
        }
        withOffsets = "-o".equals(args[0]);
        String[] rest = withOffsets ? Arrays.copyOfRange(args, 1, args.length) : args;
        try {
            probe(rest[0], rest);
        } catch (Throwable t) {
            t.printStackTrace();
        }
    }

    private static String localized(IDWriteLocalizedStrings s) {
        if (s == null) return null;
        int idx = s.FindLocaleName("en-us");
        if (idx < 0) idx = 0;
        int len = s.GetStringLength(idx);
        String v = s.GetString(idx, len);
        s.Release();
        return v;
    }

    private static void probe(String family, String[] specs) {
        IDWriteFactory factory = DWFactory.getDWriteFactory();
        IDWriteFontCollection coll = DWFactory.getFontCollection();
        IDWriteTextFormat format = factory.CreateTextFormat(family, coll,
                OS.DWRITE_FONT_WEIGHT_NORMAL, OS.DWRITE_FONT_STYLE_NORMAL,
                OS.DWRITE_FONT_STRETCH_NORMAL, 14.0f, "en-us");
        System.out.println("family requested = " + family
                + "  format=" + (format != null ? "ok" : "NULL")
                + "  offsets=" + (withOffsets ? "on" : "off"));
        if (format == null) return;

        for (int s = 1; s < specs.length; s++) {
            List<Integer> cps = new ArrayList<>();
            for (String h : specs[s].split(",")) {
                String t = h.trim();
                if (!t.isEmpty()) cps.add(Integer.parseInt(t, 16));
            }
            StringBuilder sb = new StringBuilder();
            sb.append('x');
            for (int cp : cps) sb.appendCodePoint(cp);
            sb.append('y');
            char[] chars = sb.toString().toCharArray();

            IDWriteTextLayout layout = factory.CreateTextLayout(chars, 0, chars.length,
                    format, 100000.0f, 100000.0f);
            if (layout == null) {
                System.out.println("spec " + specs[s] + " -> CreateTextLayout NULL");
                continue;
            }
            JFXTextRenderer renderer = OS.NewJFXTextRenderer();
            if (renderer == null) {
                System.out.println("spec " + specs[s] + " -> renderer NULL");
                layout.Release();
                continue;
            }
            renderer.AddRef();
            layout.Draw(0, renderer, 0, 0);

            int total = renderer.GetTotalGlyphCount();
            System.out.println();
            System.out.println("spec [" + specs[s] + "] chars=" + chars.length
                    + " totalGlyphs=" + total);

            int[] glyphs = new int[Math.max(total, 1)];
            int glyphStart = 0;
            int runIndex = 0;
            while (renderer.Next()) {
                IDWriteFontFace face = renderer.GetFontFace();
                int start = renderer.GetStart();
                int length = renderer.GetLength();
                int count = renderer.GetGlyphCount();

                String fam = "?", style = "?";
                if (face != null) {
                    IDWriteFont font = coll.GetFontFromFontFace(face);
                    if (font != null) {
                        String f1 = localized(font.GetFontFamily().GetFamilyNames());
                        if (f1 != null) fam = f1;
                        String f2 = localized(font.GetFaceNames());
                        if (f2 != null) style = f2;
                        font.Release();
                    }
                }
                if (count > 0) renderer.GetGlyphIndices(glyphs, glyphStart, 0);
                StringBuilder ids = new StringBuilder();
                for (int i = 0; i < count; i++) {
                    ids.append(String.format("0x%04x ", glyphs[glyphStart + i] & 0xFFFF));
                }
                System.out.printf("  run %d: start=%d len=%d glyphs=%d font=\"%s %s\" ids=[%s]%n",
                        runIndex++, start, length, count, fam, style, ids.toString().trim());
                if (withOffsets && count > 0) {
                    // Same call DWGlyphLayout.renderShape makes; faults when the
                    // glyph run carries NULL glyph offsets. Flush first so the
                    // run description above survives an immediate crash.
                    System.out.flush();
                    float[] offs = new float[Math.max(total, count) * 2 + 2];
                    renderer.GetGlyphOffsets(offs, glyphStart * 2);
                    StringBuilder o = new StringBuilder();
                    for (int i = 0; i < count * 2; i++) o.append(offs[glyphStart * 2 + i]).append(' ');
                    System.out.println("          offsets = " + o.toString().trim());
                }
                glyphStart += count;
            }
            renderer.Release();
            layout.Release();
        }
        format.Release();
    }
}
