package com.fablecode.ui.shell;

import com.fablecode.attachment.ComposerPayload;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;

/**
 * 会话输入器的待发送消息队列（内存态）。
 *
 * <p>
 * 运行 / 等待审批 / 等待提问时用户仍可继续输入，提交的载荷先进入这里；当前回合正常结束后由
 * {@link SessionController} 按先进先出自动发送队首。队列只在会话生命周期内存在，不写进消息流、
 * 不写进会话快照，会话关闭或切换工作区时随控制器一起丢弃。
 * </p>
 *
 * <p>
 * 每条消息带一个自增 id：输入器按 id 删除 / 取回编辑，不依赖文本内容（同文消息可以重复排队）。
 * </p>
 */
final class ComposerQueue {

  /** 队列上限；满了输入器的 Queue 按钮禁用。 */
  static final int MAX_SIZE = 10;

  /** 按入队顺序保存的消息。 */
  private final Deque<Entry> entries = new ArrayDeque<>();

  /** 下一条消息的 id。 */
  private long nextId = 1;

  /**
   * 一条排队消息。
   *
   * @param id      队列内唯一 id
   * @param payload 发送载荷（文本 + 图片 + 文件引用）
   */
  record Entry(long id, ComposerPayload payload) {
  }

  /**
   * 是否已满。
   *
   * @return true 表示不能再入队
   */
  boolean isFull() {
    return entries.size() >= MAX_SIZE;
  }

  /**
   * 是否没有排队消息。
   *
   * @return true 表示为空
   */
  boolean isEmpty() {
    return entries.isEmpty();
  }

  /**
   * 当前条数。
   *
   * @return 条数
   */
  int size() {
    return entries.size();
  }

  /**
   * 入队。
   *
   * @param payload 载荷；为空载荷或队列已满时不接收
   * @return 新条目；未接收时 {@code null}
   */
  Entry add(ComposerPayload payload) {
    if (payload == null || payload.isEmpty() || isFull()) {
      return null;
    }
    Entry entry = new Entry(nextId++, payload);
    entries.addLast(entry);
    return entry;
  }

  /**
   * 取出队首。
   *
   * @return 队首；为空时 {@code null}
   */
  Entry pollFirst() {
    return entries.pollFirst();
  }

  /**
   * 删除指定条目。
   *
   * @param id 条目 id
   * @return true 表示确实删掉了一条
   */
  boolean remove(long id) {
    return entries.removeIf(entry -> entry.id() == id);
  }

  /** 清空队列。 */
  void clear() {
    entries.clear();
  }

  /**
   * 队列快照（按入队顺序）。
   *
   * @return 不可变列表
   */
  List<Entry> snapshot() {
    return List.copyOf(entries);
  }
}
