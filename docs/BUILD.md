# FableCode · 构建与便携发布（BUILD.md）

> 依据 `DESIGN.md` §3、§11。面向构建/发布操作。开发命令见 `DEVELOPMENT.md`，用户使用见 `USAGE.md`。

## 1. 构建前置

- **JDK 25（LTS）**：编译、`jlink`、`jpackage` 必须使用**同一个 JDK 25 安装**，避免版本错配。
- **Maven 3.9+**：`pom.xml` 设置 `maven.compiler.release=25`（或明确最低目标），并在 `maven-compiler-plugin` 中固定。

## 2. 编译与测试

```powershell
mvn -B dependency:resolve   # 首次拉取依赖
mvn compile                 # 编译
mvn test                    # 运行测试
mvn clean package           # 打包
```

- 若 Maven 依赖解析失败，先检查本机 `conf/settings.xml` 的 `localRepository`，避免 `%USERPROFILE%\.m2` 权限问题。
- 打包时 `.properties` 必须按 **UTF-8** 打包：`maven-resources-plugin` 显式设置 `encoding=UTF-8`，避免非 ASCII 字符损坏（为后续多语言铺路）。

## 3. 便携发布（Windows x64 app-image）

### 推荐路线

第一轮用 `jpackage --type app-image` 验证打包；如需进一步控制体积，再手动使用 `jlink`。

示例命令（按实际产物修改，PowerShell）：

```powershell
mvn clean package

jpackage `
  --type app-image `
  --name FableCode `
  --app-version 0.1.0 `
  --input target/package `
  --main-jar FableCode.jar `
  --main-class com.fablecode.App `
  --java-options "--enable-native-access=ALL-UNNAMED" `
  --dest dist
```

手动 `jlink`（可选，控制体积时使用）：

```powershell
# 先分析所需模块；Swing 需要 java.desktop，日志需要 java.logging，
# ResourceBundle 在 java.base（无需额外模块），HTTP 客户端需要 java.net.http
jlink --output target/runtime --add-modules <模块列表>

# 再用运行时指定给 jpackage
jpackage `
  --type app-image `
  --name FableCode `
  --app-version 0.1.0 `
  --input target/package `
  --main-jar FableCode.jar `
  --main-class com.fablecode.App `
  --runtime-image target/runtime `
  --java-options "--enable-native-access=ALL-UNNAMED" `
  --dest dist
```

> 最终模块集合以实际依赖为准，不要照抄示例。

## 4. 便携目录结构（期望，以实际产物为准）

```text
FableCode/
├── FableCode.exe
├── acp/
│   └── acp.json              # Agent 启动配置（GUI 可读写，兼容手动编辑）
├── app/
│   └── FableCode.jar
├── runtime/                  # JDK 25 运行时
├── data/
│   ├── settings.json
│   ├── recent-workspaces.json
│   └── logs/
│       ├── app-*.log / acp-*.log / agent-stderr-*.log / process-*.log / git-*.log
│       └── error.log
└── README.txt
```

> 具体目录由 `jpackage --type app-image` 生成后再核对，不假设与示例完全一致。应用启动时定位实际应用目录并在其下创建 `data`；目录不可写时给出明确错误并允许选择其他数据目录。

## 5. 打包注意点

- `resources/i18n/` 的 `.properties` 按 UTF-8 打包（见 §2）。
- JDK 25 对 JNA 的受限原生访问默认会打印警告；运行脚本、IDE 运行配置与 `jpackage --java-options` 都必须带 `--enable-native-access=ALL-UNNAMED`，否则发布版启动器仍会出现该警告。
- `src/main/resources/acp.default.json` 作为内置默认模板随应用打包；**`acp/acp.json` 不由打包器自动生成**，首次 GUI 保存时按需创建。
- `acp/` 目录在发布包中**是否预置初始内容**需在打包脚本中明确（开发方案 §15 第 20 项）；可选 `jpackage --app-content` 注入，需实测确认。
- 若 FableUI 依赖尚未在 JDK 25 验证：先在独立分支完成构建与冒烟测试，再合入主线。
- 不自动将第三方 CLI 包含进发布包，除非许可、运行时与分发策略已确认。

## 6. 便携发布验收

- [ ] 在未安装 JDK 的 Windows 10/11 x64 环境运行。
- [ ] 从含空格的目录路径启动。
- [ ] 从只读目录启动时有清晰错误提示或可更换数据目录。
- [ ] 关闭窗口后子进程能正确退出。
- [ ] CLI 不存在或 ACP 初始化失败时，GUI 仍能展示可读错误。
- [ ] 复制应用目录后可启动（CLI 本身可能需单独安装）。
- [ ] 日志目录不可写时应用可运行，有可见降级提示。
- [ ] 日志总量受配置上限约束，长时间运行不无限增长。
- [ ] 目标机器未安装 `git` 时，分支条隐藏且其余功能正常。
- [ ] 运行时 `release` 显示 `JAVA_VERSION="25"`；启动日志 Java 版本与构建 JDK 一致。
- [ ] 干净环境启动后英文文案完整，无缺 key。
