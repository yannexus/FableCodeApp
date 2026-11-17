package com.fablecode.ui.testing;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 框架边界守卫：{@code com.fablecode.ui} 的框架包不得反向依赖应用代码。
 *
 * <p>
 * 组件要能单独抽走，靠的不是目录挪动，而是依赖方向。这里用源码扫描代替 ArchUnit
 * （本地仓库没有该依赖，离线构建装不上）：
 * </p>
 *
 * <ul>
 *   <li>框架包（core / components / icon / theme / layout / dialog / titlebar 与 {@code ui} 根）
 *       禁止 import {@code com.fablecode} 下除 {@code ui} 以外的任何包；</li>
 *   <li>框架代码不得读取 {@code fablecode.*} 这类应用自己的系统属性——
 *       离屏等运行模式走 {@link com.fablecode.ui.core.FxTestMode}。</li>
 * </ul>
 *
 * <p>
 * 应用页面（{@code ui.shell}、{@code ui.conversation}）不受此约束：它们本来就是应用层。
 * </p>
 */
class UiFrameworkBoundaryTest {

  /** 源码根：surefire 以模块目录为工作目录。 */
  private static final Path SOURCE_ROOT =
      Path.of(System.getProperty("basedir", "."), "src", "main", "java");

  /** 框架包（相对 {@code com/fablecode/ui}）。 */
  private static final List<String> FRAMEWORK_PACKAGES =
      List.of("core", "components", "icon", "theme", "layout", "dialog", "titlebar");

  /** 应用侧包：框架不得依赖。 */
  private static final Set<String> APP_PACKAGES = Set.of(
      "acp", "agent", "git", "i18n", "logging", "runtime", "session", "settings", "workspace");

  /** import 语句里的全限定名。 */
  private static final Pattern IMPORT = Pattern.compile(
      "^\\s*import\\s+(?:static\\s+)?(com\\.fablecode\\.[\\w.]+)\\s*;", Pattern.MULTILINE);

  /** 全限定名直接写在代码里的情况（例如 {@code com.fablecode.i18n.I18n.get(...)}）。 */
  private static final Pattern QUALIFIED = Pattern.compile(
      "com\\.fablecode\\.(\\w+)\\.");

  /** 应用专属系统属性前缀。 */
  private static final Pattern APP_PROPERTY = Pattern.compile("\"fablecode\\.[\\w.]+\"");

  /** 框架包不得依赖应用包。 */
  @Test
  void frameworkDoesNotDependOnApplicationPackages() throws IOException {
    List<String> violations = new ArrayList<>();
    for (Path file : frameworkSources()) {
      String text = Files.readString(file, StandardCharsets.UTF_8);
      Matcher imports = IMPORT.matcher(text);
      while (imports.find()) {
        String imported = imports.group(1);
        if (!imported.startsWith("com.fablecode.ui.")) {
          violations.add(location(file, text, imports.start()) + " -> " + imported);
        }
      }
      Matcher qualified = QUALIFIED.matcher(text);
      while (qualified.find()) {
        String pkg = qualified.group(1);
        if (APP_PACKAGES.contains(pkg)) {
          violations.add(location(file, text, qualified.start()) + " -> com.fablecode." + pkg + ".*");
        }
      }
    }
    assertTrue(violations.isEmpty(),
        "框架包出现应用依赖（组件将无法单独抽出）：\n" + String.join("\n", violations));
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
        "框架代码不得读取应用系统属性，运行模式请走 FxTestMode：\n"
            + String.join("\n", violations));
  }

  /** 枚举框架包下的源文件（含 {@code ui} 根目录下的类）。 */
  private static List<Path> frameworkSources() throws IOException {
    assertTrue(Files.isDirectory(SOURCE_ROOT), "找不到源码根：" + SOURCE_ROOT.toAbsolutePath());
    Path uiRoot = SOURCE_ROOT.resolve("com/fablecode/ui");
    List<Path> files = new ArrayList<>();
    try (Stream<Path> rootFiles = Files.list(uiRoot)) {
      rootFiles.filter(path -> path.toString().endsWith(".java")).forEach(files::add);
    }
    for (String pkg : FRAMEWORK_PACKAGES) {
      Path dir = uiRoot.resolve(pkg);
      assertTrue(Files.isDirectory(dir), "缺少框架包：" + dir);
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
