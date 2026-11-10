package com.fablecode.agent;

import java.nio.file.Path;
import java.time.Instant;

/**
 * 保存配置时检测到文件被外部修改。
 *
 * <p>
 * 调用方（设置页）据此弹出 Overwrite / Reload / Cancel 三选一：不覆盖是最安全的默认。
 * 时间戳取「加载时记下的 mtime」，与当前文件 mtime 不一致即视为冲突——不比较内容，
 * 因为外部用编辑器保存、格式化工具重写都会改 mtime，此时内容可能等价但用户的意图已经变。
 * </p>
 */
public class AcpConfigConflictException extends AcpConfigException {

    /** 配置文件路径。 */
    private final Path file;

    /** 加载时的 mtime（调用方持有的期望值）。 */
    private final Instant expected;

    /** 当前文件 mtime。 */
    private final Instant actual;

    /**
     * 创建冲突异常。
     *
     * @param file     配置文件
     * @param expected 加载时的 mtime
     * @param actual   当前 mtime
     */
    public AcpConfigConflictException(Path file, Instant expected, Instant actual) {
        super("config file changed on disk: " + file + " (expected " + expected + ", actual " + actual + ")", null);
        this.file = file;
        this.expected = expected;
        this.actual = actual;
    }

    /**
     * 配置文件路径。
     *
     * @return 路径
     */
    public Path file() {
        return file;
    }

    /**
     * 加载时的 mtime。
     *
     * @return 时间戳
     */
    public Instant expected() {
        return expected;
    }

    /**
     * 当前文件 mtime。
     *
     * @return 时间戳
     */
    public Instant actual() {
        return actual;
    }
}
