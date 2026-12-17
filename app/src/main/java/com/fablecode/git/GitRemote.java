package com.fablecode.git;

/**
 * 已配置的 Git 远端。
 *
 * @param name 远端名（如 {@code origin}）
 * @param url  远端地址
 */
public record GitRemote(String name, String url) {

  /** 规范化空值。 */
  public GitRemote {
    name = name == null ? "" : name;
    url = url == null ? "" : url;
  }
}