# FableCode 文档导航

> 本文是文档入口。**一个事实只保留一处真源**：状态看 `HANDOFF.md`，待办看 `.agents/TODO.md`，
> 决策看 `.mem/DOC-REVISIONS.md`，历史流水统一放 `archive/`，不再在正文里重复一遍。

## 权威文档

| 文档 | 定位 | 什么时候读 |
|---|---|---|
| [DESIGN.md](DESIGN.md) | 架构、ACP、配置、日志、i18n、打包与服务契约 | 改协议 / 服务层 / 数据结构前 |
| [UI_DESIGN.md](UI_DESIGN.md) | **界面规范唯一来源**：信息架构、几何、token、状态、交互、验收 | 改任何界面或组件前 |
| [HARD-BUGS.md](HARD-BUGS.md) | 疑难问题档案：现象、排查、根因、解法、验证 | 改原生 / 渲染 / 窗口 / 布局前 |
| [HANDOFF.md](HANDOFF.md) | **当前**交接状态：基线、最近完成、未验证项、下一步 | 接手任务前 |
| [REFERENCES.md](REFERENCES.md) | 上游协议、JavaFX、设计参考链接 | 查外部资料时 |
| [design/ui-prototype.html](../design/ui-prototype.html) | 实现视觉基线 | 做 UI 对齐时 |

## 协作与记忆

| 文档 | 定位 |
|---|---|
| [.agents/AGENTS.md](../.agents/AGENTS.md) | Agent / 人类协作者总入口规则 |
| [.agents/RULES.md](../.agents/RULES.md) | 编码与注释规范 |
| [.agents/TODO.md](../.agents/TODO.md) | **只放当前可执行待办**；历史在 `.agents/archive/` |
| [.mem/MEMORY.md](../.mem/MEMORY.md) | 长期记忆：环境、已定结论、高频坑 |
| [.mem/DOC-REVISIONS.md](../.mem/DOC-REVISIONS.md) | **2026-12 起**的设计决策记录；2026-11 在 `.mem/archive/` |
| `.mem/YYYY-MM-DD.md` | 单日工作流水，按日期追加，不回头改写 |

## 历史归档

`docs/archive/`、`.agents/archive/`、`.mem/archive/` 只做追溯，**不作为实现依据**。
旧审计、旧发布说明、旧交接、旧待办、2026-11 决策记录与旧长期记忆主题都在那里；需要查“当时为什么这么做”时再打开。

## 维护规则

1. 当前状态只写 `HANDOFF.md`；已完成的流水不再复制到 `TODO.md`。
2. 待办只写可执行动作；完成后能指出实现文件或测试，指不出来就留 `[ ]`。
3. 设计决策写 `.mem/DOC-REVISIONS.md`；界面规则写 `UI_DESIGN.md`；排查看 `HARD-BUGS.md`。
4. 新增历史内容先进当日 `.mem/`，不要继续把旧流水堆进当前文档。
5. 归档文件不改写；需要纠正结论时，在当前文档写新结论并链接归档。

