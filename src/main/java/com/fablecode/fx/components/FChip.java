package com.fablecode.fx.components;

import javafx.css.PseudoClass;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;

/**
 * 小胶囊按钮：左侧图标 + 文字，高 24（{@link Kind#PENDING} 为 20）。
 *
 * <p>
 * 三种用途：{@link Kind#AGENT} 会话里选 Agent、{@link Kind#PERM} 选权限档位、
 * {@link Kind#PENDING} 列表里的「待处理」标记。权限档位分三档，
 * <b>用图标形状 + 描边颜色区分，不只靠颜色</b>（{@link PermState#GUARDED} 锁形、
 * {@link PermState#OPEN} 实心），色盲用户也能分辨。
 * </p>
 *
 * <pre>{@code
 * FChip agent = FChip.agent("Claude Code");
 * FChip perm = FChip.perm("Read only").permState(FChip.PermState.GUARDED);
 * }</pre>
 */
public class FChip extends Button {

  /** 受限档位伪类（只读 / 计划）。 */
  private static final PseudoClass GUARDED = PseudoClass.getPseudoClass("guarded");

  /** 放行档位伪类。 */
  private static final PseudoClass OPEN = PseudoClass.getPseudoClass("open");

  /**
   * 用途。
   */
  public enum Kind {
    /** 会话里的 Agent 选择器。 */
    AGENT("f-chip-agent"),
    /** 权限档位选择器。 */
    PERM("f-chip-perm"),
    /** 列表里的待处理标记（更小、无边框）。 */
    PENDING("f-chip-pending");

    /** 样式类。 */
    private final String styleClass;

    Kind(String styleClass) {
      this.styleClass = styleClass;
    }

    /**
     * 取样式类名。
     *
     * @return 样式类
     */
    public String styleClass() {
      return styleClass;
    }
  }

  /**
   * 权限档位：普通 / 受限（只读、计划）/ 放行（全部允许）。
   */
  public enum PermState {
    /** 普通档位。 */
    NORMAL,
    /** 受限档位：图标用锁形、描边转警示色。 */
    GUARDED,
    /** 放行档位：图标实心、描边转危险色。 */
    OPEN
  }

  /** 用途。 */
  private final Kind kind;

  /** 图标槽。 */
  private final Label iconSlot = new Label();

  /** 权限档位。 */
  private PermState permState = PermState.NORMAL;

  /**
   * 构造。
   *
   * @param kind 用途
   * @param text 文字
   */
  public FChip(Kind kind, String text) {
    super(text);
    this.kind = kind == null ? Kind.AGENT : kind;
    getStyleClass().add("f-chip");
    getStyleClass().add(this.kind.styleClass());
    setFocusTraversable(true);
    iconSlot.getStyleClass().add("f-chip-icon");
    iconSlot.setMouseTransparent(true);
    iconSlot.setVisible(false);
    iconSlot.setManaged(false);
    setGraphic(iconSlot);
    setContentDisplay(ContentDisplay.LEFT);
    setGraphicTextGap(5);
  }

  /**
   * Agent 选择器胶囊。
   *
   * @param text 文字
   * @return 胶囊
   */
  public static FChip agent(String text) {
    return new FChip(Kind.AGENT, text);
  }

  /**
   * 权限档位胶囊。
   *
   * @param text 文字
   * @return 胶囊
   */
  public static FChip perm(String text) {
    return new FChip(Kind.PERM, text);
  }

  /**
   * 待处理标记。
   *
   * @param text 文字
   * @return 胶囊
   */
  public static FChip pending(String text) {
    return new FChip(Kind.PENDING, text);
  }

  /**
   * 取用途。
   *
   * @return 用途
   */
  public Kind kind() {
    return kind;
  }

  /**
   * 设图标。
   *
   * @param icon 图标节点（{@code null} 表示去掉）
   * @return this（链式）
   */
  public FChip icon(Node icon) {
    iconSlot.setGraphic(icon);
    iconSlot.setVisible(icon != null);
    iconSlot.setManaged(icon != null);
    setGraphic(icon == null ? null : iconSlot);
    return this;
  }

  /**
   * 设权限档位（只对 {@link Kind#PERM} 有意义）。
   *
   * @param value 档位
   * @return this（链式）
   */
  public FChip permState(PermState value) {
    permState = value == null ? PermState.NORMAL : value;
    pseudoClassStateChanged(GUARDED, permState == PermState.GUARDED);
    pseudoClassStateChanged(OPEN, permState == PermState.OPEN);
    return this;
  }

  /**
   * 取权限档位。
   *
   * @return 档位
   */
  public PermState permState() {
    return permState;
  }
}
