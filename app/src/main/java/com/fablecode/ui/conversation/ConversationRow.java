package com.fablecode.ui.conversation;

import javafx.scene.Node;

/** 窗口化单行模型：条目、已物化节点、实测高度与估算高度。 */
final class ConversationRow {

  ConversationItem item;
  Node rawNode;
  Node node;
  double height = -1;
  double estimate;
  boolean always;

  ConversationRow(ConversationItem item, double estimate) {
    this.item = item;
    this.estimate = estimate;
  }

  ConversationRow(Node node, boolean always) {
    this.node = node;
    this.rawNode = node;
    this.estimate = 60;
    this.always = always;
  }

  ConversationRow(Node node) {
    this(node, true);
  }

  /** 行高：已测量值优先，否则用估算值。 */
  double height() {
    return height > 0 ? height : Math.max(24, estimate);
  }
}
