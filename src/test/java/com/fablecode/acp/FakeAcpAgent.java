package com.fablecode.acp;

/**
 * 测试用假 Agent：不实现 ACP，只按参数模拟进程提前退出。
 */
public final class FakeAcpAgent {

    /** 工具类禁止实例化。 */
    private FakeAcpAgent() {
    }

    /**
     * 进程入口。
     *
     * @param args {@code exit} 表示立即以退出码 42 结束
     */
    public static void main(String[] args) {
        if (args.length > 0 && "exit".equals(args[0])) {
            System.exit(42);
        }
    }
}
