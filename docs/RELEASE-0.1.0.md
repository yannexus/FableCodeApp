# FableCode 0.1.0 便携版发布说明

> 构建日期：2026-11-13 · 目标平台：Windows 10/11 x64 · 运行时：JDK 25.0.4.1（随包）

## 交付物

`dist/FableCode/`（约 61.5 MB，可直接压缩分发）：

```text
FableCode/
├─ FableCode.exe        启动器
├─ app/                 应用 jar、依赖与 FableCode.cfg
├─ runtime/             jlink 裁剪后的 JDK 25 运行时（release: JAVA_VERSION="25.0.4.1"）
├─ acp/                 首次运行时创建的空目录（Agent 由用户在设置页添加后保存才写 acp.json）
└─ data/                首次运行后创建：settings.json / sessions.json / logs/
```

运行时模块（jlink `--add-modules` 的实际闭包）：
`java.base`、`java.datatransfer`、`java.xml`、`java.prefs`、`java.desktop`、`java.logging`、
`java.transaction.xa`、`java.sql`、`jdk.jfr`、`jdk.unsupported`。

> **jlink 说明**：`jpackage` 对非模块化应用（`--input` + `--main-jar`）默认生成**整个 JDK 运行时**（约 135 MB）。
> 要裁剪必须先 `jlink --add-modules ...` 生成运行时，再用 `--runtime-image` 交给 jpackage。
> JavaFX 仍以 classpath 方式随 `app/` 分发，不参与 jlink 模块裁剪（把它模块化会改动启动方式，不在本轮范围）。

重新打包：

```powershell
.\scripts\package-portable.ps1            # 复用 app/target 产物（脚本会先 install 三个模块）
.\scripts\package-portable.ps1 -Clean     # 重新编译并清理旧 dist / runtime
.\scripts\package-portable.ps1 -FullRuntime  # 排查模块缺失时退回完整运行时
```

> 2026-11-18 起工程为三模块（`fableui-theme` / `fableui` / `app`），`app/` 目录内随包分发三个模块 jar：
> `fablecode-0.1.0.jar`、`fableui-0.1.0.jar`、`fableui-theme-0.1.0.jar`。`--main-jar` 仍是应用 jar。

脚本要求 `JAVA_HOME`（或 `D:\jdk-25`）指向 JDK 25，编译与 jpackage 使用同一 JDK；
`-Dfablecode.home=$ROOTDIR` 已写入启动配置，覆盖默认根目录 `~/.fablecode`（优先级最高），配置与数据固定在便携目录内，不写注册表、不依赖用户目录；脚本隔离与便携版均依赖此覆盖参数。

> 该 `-Dfablecode.home=$ROOTDIR` 覆盖只对便携映像生效。非便携运行（直接用 `run-ui.ps1` / `run-cli.ps1` / 不带参数的 `java`）的默认根目录是 `~/.fablecode`（`user.home` + `.fablecode`），`acp/acp.json`、`data/settings.json`、`data/sessions.json`、`data/logs/` 都在其中；首次运行只创建 `~/.fablecode/{acp,data,data/logs}` 空目录，程序不再内置任何 Agent 配置，`acp.json` 缺失或非法时列表为空、只记 WARN、不写盘。仓库内的 `acp/`、`data/` 仅为迁移来源备份（gitignored），程序不再读取。

## 使用

1. 解压整个 `FableCode` 目录到任意位置（支持含空格的路径）。
2. 双击 `FableCode.exe`。窗口关闭即退出；关闭时 ACP 子进程与日志写入一并收尾。
3. 首轮对话需要本机已安装并可在 PATH 中找到 ACP CLI（如 `opencode`）；程序不再内置 Agent，首次启动需在设置页手动添加，`acp.json` 缺失或非法时列表为空、只记 WARN。
   Git 可选，未安装时分支条隐藏、其余功能正常。
4. 首次启动为空工作区：点标题栏左侧项目按钮选择文件夹后才开始扫描与对话；
   选择过的工作区会写入 `data/settings.json`（便携版位于映像根 `data/`，默认运行时位于 `~/.fablecode/data/`），下次启动自动恢复。
5. 迁移 / 卸载（便携版）：数据随 `-Dfablecode.home=$ROOTDIR` 留在映像目录，直接复制或删除整个 `FableCode` 目录即可；默认运行时数据在 `~/.fablecode`，迁移需单独复制该目录、卸载时删除它。仓库内的 `acp/`、`data/` 只是迁移来源备份，不是运行时数据目录。

## 本次验收（2026-11-13）

| 项 | 结果 |
|---|---|
| 便携目录复制到含空格路径（`...\portable test\FableCode`）启动 | 通过 |
| 未设置 `JAVA_HOME`、PATH 仅保留系统目录时启动 | 通过（使用内嵌运行时） |
| 启动日志 Java 版本 | `java=25.0.4.1`，与构建 JDK 一致 |
| 打包运行时 `release` | `JAVA_VERSION="25.0.4.1"` |
| 离屏渲染（`-Dfablecode.shot`）主界面 | 通过，英文文案完整，无 `!key!` 或空白按钮 |
| 生产模式无 CLI 启动 | 通过：界面正常，模型芯片显示 `No model`，不崩溃 |
| 窗口关闭后进程退出 | 通过（`FableCode` 与本次启动的 `opencode` 子进程均为 0） |
| 数据写入位置 | 便携版 `<映像根>/data/`（`-Dfablecode.home=$ROOTDIR` 覆盖默认 `~/.fablecode`），日志写入成功（settings.json 已生成） |
| 首次启动（无保存工作区） | 工作区与文件树为空（`No folder open`），只禁用发送并提示先打开文件夹，状态栏 `No project open`；不会把安装目录当工作区 |
| jlink 裁剪 | 通过：运行时 10 个模块，整包 **61.5 MB**（未裁剪时 134.7 MB） |
| 裁剪后正常回合（含 ACP 子进程） | 通过：agent 初始化、`session_list_refreshed`、关窗后子进程退出 |

覆盖方式：脚本化启动 + 日志断言 + 离屏 PNG（`target/portable-shot2.png`、`target/portable-nocli.png`）+ 裁剪运行时下的正常启动。

## 已知限制

- JavaFX 仍走 classpath（`app/`），未做模块化；如需进一步缩小，可评估 JavaFX 模块化部署（会改动启动与打包方式）。
- 未做代码签名，Windows SmartScreen 可能提示；未配置应用图标（使用默认图标）。
- 未在“全新未安装任何 JDK 的虚拟机”上验收；本机通过清空 `JAVA_HOME` 与 PATH 代理验证。
- 只读目录降级、`acp/` 首次创建、日志总量上限未做手工验收（对应单元测试已覆盖配置与索引写入）。
- 缺少 CLI 时启动阶段只降级为 `No model`；发送消息后会显示错误块，本次未发送验证。

## 安全说明

- 发布包不包含第三方 CLI；Agent 的安装、许可与升级由用户自行负责。
- 便携目录中的 `data/logs` 可能包含路径与诊断信息，分享目录前请清理 `data/`。
- `env` 字段不应存放密钥；应用不会把密钥写入日志或配置示例。
