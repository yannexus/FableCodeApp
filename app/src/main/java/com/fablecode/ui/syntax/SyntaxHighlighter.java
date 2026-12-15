package com.fablecode.ui.syntax;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * 轻量语法着色：把一段代码切成「普通 / 注释 / 字符串 / 关键字 / 数字」五类片段。
 *
 * <p>
 * 目标是会话内代码块的可读性，不是完整的词法分析器：按语言挑注释符、字符串引号与关键字表，
 * 顺序扫描一遍，注释优先于字符串（所以 {@code "http://x"} 里的 {@code //} 不会被当成注释）。
 * 不认识的标签走通用档：只认字符串与数字，不猜注释符，避免把日志里的路径当成注释整段灰掉。
 * </p>
 *
 * <p>
 * 契约：所有片段按顺序拼接后必须与输入完全一致（含空白与换行），调用方依赖这一点做复制、
 * 选区和流式尾部更新。
 * </p>
 */
public final class SyntaxHighlighter {

    /** 片段类型。 */
    public enum TokenType {
        /** 普通文本。 */
        PLAIN("plain"),
        /** 注释。 */
        COMMENT("comment"),
        /** 字符串。 */
        STRING("string"),
        /** 关键字。 */
        KEYWORD("keyword"),
        /** 数字。 */
        NUMBER("number");

        /** 样式类后缀：{@code f-code-<suffix>}。 */
        private final String cssSuffix;

        TokenType(String cssSuffix) {
            this.cssSuffix = cssSuffix;
        }

        /**
         * 样式类后缀。
         *
         * @return 后缀
         */
        public String cssSuffix() {
            return cssSuffix;
        }
    }

    /**
     * 一个着色片段。
     *
     * @param text 原文（可为空串）
     * @param type 类型
     */
    public record Span(String text, TokenType type) {
    }

    /** 通用关键字：多数 C 系语言共用。 */
    private static final Set<String> CORE = Set.of(
        "abstract", "assert", "break", "case", "catch", "class", "const", "continue",
        "default", "do", "else", "enum", "extends", "final", "finally", "for", "if",
        "implements", "import", "instanceof", "interface", "new", "package", "private",
        "protected", "public", "return", "static", "super", "switch", "this", "throw",
        "throws", "try", "var", "void", "while", "true", "false", "null");

    /** Java 额外关键字与字面量。 */
    private static final Set<String> JAVA = Set.of(
        "boolean", "byte", "char", "double", "float", "int", "long", "short", "record",
        "sealed", "permits", "yield", "synchronized", "volatile", "transient", "native",
        "strictfp");

    /** JavaScript / TypeScript 额外关键字。 */
    private static final Set<String> JS = Set.of(
        "function", "let", "await", "async", "of", "in", "typeof", "delete", "export",
        "from", "default", "undefined", "type", "readonly", "as", "namespace", "declare",
        "keyof", "infer", "satisfies");

    /** Kotlin 关键字。 */
    private static final Set<String> KOTLIN = Set.of(
        "fun", "val", "when", "object", "data", "companion", "override", "suspend",
        "lateinit", "init", "open", "internal", "sealed", "by", "where", "is", "as");

    /** Python 关键字。 */
    private static final Set<String> PYTHON = Set.of(
        "and", "as", "assert", "async", "await", "break", "class", "continue", "def", "del",
        "elif", "else", "except", "False", "finally", "for", "from", "global", "if", "import",
        "in", "is", "lambda", "None", "nonlocal", "not", "or", "pass", "raise", "return",
        "True", "try", "while", "with", "yield", "match", "case", "self");

    /** Shell 关键字。 */
    private static final Set<String> SHELL = Set.of(
        "if", "then", "else", "elif", "fi", "for", "while", "do", "done", "case", "esac",
        "function", "in", "select", "until", "time", "local", "export", "readonly", "return",
        "shift", "source", "set", "unset", "echo", "cd", "sudo");

    /** SQL 关键字（大小写不敏感）。 */
    private static final Set<String> SQL = Set.of(
        "select", "from", "where", "insert", "into", "values", "update", "set", "delete",
        "create", "table", "alter", "drop", "index", "view", "join", "left", "right", "inner",
        "outer", "on", "group", "by", "order", "having", "limit", "offset", "union", "all",
        "distinct", "as", "and", "or", "not", "null", "is", "in", "exists", "between", "like",
        "case", "when", "then", "else", "end", "count", "sum", "avg", "min", "max");

    /** Go 关键字。 */
    private static final Set<String> GO = Set.of(
        "func", "defer", "chan", "select", "range", "struct", "map", "go", "type", "make",
        "nil", "const", "package", "interface");

    /** Rust 关键字。 */
    private static final Set<String> RUST = Set.of(
        "fn", "let", "mut", "pub", "impl", "trait", "match", "use", "crate", "mod", "Some",
        "None", "Ok", "Err", "where", "loop", "struct", "enum", "ref", "dyn", "move");

    /** C / C++ 关键字。 */
    private static final Set<String> C_FAMILY = Set.of(
        "include", "define", "struct", "typedef", "sizeof", "unsigned", "signed", "long",
        "short", "NULL", "nullptr", "template", "namespace", "using", "auto", "inline",
        "virtual", "explicit", "constexpr", "std", "printf", "int", "char", "float",
        "double", "bool");

    /** C# 关键字。 */
    private static final Set<String> CSHARP = Set.of(
        "namespace", "using", "string", "bool", "int", "long", "double", "decimal", "var",
        "get", "set", "value", "async", "await", "record", "init", "readonly");

    /** Ruby 关键字。 */
    private static final Set<String> RUBY = Set.of(
        "def", "end", "module", "require", "require_relative", "attr_accessor", "do", "nil",
        "true", "false", "then", "unless", "elsif", "yield", "self", "lambda", "puts");

    /** Lua 关键字。 */
    private static final Set<String> LUA = Set.of(
        "function", "end", "local", "nil", "true", "false", "then", "elseif", "repeat",
        "until", "require", "print", "pairs", "ipairs");

    /** JSON 字面量。 */
    private static final Set<String> JSON = Set.of("true", "false", "null");

    /** PHP 关键字。 */
    private static final Set<String> PHP = Set.of(
        "function", "echo", "namespace", "use", "require", "include", "foreach", "as",
        "public", "private", "protected", "static", "true", "false", "null", "array");

    /** 语言档：注释符、块注释、字符串引号与关键字表。 */
    private record Profile(String[] lineComments, String[][] blockComments,
                           Set<String> keywords, boolean caseInsensitiveKeywords,
                           boolean backtickStrings, boolean tripleQuotes, boolean markup) {
    }

    /** 通用档：只认字符串与数字。 */
    private static final Profile PLAIN_PROFILE = new Profile(
        new String[0], new String[0][], Set.of(), false, false, false, false);

    /** 工具类禁止实例化。 */
    private SyntaxHighlighter() {
    }

    /**
     * 着色一段代码。
     *
     * @param languageTag 代码块的语言标签（可为 null / 空 / 未知）
     * @param code        代码
     * @return 顺序片段；拼起来等于 {@code code}
     */
    public static List<Span> highlight(String languageTag, String code) {
        String text = code == null ? "" : code;
        if (text.isEmpty()) {
            return List.of(new Span("", TokenType.PLAIN));
        }
        Profile profile = profile(languageTag);
        List<Span> spans = new ArrayList<>();
        int index = 0;
        int plainStart = 0;
        int length = text.length();
        while (index < length) {
            int consumed = matchBlockComment(text, index, profile, spans, plainStart);
            if (consumed > index) {
                index = consumed;
                plainStart = index;
                continue;
            }
            consumed = matchLineComment(text, index, profile, spans, plainStart);
            if (consumed > index) {
                index = consumed;
                plainStart = index;
                continue;
            }
            consumed = matchMarkupTag(text, index, profile, spans, plainStart);
            if (consumed > index) {
                index = consumed;
                plainStart = index;
                continue;
            }
            consumed = matchString(text, index, profile, spans, plainStart);
            if (consumed > index) {
                index = consumed;
                plainStart = index;
                continue;
            }
            char current = text.charAt(index);
            if (Character.isDigit(current)) {
                int end = scanNumber(text, index);
                flushPlain(text, plainStart, index, spans);
                spans.add(new Span(text.substring(index, end), TokenType.NUMBER));
                index = end;
                plainStart = index;
                continue;
            }
            if (isIdentifierStart(current)) {
                int end = scanIdentifier(text, index);
                String word = text.substring(index, end);
                if (isKeyword(word, profile)) {
                    flushPlain(text, plainStart, index, spans);
                    spans.add(new Span(word, TokenType.KEYWORD));
                    plainStart = end;
                }
                index = end;
                continue;
            }
            index++;
        }
        flushPlain(text, plainStart, length, spans);
        return spans;
    }

    /**
     * 匹配块注释。
     *
     * @return 消费到的下标；未匹配时返回原下标
     */
    private static int matchBlockComment(String text, int index, Profile profile,
                                         List<Span> spans, int plainStart) {
        for (String[] pair : profile.blockComments()) {
            if (text.startsWith(pair[0], index)) {
                int close = text.indexOf(pair[1], index + pair[0].length());
                int end = close < 0 ? text.length() : close + pair[1].length();
                flushPlain(text, plainStart, index, spans);
                spans.add(new Span(text.substring(index, end), TokenType.COMMENT));
                return end;
            }
        }
        return index;
    }

    /**
     * 匹配行注释。
     *
     * @return 消费到的下标（不含换行）；未匹配时返回原下标
     */
    private static int matchLineComment(String text, int index, Profile profile,
                                        List<Span> spans, int plainStart) {
        for (String prefix : profile.lineComments()) {
            if (text.startsWith(prefix, index)) {
                int end = text.indexOf('\n', index);
                int stop = end < 0 ? text.length() : end;
                flushPlain(text, plainStart, index, spans);
                spans.add(new Span(text.substring(index, stop), TokenType.COMMENT));
                return stop;
            }
        }
        return index;
    }

    /**
     * 标记语言（HTML / XML）的标签名按关键字着色。
     *
     * @return 消费到的下标；未匹配时返回原下标
     */
    private static int matchMarkupTag(String text, int index, Profile profile,
                                      List<Span> spans, int plainStart) {
        if (!profile.markup() || text.charAt(index) != '<') {
            return index;
        }
        int cursor = index + 1;
        if (cursor < text.length() && text.charAt(cursor) == '/') {
            cursor++;
        }
        int nameStart = cursor;
        while (cursor < text.length() && isIdentifierPart(text.charAt(cursor))) {
            cursor++;
        }
        if (cursor == nameStart) {
            return index;
        }
        flushPlain(text, plainStart, index, spans);
        spans.add(new Span(text.substring(index, cursor), TokenType.KEYWORD));
        return cursor;
    }

    /**
     * 匹配字符串：支持转义、单双引号、反引号与 Python 三引号。
     *
     * @return 消费到的下标；未匹配时返回原下标
     */
    private static int matchString(String text, int index, Profile profile,
                                   List<Span> spans, int plainStart) {
        if (profile.tripleQuotes()) {
            String triple = null;
            if (text.startsWith("\"\"\"", index)) {
                triple = "\"\"\"";
            } else if (text.startsWith("'''", index)) {
                triple = "'''";
            }
            if (triple != null) {
                int close = text.indexOf(triple, index + 3);
                int end = close < 0 ? text.length() : close + 3;
                flushPlain(text, plainStart, index, spans);
                spans.add(new Span(text.substring(index, end), TokenType.STRING));
                return end;
            }
        }
        char quote = text.charAt(index);
        boolean backtick = quote == '`' && profile.backtickStrings();
        if (quote != '"' && quote != '\'' && !backtick) {
            return index;
        }
        int cursor = index + 1;
        while (cursor < text.length()) {
            char current = text.charAt(cursor);
            if (current == '\\') {
                cursor += 2;
                continue;
            }
            if (current == quote) {
                cursor++;
                break;
            }
            if (current == '\n' && !backtick) {
                break;
            }
            cursor++;
        }
        flushPlain(text, plainStart, index, spans);
        spans.add(new Span(text.substring(index, Math.min(cursor, text.length())),
            TokenType.STRING));
        return Math.min(cursor, text.length());
    }

    /**
     * 数字扫描：十进制、小数、十六进制与常见的 1_000 写法。
     *
     * @param text  文本
     * @param start 起点（数字）
     * @return 结束下标（不含）
     */
    private static int scanNumber(String text, int start) {
        int cursor = start + 1;
        while (cursor < text.length()) {
            char current = text.charAt(cursor);
            if (Character.isLetterOrDigit(current) || current == '_' || current == '.') {
                cursor++;
                continue;
            }
            break;
        }
        return cursor;
    }

    /**
     * 标识符扫描。
     *
     * @param text  文本
     * @param start 起点
     * @return 结束下标（不含）
     */
    private static int scanIdentifier(String text, int start) {
        int cursor = start + 1;
        while (cursor < text.length() && isIdentifierPart(text.charAt(cursor))) {
            cursor++;
        }
        return cursor;
    }

    /**
     * 判断是否关键字。
     *
     * @param word    词
     * @param profile 语言档
     * @return true 表示关键字
     */
    private static boolean isKeyword(String word, Profile profile) {
        if (profile.keywords().isEmpty()) {
            return false;
        }
        return profile.keywords().contains(
            profile.caseInsensitiveKeywords() ? word.toLowerCase(Locale.ROOT) : word);
    }

    /**
     * 标识符首字符。
     *
     * @param value 字符
     * @return true 表示可作首字符
     */
    private static boolean isIdentifierStart(char value) {
        return Character.isLetter(value) || value == '_' || value == '$';
    }

    /**
     * 标识符后续字符。
     *
     * @param value 字符
     * @return true 表示可续接
     */
    private static boolean isIdentifierPart(char value) {
        return Character.isLetterOrDigit(value) || value == '_' || value == '$' || value == '-';
    }

    /**
     * 把两段标记之间的普通文本作为 PLAIN 片段补上（空区间跳过）。
     */
    private static void flushPlain(String text, int from, int to, List<Span> spans) {
        if (to <= from) {
            return;
        }
        spans.add(new Span(text.substring(from, to), TokenType.PLAIN));
    }

    /**
     * 语言标签 → 着色档。
     *
     * @param tag 语言标签
     * @return 档位
     */
    private static Profile profile(String tag) {
        if (tag == null || tag.isBlank()) {
            return PLAIN_PROFILE;
        }
        String language = tag.trim().toLowerCase(Locale.ROOT);
        int space = language.indexOf(' ');
        if (space > 0) {
            language = language.substring(0, space);
        }
        return switch (language) {
            case "java", "javafx" -> cLike(union(CORE, JAVA));
            case "js", "javascript", "jsx", "mjs", "cjs", "node" ->
                new Profile(new String[] {"//"}, new String[][] {{"/*", "*/"}},
                    union(CORE, JS), false, true, false, false);
            case "ts", "typescript", "tsx" ->
                new Profile(new String[] {"//"}, new String[][] {{"/*", "*/"}},
                    union(union(CORE, JS), JAVA), false, true, false, false);
            case "kotlin", "kt", "kts" -> cLike(union(CORE, KOTLIN));
            case "python", "py", "python3" ->
                new Profile(new String[] {"#"}, new String[0][], PYTHON, false, false, true, false);
            case "sh", "bash", "shell", "zsh", "fish", "console", "powershell", "ps1", "pwsh" ->
                new Profile(new String[] {"#"}, new String[0][], SHELL, false, true, false, false);
            case "sql", "mysql", "postgres", "postgresql", "sqlite" ->
                new Profile(new String[] {"--"}, new String[][] {{"/*", "*/"}},
                    lower(SQL), true, false, false, false);
            case "go", "golang" -> cLike(union(CORE, GO));
            case "rust", "rs" -> cLike(union(CORE, RUST));
            case "c", "h", "cc", "cpp", "c++", "cxx", "hpp", "hh" ->
                cLike(union(CORE, C_FAMILY));
            case "cs", "csharp", "c#" -> cLike(union(CORE, CSHARP));
            case "ruby", "rb" ->
                new Profile(new String[] {"#"}, new String[0][], RUBY, false, false, false, false);
            case "lua" ->
                new Profile(new String[] {"--"}, new String[][] {{"--[[", "]]"}},
                    LUA, false, false, false, false);
            case "php" ->
                new Profile(new String[] {"//", "#"}, new String[][] {{"/*", "*/"}},
                    union(CORE, PHP), false, false, false, false);
            case "json" -> new Profile(new String[0], new String[0][], JSON, false, false, false, false);
            case "jsonc", "json5" ->
                new Profile(new String[] {"//"}, new String[][] {{"/*", "*/"}},
                    JSON, false, false, false, false);
            case "yaml", "yml", "toml", "ini", "properties", "conf", "env", "dotenv" ->
                new Profile(new String[] {"#", ";"}, new String[0][],
                    Set.of("true", "false", "null", "yes", "no"), false, false, false, false);
            case "html", "htm", "xml", "svg", "vue", "xhtml" ->
                new Profile(new String[0], new String[][] {{"<!--", "-->"}},
                    Set.of(), false, false, false, true);
            case "css" -> new Profile(new String[0], new String[][] {{"/*", "*/"}},
                Set.of(), false, false, false, false);
            case "scss", "sass", "less" ->
                new Profile(new String[] {"//"}, new String[][] {{"/*", "*/"}},
                    Set.of(), false, false, false, false);
            case "markdown", "md", "mdx", "text", "txt", "log", "diff", "patch" ->
                PLAIN_PROFILE;
            default -> PLAIN_PROFILE;
        };
    }

    /**
     * C 系语言通用档：{@code //} 与 {@code /* *}{@code /} 注释、单双引号与反引号字符串。
     *
     * @param keywords 关键字
     * @return 档位
     */
    private static Profile cLike(Set<String> keywords) {
        return new Profile(new String[] {"//"}, new String[][] {{"/*", "*/"}},
            keywords, false, true, false, false);
    }

    /**
     * 合并两个关键字集合。
     *
     * @param first  集合一
     * @param second 集合二
     * @return 并集
     */
    private static Set<String> union(Set<String> first, Set<String> second) {
        java.util.HashSet<String> merged = new java.util.HashSet<>(first);
        merged.addAll(second);
        return Set.copyOf(merged);
    }

    /**
     * 全部转小写（SQL 大小写不敏感）。
     *
     * @param values 集合
     * @return 小写集合
     */
    private static Set<String> lower(Set<String> values) {
        java.util.HashSet<String> lowered = new java.util.HashSet<>();
        for (String value : values) {
            lowered.add(value.toLowerCase(Locale.ROOT));
        }
        return Set.copyOf(lowered);
    }
}
