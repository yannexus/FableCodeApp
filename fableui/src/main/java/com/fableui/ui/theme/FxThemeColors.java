package com.fableui.ui.theme;

import com.fableui.ui.core.FxLog;
import com.fableui.ui.core.FxThread;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javafx.scene.Group;
import javafx.scene.Scene;
import javafx.scene.layout.Background;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import javafx.scene.paint.Paint;

/**
 * 语义色读取：把 JavaFX CSS 的 looked-up color 暴露成 {@link Color} 对象。
 *
 * <p>
 * 颜色真源是 CSS（决策 3），但有些地方<b>必须</b>拿到 {@code Color}：离屏渲染、原生层（DWM 边框色）、
 * 自绘图形、给 {@code Canvas} 用。本类就是这条「CSS → Java」的单向桥。
 * </p>
 *
 * <p>
 * <b>怎么读到 looked-up color</b>：JavaFX 没有「按名字取变量」的公开 API，所以这里用一个
 * 离屏探针——临时 {@code Scene} 挂同样的样式表 → 根节点拿到 {@code .root} 的 token 定义 →
 * 在其下放一个 {@link Region}，用 {@code -fx-background-color: <token>} 让 CSS 引擎解析，
 * 再读回 {@link Background}。全程不碰调用方的场景树，也不修改任何节点。
 * </p>
 *
 * <p>
 * <b>约束</b>：必须在 JavaFX Application Thread 上调用（要建 {@code Scene} 与跑 CSS 计算）；
 * 结果按「样式表清单 + token」缓存，主题切换时由调用方调 {@link #invalidate()} 清空。
 * token 不存在时不抛异常——记一次 WARN 并返回调用方给的 fallback（迁移文档 §4.4 验收项）。
 * </p>
 */
public final class FxThemeColors {

  /** 缓存：key = 样式表清单 + token，value = 解析结果（{@code null} 表示解析不出来）。 */
  private static final Map<String, Color> CACHE = new HashMap<>();

  /** 已经记过 WARN 的 token（同一 token 不重复刷日志）。 */
  private static final Set<String> WARNED = new HashSet<>();

  /** 探针节点用的 style class（无样式含义，仅避免与业务节点撞名）。 */
  private static final String PROBE_STYLE_CLASS = "f-fableui-color-probe";

  /**
   * 工具类不允许实例化。
   */
  private FxThemeColors() {
  }

  /**
   * 从场景中取语义色。
   *
   * @param scene    目标场景（取其样式表清单）
   * @param token    token 名，形如 {@code -fx-fableui-window-background}
   * @param fallback 取不到时的兜底色（不抛异常）
   * @return 颜色
   * @throws IllegalStateException 不在 JavaFX Application Thread 上调用时抛出
   */
  public static Color color(Scene scene, String token, Color fallback) {
    if (token == null || token.isBlank()) {
      warnOnce(String.valueOf(token), "token name must not be empty");
      return fallback;
    }
    if (scene == null) {
      warnOnce(token, "scene is empty (window not created yet)");
      return fallback;
    }
    FxThread.checkUiThread("reading theme color " + token);
    Color resolved = resolve(scene.getStylesheets(), token);
    if (resolved == null) {
      warnOnce(token, "token not found in CSS");
      return fallback;
    }
    return resolved;
  }

  /**
   * 清空缓存（主题切换后必须调用，否则会读到上一个主题的颜色）。
   */
  public static void invalidate() {
    synchronized (CACHE) {
      CACHE.clear();
    }
  }

  /**
   * 取某个场景的语义色视图：{@code FxThemeColors.of(scene).windowBackground()}。
   *
   * <p>
   * 访问器名是**手写语义名**（不保证与 token 名一一对应），内部读 looked-up color；这样业务代码
   * 永远不用记 {@code -fx-fableui-xxx} 这类字符串，改 token 名也不会波及调用方。
   * </p>
   *
   * @param scene 目标场景
   * @return 语义色视图（轻量对象，可临时创建；内部仍然走缓存）
   */
  public static Scheme of(Scene scene) {
    return new Scheme(scene);
  }

  /**
   * 语义色视图：把一个场景的 token 读成有名字的颜色。
   *
   * <p>
   * 缺失 token 时返回<b>品红</b>并记一次 WARN —— 与「缺 key 就显示 key 本身」同一套思路：
   * 让漏定义一眼可见，而不是静默变成透明或黑色。
   * </p>
   */
  public static final class Scheme {

    /** 缺失 token 的兜底色（品红，醒目）。 */
    private static final Color MISSING = Color.web("#FF00FF");

    /** 目标场景。 */
    private final Scene scene;

    /**
     * 构造（只由 {@link FxThemeColors#of(Scene)} 调用）。
     *
     * @param scene 目标场景
     */
    private Scheme(Scene scene) {
      this.scene = scene;
    }

    // ===================== 窗口与标题栏 =====================

    /**
     * 窗口底色。
     *
     * @return 颜色（token {@code -fx-fableui-window-background}）
     */
    public Color windowBackground() {
      return get("-fx-fableui-window-background");
    }

    /**
     * 标题栏 / 覆盖层底色。
     *
     * @return 颜色（token {@code -fx-fableui-title-background}）
     */
    public Color titleBackground() {
      return get("-fx-fableui-title-background");
    }

    /**
     * 内容区底色（= 窗口底色）。
     *
     * @return 颜色（token {@code -fx-fableui-content-background}）
     */
    public Color contentBackground() {
      return get("-fx-fableui-content-background");
    }

    /**
     * 覆盖层（弹层 / 抽屉）底色。
     *
     * @return 颜色（token {@code -fx-fableui-background-overlay}）
     */
    public Color backgroundOverlay() {
      return get("-fx-fableui-background-overlay");
    }

    /**
     * 凹陷底色（输入框内部 / 代码块 / 预格式块）。
     *
     * <p>
     * 与窗口底、控件底一起构成「凸—平—凹」三档表面：窗口 &lt; 控件 &gt; 凹陷。
     * 只靠底色深浅区分层次，不额外画边，所以数值必须按主题各给一份。
     * </p>
     *
     * @return 颜色（token {@code -fx-fableui-sunken}）
     */
    public Color sunken() {
      return get("-fx-fableui-sunken");
    }

    /**
     * 标题文字色（= 主文字色）。
     *
     * @return 颜色（token {@code -fx-fableui-title-text}）
     */
    public Color titleText() {
      return get("-fx-fableui-title-text");
    }

    /**
     * 系统按钮图标色（= 常规文字色）。
     *
     * @return 颜色（token {@code -fx-fableui-system-button-icon}）
     */
    public Color systemButtonIcon() {
      return get("-fx-fableui-system-button-icon");
    }

    /**
     * 系统按钮悬停底色。
     *
     * @return 颜色（token {@code -fx-fableui-title-button-hover}）
     */
    public Color titleButtonHover() {
      return get("-fx-fableui-title-button-hover");
    }

    /**
     * 系统按钮按下底色。
     *
     * @return 颜色（token {@code -fx-fableui-title-button-pressed}）
     */
    public Color titleButtonPressed() {
      return get("-fx-fableui-title-button-pressed");
    }

    // ===================== 文字层级 =====================

    /**
     * 主文字色。
     *
     * @return 颜色（token {@code -fx-fableui-text-primary}）
     */
    public Color textPrimary() {
      return get("-fx-fableui-text-primary");
    }

    /**
     * 常规文字色。
     *
     * @return 颜色（token {@code -fx-fableui-text-regular}）
     */
    public Color textRegular() {
      return get("-fx-fableui-text-regular");
    }

    /**
     * 次要文字色。
     *
     * @return 颜色（token {@code -fx-fableui-text-secondary}）
     */
    public Color textSecondary() {
      return get("-fx-fableui-text-secondary");
    }

    /**
     * 占位文字色（输入框提示）。
     *
     * @return 颜色（token {@code -fx-fableui-text-placeholder}）
     */
    public Color textPlaceholder() {
      return get("-fx-fableui-text-placeholder");
    }

    /**
     * 禁用文字色。
     *
     * @return 颜色（token {@code -fx-fableui-text-disabled}）
     */
    public Color textDisabled() {
      return get("-fx-fableui-text-disabled");
    }

    /**
     * 成功文字色（校验通过 / 完成提示）。
     *
     * <p>
     * 不是 {@link #colorSuccess()}：那个色是给「白字压在它上面」的实心块用的，
     * 反过来当文字用在深色底上只有 3.x:1。
     * </p>
     *
     * @return 颜色（token {@code -fx-fableui-text-success}）
     */
    public Color textSuccess() {
      return get("-fx-fableui-text-success");
    }

    /**
     * 危险文字色（字段错误 / 必填星号）。
     *
     * @return 颜色（token {@code -fx-fableui-text-danger}）
     */
    public Color textDanger() {
      return get("-fx-fableui-text-danger");
    }

    // ===================== 边框 / 填充 / 控件底 =====================

    /**
     * 常规边框色。
     *
     * @return 颜色（token {@code -fx-fableui-border}）
     */
    public Color border() {
      return get("-fx-fableui-border");
    }

    /**
     * 浅边框色。
     *
     * @return 颜色（token {@code -fx-fableui-border-light}）
     */
    public Color borderLight() {
      return get("-fx-fableui-border-light");
    }

    /**
     * 更浅边框色。
     *
     * @return 颜色（token {@code -fx-fableui-border-lighter}）
     */
    public Color borderLighter() {
      return get("-fx-fableui-border-lighter");
    }

    /**
     * 悬停边框色。
     *
     * @return 颜色（token {@code -fx-fableui-border-hover}）
     */
    public Color borderHover() {
      return get("-fx-fableui-border-hover");
    }

    /**
     * 控件常态底色。
     *
     * @return 颜色（token {@code -fx-fableui-control-background}）
     */
    public Color controlBackground() {
      return get("-fx-fableui-control-background");
    }

    /**
     * 控件按下底色。
     *
     * @return 颜色（token {@code -fx-fableui-control-pressed-background}）
     */
    public Color controlPressedBackground() {
      return get("-fx-fableui-control-pressed-background");
    }

    /**
     * 控件禁用底色。
     *
     * @return 颜色（token {@code -fx-fableui-control-disabled-background}）
     */
    public Color controlDisabledBackground() {
      return get("-fx-fableui-control-disabled-background");
    }

    /**
     * 控件禁用文字色。
     *
     * @return 颜色（token {@code -fx-fableui-control-disabled-text}）
     */
    public Color controlDisabledText() {
      return get("-fx-fableui-control-disabled-text");
    }

    /**
     * 填充第 1 档（表格斑马行 / 骨架屏底）。
     *
     * @return 颜色（token {@code -fx-fableui-fill}）
     */
    public Color fill() {
      return get("-fx-fableui-fill");
    }

    /**
     * 填充第 2 档（表格悬停行 / 下拉悬停）。
     *
     * @return 颜色（token {@code -fx-fableui-fill-light}）
     */
    public Color fillLight() {
      return get("-fx-fableui-fill-light");
    }

    /**
     * 填充第 3 档（最轻的分组底色）。
     *
     * @return 颜色（token {@code -fx-fableui-fill-lighter}）
     */
    public Color fillLighter() {
      return get("-fx-fableui-fill-lighter");
    }

    // ===================== 语义基色与焦点 =====================

    /**
     * 主色。
     *
     * @return 颜色（token {@code -fx-fableui-color-primary}）
     */
    public Color colorPrimary() {
      return get("-fx-fableui-color-primary");
    }

    /**
     * 选中 / 激活底色（主色的低透明度合成色）。
     *
     * <p>
     * 用于表格选中行、激活的图标按钮、当前分支等。半透明而不是实色，是因为它要压在
     * 窗口底、控件底、浮层底上都成立；实色只能对准其中一种。
     * </p>
     *
     * @return 颜色（token {@code -fx-fableui-accent-soft}）
     */
    public Color accentSoft() {
      return get("-fx-fableui-accent-soft");
    }

    /**
     * 选中项里的强调文字色。
     *
     * <p>
     * 不要用 {@link #colorPrimary()} 当选中态文字：主色按「白字压在它上面」设计，
     * 反过来当文字用时对比不足（深色主题对窗口底只有 3.84:1）。
     * </p>
     *
     * @return 颜色（token {@code -fx-fableui-accent-text}）
     */
    public Color accentText() {
      return get("-fx-fableui-accent-text");
    }

    /**
     * 成功色。
     *
     * @return 颜色（token {@code -fx-fableui-color-success}）
     */
    public Color colorSuccess() {
      return get("-fx-fableui-color-success");
    }

    /**
     * 警告色。
     *
     * @return 颜色（token {@code -fx-fableui-color-warning}）
     */
    public Color colorWarning() {
      return get("-fx-fableui-color-warning");
    }

    /**
     * 危险色。
     *
     * @return 颜色（token {@code -fx-fableui-color-danger}）
     */
    public Color colorDanger() {
      return get("-fx-fableui-color-danger");
    }

    /**
     * 信息色。
     *
     * @return 颜色（token {@code -fx-fableui-color-info}）
     */
    public Color colorInfo() {
      return get("-fx-fableui-color-info");
    }

    /**
     * 控件焦点边框色。
     *
     * @return 颜色（token {@code -fx-fableui-control-focus}）
     */
    public Color controlFocus() {
      return get("-fx-fableui-control-focus");
    }

    /**
     * 控件焦点光晕（半透明）。
     *
     * @return 颜色（token {@code -fx-fableui-control-focus-ring}）
     */
    public Color controlFocusRing() {
      return get("-fx-fableui-control-focus-ring");
    }

    /**
     * 校验失败的焦点光晕（半透明）。
     *
     * @return 颜色（token {@code -fx-fableui-control-focus-ring-error}）
     */
    public Color controlFocusRingError() {
      return get("-fx-fableui-control-focus-ring-error");
    }

    /**
     * 按钮焦点环（半透明）。
     *
     * @return 颜色（token {@code -fx-fableui-button-focus-ring}）
     */
    public Color buttonFocusRing() {
      return get("-fx-fableui-button-focus-ring");
    }

    // ===================== 滚动条 / 下拉 / 骨架屏 / 蒙层 =====================

    /**
     * 滚动条轨道色。
     *
     * @return 颜色（token {@code -fx-fableui-scroll-track}）
     */
    public Color scrollTrack() {
      return get("-fx-fableui-scroll-track");
    }

    /**
     * 滚动条滑块色。
     *
     * @return 颜色（token {@code -fx-fableui-scroll-thumb}）
     */
    public Color scrollThumb() {
      return get("-fx-fableui-scroll-thumb");
    }

    /**
     * 滚动条滑块悬停色。
     *
     * @return 颜色（token {@code -fx-fableui-scroll-thumb-hover}）
     */
    public Color scrollThumbHover() {
      return get("-fx-fableui-scroll-thumb-hover");
    }

    /**
     * 下拉菜单项悬停底色。
     *
     * @return 颜色（token {@code -fx-fableui-dropdown-hover-background}）
     */
    public Color dropdownHoverBackground() {
      return get("-fx-fableui-dropdown-hover-background");
    }

    /**
     * 下拉菜单项按下底色。
     *
     * @return 颜色（token {@code -fx-fableui-dropdown-pressed-background}）
     */
    public Color dropdownPressedBackground() {
      return get("-fx-fableui-dropdown-pressed-background");
    }

    /**
     * 骨架屏底色。
     *
     * @return 颜色（token {@code -fx-fableui-skeleton-background}）
     */
    public Color skeletonBackground() {
      return get("-fx-fableui-skeleton-background");
    }

    /**
     * 骨架屏扫光高光（半透明）。
     *
     * @return 颜色（token {@code -fx-fableui-skeleton-sheen}）
     */
    public Color skeletonSheen() {
      return get("-fx-fableui-skeleton-sheen");
    }

    /**
     * 按钮加载遮罩（半透明）。
     *
     * @return 颜色（token {@code -fx-fableui-button-loading-mask}）
     */
    public Color buttonLoadingMask() {
      return get("-fx-fableui-button-loading-mask");
    }

    /**
     * 加载层遮罩（半透明）。
     *
     * @return 颜色（token {@code -fx-fableui-loading-mask}）
     */
    public Color loadingMask() {
      return get("-fx-fableui-loading-mask");
    }

    /**
     * 文本选中底色（半透明）。
     *
     * @return 颜色（token {@code -fx-fableui-text-selection-background}）
     */
    public Color textSelectionBackground() {
      return get("-fx-fableui-text-selection-background");
    }

    /**
     * 文本选中文字色。
     *
     * @return 颜色（token {@code -fx-fableui-text-selection-foreground}）
     */
    public Color textSelectionForeground() {
      return get("-fx-fableui-text-selection-foreground");
    }

    /**
     * 卡片外发光阴影起始色（半透明）。
     *
     * @return 颜色（token {@code -fx-fableui-card-shadow}）
     */
    public Color cardShadow() {
      return get("-fx-fableui-card-shadow");
    }

    /**
     * 读一个 token（缺失时返回品红并记 WARN）。
     *
     * @param token token 名
     * @return 颜色
     */
    private Color get(String token) {
      return color(scene, token, MISSING);
    }
  }

  /**
   * 解析一个 token（带缓存）。
   *
   * @param stylesheets 样式表清单
   * @param token       token 名
   * @return 颜色；解析不出来为 {@code null}
   */
  private static Color resolve(List<String> stylesheets, String token) {
    String key = String.join("|", stylesheets) + '#' + token;
    synchronized (CACHE) {
      if (CACHE.containsKey(key)) {
        return CACHE.get(key);
      }
    }
    Color color = probe(stylesheets, token);
    synchronized (CACHE) {
      CACHE.put(key, color);
    }
    return color;
  }

  /**
   * 用离屏探针解析 token。
   *
   * @param stylesheets 样式表清单
   * @param token       token 名
   * @return 颜色；解析不出来为 {@code null}
   */
  private static Color probe(List<String> stylesheets, String token) {
    try {
      // 临时场景：根节点自动获得 "root" style class，从而拿到 tokens.css 里 `.root` 的定义
      Group root = new Group();
      Scene probeScene = new Scene(root);
      probeScene.getStylesheets().setAll(stylesheets);
      Region probe = new Region();
      probe.getStyleClass().add(PROBE_STYLE_CLASS);
      // 框架内部的取值手段，不是给业务用的样式注入：这里只让 CSS 引擎把 token 解析成 Paint
      probe.setStyle("-fx-background-color: " + token + ";");
      root.getChildren().add(probe);
      probe.applyCss();
      Background background = probe.getBackground();
      if (background == null || background.getFills().isEmpty()) {
        return null;
      }
      Paint fill = background.getFills().get(0).getFill();
      return fill instanceof Color color ? color : null;
    } catch (Throwable throwable) {
      FxLog.debug("FxThemeColors", "failed to parse token: " + token, throwable);
      return null;
    }
  }

  /**
   * 记一次性 WARN（同一 token 只记一次）。
   *
   * @param token   token 名
   * @param reason  原因
   */
  private static void warnOnce(String token, String reason) {
    boolean first;
    synchronized (WARNED) {
      first = WARNED.add(token);
    }
    if (first) {
      FxLog.warn("FxThemeColors", "color lookup failed (" + reason + "), falling back to: " + token, null);
    }
  }
}
