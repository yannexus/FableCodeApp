package com.fablecode.ui.components;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * 脚本外部运行命令组装：按平台与后缀生成正确的启动器。
 */
class ScriptRunnerTest {

    /** Windows：PowerShell / 批处理 / VBS / bash 各用对应解释器开新窗口。 */
    @Test
    void windowsCommandsMatchScriptType() {
        List<String> ps1 = ScriptRunner.commandFor(Path.of("C:/ws/run.ps1"), "Windows 11");
        assertTrue(ps1.contains("powershell.exe"));
        assertTrue(ps1.contains("-ExecutionPolicy"));
        assertTrue(ps1.contains("C:\\ws\\run.ps1".replace('\\', java.io.File.separatorChar))
            || ps1.contains("C:\\ws\\run.ps1"));

        List<String> bat = ScriptRunner.commandFor(Path.of("C:/ws/run.bat"), "Windows 11");
        assertEquals("cmd.exe", bat.get(4));
        assertTrue(bat.contains("call"));

        List<String> vbs = ScriptRunner.commandFor(Path.of("C:/ws/run.vbs"), "Windows 11");
        assertTrue(vbs.contains("wscript.exe"));

        List<String> sh = ScriptRunner.commandFor(Path.of("C:/ws/run.sh"), "Windows 11");
        assertTrue(sh.contains("bash"));
    }

    /** 未识别后缀返回 null，调用方退回系统默认程序。 */
    @Test
    void unsupportedScriptFallsBack() {
        assertNull(ScriptRunner.commandFor(Path.of("C:/ws/notes.txt"), "Windows 11"));
        assertNull(ScriptRunner.commandFor(Path.of("C:/ws/run.ps1"), "Linux"));
        assertNull(ScriptRunner.commandFor(null, "Windows 11"));
    }

    /** 内部运行：PowerShell 脚本用 & 调用，路径带引号转义由测试覆盖。 */
    @Test
    void internalCommandsUseInlineInterpreters() {
        String ps1 = ScriptRunner.internalCommand(Path.of("C:/ws/run.ps1"), "Windows 11");
        assertTrue(ps1 != null && ps1.startsWith("& "), "ps1 应在当前 PowerShell 会话执行：" + ps1);
        assertTrue(ps1.contains("run.ps1"));
        String bat = ScriptRunner.internalCommand(Path.of("C:/ws/run.bat"), "Windows 11");
        assertTrue(bat != null && bat.startsWith("& "), "bat/cmd 应经 PowerShell 调用：" + bat);
        String sh = ScriptRunner.internalCommand(Path.of("/tmp/run.sh"), "Linux");
        assertEquals("sh '" + Path.of("/tmp/run.sh") + "'", sh);
        Path quoted = Path.of("/tmp/a'b.sh");
        String quote = ScriptRunner.internalCommand(quoted, "Linux");
        assertEquals("sh '" + quoted.toString().replace("'", "'\\''") + "'", quote,
            "含单引号路径需要 POSIX 转义");
        assertNull(ScriptRunner.internalCommand(Path.of("C:/ws/notes.txt"), "Windows 11"));
        assertNull(ScriptRunner.internalCommand(null, "Linux"));
    }

    /** macOS / Linux 的 shell 脚本走终端。 */
    @Test
    void unixShellScriptsUseTerminal() {
        List<String> mac = ScriptRunner.commandFor(Path.of("/tmp/run.sh"), "Mac OS X");
        assertEquals("open", mac.get(0));
        List<String> linux = ScriptRunner.commandFor(Path.of("/tmp/run.sh"), "Linux");
        assertEquals("x-terminal-emulator", linux.get(0));
    }
}