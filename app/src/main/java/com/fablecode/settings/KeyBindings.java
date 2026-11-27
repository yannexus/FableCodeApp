package com.fablecode.settings;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fablecode.logging.AppLog;
import com.fablecode.logging.LogChannel;
import com.fablecode.runtime.AppPaths;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import javafx.scene.input.KeyCode;

/**
 * 键位绑定集合：内置默认 JSON 与用户键位文件覆盖的合并结果。
 *
 * <p>内置默认来自 classpath 资源 {@code /key_set.json}；用户可通过
 * {@code <appRoot>/data/key_set.json} 覆盖 / 新增，结构为
 * {@code {"version":1,"bindings":[{"id":"<action id>","key":{"code":"<KEY>","modifiers":["SHIFT"]}}]}}。
 * version 不符或条目非法时整文件回退到默认值，不抛异常、不阻断启动。</p>
 */
public final class KeyBindings {

    /** 内置默认 JSON 资源路径。 */
    private static final String BUILTIN_RESOURCE = "/key_set.json";

    private final Map<KeyBinding.Action, KeyBinding> byAction;
    private final Set<KeyBinding.Action> overridden;

    private KeyBindings(Map<KeyBinding.Action, KeyBinding> byAction, Set<KeyBinding.Action> overridden) {
        this.byAction = byAction;
        this.overridden = overridden;
    }

    /** 内置默认（来自内置 JSON）。 */
    public static KeyBindings defaults() {
        KeyBindings result = new KeyBindings(new HashMap<>(), new HashSet<>());
        loadBuiltInInto(result);
        return result;
    }

    /** 从用户键位文件加载并合并；文件缺失 / 非法时回落到内置默认。 */
    public static KeyBindings load() {
        return load(AppPaths.keySetFile());
    }

    /** 从指定用户键位文件加载并合并；文件缺失 / 非法时回落到内置默认。 */
    public static KeyBindings load(Path file) {
        KeyBindings result = defaults();
        if (file == null || !Files.isRegularFile(file)) {
            return result;
        }
        KeyBindings merged = new KeyBindings(new HashMap<>(result.byAction()), new HashSet<>(result.overridden));
        try {
            ObjectMapper mapper = new ObjectMapper();
            JsonNode root = mapper.readTree(file.toFile());
            if (root.has("version") && root.get("version").asInt() != 1) {
                AppLog.warn(LogChannel.APP, "keybindings version mismatch, fallback to defaults: {0}", file);
                return defaults();
            }
            JsonNode bindings = root.get("bindings");
            if (bindings != null && bindings.isArray()) {
                for (JsonNode node : bindings) {
                    KeyBinding binding = parse(node);
                    if (binding == null) {
                        continue;
                    }
                    merged.byAction.put(binding.action(), binding);
                    merged.overridden.add(binding.action());
                }
            }
            return merged;
        } catch (Exception e) {
            AppLog.warn(LogChannel.APP, "failed to parse keybindings file {0}, fallback to defaults: {1}", file,
                e.getMessage());
            return defaults();
        }
    }

    /** 从内置 JSON 资源解析默认绑定。 */
    private static void loadBuiltInInto(KeyBindings result) {
        try (InputStream in = KeyBindings.class.getResourceAsStream(BUILTIN_RESOURCE)) {
            if (in == null) {
                return;
            }
            JsonNode root = new ObjectMapper().readTree(in);
            JsonNode bindings = root.get("bindings");
            if (root.has("version") && root.get("version").asInt() == 1 && bindings != null && bindings.isArray()) {
                for (JsonNode node : bindings) {
                    KeyBinding binding = parse(node);
                    if (binding == null) {
                        continue;
                    }
                    result.byAction.put(binding.action(), binding);
                }
            }
        } catch (Exception e) {
            AppLog.warn(LogChannel.APP, "failed to parse built-in keybindings resource {0}, use empty set", BUILTIN_RESOURCE);
        }
    }

    /** 解析一条 JSON 绑定；非法返回 null（调用方跳过并 WARN）。 */
    private static KeyBinding parse(JsonNode node) {
        KeyBinding.Action action = KeyBinding.Action.fromId(node.path("id").asText(null));
        if (action == null) {
            AppLog.warn(LogChannel.APP, "unknown keybinding action id ignored: {0}", node.path("id").asText(null));
            return null;
        }
        JsonNode keyNode = node.get("key");
        KeyCode code = keyCode(keyNode.path("code").asText(null));
        if (code == null) {
            AppLog.warn(LogChannel.APP, "keybinding {0} has invalid key code, ignored", action.id());
            return null;
        }
        boolean shift = false;
        boolean ctrl = false;
        boolean alt = false;
        JsonNode modifiers = keyNode.path("modifiers");
        if (modifiers.isArray()) {
            for (JsonNode modifier : modifiers) {
                switch (modifier.asText(null)) {
                    case "SHIFT" -> shift = true;
                    case "CTRL", "META" -> ctrl = true;
                    case "ALT" -> alt = true;
                    default -> {
                    }
                }
            }
        }
        return KeyBinding.of(action, code, shift, ctrl, alt);
    }

    private static KeyCode keyCode(String name) {
        if (name == null) {
            return null;
        }
        try {
            return KeyCode.valueOf(name.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** 指定动作的当前绑定；未配置时返回 null。 */
    public KeyBinding forAction(KeyBinding.Action action) {
        return byAction.get(action);
    }

    /**
     * 按动作 id 判定组合键是否命中；未知 id / 未配置返回 false。
     *
     * <p>供不依赖 {@code com.fablecode} 的框架组件（如 {@code FTextSelection}）通过回调使用。</p>
     */
    public boolean matches(String actionId, KeyCode code, boolean shift, boolean ctrl, boolean alt) {
        KeyBinding binding = byAction.get(KeyBinding.Action.fromId(actionId));
        return binding != null && binding.matches(code, shift, ctrl, alt);
    }

    /** 指定动作是否来自用户覆盖。 */
    public boolean isOverridden(KeyBinding.Action action) {
        return overridden.contains(action);
    }

    public Map<KeyBinding.Action, KeyBinding> byAction() {
        return Map.copyOf(byAction);
    }
}
