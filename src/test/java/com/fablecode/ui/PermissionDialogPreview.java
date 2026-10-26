package com.fablecode.ui;

import com.fable.core.FableUI;
import com.fable.theme.ThemeMode;

import javax.swing.SwingUtilities;

/**
 * 权限对话框 UI 预览入口，仅用于开发期人工评审。
 */
public final class PermissionDialogPreview {

    private PermissionDialogPreview() {
    }

    /**
     * 打开模拟权限请求。
     *
     * @param args 忽略
     * @throws Exception EDT 调用失败
     */
    public static void main(String[] args) throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            FableUI.setup(ThemeMode.DARK);
            String selected = PermissionDialog.showDialog(null, PermissionPrompt.preview());
            System.out.println("permission_preview_result=" + selected);
            System.exit(0);
        });
    }
}
