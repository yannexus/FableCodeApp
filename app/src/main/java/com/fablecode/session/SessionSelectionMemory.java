package com.fablecode.session;

/**
 * 会话级配置选择的读写入口。
 *
 * <p>选择存在会话索引 {@code data/sessions.json} 的对应记录里；服务层只认这个接口，
 * 不直接碰索引文件，便于测试替换为内存实现。</p>
 */
public interface SessionSelectionMemory {

    /**
     * 读取某个会话记住的选择。
     *
     * @param sessionId 会话 id
     * @return 选择；没有记录时为空记录
     */
    SessionSelection find(String sessionId);

    /**
     * 记住某个会话的选择。
     *
     * @param sessionId 会话 id
     * @param selection 选择
     */
    void remember(String sessionId, SessionSelection selection);

    /** 不持久化的空实现（测试与无索引场景）。 */
    SessionSelectionMemory NONE = new SessionSelectionMemory() {
        @Override
        public SessionSelection find(String sessionId) {
            return SessionSelection.EMPTY;
        }

        @Override
        public void remember(String sessionId, SessionSelection selection) {
        }
    };
}
