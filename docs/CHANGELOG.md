# Changelog

本项目遵循 [Keep a Changelog](https://keepachangelog.com/zh-CN/1.1.0/) 的格式约定，版本号遵循 [Semantic Versioning](https://semver.org/lang/zh-CN/)。

## [0.1.0] - 2026-10-25

### 新增
- 项目初始化：Maven 工程骨架，`pom.xml`（`io.github.yannexus:fablecode:0.1.0`），依赖 `fableui:0.0.4`，`maven.compiler.release=25`。
- 文档体系（本次补全）：
  - 根目录：`README.md`、`LICENSE`（占位）；`docs/`：`DEVELOPMENT.md`（实操）、`DESIGN.md`（设计）、`REFERENCES.md`（参考）、`CHANGELOG.md`（本文件）等。
  - `.agents/`：`AGENTS.md`（Agent 协作规则）、`TODO.md`（任务清单），与既有 `RULES.md` 配套。
  - `docs/`：`ROADMAP.md`（里程碑追踪）、`USAGE.md`（使用手册）、`TECH_DECISIONS.md`（ADR）、`TESTING.md`（测试清单）、`BUILD.md`（构建发布）。
- 里程碑 M0（编码与工程基线）完成：
  - 确认 FableUI 分支、组件 API、JDK 25 兼容性、Maven 依赖。
  - 目录结构、i18n 门面与英文资源、日志子系统、Git 探测服务、Agent 配置服务层。

### 未发布
- M1–M6 里程碑（ACP 原型、桌面聊天、审批与活动、持久化与 Git 面板、分支切换、便携版）尚未实现，见 `docs/ROADMAP.md` 与 `.agents/TODO.md`。

### 说明
- 第 1 版仅提供英文（en-US）UI 文案。
- 许可证尚未确定，见 `LICENSE`。
