# Third-party icons

## Lucide

- **来源**：https://lucide.dev（Lucide Icons）
- **版本**：路径几何取自 `design/ui-prototype.html` 中内联的同名 `<symbol>`（Lucide 24×24 视口几何）
- **许可证**：ISC License
- **使用方式**：路径数据登记在 `com.fablecode.ui.icon.IconName`，由 `SvgPathParser` 解析为
  `Path2D` 后用 Java2D 按目标尺寸描边绘制（`LucideIcon`）。不预渲染位图，因此任意 DPI 下都清晰，
  颜色随主题变化。
- **绘制参数**：viewBox 24、`stroke-width 1.75`（与原型 `.ic` 一致）、圆线帽、圆拐角、只描边不填充。

### 已登记图标

| IconName | 原型 symbol | 用途 |
|---|---|---|
| FOLDER / FOLDER_OPEN | `i-folder` / `i-folder-open` | 活动栏 Workspace、文件树目录、项目切换 |
| MESSAGE | `i-message` | 活动栏 Agent sessions、空会话态 |
| SETTINGS | `i-settings` | 活动栏 Settings |
| GIT / GIT_COMMIT | `i-git` / `i-git-commit` | 活动栏源码管理、分支条、Git 面板 |
| CHEVRON_DOWN / CHEVRON_RIGHT | `i-chevron-down` / `i-chevron-right` | 树展开折叠、下拉、分组 |
| PLUS / REFRESH / SEARCH | `i-plus` / `i-refresh` / `i-search` | 面板头工具按钮 |
| FILE / FILE_CODE | `i-file` / `i-file-code` | 文件树叶子节点 |
| X / CHECK / MINUS / SQUARE | `i-x` / `i-check` / `i-minus` / `i-square` | 关闭、成功、窗口控制备用 |
| MORE | `i-more` | 会话头 Details |
| PANEL_LEFT | `i-panel-left` | 面板开合备用 |
| SCROLL / TERMINAL / ARROW_UP | `i-scroll` / `i-terminal` / `i-arrow-up` | 状态栏 Logs / Activity、发送按钮 |
