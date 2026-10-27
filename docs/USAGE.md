# FableCode · 使用手册（USAGE.md）

> 面向 **最终用户** 的操作指南（第 1 版仅英文 UI）。构建/打包见 `BUILD.md`，开发者/Agent 上手见 `DEVELOPMENT.md`。

## 1. 前置条件

FableCode 通过子进程代理本机 CLI Agent，使用前需要：

- 一个支持 **ACP v1** 的 CLI Agent（首期为 **OpenCode**）。
- 该 CLI 的模型访问密钥已按其自身方式配置好（**FableCode 不接触密钥**，模型配置由 CLI 自己管理）。
- `git`（可选，用于分支切换与 Git 状态面板；缺失时分支条隐藏，其余功能正常）。

## 2. 首次启动

1. 解压便携目录，运行 `FableCode.exe`。
2. 在项目树中选择本地项目工作目录。
3. 打开**设置页 → Agent 配置**，确认或新增 Agent：
   - 默认内置 OpenCode 模板（`acp/acp.json` 缺失时自动使用内置默认，并在设置页提示来源为 builtin）。
   - 可添加 / 编辑 / 删除 Agent，设置启用/禁用与默认项。
   - 也可手动编辑 `<应用根目录>/acp/acp.json`（GUI 兼容手动编辑；保存时检测外部修改）。
4. 返回主界面，新建会话并开始对话。

## 3. 日常使用

- **发送 / 停止**：输入消息发送；需要时可停止当前任务（行为取决于 Agent 的 ACP 能力）。
- **权限审批**：Agent 发起权限请求时，对话流内就地出现审批块；选择允许/拒绝/取消，结果回传 Agent，不遮挡会话。
- **分支快捷切换**：左侧分支条显示当前分支与脏状态；切换前若存在未提交更改或 Agent 任务运行中，会被阻止并提示。
- **Git 面板**：右侧面板只读展示仓库状态（暂存/提交/合并等写操作不在首期范围内）。
- **日志面板**：查看结构化日志；可在设置页调整级别与缓冲行数，支持导出诊断包（已脱敏）。

## 4. 配置说明

### `acp/acp.json`（Agent 启动配置）

位于 `<应用根目录>/acp/acp.json`，GUI 可读写、手动编辑兼容。

```json
{
  "version": 1,
  "defaultAgent": "opencode",
  "agents": [
    { "id": "opencode", "displayName": "OpenCode", "command": "opencode", "args": ["acp"], "enabled": true, "env": {} }
  ]
}
```

- `version`：配置格式版本（首期固定 `1`）。
- `defaultAgent`：默认选中 Agent id；缺失时取第一个 `enabled=true` 的条目。
- `agents[].id`：唯一标识，供 `settings.json` 的 `activeAgent` 引用。
- `agents[].command`：可执行文件名或绝对路径。
- `agents[].args`：启动参数数组（含空格/引号时按数组原样传递，不经过 shell 二次解析）。
- `agents[].env`：追加环境变量；**不得存放密钥**，敏感值从外部注入。
- 保存采用原子写入并保留 `acp.json.bak`（一份）供人工恢复。

### `settings.json`（用户偏好，位于 `data/`）

```json
{
  "activeAgent": "opencode",
  "ui": { "theme": "dark", "locale": "en-US" },
  "git": { "enabled": true, "command": "git", "statusRefreshIntervalSec": 5, "allowSwitchDuringAgentTask": false },
  "logging": {
    "level": "INFO", "acpProtocolLevel": "INFO", "logAcpPayload": false, "logUserContent": false,
    "jsonLines": false, "maxFileSizeMb": 8, "retainDays": 7, "maxTotalSizeMb": 50,
    "queueCapacity": 8192, "uiBufferLines": 2000
  }
}
```

- `activeAgent` 引用 `acp/acp.json` 中某个 `agents[].id`；引用无效时回退 `defaultAgent`。
- `ui.locale` 第 1 版仅接受 `en-US`；非法值回退并记录 WARN。

## 5. 数据与日志

- 用户偏好与程序文件分离（`data/`），便于更新程序时保留数据。
- 日志位于 `<应用根目录>/data/logs/`，按通道分文件（app / acp / agent-stderr / process / git / error），按日切分与大小滚动，受总量上限约束。
- 默认不记录用户消息内容与协议明文；敏感信息（密钥、Bearer、`env` 值）不会出现在日志中。

## 6. 常见问题

- **Agent 无法连接**：确认 CLI 已安装且配置好密钥；在设置页「检查命令」验证命令可执行。
- **分支条不显示**：目标目录不是 Git 仓库，或 `git` 未安装/版本过低；相应提示会在 Git 面板给出。
- **目录只读**：应用在只读介质上会进入只读模式（如禁止保存），并给出可读提示。
- **日志过大/磁盘满**：日志受总量上限约束；`data/logs` 不可写时应用仍可运行并有降级提示。
