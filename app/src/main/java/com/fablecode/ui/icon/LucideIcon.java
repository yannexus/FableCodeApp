package com.fablecode.ui.icon;

import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.layout.Pane;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Line;
import javafx.scene.shape.Rectangle;
import javafx.scene.shape.SVGPath;
import javafx.scene.shape.Shape;
import javafx.scene.shape.StrokeLineCap;
import javafx.scene.shape.StrokeLineJoin;
import javafx.scene.transform.Scale;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Lucide 图标（24 栅格），几何与 {@code design/ui-prototype.html} 的 {@code <symbol>} 逐字一致。
 *
 * <p>
 * <b>为什么不手写路径</b>：手绘「差不多」的图标在 16px 下能看，放大或换 DPI 就露馅——
 * 库路径里的圆角半径、端点位置都是设计过的。这里直接照抄原型 sprite 里的 markup，
 * 只有一处换算：原型 {@code .ic} 的 {@code stroke-width:1.75} 是 24 栅格单位，
 * 渲染到 16px 时视觉描边约 1.17px，所以内部统一按 1.75 画，再整体缩放到目标尺寸。
 * </p>
 *
 * <p>
 * 颜色不走代码：每个形状都带上调用方给的样式类，由 CSS 的 {@code -fx-stroke} 决定
 * （{@code .fx-activity-icon} 之类），换主题不用改这里。
 * </p>
 */
public final class LucideIcon {

  /** 描边宽度（24 栅格单位，与原型 .ic 一致）。 */
  private static final double STROKE = 1.75;

  /** 单个图元。 */
  private static final Pattern ELEMENT =
      Pattern.compile("<(path|line|polyline|polygon|circle|rect)\\b([^>]*)/?>");

  /**
   * 属性。
   *
   * <p>
   * 名字里允许数字：SVG 的 {@code x1 / y1 / x2 / y2} 带数字，写成 {@code [a-zA-Z]+} 会在 {@code x} 处停下，
   * 整个属性匹配失败 —— 结果是 {@code <line>} 的四个坐标全是 0，图元退化成一个小圆点（HB-024）。
   * </p>
   */
  static final Pattern ATTR = Pattern.compile("([a-zA-Z][a-zA-Z0-9]*)=\"([^\"]*)\"");

  /**
   * 用工的图标。
   *
   * <p>markup 直接来自原型的 symbol，不要在这里「优化」路径。</p>
   */
  public enum Glyph {
    /** 文件夹（工作区）。 */
    FOLDER("<path d=\"M20 20a2 2 0 0 0 2-2V8a2 2 0 0 0-2-2h-7.9a2 2 0 0 1-1.69-.9L9.6 3.9A2 2 0 0 0 "
        + "7.93 3H4a2 2 0 0 0-2 2v13a2 2 0 0 0 2 2Z\"/>"),
    /** 消息气泡（会话）。 */
    MESSAGE("<path d=\"M21 15a2 2 0 0 1-2 2H7l-4 4V5a2 2 0 0 1 2-2h14a2 2 0 0 1 2 2z\"/>"),
    /** 铃铛（通知收纳）。 */
    BELL("<path d=\"M10.268 21a2 2 0 0 0 3.464 0\"/>"
        + "<path d=\"M3.262 15.326A1 1 0 0 0 4 17h16a1 1 0 0 0 .74-1.673"
        + "C19.41 13.956 18 12.499 18 8A6 6 0 0 0 6 8c0 4.499-1.411 5.956-2.738 7.326\"/>"),
    /** 引用消息（输入器引用卡片）。 */
    QUOTE("<path d=\"M16 3a2 2 0 0 0-2 2v6a2 2 0 0 0 2 2 1 1 0 0 1 1 1v1a2 2 0 0 1-2 2 "
        + "1 1 0 0 0-1 1v2a1 1 0 0 0 1 1 6 6 0 0 0 6-6V5a2 2 0 0 0-2-2z\"/>"
        + "<path d=\"M5 3a2 2 0 0 0-2 2v6a2 2 0 0 0 2 2 1 1 0 0 1 1 1v1a2 2 0 0 1-2 2 "
        + "1 1 0 0 0-1 1v2a1 1 0 0 0 1 1 6 6 0 0 0 6-6V5a2 2 0 0 0-2-2z\"/>"),
    /** 齿轮（设置）。 */
    SETTINGS("<path d=\"M12.22 2h-.44a2 2 0 0 0-2 2v.18a2 2 0 0 1-1 1.73l-.43.25a2 2 0 0 1-2 0l-.15-.08a2 2 0 "
        + "0 0-2.73.73l-.22.38a2 2 0 0 0 .73 2.73l.15.1a2 2 0 0 1 1 1.72v.51a2 2 0 0 1-1 1.74l-.15.09a2 2 0 "
        + "0 0-.73 2.73l.22.38a2 2 0 0 0 2.73.73l.15-.08a2 2 0 0 1 2 0l.43.25a2 2 0 0 1 1 1.73V20a2 2 0 0 0 "
        + "2 2h.44a2 2 0 0 0 2-2v-.18a2 2 0 0 1 1-1.73l.43-.25a2 2 0 0 1 2 0l.15.08a2 2 0 0 0 2.73-.73l.22-.39a2 "
        + "2 0 0 0-.73-2.73l-.15-.08a2 2 0 0 1-1-1.74v-.5a2 2 0 0 1 1-1.74l.15-.09a2 2 0 0 0 .73-2.73l-.22-.38a2 "
        + "2 0 0 0-2.73-.73l-.15.08a2 2 0 0 1-2 0l-.43-.25a2 2 0 0 1-1-1.73V4a2 2 0 0 0-2-2z\"/>"
        + "<circle cx=\"12\" cy=\"12\" r=\"3\"/>"),
    /** 分支（源码管理）。 */
    GIT("<line x1=\"6\" x2=\"6\" y1=\"3\" y2=\"15\"/><circle cx=\"18\" cy=\"6\" r=\"3\"/>"
        + "<circle cx=\"6\" cy=\"18\" r=\"3\"/><path d=\"M18 9a9 9 0 0 1-9 9\"/>"),
    /** 分支分叉（Git 面板当前分支标识，与标题栏 / 活动栏的 GIT 图标形状区分）。 */
    GIT_FORK("<circle cx=\"12\" cy=\"18\" r=\"3\"/><circle cx=\"6\" cy=\"6\" r=\"3\"/>"
        + "<circle cx=\"18\" cy=\"6\" r=\"3\"/>"
        + "<path d=\"M18 9v2c0 .6-.4 1-1 1H7c-.6 0-1-.4-1-1V9\"/>"
        + "<path d=\"M12 12v3\"/>"),
    /** 时钟（抽屉 Activity 页签）。 */
    CLOCK("<circle cx=\"12\" cy=\"12\" r=\"10\"/><polyline points=\"12 6 12 12 16 14\"/>"),
    /** 终端（抽屉 Output 页签）。 */
    TERMINAL("<polyline points=\"4 17 10 11 4 5\"/><line x1=\"12\" x2=\"20\" y1=\"19\" y2=\"19\"/>"),
    /** 卷轴（抽屉 Logs 页签）。 */
    SCROLL("<path d=\"M15 12h-5\"/><path d=\"M15 8h-5\"/>"
        + "<path d=\"M19 17V5a2 2 0 0 0-2-2H4\"/>"
        + "<path d=\"M8 21h12a2 2 0 0 0 2-2v-1a1 1 0 0 0-1-1H11a1 1 0 0 0-1 1v1"
        + "a2 2 0 1 1-4 0V5a2 2 0 1 0-4 0v2a1 1 0 0 0 1 1h3\"/>"),
    /** 成功圆圈（活动状态）。 */
    CHECK_CIRCLE("<circle cx=\"12\" cy=\"12\" r=\"10\"/><path d=\"m9 12 2 2 4-4\"/>"),
    /** 告警圆圈（活动失败状态）。 */
    ALERT_CIRCLE("<circle cx=\"12\" cy=\"12\" r=\"10\"/><line x1=\"12\" x2=\"12\" y1=\"8\" y2=\"12\"/>"
        + "<line x1=\"12\" x2=\"12.01\" y1=\"16\" y2=\"16\"/>"),
    /** 关闭。 */
    X("<path d=\"M18 6 6 18\"/><path d=\"m6 6 12 12\"/>"),
    /** 刷子清洁（清除过滤）。 */
    BRUSH_CLEANING("<path d=\"m16 22-1-4\"/>"
        + "<path d=\"M19 14a1 1 0 0 0 1-1v-1a2 2 0 0 0-2-2h-3a1 1 0 0 1-1-1V4a2 2 0 0 0-4 0v5"
        + "a1 1 0 0 1-1 1H6a2 2 0 0 0-2 2v1a1 1 0 0 0 1 1\"/>"
        + "<path d=\"M19 14H5l-1.973 6.767A1 1 0 0 0 4 22h16a1 1 0 0 0 .973-1.233z\"/>"
        + "<path d=\"m8 22 1-4\"/>"),
    /** 加号。 */
    PLUS("<path d=\"M5 12h14\"/><path d=\"M12 5v14\"/>"),
    /** 向下箭头。 */
    CHEVRON_DOWN("<path d=\"m6 9 6 6 6-6\"/>"),
    /** 向左箭头。 */
    CHEVRON_LEFT("<path d=\"m15 18-6-6 6-6\"/>"),
    /** 向右箭头。 */
    CHEVRON_RIGHT("<path d=\"m9 18 6-6-6-6\"/>"),
    /** 搜索。 */
    SEARCH("<circle cx=\"11\" cy=\"11\" r=\"8\"/><path d=\"m21 21-4.3-4.3\"/>"),
    /** 过滤（漏斗）。 */
    FILTER("<path d=\"M10 20a1 1 0 0 0 .553.895l2 1A1 1 0 0 0 14 21v-7"
        + "a2 2 0 0 1 .517-1.341L21.74 4.67A1 1 0 0 0 21 3H3a1 1 0 0 0-.742 1.67"
        + "l7.225 7.989A2 2 0 0 1 10 14z\"/>"),
    /** 垃圾桶。 */
    TRASH("<path d=\"M3 6h18\"/><path d=\"M19 6v14c0 1-1 2-2 2H7c-1 0-2-1-2-2V6\"/>"
        + "<path d=\"M8 6V4c0-1 1-2 2-2h4c1 0 2 1 2 2v2\"/>"),
    /** 归档（会话归档 / 取消归档）。 */
    ARCHIVE("<rect width=\"20\" height=\"5\" x=\"2\" y=\"3\" rx=\"1\"/>"
        + "<path d=\"M4 8v11a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8\"/><path d=\"M10 12h4\"/>"),
    /** 撤销（回滚到上次提交）。 */
    UNDO("<path d=\"M3 7v6h6\"/><path d=\"M21 17a9 9 0 0 0-9-9 9 9 0 0 0-6 2.3L3 13\"/>"),
    /** 左侧面板。 */
    PANEL_LEFT("<rect width=\"18\" height=\"18\" x=\"3\" y=\"3\" rx=\"2\"/><path d=\"M9 3v18\"/>"),
    /** 最小化（标题栏）。 */
    MINUS("<path d=\"M5 12h14\"/>"),
    /** 最大化（标题栏）。 */
    SQUARE("<rect width=\"18\" height=\"18\" x=\"3\" y=\"3\" rx=\"2\"/>"),
    /** 刷新。 */
    REFRESH("<path d=\"M3 12a9 9 0 0 1 9-9 9.75 9.75 0 0 1 6.74 2.74L21 8\"/><path d=\"M21 3v5h-5\"/>"
        + "<path d=\"M21 12a9 9 0 0 1-9 9 9.75 9.75 0 0 1-6.74-2.74L3 16\"/><path d=\"M8 16H3v5\"/>"),
    /** 文件。 */
    FILE("<path d=\"M15 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V7Z\"/>"
        + "<path d=\"M14 2v4a2 2 0 0 0 2 2h4\"/>"),
    /** 代码文件。 */
    FILE_CODE("<path d=\"M15 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V7Z\"/>"
        + "<path d=\"M14 2v4a2 2 0 0 0 2 2h4\"/><path d=\"m9 18 3-3-3-3\"/><path d=\"m15 12-3 3 3 3\"/>"),
    /** 文件 diff 页签：文件轮廓 + 加/减两条短横。 */
    FILE_DIFF("<path d=\"M15 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V7Z\"/>"
        + "<path d=\"M14 2v4a2 2 0 0 0 2 2h4\"/><path d=\"M9 12h6\"/><path d=\"M9 16h6\"/>"),
    /** 勾选（工具完成、菜单当前项）。 */
    CHECK("<path d=\"M20 6 9 17l-5-5\"/>"),
    /** 警示三角（审批、错误）。 */
    ALERT("<path d=\"m21.73 18-8-14a2 2 0 0 0-3.48 0l-8 14A2 2 0 0 0 4 21h16a2 2 0 0 0 "
        + "1.73-3Z\"/><path d=\"M12 9v4\"/><path d=\"M12 17h.01\"/>"),
    /** 上行箭头（发送）。 */
    ARROW_UP("<path d=\"m5 12 7-7 7 7\"/><path d=\"M12 19V5\"/>"),
    /** 下行箭头（回到最新内容）。 */
    ARROW_DOWN("<path d=\"M12 5v14\"/><path d=\"m19 12-7 7-7-7\"/>"),
    /** 左右互换（分支比较交换基准与目标）。 */
    ARROW_LEFT_RIGHT("<path d=\"M8 3 4 7l4 4\"/><path d=\"M4 7h16\"/>"
        + "<path d=\"m16 21 4-4-4-4\"/><path d=\"M20 17H4\"/>"),
    /** 下行到基线（Git pull：更新并合并上游）。 */
    ARROW_DOWN_TO_LINE("<path d=\"M12 3v12\"/><path d=\"m17 10-5 5-5-5\"/>"
        + "<path d=\"M22 21H2\"/>"),
    /** 上行到顶线（Git push：推送到当前分支上游）。 */
    ARROW_UP_TO_LINE("<path d=\"M12 21V9\"/><path d=\"m17 14-5-5-5 5\"/>"
        + "<path d=\"M22 3H2\"/>"),
    /** 闪电（队列：立即打断并发送）。 */
    ZAP("<path d=\"M4 14a1 1 0 0 1-.78-1.63l9.9-10.2a.5.5 0 0 1 .86.46l-1.92 "
        + "6.02A1 1 0 0 0 13 10h7a1 1 0 0 1 .78 1.63l-9.9 10.2a.5.5 0 0 1-.86-.46l1.92"
        + "-6.02A1 1 0 0 0 11 14z\"/>"),
    /** 铅笔（编辑工具）。 */
    PENCIL("<path d=\"M21.174 6.812a1 1 0 0 0-3.986-3.987L3.842 16.174a2 2 0 0 0-.5.83l-1.321 "
        + "4.352a.5.5 0 0 0 .623.622l4.353-1.32a2 2 0 0 0 .83-.497z\"/><path d=\"m15 5 4 4\"/>"),
    /** 更多（页签管理）。 */
    MORE("<circle cx=\"12\" cy=\"12\" r=\"1\"/><circle cx=\"19\" cy=\"12\" r=\"1\"/>"
        + "<circle cx=\"5\" cy=\"12\" r=\"1\"/>"),
    TAG("<path d=\"M12.586 2.586A2 2 0 0 0 11.172 2H4a2 2 0 0 0-2 2v7.172a2 2 0 0 0 .586 1.414l8.704 8.704a2.426 2.426 0 0 0 3.42 0l6.58-6.58a2.426 2.426 0 0 0 0-3.42z\"/>"
        + "<circle cx=\"7.5\" cy=\"7.5\" r=\".5\"/>"),
    /** 锁（权限档位）。 */
    LOCK("<rect width=\"18\" height=\"11\" x=\"3\" y=\"11\" rx=\"2\" ry=\"2\"/>"
        + "<path d=\"M7 11V7a5 5 0 0 1 10 0v4\"/>"),
    /** 加载环（运行中）。 */
    LOADER("<path d=\"M12 2v4\"/><path d=\"m16.2 7.8 2.9-2.9\"/><path d=\"M18 12h4\"/>"
        + "<path d=\"m16.2 16.2 2.9 2.9\"/><path d=\"M12 18v4\"/><path d=\"m4.9 19.1 2.9-2.9\"/>"
        + "<path d=\"M2 12h4\"/><path d=\"m4.9 4.9 2.9 2.9\"/>"),
    /** 单弧加载环（Lucide {@code loader-circle}）：比八辐条在大或小尺寸下都干净，适合旋转动画。 */
    LOADER_CIRCLE("<path d=\"M21 12a9 9 0 1 1-6.219-8.56\"/>"),
    /** 思考 / 推理（工具组总行）。 */
    SPARKLES("<path d=\"m12 3-1.9 5.8a2 2 0 0 1-1.3 1.3L3 12l5.8 1.9a2 2 0 0 1 1.3 1.3"
        + "L12 21l1.9-5.8a2 2 0 0 1 1.3-1.3L21 12l-5.8-1.9a2 2 0 0 1-1.3-1.3Z\"/>"
        + "<path d=\"M5 3v4\"/><path d=\"M19 17v4\"/><path d=\"M3 5h4\"/><path d=\"M17 19h4\"/>"),
    /** 外链（导出 / HTTP Agent）。 */
    EXTERNAL("<path d=\"M15 3h6v6\"/><path d=\"M10 14 21 3\"/>"
        + "<path d=\"M18 13v6a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V8a2 2 0 0 1 2-2h6\"/>"),
    /** 代码括号（代码块头）。 */
    CODE("<path d=\"m16 18 6-6-6-6\"/><path d=\"m8 6-6 6 6 6\"/>"),
    /** 复制。 */
    COPY("<rect width=\"14\" height=\"14\" x=\"8\" y=\"8\" rx=\"2\" ry=\"2\"/>"
        + "<path d=\"M4 16c-1.1 0-2-.9-2-2V4c0-1.1.9-2 2-2h10c1.1 0 2 .9 2 2\"/>"),
    /** 提交节点（当前分支）。 */
    GIT_COMMIT("<circle cx=\"12\" cy=\"12\" r=\"3\"/><line x1=\"3\" x2=\"9\" y1=\"12\" y2=\"12\"/>"
        + "<line x1=\"15\" x2=\"21\" y1=\"12\" y2=\"12\"/>"),
    /** 合并分支（Git 面板 merge）。 */
    GIT_MERGE("<circle cx=\"18\" cy=\"18\" r=\"3\"/><circle cx=\"6\" cy=\"6\" r=\"3\"/>"
        + "<path d=\"M6 21V9a9 9 0 0 0 9 9\"/>"),
    /** 下载远端引用（Git 面板 fetch）。 */
    DOWNLOAD("<path d=\"M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4\"/>"
        + "<polyline points=\"7 10 12 15 17 10\"/><line x1=\"12\" x2=\"12\" y1=\"15\" y2=\"3\"/>"),
    /** 打开的文件夹（打开日志目录）。 */
    FOLDER_OPEN("<path d=\"m6 14 1.5-2.9A2 2 0 0 1 9.24 10H20a2 2 0 0 1 1.94 2.5l-1.54 6a2 2 0 0 1-1.95 "
        + "1.5H4a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h3.9a2 2 0 0 1 1.69.9l.81 1.2a2 2 0 0 0 1.67.9H18a2 2 0 0 1 2 2v2\"/>"),
    /** 信息（审批说明）。 */
    INFO("<circle cx=\"12\" cy=\"12\" r=\"10\"/><path d=\"M12 16v-4\"/><path d=\"M12 8h.01\"/>"),
    /** 提问（提问块 / question 工具，Lucide {@code circle-help}）。 */
    QUESTION("<circle cx=\"12\" cy=\"12\" r=\"10\"/>"
        + "<path d=\"M9.09 9a3 3 0 0 1 5.83 1c0 2-3 3-3 3\"/><path d=\"M12 17h.01\"/>"),
    /** 向上箭头（收起）。 */
    CHEVRON_UP("<path d=\"m18 15-6-6-6 6\"/>"),
    /** 全部收起（Lucide {@code fold-vertical}）。 */
    COLLAPSE_ALL("<path d=\"M12 22v-6\"/><path d=\"M12 8V2\"/><path d=\"M4 12H2\"/>"
        + "<path d=\"M10 12H8\"/><path d=\"M16 12h-2\"/><path d=\"M22 12h-2\"/>"
        + "<path d=\"m15 19-3-3-3 3\"/><path d=\"m15 5-3 3-3-3\"/>"),
    /** 全部展开（Lucide {@code unfold-vertical}）。 */
    EXPAND_ALL("<path d=\"M12 22v-6\"/><path d=\"M12 8V2\"/><path d=\"M4 12H2\"/>"
        + "<path d=\"M10 12H8\"/><path d=\"M16 12h-2\"/><path d=\"M22 12h-2\"/>"
        + "<path d=\"m15 19-3 3-3-3\"/><path d=\"m15 5-3-3-3 3\"/>"),
    /** 最大化（Lucide {@code maximize-2}）。 */
    MAXIMIZE_2("<polyline points=\"15 3 21 3 21 9\"/>"
        + "<polyline points=\"9 21 3 21 3 15\"/>"
        + "<line x1=\"21\" x2=\"14\" y1=\"3\" y2=\"10\"/>"
        + "<line x1=\"3\" x2=\"10\" y1=\"21\" y2=\"14\"/>"),
    /** 还原（Lucide {@code minimize-2}）。 */
    MINIMIZE_2("<polyline points=\"4 14 10 14 10 20\"/>"
        + "<polyline points=\"20 10 14 10 14 4\"/>"
        + "<line x1=\"14\" x2=\"21\" y1=\"10\" y2=\"3\"/>"
        + "<line x1=\"3\" x2=\"10\" y1=\"21\" y2=\"14\"/>"),
    /** 回形针（输入器附件按钮）。 */
    PAPERCLIP("<path d=\"m21.44 11.05-9.19 9.19a6 6 0 0 1-8.49-8.49l8.57-8.57A4 4 0 1 1 18 8.84l-8.59 8.57a2 2 0 0 1-2.83-2.83l8.49-8.48\"/>"),
    /** 云（远端分支 / 远端状态，Lucide {@code cloud}）。 */
    CLOUD("<path d=\"M17.5 19H9a7 7 0 1 1 6.71-9h1.79a4.5 4.5 0 1 1 0 9Z\"/>"),
    /** 显示器（本地分支，Lucide {@code monitor}）。 */
    MONITOR("<rect width=\"20\" height=\"14\" x=\"2\" y=\"3\" rx=\"2\"/>"
        + "<line x1=\"8\" x2=\"16\" y1=\"21\" y2=\"21\"/><line x1=\"12\" x2=\"12\" y1=\"17\" y2=\"21\"/>"),
    /** 方框终端（控制台等终端入口，Lucide {@code square-terminal}）。 */
    SQUARE_TERMINAL("<path d=\"m7 11 2-2-2-2\"/><path d=\"M11 13h4\"/>"
        + "<rect width=\"18\" height=\"18\" x=\"3\" y=\"3\" rx=\"2\" ry=\"2\"/>"),
    /** 终端文件（脚本文件，Lucide {@code file-terminal}）。 */
    FILE_TERMINAL("<path d=\"M6 22a2 2 0 0 1-2-2V4a2 2 0 0 1 2-2h8a2.4 2.4 0 0 1 1.704.706"
        + "l3.588 3.588A2.4 2.4 0 0 1 20 8v12a2 2 0 0 1-2 2z\"/>"
        + "<path d=\"M14 2v5a1 1 0 0 0 1 1h5\"/>"
        + "<path d=\"m8 16 2-2-2-2\"/><path d=\"M12 18h4\"/>"),
    /** 文本文件（文本类文件，Lucide {@code file-text}）。 */
    FILE_TEXT("<path d=\"M15 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V7Z\"/>"
        + "<path d=\"M14 2v4a2 2 0 0 0 2 2h4\"/><path d=\"M10 9H8\"/>"
        + "<path d=\"M16 13H8\"/><path d=\"M16 17H8\"/>"),
    /** 数字文件（非图片的二进制文件，Lucide {@code file-digit}）。 */
    FILE_DIGIT("<path d=\"M4 22h14a2 2 0 0 0 2-2V7l-5-5H6a2 2 0 0 0-2 2v4\"/>"
        + "<path d=\"M14 2v4a2 2 0 0 0 2 2h4\"/>"
        + "<rect width=\"4\" height=\"6\" x=\"2\" y=\"12\" rx=\"2\"/>"
        + "<path d=\"M10 12h2v6\"/><path d=\"M10 18h4\"/>"),
    /** 图片文件（Lucide {@code file-image}）。 */
    FILE_IMAGE("<path d=\"M15 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V7Z\"/>"
        + "<path d=\"M14 2v4a2 2 0 0 0 2 2h4\"/><circle cx=\"10\" cy=\"12\" r=\"2\"/>"
        + "<path d=\"m20 17-1.296-1.296a2.41 2.41 0 0 0-3.408 0L9 22\"/>"),
    /** 花括号文件（代码文件，Lucide {@code file-braces}）。 */
    FILE_BRACES("<path d=\"M15 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V7Z\"/>"
        + "<path d=\"M14 2v4a2 2 0 0 0 2 2h4\"/>"
        + "<path d=\"M10 12a1 1 0 0 0-1 1v1a1 1 0 0 1-1 1 1 1 0 0 1 1 1v1a1 1 0 0 0 1 1\"/>"
        + "<path d=\"M14 18a1 1 0 0 0 1-1v-1a1 1 0 0 1 1-1 1 1 0 0 1-1-1v-1a1 1 0 0 0-1-1\"/>");

    /** 原型 sprite 里的 shape markup。 */
    private final String markup;

    Glyph(String markup) {
      this.markup = markup;
    }

    /**
     * 原始 markup。
     *
     * @return markup
     */
    public String markup() {
      return markup;
    }
  }

  /**
   * 工具类不允许实例化。
   */
  private LucideIcon() {
  }

  /**
   * 造一个图标节点。
   *
   * @param glyph      图标
   * @param size       目标边长（16 / 20 / 14 …）
   * @param styleClass 形状上的样式类（决定描边色），可为 null
   * @return 图标节点
   */
  public static Node create(Glyph glyph, double size, String styleClass) {
    Group group = new Group();
    Matcher element = ELEMENT.matcher(glyph.markup());
    while (element.find()) {
      Shape shape = shapeOf(element.group(1), element.group(2));
      if (shape == null) {
        continue;
      }
      shape.setFill(Color.TRANSPARENT);
      shape.setStrokeWidth(STROKE);
      shape.setStrokeLineCap(StrokeLineCap.ROUND);
      shape.setStrokeLineJoin(StrokeLineJoin.ROUND);
      // 兜底样式类：调用方给的类若在 CSS 里没有颜色规则，描边会保持默认黑色 -> 深色背景上「图标消失」。
      // 这里先挂 f-icon-shape-outline（base.css 里有一条单类默认色），自定义类再挂上去覆盖它。
      shape.getStyleClass().add("f-icon-shape-outline");
      if (styleClass != null) {
        shape.getStyleClass().add(styleClass);
      }
      group.getChildren().add(shape);
    }
    // 24 栅格 → 目标尺寸：绕原点缩放
    group.getTransforms().add(new Scale(size / 24.0, size / 24.0));

    // 外面套一个定尺寸的「视口盒」：节点自身的 transform 不计入 layoutBounds，
    // 直接把带 Scale 的 Group 交给外层，布局量到的是 24 栅格尺寸（≈21.9），肉眼看到的却是 16.5，
    // 于是图标恒定向左上偏约 2px（HB-025，HB-015 的复发）。
    // 原型是 .act-btn svg{width:20px;height:20px} 的 svg 视口盒被居中，这里等价。
    Pane viewport = new Pane(group);
    viewport.setMinSize(size, size);
    viewport.setPrefSize(size, size);
    viewport.setMaxSize(size, size);
    viewport.setMouseTransparent(true);
    return viewport;
  }

  /**
   * 按标记名造图元。
   *
   * @param tag   标记名
   * @param attrs 属性串
   * @return 图元；不支持时返回 null
   */
  private static Shape shapeOf(String tag, String attrs) {
    Matcher matcher = ATTR.matcher(attrs);
    String d = null;
    String points = null;
    double x1 = 0;
    double y1 = 0;
    double x2 = 0;
    double y2 = 0;
    double cx = 0;
    double cy = 0;
    double r = 0;
    double x = 0;
    double y = 0;
    double w = 0;
    double h = 0;
    double rx = 0;
    while (matcher.find()) {
      String key = matcher.group(1);
      String value = matcher.group(2);
      switch (key) {
        case "d" -> d = value;
        case "x1" -> x1 = num(value);
        case "y1" -> y1 = num(value);
        case "x2" -> x2 = num(value);
        case "y2" -> y2 = num(value);
        case "cx" -> cx = num(value);
        case "cy" -> cy = num(value);
        case "r" -> r = num(value);
        case "x" -> x = num(value);
        case "y" -> y = num(value);
        case "width" -> w = num(value);
        case "height" -> h = num(value);
        case "rx" -> rx = num(value);
        case "points" -> points = value;
        default -> {
          // 其余属性（stroke / fill 之类）颜色一律交给 CSS，这里忽略
        }
      }
    }
    return switch (tag) {
      case "path" -> {
        SVGPath path = new SVGPath();
        path.setContent(d);
        yield path;
      }
      case "line" -> new Line(x1, y1, x2, y2);
      case "polyline" -> polyline(points, false);
      case "polygon" -> polyline(points, true);
      case "circle" -> new Circle(cx, cy, r);
      case "rect" -> {
        Rectangle rect = new Rectangle(x, y, w, h);
        rect.setArcWidth(rx * 2);
        rect.setArcHeight(rx * 2);
        yield rect;
      }
      default -> null;
    };
  }

  /**
   * 把 {@code points="x1 y1 x2 y2 …"} 转成描边路径。
   *
   * <p>
   * Lucide 里不少图元用 {@code <polyline>}（时钟指针、终端的 {@code >}、勾选）。JavaFX 没有对应类，
   * 用 {@link SVGPath} 走 {@code M/L} 表达最直接；{@code polygon} 再补一个 {@code Z} 闭合。
   * 只描边不填充，与其它图元一致。
   * </p>
   *
   * @param points  原始 points 串（可为 null）
   * @param closed  是否闭合（polygon）
   * @return 路径图元
   */
  private static Shape polyline(String points, boolean closed) {
    SVGPath path = new SVGPath();
    if (points == null || points.isBlank()) {
      path.setContent("");
      return path;
    }
    String[] numbers = points.trim().split("[\\s,]+");
    StringBuilder d = new StringBuilder();
    for (int i = 0; i + 1 < numbers.length; i += 2) {
      d.append(i == 0 ? "M" : " L").append(numbers[i]).append(' ').append(numbers[i + 1]);
    }
    if (closed) {
      d.append(" Z");
    }
    path.setContent(d.toString());
    return path;
  }

  /**
   * 解析数字。
   *
   * @param value 文本
   * @return 数值
   */
  private static double num(String value) {
    return value == null || value.isBlank() ? 0 : Double.parseDouble(value.trim());
  }
}
