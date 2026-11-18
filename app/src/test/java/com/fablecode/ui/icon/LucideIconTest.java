package com.fablecode.ui.icon;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 图标 markup 的解析守卫。
 *
 * <p>
 * 这里守的是「markup 里的每个属性都能被解出来」，而不是「图标节点非空」——
 * HB-024 就是这么漏过去的：{@code <line x1="6" .../>} 的四个坐标因为属性名带数字而全部没解析，
 * 图元退化成零长度线段（渲染成一个小圆点），而节点本身完全正常、测试也全绿。
 * </p>
 */
class LucideIconTest {

  /**
   * 每个图标的每个属性都必须被 {@link LucideIcon#ATTR} 匹配到。
   *
   * <p>
   * 用「markup 里 {@code =} 的个数」与「正则匹配次数」对比：任何属性名没被解析出来，两边就对不上。
   * </p>
   */
  @Test
  void everyAttributeIsParsed() {
    for (LucideIcon.Glyph glyph : LucideIcon.Glyph.values()) {
      String markup = glyph.markup();
      long equalsCount = markup.chars().filter(ch -> ch == '=').count();
      Matcher matcher = LucideIcon.ATTR.matcher(markup);
      long matched = 0;
      while (matcher.find()) {
        matched++;
      }
      assertEquals(equalsCount, matched, glyph + " has attributes that were not parsed: " + markup);
    }
  }

  /**
   * {@code <line>} 的 x1 / y1 / x2 / y2 是唯一带数字的属性名，单独钉一次。
   */
  @Test
  void lineCoordinatesAreParsed() {
    Map<String, String> attrs = new HashMap<>();
    Matcher matcher = LucideIcon.ATTR.matcher(LucideIcon.Glyph.GIT.markup());
    while (matcher.find()) {
      attrs.putIfAbsent(matcher.group(1), matcher.group(2));
    }
    assertEquals("6", attrs.get("x1"), "x1 was not parsed: " + attrs);
    assertEquals("3", attrs.get("y1"), "y1 was not parsed: " + attrs);
    assertEquals("6", attrs.get("x2"), "x2 was not parsed: " + attrs);
    assertEquals("15", attrs.get("y2"), "y2 was not parsed: " + attrs);
  }
}
