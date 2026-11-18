package com.fableui.ui.testing;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 框架边界守卫：{@code com.fableui.ui} 的框架包不得反向依赖应用代码。
 *
 * <p>
 * 组件要能单独抽走，靠的不是目录挪动，而是依赖方向。这里用源码扫描代替 ArchUnit
 * （本地仓库没有该依赖，离线构建装不上）：
 * </p>
 *
 * <ul>
 *   <li>框架包（core / components / theme / layout / dialog / titlebar 与 {@code ui} 根）
 *       禁止出现任何 {@code com.fablecode} 引用（应用层包名）；</li>
 *   <li>框架代码不得读取 {@code fablecode.*} 这类应用自己的系统属性——
 *       离屏等运行模式走 {@link com.fableui.ui.core.FxTestMode}。</li>
 * </ul>
 *
 * <p>
 * 2026-11-18 起应用专用组件与图标资源已下沉 app 模块，框架侧一个应用类都不该再看到；
 * Maven 依赖方向（app → fableui）是第二道守卫，这里是源码级的第一道。
 * </p>
 */
class UiFrameworkBoundaryTest {

  /** 源码根：surefire 以模块目录为工作目录。 */
  private static final Path SOURCE_ROOT =
      Path.of(System.getProperty("basedir", "."), "src", "main", "java");

  /** 框架包（相对 {@code com/fableui/ui}）。 */
  private static final List<String> FRAMEWORK_PACKAGES =
      List.of("core", "components", "theme", "layout", "dialog", "titlebar");

  /** import 语句里的应用包全限定名（出现即违规）。 */
  private static final Pattern IMPORT = Pattern.compile(
      "^\\s*import\\s+(?:static\\s+)?(com\\.fablecode\\.[\\w.]+)\\s*;", Pattern.MULTILINE);

  /** 全限定名直接写在代码里的情况（例如 {@code com.fablecode.i18n.I18n.get(...)}）。 */
  private static final Pattern QUALIFIED = Pattern.compile(
      "com\\.fablecode\\.\\w+");

  /** 应用专属系统属性前缀。 */
  private static final Pattern APP_PROPERTY = Pattern.compile("\"fablecode\\.[\\w.]+\"");

  /** 框架包不得依赖应用代码。 */
  @Test
  void frameworkDoesNotDependOnApplicationPackages() throws IOException {
    List<String> violations = new ArrayList<>();
    for (Path file : frameworkSources()) {
      String text = Files.readString(file, StandardCharsets.UTF_8);
      Matcher imports = IMPORT.matcher(text);
      while (imports.find()) {
        violations.add(location(file, text, imports.start()) + " -> " + imports.group(1));
      }
      Matcher qualified = QUALIFIED.matcher(text);
      while (qualified.find()) {
        violations.add(location(file, text, qualified.start()) + " -> " + qualified.group());
      }
    }
    assertTrue(violations.isEmpty(),
        "framework package has application dependencies (components cannot be extracted standalone):\n"
            + String.join("\n", violations));
  }

  /** 框架代码不读取应用自己的系统属性。 */
  @Test
  void frameworkDoesNotReadApplicationSystemProperties() throws IOException {
    List<String> violations = new ArrayList<>();
    for (Path file : frameworkSources()) {
      String text = Files.readString(file, StandardCharsets.UTF_8);
      Matcher property = APP_PROPERTY.matcher(text);
      while (property.find()) {
        violations.add(location(file, text, property.start()) + " -> " + property.group());
      }
    }
    assertTrue(violations.isEmpty(),
        "framework code must not read application system properties, use FxTestMode instead:\n"
            + String.join("\n", violations));
  }

  /** 枚举框架包下的源文件（含 {@code ui} 根目录下的类）。 */
  private static List<Path> frameworkSources() throws IOException {
    assertTrue(Files.isDirectory(SOURCE_ROOT), "source root not found: " + SOURCE_ROOT.toAbsolutePath());
    Path uiRoot = SOURCE_ROOT.resolve("com/fableui/ui");
    List<Path> files = new ArrayList<>();
    try (Stream<Path> rootFiles = Files.list(uiRoot)) {
      rootFiles.filter(path -> path.toString().endsWith(".java")).forEach(files::add);
    }
    for (String pkg : FRAMEWORK_PACKAGES) {
      Path dir = uiRoot.resolve(pkg);
      assertTrue(Files.isDirectory(dir), "missing framework package: " + dir);
      try (Stream<Path> packageFiles = Files.walk(dir)) {
        packageFiles.filter(path -> path.toString().endsWith(".java")).forEach(files::add);
      }
    }
    return files;
  }

  /** 把字符偏移换算成 {@code 文件:行号}。 */
  private static String location(Path file, String text, int offset) {
    int line = (int) text.substring(0, offset).chars().filter(ch -> ch == '\n').count() + 1;
    return file.getFileName() + ":" + line;
  }
}
