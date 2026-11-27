package com.fablecode.ui.shell;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Git 变更文件行展示字段。 */
class GitChangeTest {

  /** 目录列展示完整父路径，保留全部包层级。 */
  @Test
  void directoryKeepsFullParentPath() {
    WorkbenchModel.GitChange change = new WorkbenchModel.GitChange(
        "app/src/main/java/com/fablecode/ui/shell/Workbench.java", "M");
    assertEquals("app/src/main/java/com/fablecode/ui/shell", change.directory());
  }

  /** 仓库根目录下的文件没有父目录。 */
  @Test
  void directoryIsBlankForRootFile() {
    assertEquals("", new WorkbenchModel.GitChange("README.md", "M").directory());
  }
}