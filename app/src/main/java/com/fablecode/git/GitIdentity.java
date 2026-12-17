package com.fablecode.git;

/**
 * Git 提交身份快照：Global / Local 两级配置与当前生效值。
 *
 * @param globalName     全局 {@code user.name}
 * @param globalEmail    全局 {@code user.email}
 * @param localName      仓库本地 {@code user.name}
 * @param localEmail     仓库本地 {@code user.email}
 * @param effectiveName  当前仓库生效的 {@code user.name}（Local 覆盖 Global）
 * @param effectiveEmail 当前仓库生效的 {@code user.email}
 */
public record GitIdentity(String globalName, String globalEmail, String localName,
                          String localEmail, String effectiveName, String effectiveEmail) {

  /** 规范化空值。 */
  public GitIdentity {
    globalName = globalName == null ? "" : globalName;
    globalEmail = globalEmail == null ? "" : globalEmail;
    localName = localName == null ? "" : localName;
    localEmail = localEmail == null ? "" : localEmail;
    effectiveName = effectiveName == null ? "" : effectiveName;
    effectiveEmail = effectiveEmail == null ? "" : effectiveEmail;
  }

  /**
   * 没有配置任何身份时的空快照。
   *
   * @return 空快照
   */
  public static GitIdentity empty() {
    return new GitIdentity("", "", "", "", "", "");
  }
}