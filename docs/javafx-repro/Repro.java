import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.text.Font;
import javafx.stage.Stage;

/**
 * Standalone reproducer for the JavaFX/Windows DirectWrite crash in
 * JFXTextRendererGetGlyphOffsets (javafx_font.dll, RVA 0x7518).
 *
 * <p>The node structure, the CSS font family list and the size replicate the
 * tool-detail row of the application: a multi-line Label rendered with
 * {@code -fx-font-family: "Consolas", "JetBrains Mono", "Courier New", monospace}
 * and {@code -fx-font-size: 12px}, {@code wrapText=false},
 * {@code maxWidth=USE_PREF_SIZE}, wrapped in a StackPane and a horizontal
 * ScrollPane (maxHeight 140), all inside a scrollable column. That is the exact
 * chain seen in the crash stack:</p>
 *
 * <pre>
 *   ScrollPaneSkin.computePrefHeight
 *     -&gt; StackPane
 *       -&gt; LabeledSkinBase.computePrefHeight
 *         -&gt; PrismTextLayout.shape / layout
 *           -&gt; DWGlyphLayout.renderShape
 *             -&gt; JFXTextRenderer.GetGlyphOffsets
 * </pre>
 *
 * <p>The font is set through CSS because that is what the application does; it is
 * not a reproduction trick. On Windows every font created by PrismFontFactory is
 * wrapped in a PrismCompositeFontResource (`createFont` passes {@code wantComp=true}),
 * so {@code DWGlyphLayout.renderShape} — the only path calling GetGlyphOffsets —
 * runs whenever the selected slot font maps any character to glyph 0, which is
 * routine for CJK, emoji and control characters in a monospace family. The fault
 * needs the extra condition inside renderShape: a run with {@code glyphCount > 0}
 * whose {@code glyphOffsets} pointer is NULL.</p>
 *
 * <p>Usage:</p>
 * <pre>
 *   java -cp "&lt;javafx jars&gt;" Repro.java --matrix --session &lt;session.json&gt; --out out
 *   java -cp "&lt;javafx jars&gt;" Repro.java --file cases.txt --start 120 --out out
 * </pre>
 *
 * <p>Before every render the current text is written to {@code current-case.txt}
 * and a line is appended to {@code repro.log}. A hard JVM crash therefore leaves
 * the offending text on disk; that file is what a bug report needs.</p>
 */
public final class Repro {

  /** Directory for current-case.txt / repro.log. */
  private static Path outDir = Path.of(".");

  /** Append-only progress log; written per case so a crash cannot lose it. */
  private static Path logFile;

  /** Texts to render, in order. */
  private static final List<String> CASES = new ArrayList<>();

  /** First case index to run (bisect support). */
  private static int startIndex;

  /** How many cases to run from {@link #startIndex}; {@code --count 1} means one fresh JVM per case. */
  private static int count = Integer.MAX_VALUE;

  /** How many times each case is rendered. */
  private static int repeats = 1;

  /** Scene width; the label sits in a scroll pane, so this is the chat column width. */
  private static double sceneWidth = 760;

  /** Font size of .f-status-detail-text. */
  private static double fontSize = 12;

  /** Font family list of .f-status-detail-text (copied from the application CSS). */
  private static String fontFamilies =
      "\"Consolas\", \"JetBrains Mono\", \"Courier New\", monospace";

  /** Write every case to cases/case-NNNN.txt in addition to current-case.txt. */
  private static boolean dumpAll;

  /**
   * Short-lived junk (in KB) allocated before every layout pass; 0 disables it.
   *
   * <p>The application runs with {@code -Xmx768m} and was collecting garbage roughly
   * every second when it crashed. Allocating here puts the same GC pressure on the
   * layout pass, so a stale JNI array pointer inside the renderer has a chance to be
   * observed.</p>
   */
  private static int gcKilobytes;

  /** Keeps the junk arrays reachable so the JIT cannot elide them. */
  private static long junkSink;

  /**
   * When set, the font factory cache is emptied and a brand-new detail label is
   * built for every case.
   *
   * <p>The crashing process had just instantiated a fallback font for the first
   * time when it died ({@code FontFileReader.readFromFile} was being compiled two
   * milliseconds before the fault), so the shape that faulted was also the first
   * shape in that JVM with a freshly created font resource. Replaying text in a
   * long-lived harness cannot reach that state; emptying the cache and re-creating
   * the node can.</p>
   */
  private static boolean coldFont;

  /** True once the factory cache has been cleared at least once. */
  private static boolean cacheCleared;

  /**
   * Value of the {@code * { -fx-font-smoothing-type: ... }} rule; the application
   * writes {@code lcd} for the whole window, plain JavaFX defaults to {@code gray}.
   */
  private static String smoothing = "";

  /** Minimum length of strings harvested from a session JSON. */
  private static int minLength = 8;

  private static Label detail;
  private static StackPane host;
  private static ScrollPane detailScroll;
  private static Stage stage;

  private Repro() {
  }

  public static void main(String[] args) throws Exception {
    if (!parseArgs(args)) {
      return;
    }
    if (CASES.isEmpty()) {
      System.out.println("no cases; pass --matrix, --file <path> or --session <path>");
      System.exit(2);
    }
    if (startIndex >= CASES.size()) {
      System.out.println("--start " + startIndex + " is past the end (" + CASES.size() + ")");
      System.exit(2);
    }
    Files.createDirectories(outDir);
    logFile = outDir.resolve("repro.log");
    Files.writeString(logFile, "", StandardCharsets.UTF_8);

    CountDownLatch started = new CountDownLatch(1);
    Platform.startup(started::countDown);
    started.await();

    CountDownLatch done = new CountDownLatch(1);
    Platform.runLater(() -> {
      try {
        run();
      } catch (Throwable error) {
        log("HARNESS-ERROR " + error);
        error.printStackTrace();
      } finally {
        done.countDown();
      }
    });
    done.await();
    log("DONE cases=" + CASES.size() + " (no crash in this JVM)");
    System.exit(0);
  }

  /** Parses the command line; returns false when the run should stop. */
  private static boolean parseArgs(String[] args) throws Exception {
    boolean any = false;
    for (int i = 0; i < args.length; i++) {
      String arg = args[i];
      switch (arg) {
        case "--matrix" -> {
          CASES.addAll(matrixCases());
          any = true;
        }
        case "--file" -> {
          CASES.addAll(fileCases(Path.of(require(args, ++i, "--file"))));
          any = true;
        }
        case "--session" -> {
          CASES.addAll(sessionCases(Path.of(require(args, ++i, "--session"))));
          any = true;
        }
        case "--out" -> outDir = Path.of(require(args, ++i, "--out"));
        case "--start" -> startIndex = Integer.parseInt(require(args, ++i, "--start"));
        case "--count" -> count = Math.max(0, Integer.parseInt(require(args, ++i, "--count")));
        case "--repeat" -> repeats = Math.max(1, Integer.parseInt(require(args, ++i, "--repeat")));
        case "--width" -> sceneWidth = Double.parseDouble(require(args, ++i, "--width"));
        case "--size" -> fontSize = Double.parseDouble(require(args, ++i, "--size"));
        case "--font" -> fontFamilies = normalizeFamilies(require(args, ++i, "--font"));
        case "--minlen" -> minLength = Integer.parseInt(require(args, ++i, "--minlen"));
        case "--dump" -> dumpAll = true;
        case "--gc" -> gcKilobytes = Math.max(0, Integer.parseInt(require(args, ++i, "--gc")));
        case "--cold-font" -> coldFont = true;
        case "--smoothing" -> smoothing = require(args, ++i, "--smoothing");
        case "--list" -> {
          for (int k = 0; k < CASES.size(); k++) {
            String text = CASES.get(k);
            System.out.println("CASE " + k + " len=" + text.length()
                + " lines=" + text.split("\n", -1).length + " preview=" + preview(text));
          }
          System.out.println("cases=" + CASES.size());
          return false;
        }
        default -> {
          System.out.println("unknown option: " + arg);
          return false;
        }
      }
    }
    return any;
  }

  private static String require(String[] args, int index, String option) {
    if (index >= args.length) {
      throw new IllegalArgumentException(option + " needs a value");
    }
    return args[index];
  }

  /**
   * Quotes every family that contains a space; JavaFX CSS silently falls back to the
   * default font when a multi-word family is not quoted, so an unquoted
   * {@code --font JetBrains Mono} would quietly test a different font.
   */
  private static String normalizeFamilies(String families) {
    StringBuilder out = new StringBuilder(families.length() + 8);
    for (String part : families.split(",")) {
      String family = part.trim();
      if (family.isEmpty()) {
        continue;
      }
      if (out.length() > 0) {
        out.append(", ");
      }
      if (family.indexOf(' ') >= 0 && !family.startsWith("\"")) {
        out.append('"').append(family).append('"');
      } else {
        out.append(family);
      }
    }
    return out.toString();
  }

  /** Builds the scene once, then renders every case on the FX thread. */
  private static void run() throws Exception {
    buildUi();
    log("java.version=" + System.getProperty("java.version")
        + " javafx.version=" + System.getProperty("javafx.version", "unknown")
        + " os=" + System.getProperty("os.name") + " " + System.getProperty("os.version"));
    log("font-families=" + fontFamilies + " size=" + fontSize + " width=" + sceneWidth);
    log("gc-pressure-kb=" + gcKilobytes
        + " max-mb=" + (Runtime.getRuntime().maxMemory() >> 20)
        + " cold-font=" + coldFont);
    log("resolved-font=" + detail.getFont());
    log("cases=" + CASES.size() + " start=" + startIndex + " repeat=" + repeats);

    for (int i = startIndex; i < CASES.size() && i < startIndex + count; i++) {
      render(i, CASES.get(i));
    }
  }

  /** Creates the exact node chain of FStatusRow.detail(String). */
  private static void buildUi() throws Exception {
    Path css = outDir.resolve("repro.css");
    String smoothingRule = smoothing.isEmpty() ? "" : """
        * { -fx-font-smoothing-type: %s; }
        """.formatted(smoothing);
    Files.writeString(css, (smoothingRule + """
        .f-status-row-name { -fx-font-size: 13px; -fx-font-weight: 500; }
        .f-status-row-argument { -fx-font-size: 12px; }
        .f-status-detail { -fx-padding: 0 12 10 40; }
        .f-status-detail-text {
            -fx-font-family: %s;
            -fx-font-size: %.2fpx;
            -fx-padding: 8 10 8 10;
        }
        """).formatted(fontFamilies, fontSize), StandardCharsets.UTF_8);

    detail = new Label("");
    detail.getStyleClass().add("f-status-detail-text");
    detail.setWrapText(false);
    detail.setMaxWidth(Region.USE_PREF_SIZE);

    host = new StackPane(detail);
    host.getStyleClass().add("f-status-detail-content");
    host.setAlignment(Pos.TOP_LEFT);
    host.setMaxWidth(Region.USE_PREF_SIZE);

    detailScroll = new ScrollPane(host);
    detailScroll.setFitToWidth(false);
    detailScroll.setFitToHeight(false);
    detailScroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
    detailScroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
    detailScroll.setMaxHeight(140);

    VBox detailBox = new VBox(detailScroll);
    detailBox.getStyleClass().add("f-status-detail");
    VBox.setMargin(detailBox, new Insets(8, 0, 10, 0));

    Label name = new Label("bash");
    name.getStyleClass().add("f-status-row-name");
    Label argument = new Label("command");
    argument.getStyleClass().add("f-status-row-argument");
    HBox line = new HBox(8, name, argument);
    line.setPadding(new Insets(0, 12, 0, 12));

    VBox row = new VBox(line, detailBox);
    VBox column = new VBox(row);
    column.setPadding(new Insets(16));

    ScrollPane conversation = new ScrollPane(column);
    conversation.setFitToWidth(true);
    Scene scene = new Scene(conversation, sceneWidth, 620);
    scene.getStylesheets().add(css.toUri().toString());

    stage = new Stage();
    stage.setScene(scene);
    stage.setTitle("JavaFX glyph-offset crash reproducer");
    stage.show();
  }

  /** Renders one case; the text is persisted before the layout pass. */
  private static void render(int index, String text) throws Exception {
    Files.writeString(outDir.resolve("current-case.txt"), safeText(text), StandardCharsets.UTF_8);
    if (dumpAll) {
      Path dir = outDir.resolve("cases");
      Files.createDirectories(dir);
      Files.writeString(dir.resolve("case-%05d.txt".formatted(index)), safeText(text),
          StandardCharsets.UTF_8);
    }
    log("CASE " + index + " len=" + text.length() + " lines=" + text.split("\n", -1).length
        + " preview=" + preview(text));
    if (coldFont) {
      clearFontCache();
      rebuildDetail();
    }
    detail.setText(text);
    for (int round = 0; round < repeats; round++) {
      layoutPass();
    }
    log("OK " + index);
  }

  /** The layout queries from the crash stack, root first. */
  private static void layoutPass() {
    pressure();
    Scene scene = stage.getScene();
    scene.getRoot().applyCss();
    scene.getRoot().layout();
    detail.prefWidth(-1);
    detail.prefHeight(-1);
    host.prefHeight(-1);
    detailScroll.applyCss();
    detailScroll.prefHeight(-1);
    detailScroll.layout();
    scene.getRoot().layout();
  }

  /**
   * Allocates {@link #gcKilobytes} KB of short-lived junk so the collector runs as
   * often as it did in the crashing application.
   */
  private static void pressure() {
    if (gcKilobytes <= 0) {
      return;
    }
    byte[] junk = new byte[gcKilobytes * 1024];
    junk[0] = 1;
    junk[junk.length - 1] = 1;
    junkSink += junk[0] + junk[junk.length - 1] + junk.length;
  }

  /**
   * Replaces the detail label with a brand-new node, so the CSS pass resolves the
   * font from scratch instead of reusing the property of an existing label.
   */
  private static void rebuildDetail() {
    Label label = new Label("");
    label.getStyleClass().add("f-status-detail-text");
    label.setWrapText(false);
    label.setMaxWidth(Region.USE_PREF_SIZE);
    // A direct font lookup makes the factory build a new resource even though CSS
    // has not been applied to this node yet; CSS then reuses what it just cached.
    label.setFont(Font.font(firstFamily(), fontSize));
    host.getChildren().setAll(label);
    detail = label;
  }

  /**
   * Empties the font factory caches through reflection (they are package private
   * and {@code PrismFontFactory} exposes no public reset in JavaFX 27).
   *
   * <p>Dropping the last strong reference to a {@code PrismFontFile} hands it to
   * the font disposer, so the next lookup reads and parses the font file again —
   * the {@code FontFileReader.readFromFile} call that the crashing thread was
   * still compiling.</p>
   */
  private static void clearFontCache() {
    try {
      Class<?> type = Class.forName("com.sun.javafx.font.PrismFontFactory");
      Object factory = type.getMethod("getFontFactory").invoke(null);
      String[] fields = {"fontResourceMap", "compResourceMap", "fileNameToFontResourceMap"};
      for (String name : fields) {
        java.lang.reflect.Field field = type.getDeclaredField(name);
        field.setAccessible(true);
        Object value = field.get(factory);
        if (value instanceof java.util.Map<?, ?> map) {
          map.clear();
        }
      }
      if (!cacheCleared) {
        cacheCleared = true;
        log("font-cache-cleared fields=" + String.join(",", fields));
      }
    } catch (ReflectiveOperationException | RuntimeException error) {
      if (!cacheCleared) {
        cacheCleared = true;
        log("font-cache-clear-failed " + error);
      }
    }
  }

  /** First family of the configured list, without CSS quotes. */
  private static String firstFamily() {
    for (String part : fontFamilies.split(",")) {
      String family = part.trim();
      if (!family.isEmpty()) {
        return family.startsWith("\"") && family.endsWith("\"")
            ? family.substring(1, family.length() - 1) : family;
      }
    }
    return "System";
  }

  // ------------------------------------------------------------------
  // Case sources
  // ------------------------------------------------------------------
  /** Synthetic matrix: characters that are missing from the primary family. */
  private static List<String> matrixCases() {
    String esc = "\u001b";
    String cjk = "删除失败，文件仍存在";
    String emoji = "\uD83D\uDE80";
    String zwj = "\uD83D\uDC68\u200D\uD83D\uDC69\u200D\uD83D\uDC67";
    String combining = "e\u0301\u0301\u0301";
    String loneSurrogate = Character.toString((char) 0xD800);
    String[] prefixes = {
        esc,
        esc + "[31;1m",
        esc + "[0m",
        cjk,
        emoji,
        zwj,
        combining,
        "\u2764\uFE0F",
        "مرحبا",
        "ก\u0E33",
        "नमस्ते",
        "\u200B",
        "\u00A0",
        "┌─┬─┐",
        "\u0001",
        "\u0007",
        loneSurrogate,
    };
    String tail = "D:\\IdeaProjects\\FableCode\\app\\src\\main\\java\\com\\fablecode\\acp\\AcpClient.java";
    String[] suffixes = {"", "abc", tail, "\nabc\ndef", "\t", "\n" + tail + "\n" + tail};

    List<String> cases = new ArrayList<>();
    cases.add("Get-Location\n\n" + esc + "[32;1mPath" + esc + "[0m\n"
        + esc + "[32;1m----" + esc + "[0m\nD:\\IdeaProjects\\FableCode\n\n"
        + "{\"metadata\":{\"status\":\"completed\",\"exit\":0}}");
    cases.add("del permission_test.txt\n" + esc + "[31;1mif: " + esc + "[31;1m"
        + cjk + esc + "[0m\n" + esc + "[31;1m" + esc + "[31;1m"
        + "请检查命令名称的拼写" + esc + "[0m");
    for (String prefix : prefixes) {
      for (String suffix : suffixes) {
        cases.add(prefix + suffix);
      }
    }
    StringBuilder ansiBlock = new StringBuilder();
    for (int i = 0; i < 40; i++) {
      ansiBlock.append(esc).append("[3").append(i % 8).append(";1m")
          .append("line ").append(i).append(" 命令输出 ").append(esc).append("[0m\n");
    }
    cases.add(ansiBlock.toString());
    cases.add("a".repeat(4096));
    cases.add(cjk + "a".repeat(4096));
    cases.add((cjk + "\n").repeat(200));
    cases.add("a\r\nb\r\nc");
    cases.add("a\u0000b\u007Fc\u0085d");
    return cases;
  }

  /** One case per line; {@code \n}, {@code \t}, {@code \\} and {@code \}{@code uXXXX} decode. */
  private static List<String> fileCases(Path path) throws Exception {
    List<String> cases = new ArrayList<>();
    for (String line : Files.readAllLines(path, StandardCharsets.UTF_8)) {
      if (line.isBlank()) {
        continue;
      }
      cases.add(unescape(line));
    }
    return cases;
  }

  /**
   * Harvests every JSON string value from a session snapshot; that is the set of
   * texts the conversation view can lay out (message markdown, tool details...).
   */
  private static List<String> sessionCases(Path path) throws Exception {
    String json = Files.readString(path, StandardCharsets.UTF_8);
    LinkedHashSet<String> unique = new LinkedHashSet<>();
    StringBuilder current = null;
    for (int i = 0; i < json.length(); i++) {
      char ch = json.charAt(i);
      if (current == null) {
        if (ch == '"') {
          current = new StringBuilder();
        }
        continue;
      }
      if (ch == '\\' && i + 1 < json.length()) {
        char next = json.charAt(++i);
        switch (next) {
          case 'n' -> current.append('\n');
          case 'r' -> current.append('\r');
          case 't' -> current.append('\t');
          case 'b' -> current.append('\b');
          case 'f' -> current.append('\f');
          case 'u' -> {
            if (i + 4 < json.length()) {
              current.append((char) Integer.parseInt(json.substring(i + 1, i + 5), 16));
              i += 4;
            }
          }
          default -> current.append(next);
        }
        continue;
      }
      if (ch == '"') {
        if (current.length() >= minLength) {
          unique.add(current.toString());
        }
        current = null;
        continue;
      }
      current.append(ch);
    }
    List<String> cases = new ArrayList<>(unique);
    System.out.println("session strings=" + cases.size() + " minlen=" + minLength);
    return cases;
  }

  /** Resolves escape sequences of the case file format. */
  private static String unescape(String line) {
    StringBuilder builder = new StringBuilder(line.length());
    for (int i = 0; i < line.length(); i++) {
      char ch = line.charAt(i);
      if (ch != '\\' || i + 1 >= line.length()) {
        builder.append(ch);
        continue;
      }
      char next = line.charAt(++i);
      switch (next) {
        case 'n' -> builder.append('\n');
        case 'r' -> builder.append('\r');
        case 't' -> builder.append('\t');
        case '\\' -> builder.append('\\');
        case 'u' -> {
          if (i + 4 < line.length()) {
            builder.append((char) Integer.parseInt(line.substring(i + 1, i + 5), 16));
            i += 4;
          }
        }
        default -> builder.append(next);
      }
    }
    return builder.toString();
  }

  // ------------------------------------------------------------------
  // Diagnostics
  // ------------------------------------------------------------------

  /** Appends one line to repro.log and to stdout. */
  private static void log(String line) {
    try {
      Files.writeString(logFile, safeText(line) + "\n", StandardCharsets.UTF_8,
          StandardOpenOption.CREATE, StandardOpenOption.APPEND);
    } catch (Exception ignored) {
      // Logging must never mask the crash under investigation.
    }
    System.out.println(line);
  }

  /**
   * Replaces unpaired surrogates so the text can be written as UTF-8; the
   * in-memory string handed to the layout keeps the original code units.
   */
  private static String safeText(String text) {
    StringBuilder builder = new StringBuilder(text.length());
    for (int i = 0; i < text.length(); i++) {
      char ch = text.charAt(i);
      if (Character.isHighSurrogate(ch)) {
        if (i + 1 < text.length() && Character.isLowSurrogate(text.charAt(i + 1))) {
          builder.append(ch).append(text.charAt(++i));
        } else {
          builder.append('?');
        }
      } else if (Character.isLowSurrogate(ch)) {
        builder.append('?');
      } else {
        builder.append(ch);
      }
    }
    return builder.toString();
  }

  /** First 160 characters, control characters escaped. */
  private static String preview(String text) {
    StringBuilder builder = new StringBuilder();
    for (int i = 0; i < text.length() && builder.length() < 160; i++) {
      char ch = text.charAt(i);
      builder.append(ch < 0x20 || ch == 0x7F ? "\\u%04X".formatted((int) ch) : ch);
    }
    return builder.toString();
  }
}