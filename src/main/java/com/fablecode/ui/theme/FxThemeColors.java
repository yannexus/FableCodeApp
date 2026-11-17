package com.fablecode.ui.theme;

import com.fablecode.ui.core.FxLog;
import com.fablecode.ui.core.FxThread;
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
 * 结果按「样式表清单 + token」缓存，主题切换时由 {@code FableCode} 调 {@link #invalidate()} 清空。
 * token 不存在时不抛异常——记一次 WARN 并返回调用方给的 fallback（迁移文档 §4.4 验收项）。
 * </p>
 */
public final class FxThemeColors {

  /** 缓存：key = 样式表清单 + token，value = 解析结果（{@code null} 表示解析不出来）。 */
  private static final Map<String, Color> CACHE = new HashMap<>();

  /** 已经记过 WARN 的 token（同一 token 不重复刷日志）。 */
  private static final Set<String> WARNED = new HashSet<>();

  /** 探针节点用的 style class（无样式含义，仅避免与业务节点撞名）。 */
  private static final String PROBE_STYLE_CLASS = "f-fablecode-color-probe";

  /**
   * 工具类不允许实例化。
   */
  private FxThemeColors() {
  }

  /**
   * 从场景中取语义色。
   *
   * @param scene    目标场景（取其样式表清单）
   * @param token    token 名，形如 {@code -fx-fablecode-window-background}
   * @param fallback 取不到时的兜底色（不抛异常）
   * @return 颜色
   * @throws IllegalStateException 不在 JavaFX Application Thread 上调用时抛出
   */
  public static Color color(Scene scene, String token, Color fallback) {
    if (token == null || token.isBlank()) {
      warnOnce(String.valueOf(token), "token 名为空");
      return fallback;
    }
    if (scene == null) {
      warnOnce(token, "场景为空（窗口还没建好？）");
      return fallback;
    }
    FxThread.checkUiThread("读取主题色 " + token);
    Color resolved = resolve(scene.getStylesheets(), token);
    if (resolved == null) {
      warnOnce(token, "CSS 里找不到该 token");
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
   * 永远不用记 {@code -fx-fablecode-xxx} 这类字符串，改 token 名也不会波及调用方。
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
     * @return 颜色（token {@code -fx-fablecode-window-background}）
     */
    public Color windowBackground() {
      return get("-fx-fablecode-window-background");
    }

    /**
     * 标题栏 / 覆盖层底色。
     *
     * @return 颜色（token {@code -fx-fablecode-title-background}）
     */
    public Color titleBackground() {
      return get("-fx-fablecode-title-background");
    }

    /**
     * 内容区底色（= 窗口底色）。
     *
     * @return 颜色（token {@code -fx-fablecode-content-background}）
     */
    public Color contentBackground() {
      return get("-fx-fablecode-content-background");
    }

    /**
     * 覆盖层（弹层 / 抽屉）底色。
     *
     * @return 颜色（token {@code -fx-fablecode-background-overlay}）
     */
    public Color backgroundOverlay() {
      return get("-fx-fablecode-background-overlay");
    }

    /**
     * 凹陷底色（输入框内部 / 代码块 / 预格式块）。
     *
     * <p>
     * 与窗口底、控件底一起构成「凸—平—凹」三档表面：窗口 &lt; 控件 &gt; 凹陷。
     * 只靠底色深浅区分层次，不额外画边，所以数值必须按主题各给一份。
     * </p>
     *
     * @return 颜色（token {@code -fx-fablecode-sunken}）
     */
    public Color sunken() {
      return get("-fx-fablecode-sunken");
    }

    /**
     * 标题文字色（= 主文字色）。
     *
     * @return 颜色（token {@code -fx-fablecode-title-text}）
     */
    public Color titleText() {
      return get("-fx-fablecode-title-text");
    }

    /**
     * 系统按钮图标色（= 常规文字色）。
     *
     * @return 颜色（token {@code -fx-fablecode-system-button-icon}）
     */
    public Color systemButtonIcon() {
      return get("-fx-fablecode-system-button-icon");
    }

    /**
     * 系统按钮悬停底色。
     *
     * @return 颜色（token {@code -fx-fablecode-title-button-hover}）
     */
    public Color titleButtonHover() {
      return get("-fx-fablecode-title-button-hover");
    }

    /**
     * 系统按钮按下底色。
     *
     * @return 颜色（token {@code -fx-fablecode-title-button-pressed}）
     */
    public Color titleButtonPressed() {
      return get("-fx-fablecode-title-button-pressed");
    }

    // ===================== 文字层级 =====================

    /**
     * 主文字色。
     *
     * @return 颜色（token {@code -fx-fablecode-text-primary}）
     */
    public Color textPrimary() {
      return get("-fx-fablecode-text-primary");
    }

    /**
     * 常规文字色。
     *
     * @return 颜色（token {@code -fx-fablecode-text-regular}）
     */
    public Color textRegular() {
      return get("-fx-fablecode-text-regular");
    }

    /**
     * 次要文字色。
     *
     * @return 颜色（token {@code -fx-fablecode-text-secondary}）
     */
    public Color textSecondary() {
      return get("-fx-fablecode-text-secondary");
    }

    /**
     * 占位文字色（输入框提示）。
     *
     * @return 颜色（token {@code -fx-fablecode-text-placeholder}）
     */
    public Color textPlaceholder() {
      return get("-fx-fablecode-text-placeholder");
    }

    /**
     * 禁用文字色。
     *
     * @return 颜色（token {@code -fx-fablecode-text-disabled}）
     */
    public Color textDisabled() {
      return get("-fx-fablecode-text-disabled");
    }

    /**
     * 成功文字色（校验通过 / 完成提示）。
     *
     * <p>
     * 不是 {@link #colorSuccess()}：那个色是给「白字压在它上面」的实心块用的，
     * 反过来当文字用在深色底上只有 3.x:1。
     * </p>
     *
     * @return 颜色（token {@code -fx-fablecode-text-success}）
     */
    public Color textSuccess() {
      return get("-fx-fablecode-text-success");
    }

    /**
     * 危险文字色（字段错误 / 必填星号）。
     *
     * @return 颜色（token {@code -fx-fablecode-text-danger}）
     */
    public Color textDanger() {
      return get("-fx-fablecode-text-danger");
    }

    // ===================== 边框 / 填充 / 控件底 =====================

    /**
     * 常规边框色。
     *
     * @return 颜色（token {@code -fx-fablecode-border}）
     */
    public Color border() {
      return get("-fx-fablecode-border");
    }

    /**
     * 浅边框色。
     *
     * @return 颜色（token {@code -fx-fablecode-border-light}）
     */
    public Color borderLight() {
      return get("-fx-fablecode-border-light");
    }

    /**
     * 更浅边框色。
     *
     * @return 颜色（token {@code -fx-fablecode-border-lighter}）
     */
    public Color borderLighter() {
      return get("-fx-fablecode-border-lighter");
    }

    /**
     * 悬停边框色。
     *
     * @return 颜色（token {@code -fx-fablecode-border-hover}）
     */
    public Color borderHover() {
      return get("-fx-fablecode-border-hover");
    }

    /**
     * 控件常态底色。
     *
     * @return 颜色（token {@code -fx-fablecode-control-background}）
     */
    public Color controlBackground() {
      return get("-fx-fablecode-control-background");
    }

    /**
     * 控件按下底色。
     *
     * @return 颜色（token {@code -fx-fablecode-control-pressed-background}）
     */
    public Color controlPressedBackground() {
      return get("-fx-fablecode-control-pressed-background");
    }

    /**
     * 控件禁用底色。
     *
     * @return 颜色（token {@code -fx-fablecode-control-disabled-background}）
     */
    public Color controlDisabledBackground() {
      return get("-fx-fablecode-control-disabled-background");
    }

    /**
     * 控件禁用文字色。
     *
     * @return 颜色（token {@code -fx-fablecode-control-disabled-text}）
     */
    public Color controlDisabledText() {
      return get("-fx-fablecode-control-disabled-text");
    }

    /**
     * 填充第 1 档（表格斑马行 / 骨架屏底）。
     *
     * @return 颜色（token {@code -fx-fablecode-fill}）
     */
    public Color fill() {
      return get("-fx-fablecode-fill");
    }

    /**
     * 填充第 2 档（表格悬停行 / 下拉悬停）。
     *
     * @return 颜色（token {@code -fx-fablecode-fill-light}）
     */
    public Color fillLight() {
      return get("-fx-fablecode-fill-light");
    }

    /**
     * 填充第 3 档（最轻的分组底色）。
     *
     * @return 颜色（token {@code -fx-fablecode-fill-lighter}）
     */
    public Color fillLighter() {
      return get("-fx-fablecode-fill-lighter");
    }

    // ===================== 语义基色与焦点 =====================

    /**
     * 主色。
     *
     * @return 颜色（token {@code -fx-fablecode-color-primary}）
     */
    public Color colorPrimary() {
      return get("-fx-fablecode-color-primary");
    }

    /**
     * 选中 / 激活底色（主色的低透明度合成色）。
     *
     * <p>
     * 用于表格选中行、激活的图标按钮、当前分支等。半透明而不是实色，是因为它要压在
     * 窗口底、控件底、浮层底上都成立；实色只能对准其中一种。
     * </p>
     *
     * @return 颜色（token {@code -fx-fablecode-accent-soft}）
     */
    public Color accentSoft() {
      return get("-fx-fablecode-accent-soft");
    }

    /**
     * 选中项里的强调文字色。
     *
     * <p>
     * 不要用 {@link #colorPrimary()} 当选中态文字：主色按「白字压在它上面」设计，
     * 反过来当文字用时对比不足（深色主题对窗口底只有 3.84:1）。
     * </p>
     *
     * @return 颜色（token {@code -fx-fablecode-accent-text}）
     */
    public Color accentText() {
      return get("-fx-fablecode-accent-text");
    }

    /**
     * 成功色。
     *
     * @return 颜色（token {@code -fx-fablecode-color-success}）
     */
    public Color colorSuccess() {
      return get("-fx-fablecode-color-success");
    }

    /**
     * 警告色。
     *
     * @return 颜色（token {@code -fx-fablecode-color-warning}）
     */
    public Color colorWarning() {
      return get("-fx-fablecode-color-warning");
    }

    /**
     * 危险色。
     *
     * @return 颜色（token {@code -fx-fablecode-color-danger}）
     */
    public Color colorDanger() {
      return get("-fx-fablecode-color-danger");
    }

    /**
     * 信息色。
     *
     * @return 颜色（token {@code -fx-fablecode-color-info}）
     */
    public Color colorInfo() {
      return get("-fx-fablecode-color-info");
    }

    /**
     * 控件焦点边框色。
     *
     * @return 颜色（token {@code -fx-fablecode-control-focus}）
     */
    public Color controlFocus() {
      return get("-fx-fablecode-control-focus");
    }

    /**
     * 控件焦点光晕（半透明）。
     *
     * @return 颜色（token {@code -fx-fablecode-control-focus-ring}）
     */
    public Color controlFocusRing() {
      return get("-fx-fablecode-control-focus-ring");
    }

    /**
     * 校验失败的焦点光晕（半透明）。
     *
     * @return 颜色（token {@code -fx-fablecode-control-focus-ring-error}）
     */
    public Color controlFocusRingError() {
      return get("-fx-fablecode-control-focus-ring-error");
    }

    /**
     * 按钮焦点环（半透明）。
     *
     * @return 颜色（token {@code -fx-fablecode-button-focus-ring}）
     */
    public Color buttonFocusRing() {
      return get("-fx-fablecode-button-focus-ring");
    }

    // ===================== 滚动条 / 下拉 / 骨架屏 / 蒙层 =====================

    /**
     * 滚动条轨道色。
     *
     * @return 颜色（token {@code -fx-fablecode-scroll-track}）
     */
    public Color scrollTrack() {
      return get("-fx-fablecode-scroll-track");
    }

    /**
     * 滚动条滑块色。
     *
     * @return 颜色（token {@code -fx-fablecode-scroll-thumb}）
     */
    public Color scrollThumb() {
      return get("-fx-fablecode-scroll-thumb");
    }

    /**
     * 滚动条滑块悬停色。
     *
     * @return 颜色（token {@code -fx-fablecode-scroll-thumb-hover}）
     */
    public Color scrollThumbHover() {
      return get("-fx-fablecode-scroll-thumb-hover");
    }

    /**
     * 下拉菜单项悬停底色。
     *
     * @return 颜色（token {@code -fx-fablecode-dropdown-hover-background}）
     */
    public Color dropdownHoverBackground() {
      return get("-fx-fablecode-dropdown-hover-background");
    }

    /**
     * 下拉菜单项按下底色。
     *
     * @return 颜色（token {@code -fx-fablecode-dropdown-pressed-background}）
     */
    public Color dropdownPressedBackground() {
      return get("-fx-fablecode-dropdown-pressed-background");
    }

    /**
     * 骨架屏底色。
     *
     * @return 颜色（token {@code -fx-fablecode-skeleton-background}）
     */
    public Color skeletonBackground() {
      return get("-fx-fablecode-skeleton-background");
    }

    /**
     * 骨架屏扫光高光（半透明）。
     *
     * @return 颜色（token {@code -fx-fablecode-skeleton-sheen}）
     */
    public Color skeletonSheen() {
      return get("-fx-fablecode-skeleton-sheen");
    }

    /**
     * 按钮加载遮罩（半透明）。
     *
     * @return 颜色（token {@code -fx-fablecode-button-loading-mask}）
     */
    public Color buttonLoadingMask() {
      return get("-fx-fablecode-button-loading-mask");
    }

    /**
     * 加载层遮罩（半透明）。
     *
     * @return 颜色（token {@code -fx-fablecode-loading-mask}）
     */
    public Color loadingMask() {
      return get("-fx-fablecode-loading-mask");
    }

    /**
     * 文本选中底色（半透明）。
     *
     * @return 颜色（token {@code -fx-fablecode-text-selection-background}）
     */
    public Color textSelectionBackground() {
      return get("-fx-fablecode-text-selection-background");
    }

    /**
     * 文本选中文字色。
     *
     * @return 颜色（token {@code -fx-fablecode-text-selection-foreground}）
     */
    public Color textSelectionForeground() {
      return get("-fx-fablecode-text-selection-foreground");
    }

    /**
     * 卡片外发光阴影起始色（半透明）。
     *
     * @return 颜色（token {@code -fx-fablecode-card-shadow}）
     */
    public Color cardShadow() {
      return get("-fx-fablecode-card-shadow");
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
      FxLog.debug("FxThemeColors", "解析 token 失败：" + token, throwable);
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
      FxLog.warn("FxThemeColors", "取色失败（" + reason + "），返回 fallback：" + token, null);
    }
  }
}
