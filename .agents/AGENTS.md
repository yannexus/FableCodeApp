# FableCode · Agent 协作工作规则

> 本文是面向 **AI Agent（以及人类协作者）** 在本项目工作时必须遵守的**总入口规则**。编码细节规范见 [RULES.md](RULES.md)，实操命令与目录导航见 [DEVELOPMENT.md](../docs/DEVELOPMENT.md)，当前任务见 [TODO.md](TODO.md)。

## 0. 进入项目先读什么

开始任何工作前，按顺序阅读（依赖关系在前）：

1. `DEVELOPMENT.md` —— 唯一核心文档（实操 + 完整设计：技术选型、架构、协议、i18n、日志、里程碑）。
2. `.mem/MEMORY.md` —— 项目长期记忆（环境、已定决策、踩过的坑）。
3. `docs/HANDOFF.md` —— 交接状态（当前进度、下一步）。
4. `.agents/RULES.md` + 本文 —— 必须遵守的约束。
5. `.agents/TODO.md` —— 当前待办。

> 记忆可能滞后于真实状态；以 `docs/HANDOFF.md` 与仓库实际代码为准。

## 1. 硬性约束（违反即失败）

- **用户可见文案禁止硬编码英文字面量**：必须通过 `I18n` 门面引用 `messages_en.properties` 中的 key（key 集中在 `I18nKeys`）。缺失 key 时显示 key 本身并记 `WARN`，不得出现空白按钮或 `!key!`。
- **敏感信息不得进入日志/配置/明文**：API Key、Bearer 头、`env` 值一律脱敏或不落盘；默认不记录用户消息内容。
- **不静默降级技术基线**：JDK 25 是基线；若需回退到 21，必须在 `pom.xml` 注明原因并写进发布说明。
- **不臆造 FableUI API**：使用组件前核对目标分支真实存在的 API（见开发方案第 4、15 章）。
- **不修改既有决策**：如需调整，先在 `docs/TECH_DECISIONS.md` 追加一条 ADR，说明理由与权衡，再改动代码。

## 2. 工作流

遵循「探查 → 约束 → 证据 → 执行 → 验证 → 交付」：

1. **探查**：读上述文档，确认当前里程碑与任务（`TODO.md`）。
2. **约束**：遵守 rules + 本文 + ADR；新增约束需成文。
3. **证据**：不靠"应该/大概"；涉及 FableUI、JDK、OpenCode ACP 的行为必须核对真实源码/输出。
4. **执行**：只改任务范围内代码；分层清晰（UI 不碰协议/文件/git，见开发方案 2.1）。
5. **验证**：按 `docs/TESTING.md` 清单执行；`mvn compile` / `mvn test` 通过。
6. **交付**：更新 `CHANGELOG.md`、`HANDOFF.md`、`.mem/` 每日文件、`TODO.md`，提交信息遵循规范。

## 3. 文档维护纪律

- 每个里程碑完成：更新 `docs/HANDOFF.md`、`.mem/MEMORY.md` 与每日文件、`.agents/TODO.md`。
- 每个技术决策落地：在 `docs/TECH_DECISIONS.md` 追加记录（决策 / 理由 / 权衡 / 日期）。
- 测试新增/变更：同步 `docs/TESTING.md`。
- 构建/打包变化：同步 `docs/BUILD.md`。
- 不留下"仅存在于口头"的约定：任何约束都要落到某份文档里。

## 4. 跨会话记忆

- 重要进展、坑、结论写入 `.mem/MEMORY.md`；单日工作写 `.mem/YYYY-MM-DD.md`。
- 交接给下一个 Agent 时，`docs/HANDOFF.md` 必须准确反映"当前在哪、下一步做什么、已知阻塞"。

## 5. 其他

- 首期仅英文文案；不实现语言切换 UI。
- Agent 返回的文本、代码、命令、路径、分支名**不翻译**。
- 权限审批、分支切换、取消等系统提示通过 key + 参数渲染，日志只记 key 与参数。
