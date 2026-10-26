package com.fablecode.ui;

import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;

import java.util.List;
import java.util.Objects;

/**
 * 权限审批对话框的视图模型。
 *
 * <p>这是 UI 层与 ACP 层之间的边界对象：Agent 提供的标题、目标与详情原样展示，
 * 不翻译；按钮文案由 UI 层根据 {@link Option.Kind} 决定是否本地化。</p>
 *
 * @param title    Agent 提供的请求标题
 * @param toolName 工具名
 * @param target   目标资源
 * @param detail   请求详情（命令、参数或文件内容片段）
 * @param options  可选操作
 */
public record PermissionPrompt(
        String title,
        String toolName,
        String target,
        String detail,
        List<Option> options) {

    /**
     * 规范化空值，避免 UI 出现 null。
     */
    public PermissionPrompt {
        title = normalize(title);
        toolName = normalize(toolName);
        target = normalize(target);
        detail = normalize(detail);
        options = options == null ? List.of() : List.copyOf(options);
    }

    /**
     * 创建带默认选项的模拟请求，供 UI 预览与测试使用。
     *
     * @return 模拟请求
     */
    public static PermissionPrompt preview() {
        return new PermissionPrompt(
                "Run a shell command",
                "bash",
                "D:\\IdeaProjects\\FableCode",
                "echo \"permission-check\"\n"
                        + "git status --porcelain=v1\n"
                        + "Remove-Item -Recurse -Force target\\ui-home",
                List.of(
                        new Option("allow-once", I18n.get(I18nKeys.UI_PERMISSION_ALLOW_ONCE),
                                Option.Kind.ALLOW),
                        new Option("allow-always", I18n.get(I18nKeys.UI_PERMISSION_ALLOW_ALWAYS),
                                Option.Kind.ALLOW_ALWAYS),
                        new Option("reject-once", I18n.get(I18nKeys.UI_PERMISSION_REJECT),
                                Option.Kind.REJECT)));
    }

    /**
     * 单个权限选项。
     *
     * @param id    协议侧 optionId
     * @param label 展示文本；Agent 提供的内容不翻译
     * @param kind  选项语义
     */
    public record Option(String id, String label, Kind kind) {

        /**
         * 校验并补全空值。
         */
        public Option {
            id = Objects.requireNonNull(id, "id");
            label = label == null || label.isBlank() ? id : label;
            kind = kind == null ? Kind.OTHER : kind;
        }

        /**
         * 选项语义，仅用于按钮样式，不改变协议值。
         */
        public enum Kind {
            /** 允许一次。 */
            ALLOW,
            /** 始终允许。 */
            ALLOW_ALWAYS,
            /** 拒绝。 */
            REJECT,
            /** 其他自定义选项。 */
            OTHER
        }
    }

    private static String normalize(String value) {
        return value == null ? "" : value;
    }
}
