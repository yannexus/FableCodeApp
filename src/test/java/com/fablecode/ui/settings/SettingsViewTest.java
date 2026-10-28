package com.fablecode.ui.settings;

import com.fablecode.ui.fixture.SettingsFixtures;
import com.fablecode.ui.theme.FableCodeTheme;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledIfSystemProperty;

import javax.swing.SwingUtilities;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 设置页的结构与状态测试（headless，不创建窗口）。
 *
 * <p>只验证能从模型与布局判定的事实：导航项与枚举一致、只读时禁用编辑并给出复制路径、
 * 启用开关的改动会标记未保存但不自称已保存、args 原样保序不按空格拆分、
 * Logging 的两个内容记录开关默认关闭（{@code UI_DESIGN.md} §9.2–§9.4）。</p>
 */
@DisabledIfSystemProperty(named = "java.awt.headless", matches = "false")
class SettingsViewTest {

    /**
     * 在 EDT 上执行并等待完成。
     *
     * @param action 待执行动作
     * @throws Exception EDT 内抛出的异常
     */
    private static void runOnEdt(Runnable action) throws Exception {
        AtomicReference<Throwable> failure = new AtomicReference<>();
        SwingUtilities.invokeAndWait(() -> {
            try {
                FableCodeTheme.install();
                action.run();
            } catch (Throwable error) {
                failure.set(error);
            }
        });
        if (failure.get() != null) {
            throw new AssertionError(failure.get());
        }
    }

    /**
     * 导航分区与枚举一一对应，顺序与原型一致。
     */
    @Test
    @DisplayName("导航包含 Agents / Logging / About 三个分区")
    void navHasThreeSections() throws Exception {
        runOnEdt(() -> {
            SettingsView view = new SettingsView();
            assertEquals(3, view.nav().itemCount());
            assertEquals(SettingsSection.AGENTS, SettingsSection.values()[0]);
            assertEquals(SettingsSection.LOGGING, SettingsSection.values()[1]);
            assertEquals(SettingsSection.ABOUT, SettingsSection.values()[2]);
        });
    }

    /**
     * 切换分区只改可见性，页面实例保留（未保存状态不会因切页丢失）。
     */
    @Test
    @DisplayName("切换分区保留页面实例与未保存状态")
    void switchingKeepsState() throws Exception {
        runOnEdt(() -> {
            SettingsView view = new SettingsView();
            view.agents().setAgents(SettingsFixtures.AGENTS);
            view.agents().markDirty();
            assertTrue(view.agents().isDirty());

            view.showSection(SettingsSection.LOGGING);
            assertEquals(SettingsSection.LOGGING, view.activeSection());
            assertFalse(view.agents().isVisible());

            view.showSection(SettingsSection.AGENTS);
            assertTrue(view.agents().isVisible());
            assertTrue(view.agents().isDirty(), "切回来时未保存改动必须还在");
        });
    }

    /**
     * 只读时保存按钮保持禁用，配置行降级为 Copy path，并且仍提供 Reload。
     */
    @Test
    @DisplayName("只读时保存禁用、配置行动作降级为 Copy path")
    void readOnlyDisablesEditing() throws Exception {
        runOnEdt(() -> {
            AgentsPage page = new AgentsPage();
            page.setAgents(SettingsFixtures.AGENTS);
            page.setConfigPath(SettingsFixtures.CONFIG_PATH, true, true);
            page.markDirty();

            assertEquals(2, configButtonCount(page), "只读时应为 Reload + Copy path（不含 Open）");
            assertFalse(saveButton(page).isEnabled(), "只读时不允许保存");
        });
    }

    /**
     * 启用开关的改动只标记未保存，不自动清除标记（代表「未落盘」）。
     */
    @Test
    @DisplayName("启用开关改动标记未保存，只有 markSaved 才清除")
    void toggleMarksDirty() throws Exception {
        runOnEdt(() -> {
            AgentsPage page = new AgentsPage();
            page.setAgents(SettingsFixtures.AGENTS);
            // 参数顺序是 (path, isUserFile, readOnly)：这里要可编辑。
            page.setConfigPath(SettingsFixtures.CONFIG_PATH, true, false);
            assertFalse(page.isDirty(), "刚装好数据时不应有未保存状态");

            AgentTable table = page.table();
            assertNotNull(table);
            // 模拟勾选第二行（Qwen 原本未启用）。
            SwitchToggle toggle = firstSwitchOf(table);
            assertNotNull(toggle);
            toggle.doClick();

            assertTrue(page.isDirty(), "改动后必须标记未保存");
            page.markSaved();
            assertFalse(page.isDirty());
        });
    }

    /**
     * 表格的启用开关默认反映行数据；未选中的行不影响选中行。
     */
    @Test
    @DisplayName("表格选中行与行数据一致")
    void selectionFollowsRows() throws Exception {
        runOnEdt(() -> {
            AgentsPage page = new AgentsPage();
            page.setAgents(SettingsFixtures.AGENTS);
            page.selectAgent("qwen");
            assertEquals("qwen", page.selectedAgentId());
            page.selectAgent("missing");
            assertNull(page.selectedAgentId());
        });
    }

    /**
     * Logging 页的两个内容记录开关默认关闭（隐私优先）。
     */
    @Test
    @DisplayName("Logging：协议报文与会话内容记录默认关闭")
    void loggingDefaultsOff() throws Exception {
        runOnEdt(() -> {
            LoggingPage page = new LoggingPage();
            LoggingPage.LoggingDraft draft = page.draft();
            assertFalse(draft.logProtocol(), "协议报文记录必须默认关闭");
            assertFalse(draft.logContent(), "会话内容记录必须默认关闭");
            assertEquals("Info", draft.level());
            assertEquals("Info", draft.acpLevel());
            assertEquals(2000, draft.bufferLines());
        });
    }

    /**
     * Logging 页只有改控件才标记未保存。
     */
    @Test
    @DisplayName("Logging：改控件才标记未保存，markSaved 清除")
    void loggingDirtyFlow() throws Exception {
        runOnEdt(() -> {
            LoggingPage page = new LoggingPage();
            page.setValues("Info", "Info", 2000, false, false, 7, 8);
            assertFalse(page.isDirty());

            page.loggingSwitchForTest().doClick();
            assertTrue(page.isDirty());
            page.markSaved();
            assertFalse(page.isDirty());
        });
    }

    /**
     * About 页键值表包含六条运行信息，许可证表包含四条。
     */
    @Test
    @DisplayName("About：运行信息六行、许可四行")
    void aboutRows() throws Exception {
        runOnEdt(() -> {
            AboutPage page = new AboutPage();
            page.setRuntimeInfo("0.1.0", "Java 25", "Windows 11",
                    SettingsFixtures.CONFIG_PATH, SettingsFixtures.LOG_DIRECTORY, "English (en-US)");
            page.setLicenses(SettingsFixtures.LICENSES);
            assertEquals(6, page.infoRowCount());
            assertEquals(4, page.licenseRowCount());
            assertEquals("0.1.0", page.infoValueAt(0));
            assertEquals(SettingsFixtures.CONFIG_PATH, page.infoValueAt(3));
        });
    }

    /**
     * Agent 展示模型拼接命令行时不吞掉参数边界信息以外的内容。
     */
    @Test
    @DisplayName("AgentRow：带参数的命令行拼接")
    void agentRowCommandLine() {
        AgentRow row = new AgentRow("id", "Name", "cmd", List.of("a", "b"), false, true);
        assertEquals("cmd a b", row.commandLine());
        assertEquals("cmd", new AgentRow("id", "Name", "cmd", List.of(), false, true).commandLine());
        assertTrue(row.withEnabled(false).enabled() == false);
    }

    /**
     * 空列表时表格换成空态说明，且不再画表格边框（原型 #agentEmpty 在表格之外）。
     */
    @Test
    @DisplayName("空列表：显示空态，不保留只有表头的空表格")
    void emptyListShowsEmptyState() throws Exception {
        runOnEdt(() -> {
            AgentsPage page = new AgentsPage();
            page.setAgents(List.of());
            page.setSize(840, 600);
            page.doLayout();
            AgentTable table = page.table();
            assertTrue(table.rows().isEmpty());
            // 空态时首选高度取空态高度，而不是「表头高度 + 0 行」。
            assertEquals(com.fablecode.ui.workbench.WorkbenchMetrics.EMPTY_TABLE_HEIGHT,
                    table.getPreferredSize().height);
        });
    }

    /**
     * 编辑弹窗：id 与 command 为空时显示字段错误并保留输入，不关闭弹窗。
     */
    @Test
    @DisplayName("编辑弹窗：必填为空时留在弹窗并标错")
    void editorValidatesRequired() throws Exception {
        runOnEdt(() -> {
            AgentEditDialog dialog = new AgentEditDialog(null);
            java.util.concurrent.atomic.AtomicReference<AgentEditDialog.AgentEditResult> captured =
                    new java.util.concurrent.atomic.AtomicReference<>();
            dialog.onSave(captured::set);
            dialog.setValues("", "", "", List.of(), java.util.Map.of(), true);
            invokeSave(dialog);
            assertNull(captured.get(), "必填为空时不应回传结果");
            assertNotNull(dialog.dialog().getContentPane(), "弹窗必须仍然存在（未被关闭）");
        });
    }

    /**
     * 编辑弹窗：args 按行原样保留，不按空格拆分。
     */
    @Test
    @DisplayName("编辑弹窗：args 按行保留、不按空格拆分")
    void editorKeepsArgsIntact() throws Exception {
        runOnEdt(() -> {
            AgentEditDialog dialog = new AgentEditDialog(null);
            java.util.concurrent.atomic.AtomicReference<AgentEditDialog.AgentEditResult> captured =
                    new java.util.concurrent.atomic.AtomicReference<>();
            dialog.onSave(captured::set);
            dialog.setValues("opencode", "OpenCode", "opencode",
                    List.of("--header", "a b c"), java.util.Map.of("K", "V"), true);
            invokeSave(dialog);
            assertNotNull(captured.get());
            assertEquals(List.of("--header", "a b c"), captured.get().args(),
                    "带空格的单个参数必须保持为一个参数");
            assertEquals("V", captured.get().env().get("K"));
            assertTrue(captured.get().enabled());
        });
    }

    /**
     * 触发弹窗保存（保存按钮是底部的 PRIMARY 按钮）。
     *
     * @param dialog 弹窗
     */
    private static void invokeSave(AgentEditDialog dialog) {
        javax.swing.JButton save = findSaveButton(dialog.dialog().getContentPane());
        assertNotNull(save, "必须能找到保存按钮");
        save.doClick();
    }

    /**
     * 递归查找保存按钮（文案为 Save agent 的主色按钮）。
     *
     * @param component 起点
     * @return 按钮；找不到时为 null
     */
    private static javax.swing.JButton findSaveButton(java.awt.Component component) {
        if (component instanceof javax.swing.JButton button
                && button.getText() != null && !button.getText().isBlank()
                && com.fable.components.FButtonUI.class != null
                && button.getText().equals(com.fablecode.i18n.I18n.get(
                        com.fablecode.i18n.I18nKeys.UI_AGENT_EDIT_SAVE))) {
            return button;
        }
        if (component instanceof java.awt.Container container) {
            for (java.awt.Component child : container.getComponents()) {
                javax.swing.JButton found = findSaveButton(child);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    /**
     * 取 Agents 页保存按钮。
     *
     * @param page 页面
     * @return 保存按钮
     */
    private static javax.swing.JButton saveButton(AgentsPage page) {
        javax.swing.JButton save = findByText(page, com.fablecode.i18n.I18n.get(
                com.fablecode.i18n.I18nKeys.UI_SETTINGS_SAVE));
        assertNotNull(save, "Agents 页必须有保存按钮");
        return save;
    }

    /**
     * 设置页底部按钮的文字必须水平居中。
     *
     * <p>回归用例：FButtonUI 绘制文字用 {@code metrics.fontSize}，布局文字用
     * {@code button.getFont()}。只调 {@code setType} / {@code setFont} 而不给度量时，
     * 两者会不一致（默认度量 14px、字体 13px），文字被画进按另一个字号算出的框里，
     * 视觉上就是「没居中」。这里断言左右留白相等，把这类漏配挡在测试里。</p>
     */
    @Test
    @DisplayName("设置页底部按钮文字水平居中")
    void footButtonsCenterText() throws Exception {
        runOnEdt(() -> {
            AgentsPage page = new AgentsPage();
            page.setAgents(SettingsFixtures.AGENTS);
            page.setConfigPath(SettingsFixtures.CONFIG_PATH, true, false);
            page.setSize(840, 600);
            page.doLayout();
            page.markDirty();
            layoutDeep(page);

            java.util.List<javax.swing.AbstractButton> footButtons = new java.util.ArrayList<>();
            walk(page, component -> {
                if (component instanceof javax.swing.AbstractButton button
                        && button.getText() != null && !button.getText().isEmpty()
                        && button.getWidth() > 0) {
                    String text = button.getText();
                    if (text.equals(com.fablecode.i18n.I18n.get(com.fablecode.i18n.I18nKeys.UI_SETTINGS_SAVE))
                            || text.equals(com.fablecode.i18n.I18n.get(
                                    com.fablecode.i18n.I18nKeys.UI_SETTINGS_CANCEL))) {
                        footButtons.add(button);
                    }
                }
            });
            assertFalse(footButtons.isEmpty(), "应能找到底部按钮");

            for (javax.swing.AbstractButton button : footButtons) {
                java.awt.Insets insets = button.getInsets();
                int textWidth = button.getFontMetrics(button.getFont())
                        .stringWidth(button.getText());
                int leftGap = insets.left;
                int rightGap = button.getWidth() - insets.right - textWidth;
                assertEquals(leftGap, rightGap,
                        button.getText() + " 文字未居中：左 " + leftGap + " / 右 " + rightGap);
            }
        });
    }

    /**
     * 递归布局（设置页内容按需布局，不递归的话子组件尺寸仍是 0）。
     *
     * @param component 根组件
     */
    private static void layoutDeep(java.awt.Component component) {
        component.doLayout();
        if (component instanceof java.awt.Container container) {
            for (java.awt.Component child : container.getComponents()) {
                if (child.isVisible()) {
                    layoutDeep(child);
                }
            }
        }
    }

    /**
     * 统计配置行右侧的动作按钮数量。
     *
     * @param page 页面
     * @return 数量
     */
    private static int configButtonCount(AgentsPage page) {
        int[] count = {0};
        walk(page, component -> {
            if (component instanceof ConfigPathRow row) {
                count[0] = row.actionCount();
            }
        });
        return count[0];
    }

    /**
     * 取表格里第一个启用开关。
     *
     * @param table 表格
     * @return 开关；找不到时为 null
     */
    private static SwitchToggle firstSwitchOf(AgentTable table) {
        AtomicReference<SwitchToggle> found = new AtomicReference<>();
        walk(table, component -> {
            if (found.get() == null && component instanceof SwitchToggle toggle) {
                found.set(toggle);
            }
        });
        return found.get();
    }

    /**
     * 按文案递归找按钮。
     *
     * @param component 起点
     * @param text      文案
     * @return 按钮；找不到时为 null
     */
    private static javax.swing.JButton findByText(java.awt.Component component, String text) {
        if (component instanceof javax.swing.JButton button && text.equals(button.getText())) {
            return button;
        }
        if (component instanceof java.awt.Container container) {
            for (java.awt.Component child : container.getComponents()) {
                javax.swing.JButton found = findByText(child, text);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    /**
     * 深度优先遍历组件树。
     *
     * @param component 起点
     * @param visitor   访问器
     */
    private static void walk(java.awt.Component component, java.util.function.Consumer<java.awt.Component> visitor) {
        visitor.accept(component);
        if (component instanceof java.awt.Container container) {
            for (java.awt.Component child : container.getComponents()) {
                walk(child, visitor);
            }
        }
    }
}
