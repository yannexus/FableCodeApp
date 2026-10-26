package com.fablecode.ui;

import com.fable.core.FableUI;
import com.fable.theme.ThemeMode;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import javax.swing.JTextPane;
import javax.swing.SwingUtilities;
import javax.swing.text.SimpleAttributeSet;
import javax.swing.text.StyleConstants;
import javax.swing.text.StyledDocument;
import java.awt.Font;
import java.lang.reflect.Field;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 对话消息渲染测试：代码围栏必须跨增量识别，且不把行内反引号误判为代码块。
 */
class ChatPanelTest {

    /**
     * 初始化 FableUI 主题，供组件读取颜色。
     */
    @BeforeAll
    static void setUpTheme() throws Exception {
        SwingUtilities.invokeAndWait(() -> FableUI.setup(ThemeMode.DARK));
    }

    /**
     * 跨多个增量到达的代码围栏应被隐藏，代码内容使用等宽字体。
     */
    @Test
    void rendersFencedCodeAcrossChunks() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            try {
                ChatPanel panel = new ChatPanel(text -> true, () -> {
                });
                panel.appendAgentText("before\n``");
                panel.appendAgentText("`java\nint x = 1;\n``");
                panel.appendAgentText("`\nafter");

                StyledDocument document = transcript(panel).getStyledDocument();
                String text = document.getText(0, document.getLength());
                assertFalse(text.contains("```"), "fence markers must not be rendered");
                assertTrue(text.contains("int x = 1;"));
                assertTrue(text.contains("after"));

                int codeIndex = text.indexOf("int x");
                int bodyIndex = text.indexOf("before");
                assertEquals(Font.MONOSPACED, fontFamily(document, codeIndex));
                assertFalse(Font.MONOSPACED.equals(fontFamily(document, bodyIndex)));
            } catch (Exception exception) {
                throw new AssertionError(exception);
            }
        });
    }

    /**
     * 行内反引号不应开启代码块。
     */
    @Test
    void keepsInlineBackticksInBodyText() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            try {
                ChatPanel panel = new ChatPanel(text -> true, () -> {
                });
                panel.appendAgentText("use `code` inline");

                StyledDocument document = transcript(panel).getStyledDocument();
                String text = document.getText(0, document.getLength());
                assertTrue(text.contains("`code`"));
                assertFalse(Font.MONOSPACED.equals(fontFamily(document, text.indexOf("`code`"))));
            } catch (Exception exception) {
                throw new AssertionError(exception);
            }
        });
    }

    private static JTextPane transcript(ChatPanel panel) throws ReflectiveOperationException {
        Field field = ChatPanel.class.getDeclaredField("transcript");
        field.setAccessible(true);
        return (JTextPane) field.get(panel);
    }

    private static String fontFamily(StyledDocument document, int index) {
        SimpleAttributeSet attributes = new SimpleAttributeSet(
                document.getCharacterElement(index).getAttributes());
        return StyleConstants.getFontFamily(attributes);
    }
}
