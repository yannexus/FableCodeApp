package com.fablecode.ui.icon;

import java.awt.Color;
import java.awt.geom.Path2D;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import javax.swing.Icon;

/**
 * 图标工厂：对外创建 {@link Icon}，内部缓存解析后的路径。
 *
 * <p>路径解析只在首次使用时发生一次，缓存使用 {@link ConcurrentHashMap} 的原子计算，
 * 保证线程安全的懒加载；同一图标的所有实例共享同一组路径对象。</p>
 */
public final class FableCodeIcons {

    /** 已解析路径的缓存：键为图标名，值为该图标各段 path 的路径。 */
    private static final Map<IconName, List<Path2D.Double>> CACHE = new ConcurrentHashMap<>();

    /**
     * 工具类，禁止实例化。
     */
    private FableCodeIcons() {
    }

    /**
     * 创建指定尺寸与颜色的图标。
     *
     * @param name  图标名称
     * @param size  目标边长（像素），必须为正数
     * @param color 描边颜色
     * @return 可直接交给 Swing 组件使用的图标
     */
    public static Icon of(IconName name, int size, Color color) {
        return new LucideIcon(name, size, color);
    }

    /**
     * 取某图标的已解析路径，首次调用时解析并缓存。
     *
     * <p>返回的列表不可变，其中的 {@link Path2D} 实例被所有图标共享，调用方不得修改。</p>
     *
     * @param name 图标名称
     * @return 该图标各段 path 的路径列表
     */
    static List<Path2D.Double> pathsOf(IconName name) {
        return CACHE.computeIfAbsent(name, key -> {
            String[] data = key.paths();
            List<Path2D.Double> parsed = new ArrayList<>(data.length);
            for (String d : data) {
                parsed.add(SvgPathParser.parse(d));
            }
            return List.copyOf(parsed);
        });
    }
}
