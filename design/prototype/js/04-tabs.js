/* ============================================================
   中央区页签：会话页签 / 代码文件页签 / 设置页签
   由 design/ui-prototype.html 的内联脚本拆出；按文件名顺序加载，
   共享同一全局词法作用域（经典脚本，非 module）。

   约定（docs/UI_DESIGN.md §3.4）：
   - 页签是中央区的唯一入口：会话、文件、设置都先成为页签再显示；
   - 会话页签各自记住线程与状态，切换页签不重建会话，也不停任务；
   - 文件页签只读，同一路径只开一个；关闭是「从视图移除」，不是删文件；
   - 关掉最后一个页签进入空态，但页签栏保留，否则没有回来的入口。
   ============================================================ */

  const tabbar = $('#tabbar');
  const tabStrip = $('#tabs');
  const tabMenu = $('#tabMenu');
  const paneHost = $('#panes');
  const fileView = $('#fileView');
  const emptyPane = $('#paneEmpty');
  const tbAgentWrap = $('.tb-session .s-agent');

  let tabs = [];            // 打开顺序，数组末尾在右侧
  let activeTabId = null;
  let sessionSeq = 0;

  /* ---------- 会话种子：左侧列表点开的就是这几条 ---------- */
  const SESSION_SEEDS = {
    refactor:     { title: 'Refactor cancel flow',  agent: 'OpenCode', thread: 'standard', mode: 'idle' },
    scaling:      { title: 'Fix 125% scaling',      agent: 'OpenCode', thread: 'standard', mode: 'idle' },
    'git-empty':  { title: 'Git panel empty state', agent: 'OpenCode', thread: 'empty',    mode: 'idle' }
  };

  /* ---------- 文件内容：只读预览用的样例源码 ---------- */
  const FILE_SOURCE = {
    'src/main/java/com/fablecode/acp/AcpClient.java': {
      dirty: true,
      lang: 'java',
      code: `package com.fablecode.acp;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicReference;

// One session at a time: the client owns the process, the prompt id and the
// cancel guard. The UI layer never sees a JSON-RPC frame.
public final class AcpClient implements AutoCloseable {

    private final AcpConnection connection;
    private final AtomicReference<String> activePrompt = new AtomicReference<>();

    public AcpClient(AcpConnection connection) {
        this.connection = connection;
    }

    public boolean isBusy() {
        return activePrompt.get() != null;
    }

    // Cancelling twice must not send two session/cancel frames. The first call
    // clears the id; the second sees null and returns false.
    public boolean cancelCurrentTask() {
        String id = activePrompt.getAndSet(null);
        if (id == null) {
            return false;
        }
        connection.notify("session/cancel", new CancelParams(id));
        return true;
    }

    public CompletableFuture<Void> prompt(String sessionId, String text) {
        activePrompt.set(sessionId);
        return connection.request("session/prompt", new PromptParams(sessionId, text))
                .thenApply(frame -> null);
    }

    @Override
    public void close() {
        activePrompt.set(null);
        connection.close();
    }
}`
    },

    'src/main/java/com/fablecode/acp/AcpConnection.java': {
      lang: 'java',
      code: `package com.fablecode.acp;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

// Owns the child process and the line-delimited JSON-RPC stream. Reads happen
// on one thread only; callers never touch the process streams directly.
final class AcpConnection implements AutoCloseable {

    private final Process process;
    private final BufferedReader reader;

    AcpConnection(Process process) {
        this.process = process;
        this.reader = new BufferedReader(
                new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8));
    }

    void notify(String method, Object params) {
        write(frame(method, params, null));
    }

    void close() {
        process.destroy();
    }
}`
    },

    'src/main/java/com/fablecode/acp/AcpPermissionHandler.java': {
      lang: 'java',
      code: `package com.fablecode.acp;

import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

// Every request is removed from the map before it completes, so a late cancel
// or a second click cannot answer the same request twice.
public final class AcpPermissionHandler {

    private final Map<String, Pending> pending = new ConcurrentHashMap<>();

    public CompletableFuture<Decision> request(PermissionRequest req) {
        Pending p = new Pending(req.options());
        pending.put(req.id(), p);
        return p.future;
    }

    public void decide(String id, String optionId) {
        Pending p = pending.remove(id);
        if (p == null || !p.done.compareAndSet(false, true)) {
            return; // already answered or expired
        }
        p.future.complete(new Decision(optionId));
    }

    public void cancelAll() {
        pending.forEach((id, p) -> {
            if (p.done.compareAndSet(false, true)) {
                p.future.complete(Decision.cancelled());
            }
        });
        pending.clear();
    }
}`
    },

    'src/main/java/com/fablecode/ui/ChatPanel.java': {
      dirty: true,
      lang: 'java',
      code: `package com.fablecode.ui;

import javax.swing.JPanel;
import javax.swing.JTextArea;

// The composer mirrors the session state. It never starts or stops a task on
// its own: it only reflects what the client already reported.
final class ChatPanel extends JPanel {

    private final JTextArea input = new JTextArea(2, 40);
    private State state = State.READY;

    enum State { READY, RUNNING, WAITING, CLOSED }

    void refreshComposer(State next) {
        this.state = next;
        boolean closed = next == State.CLOSED;
        input.setEnabled(!closed);
        input.setEditable(!closed);
        stopButton.setVisible(next == State.RUNNING || next == State.WAITING);
        sendButton.setVisible(next == State.READY);
    }

    void appendSystemNote(String text) {
        transcript.append("\\n" + text + "\\n");
    }

    State state() {
        return state;
    }
}`
    },

    'src/main/resources/i18n/messages_en.properties': {
      dirty: true,
      lang: 'props',
      code: `# Chat surface
chat.composer.placeholder=Message {0}
chat.task.cancelled=Task cancelled
chat.hint.idle=Enter to send, Shift+Enter for newline
chat.hint.running=Task running - Stop to cancel

# Permission dialog
permission.title=Permission required
permission.allowOnce=Allow once
permission.alwaysAllow=Always allow
permission.cancel=Cancel request

# Status bar
status.ready=Ready
status.failed=Failed - Agent process exited`
    },

    'pom.xml': {
      lang: 'xml',
      code: `<?xml version="1.0" encoding="UTF-8"?>
<project xmlns="http://maven.apache.org/POM/4.0.0">
  <modelVersion>4.0.0</modelVersion>

  <groupId>com.fablecode</groupId>
  <artifactId>fablecode</artifactId>
  <version>0.1.0</version>

  <properties>
    <maven.compiler.release>25</maven.compiler.release>
    <project.build.sourceEncoding>UTF-8</project.build.sourceEncoding>
  </properties>

  <dependencies>
    <dependency>
      <groupId>com.fableui</groupId>
      <artifactId>fableui</artifactId>
      <version>0.1.2</version>
    </dependency>
  </dependencies>
</project>`
    },

    'README.md': {
      lang: 'text',
      code: `# FableCode

A desktop client for ACP agents. No telemetry, no network calls of its own.

- Workspace tree, agent sessions and source control live in the side panels.
- The center area is tabbed: sessions and files share one tab strip.
- Permission requests are answered inline, in the conversation.
- Git is read-only in this version; staging and commits are not available.`
    },

    'src/main/java/com/fablecode/ui/FableCodeFrame.java': {
      lang: 'java',
      code: `package com.fablecode.ui;

import javax.swing.JFrame;

// Top-level window: title bar, workbench row, status bar.
public final class FableCodeFrame extends JFrame {

    private final Workbench workbench = new Workbench();

    public FableCodeFrame() {
        setTitle("FableCode");
        setContentPane(workbench);
        setMinimumSize(new Dimension(960, 640));
    }
}`
    },

    'src/main/java/com/fablecode/ui/GitPanel.java': {
      lang: 'java',
      code: `package com.fablecode.ui;

// Read-only for now: the panel reports the branch and the three change groups.
final class GitPanel extends JPanel {

    void showClean() {
        body.showState("No changes", "Working tree is clean.");
    }

    void showNotARepository() {
        body.showState("Not a Git repository", "Source control is unavailable for this folder.");
    }
}`
    }
  };

  const LANG_LABEL = { java: 'Java', props: 'Properties', xml: 'XML', md: 'Markdown', text: 'Plain text' };

  /* ---------- 小工具 ---------- */
  function escText(value) {
    return String(value).replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;');
  }

  function escAttr(value) {
    return escText(value).replace(/"/g, '&quot;');
  }

  function basename(path) {
    const i = path.lastIndexOf('/');
    return i < 0 ? path : path.slice(i + 1);
  }

  function langOf(path) {
    if (path.endsWith('.java')) return 'java';
    if (path.endsWith('.properties')) return 'props';
    if (path.endsWith('.xml')) return 'xml';
    if (path.endsWith('.md')) return 'md';
    return 'text';
  }

  const JAVA_KEYWORDS = new Set([
    'public', 'private', 'protected', 'class', 'interface', 'enum', 'record', 'final',
    'static', 'void', 'new', 'return', 'if', 'else', 'for', 'while', 'switch', 'case',
    'break', 'continue', 'throw', 'throws', 'try', 'catch', 'finally', 'import', 'package',
    'extends', 'implements', 'this', 'super', 'null', 'true', 'false', 'synchronized',
    'volatile', 'instanceof'
  ]);

  /* 着色按行做：块注释与跨行字符串换来的复杂度不值得，原型只需要「像代码」。
     注意先转义再着色，插入的标签不会被二次扫描。 */
  function hlJavaLine(line) {
    return escText(line).replace(
      /(\/\/.*$)|("(?:\\.|[^"\\])*")|\b(\d[\w.]*)\b|([A-Za-z_$][\w$]*)(\s*\()?/g,
      (match, comment, str, num, ident, call) => {
        if (comment) return '<span class="tok-c">' + comment + '</span>';
        if (str) return '<span class="tok-s">' + str + '</span>';
        if (num) return '<span class="tok-n">' + num + '</span>';
        if (ident) {
          if (JAVA_KEYWORDS.has(ident)) return '<span class="tok-k">' + ident + '</span>';
          if (call) return '<span class="tok-f">' + ident + '</span>' + call;
        }
        return match;
      });
  }

  function hlPropsLine(line) {
    const trimmed = line.trim();
    if (trimmed.startsWith('#') || trimmed.startsWith('!')) {
      return '<span class="tok-c">' + escText(line) + '</span>';
    }
    const eq = line.indexOf('=');
    if (eq < 0) return escText(line);
    return '<span class="tok-f">' + escText(line.slice(0, eq)) + '</span>=' +
      '<span class="tok-s">' + escText(line.slice(eq + 1)) + '</span>';
  }

  function hlXmlLine(line) {
    return escText(line).replace(/(&lt;\/?)([\w:.-]+)|("[^"]*")|(\/?&gt;)/g,
      (match, open, tag, str, close) => {
        if (tag) return '<span class="tok-k">' + open + tag + '</span>';
        if (str) return '<span class="tok-s">' + str + '</span>';
        if (close) return '<span class="tok-k">' + close + '</span>';
        return match;
      });
  }

  function highlightLine(line, lang) {
    if (lang === 'java') return hlJavaLine(line);
    if (lang === 'props') return hlPropsLine(line);
    if (lang === 'xml') return hlXmlLine(line);
    return escText(line);
  }

  /* ---------- 页签渲染 ---------- */
  function tabIcon(kind) {
    if (kind === 'session') return '#i-message';
    if (kind === 'file') return '#i-file-code';
    return '#i-settings';
  }

  function tabDot(tab) {
    if (tab.kind === 'file') {
      return tab.dirty ? '<span class="tab-dot mod" title="Modified"></span>' : '';
    }
    if (tab.kind === 'session') {
      if (tab.mode === 'running') return '<span class="tab-dot run" title="Working"></span>';
      if (tab.mode === 'waiting') return '<span class="tab-dot wait" title="Waiting for approval"></span>';
      if (tab.mode === 'error') return '<span class="tab-dot err" title="Failed"></span>';
    }
    return '';
  }

  function renderTabs() {
    tabStrip.innerHTML = tabs.map(tab => {
      const active = tab.id === activeTabId;
      return '<div class="tab' + (active ? ' on' : '') + '" role="tab"' +
        ' aria-selected="' + active + '" tabindex="' + (active ? '0' : '-1') + '"' +
        ' data-tabid="' + escAttr(tab.id) + '"' +
        ' draggable="true"' +
        ' title="' + escAttr(tab.path || tab.title) + '">' +
        '<svg class="ic tic"><use href="' + tabIcon(tab.kind) + '"/></svg>' +
        tabDot(tab) +
        '<span class="tlabel">' + escText(tab.title) + '</span>' +
        '<button class="btn btn-tclose" data-close="' + escAttr(tab.id) + '" draggable="false"' +
        ' title="Close tab" aria-label="Close ' + escAttr(tab.title) + '">' +
        '<svg class="ic"><use href="#i-x"/></svg></button>' +
        '</div>';
    }).join('');
    const current = tabStrip.querySelector('.tab.on');
    if (current) current.scrollIntoView({ block: 'nearest', inline: 'nearest' });
  }

  /* 左侧面板与页签保持一致：打开态、当前态分别可见 */
  function syncSideIndicators() {
    const active = tabs.find(tab => tab.id === activeTabId);
    const activeSessionKey = active && active.kind === 'session' ? active.key : null;
    const activePath = active && active.kind === 'file' ? active.path : null;
    $$('.session').forEach(el => {
      const key = el.dataset.sessionKey;
      el.classList.toggle('on', key === activeSessionKey);
      el.classList.toggle('is-open-tab', tabs.some(tab => tab.kind === 'session' && tab.key === key));
    });
    $$('.tree .row[data-file]').forEach(row => {
      row.classList.toggle('on', row.dataset.file === activePath);
      row.classList.toggle('is-open-tab', tabs.some(tab => tab.kind === 'file' && tab.path === row.dataset.file));
      row.setAttribute('aria-selected', String(row.dataset.file === activePath));
    });
  }

  /* ---------- 顶部/底部状态与当前页签对齐 ---------- */
  function syncTopbar(tab) {
    if (tab.kind === 'session') {
      tbSession.textContent = tab.title;
      tbAgentWrap.hidden = false;
      $('#tbAgentName').textContent = tab.agent || 'OpenCode';
      $('#tbState').textContent = tab.mode === 'error'
        ? 'Failed'
        : tab.mode === 'waiting'
          ? 'Waiting'
          : tab.mode === 'running' ? 'Working' : 'Ready';
      tbDot.className = 'dot' + (tab.mode === 'error'
        ? ' error'
        : tab.mode === 'running' || tab.mode === 'waiting' ? ' busy' : ' ready');
      return;
    }
    tbAgentWrap.hidden = true;
    tbSession.textContent = tab.kind === 'file' ? basename(tab.path) : 'Settings';
    tbDot.className = 'dot';
    if (tab.kind === 'file') {
      sbDot.className = 'dot ready';
      sbText.textContent = tab.path + (tab.dirty ? ' · Modified' : '');
    }
  }

  /* ---------- 会话页签 ---------- */
  function sessionTabFromSeed(key) {
    const seed = SESSION_SEEDS[key];
    return {
      id: 'session:' + key,
      kind: 'session',
      key: key,
      title: seed.title,
      agent: seed.agent,
      thread: seed.thread,
      mode: seed.mode
    };
  }

  function ensureSessionTab(title) {
    let tab = tabs.find(t => t.kind === 'session' && t.title === title);
    if (tab) return tab;
    const seeded = Object.keys(SESSION_SEEDS).find(key => SESSION_SEEDS[key].title === title);
    if (seeded) {
      tab = sessionTabFromSeed(seeded);
    } else {
      sessionSeq += 1;
      tab = {
        id: 'session:new-' + sessionSeq,
        kind: 'session',
        key: 'new-' + sessionSeq,
        title: title,
        agent: 'OpenCode',
        thread: 'standard',
        mode: 'idle'
      };
    }
    tabs.push(tab);
    return tab;
  }

  function openSessionTab(key) {
    const seed = SESSION_SEEDS[key];
    if (!seed) return;
    const id = 'session:' + key;
    if (!tabs.some(tab => tab.id === id)) tabs.push(sessionTabFromSeed(key));
    activateTab(id);
  }

  function newSessionTab() {
    sessionSeq += 1;
    const key = 'new-' + sessionSeq;
    const title = sessionSeq === 1 ? 'New session' : 'New session ' + sessionSeq;
    // 新会话同时进「会话列表」与「页签栏」：两处是同一份会话，不是两份数据。
    SESSION_SEEDS[key] = { title: title, agent: 'OpenCode', thread: 'empty', mode: 'idle' };
    appendSessionRow(key, title);
    const tab = {
      id: 'session:' + key,
      kind: 'session',
      key: key,
      title: title,
      agent: 'OpenCode',
      thread: 'empty',
      mode: 'idle'
    };
    tabs.push(tab);
    activateTab(tab.id);
    composerInput.focus();
  }

  /* 会话列表里的动态行：页签关掉后行还在，点一下能重新打开 */
  function appendSessionRow(key, title) {
    const list = $('#sessionsView .session-list');
    if (!list) return;
    const row = document.createElement('div');
    row.className = 'session';
    row.dataset.session = title;
    row.dataset.sessionKey = key;
    row.dataset.dynamic = '1';
    row.innerHTML = '<div class="s-title"></div><div class="s-meta"><span>OpenCode</span>' +
      '<span class="sep">·</span><span>Now</span><span class="sep">·</span>' +
      '<span class="s-state">Idle</span></div>';
    row.querySelector('.s-title').textContent = title;
    row.addEventListener('click', () => openSessionTab(key));
    list.insertBefore(row, list.firstChild);
  }

  function applySessionTab(tab) {
    $('#headAgent').textContent = tab.agent || 'OpenCode';
    $('#agentChipName').textContent = tab.agent || 'OpenCode';
    setThread(tab.thread || 'standard');
    setComposer(tab.mode || 'idle');
    setStatus(tab.mode || 'idle');
    // 详情浮层属于上一个会话：切换页签时统一由组件收起（不要直接写 hidden）。
    Popover.hide($('#sessionDetailsPop'));
  }

  /* ---------- 文件页签 ---------- */
  function openFileTab(path, silent) {
    const id = 'file:' + path;
    let tab = tabs.find(t => t.id === id);
    if (!tab) {
      const src = FILE_SOURCE[path];
      tab = {
        id: id,
        kind: 'file',
        path: path,
        title: basename(path),
        dirty: !!(src && src.dirty)
      };
      tabs.push(tab);
    }
    if (!silent) activateTab(id);
    return tab;
  }

  function renderFileTab(tab) {
    const src = FILE_SOURCE[tab.path];
    const lang = (src && src.lang) || langOf(tab.path);
    const code = src ? src.code : '// No preview for this file in the prototype.';
    const lines = code.replace(/\r\n/g, '\n').split('\n');
    let html = '';
    for (let i = 0; i < lines.length; i += 1) {
      html += '<div class="cl"><span class="ln">' + (i + 1) + '</span>' +
        '<span class="lc">' + (highlightLine(lines[i], lang) || ' ') + '</span></div>';
    }
    $('#codeLines').innerHTML = html;
    const parts = tab.path.split('/');
    $('#fileCrumb').innerHTML = parts.map((part, i) =>
      '<span class="crumb' + (i === parts.length - 1 ? ' leaf' : '') + '">' + escText(part) + '</span>'
    ).join('<span class="crumb sep">›</span>');
    $('#fileMeta').textContent = LANG_LABEL[lang] + ' · UTF-8 · LF';
    $('#fileModBadge').hidden = !tab.dirty;
    $('#fileScroll').scrollTop = 0;
  }

  /* ---------- 激活 / 关闭 ---------- */
  /**
   * 通用开页签：已存在则合并描述再激活，不存在则追加。
   * 设置页签用它把「当前分区」一并带回，预览行为与真实实现一致。
   *
   * @param {object} spec {id, kind, title, path?, pane?, dirty?}
   * @returns {object} 页签对象
   */
  function openTab(spec) {
    let tab = tabs.find(t => t.id === spec.id);
    if (tab) Object.assign(tab, spec);
    else {
      tab = Object.assign({}, spec);
      tabs.push(tab);
    }
    activateTab(tab.id);
    return tab;
  }

  function activateTab(id) {
    const tab = tabs.find(t => t.id === id);
    if (!tab) return;
    activeTabId = id;
    closeTabMenu();
    emptyPane.hidden = true;
    paneHost.hidden = false;
    chatView.hidden = tab.kind !== 'session';
    fileView.hidden = tab.kind !== 'file';
    settingsView.hidden = tab.kind !== 'settings';
    if (tab.kind === 'session') {
      applySessionTab(tab);
      $('#actSettings').classList.remove('on');
    } else if (tab.kind === 'file') {
      renderFileTab(tab);
      $('#actSettings').classList.remove('on');
    } else {
      $('#actSettings').classList.add('on');
      showSettingsPane(tab.pane || 'agents');
    }
    syncTopbar(tab);
    renderTabs();
    syncSideIndicators();
  }

  function showEmptyPane() {
    activeTabId = null;
    closeTabMenu();
    chatView.hidden = true;
    fileView.hidden = true;
    settingsView.hidden = true;
    emptyPane.hidden = false;
    tbSession.textContent = 'No open tabs';
    tbAgentWrap.hidden = true;
    tbDot.className = 'dot';
    sbDot.className = 'dot';
    sbText.textContent = 'Ready · no open tabs';
    $('#actSettings').classList.remove('on');
    renderTabs();
    syncSideIndicators();
  }

  function closeTab(id) {
    const index = tabs.findIndex(tab => tab.id === id);
    if (index < 0) return;
    const wasActive = activeTabId === id;
    tabs.splice(index, 1);
    if (!tabs.length) {
      showEmptyPane();
      return;
    }
    if (wasActive) {
      const next = tabs[index] || tabs[index - 1];
      activateTab(next.id);
    } else {
      renderTabs();
      syncSideIndicators();
    }
  }

  function closeOtherTabs(id) {
    tabs = tabs.filter(tab => tab.id === id);
    if (tabs.length) activateTab(id);
    else showEmptyPane();
  }

  function closeAllTabs() {
    tabs = [];
    showEmptyPane();
  }

  /* 只在评审场景切换时用：清空页签栏，让每个场景从确定状态开始 */
  function resetTabs() {
    tabs = [];
    activeTabId = null;
    closeTabMenu();
    tabStrip.innerHTML = '';
    // 会话列表里的动态行也要跟着走，否则场景之间会残留「New session 3」这类行。
    $$('#sessionsView .session[data-dynamic]').forEach(row => row.remove());
  }

  /* ---------- 页签管理菜单（右键 / 更多按钮共用）---------- */
  function renderTabMenu(tab) {
    const list = tabs.map(t => {
      const on = t.id === activeTabId;
      return '<div class="tm-item' + (on ? ' on' : '') + '" data-goto="' + escAttr(t.id) + '">' +
        '<svg class="ic"><use href="' + tabIcon(t.kind) + '"/></svg>' +
        '<span class="tm-label">' + escText(t.title) + '</span>' +
        (on ? '<svg class="ic tm-check"><use href="#i-check"/></svg>' : '') +
        '</div>';
    }).join('');
    tabMenu.innerHTML =
      '<div class="tm-head">' + escText(tab.title) + '</div>' +
      '<div class="tm-item" data-tab-action="close"><svg class="ic"><use href="#i-x"/></svg><span>Close</span></div>' +
      '<div class="tm-item" data-tab-action="others"><svg class="ic"><use href="#i-panel-left"/></svg><span>Close others</span></div>' +
      '<div class="tm-item" data-tab-action="all"><svg class="ic"><use href="#i-trash"/></svg><span>Close all</span></div>' +
      '<div class="pop-sep"></div>' +
      '<div class="tm-sub">Open tabs</div>' +
      '<div class="tm-list">' + list + '</div>';
  }

  /* 右键菜单：按屏幕坐标展开（对应 Java 侧 FPopover.showAt / openAt）。
     更多按钮走下面的 attach，用触发按钮做锚点，两者共用同一个面板。 */
  function openTabMenu(tabId, x, y) {
    const tab = tabs.find(t => t.id === tabId) || tabs.find(t => t.id === activeTabId);
    if (!tab) { closeTabMenu(); return; }
    renderTabMenu(tab);
    Popover.openAt(tabMenu, x, y, Popover.BELOW);
  }

  function closeTabMenu() {
    Popover.hide(tabMenu);
  }

  /* ---------- 事件 ---------- */
  /* ---------- 拖动排序：指针越过邻页签中线就换位，松手后把 DOM 顺序写回 tabs ---------- */
  let dragTabId = null;
  let dragDropped = false;

  tabStrip.addEventListener('dragstart', e => {
    const el = e.target.closest('.tab');
    if (!el) return;
    dragTabId = el.dataset.tabid;
    dragDropped = false;
    el.classList.add('dragging');
    if (e.dataTransfer) {
      e.dataTransfer.effectAllowed = 'move';
      e.dataTransfer.setData('text/plain', dragTabId);
    }
  });

  tabStrip.addEventListener('dragover', e => {
    if (!dragTabId) return;
    e.preventDefault();
    if (e.dataTransfer) e.dataTransfer.dropEffect = 'move';
    const over = e.target.closest('.tab');
    if (!over || over.dataset.tabid === dragTabId) return;
    const dragged = [...tabStrip.querySelectorAll('.tab')]
      .find(el => el.dataset.tabid === dragTabId);
    if (!dragged) return;
    const rect = over.getBoundingClientRect();
    const before = e.clientX < rect.left + rect.width / 2;
    tabStrip.insertBefore(dragged, before ? over : over.nextSibling);
  });

  tabStrip.addEventListener('drop', e => {
    if (!dragTabId) return;
    e.preventDefault();
    dragDropped = true;
    syncTabOrder();
  });

  tabStrip.addEventListener('dragend', () => {
    const dragged = [...tabStrip.querySelectorAll('.tab')]
      .find(el => el.dataset.tabid === dragTabId);
    if (dragged) dragged.classList.remove('dragging');
    if (dragDropped) {
      syncTabOrder();
    } else {
      // 取消拖动：tabs 数组没动过，按原顺序重画即可
      renderTabs();
    }
    dragTabId = null;
    dragDropped = false;
  });

  /** 把当前 DOM 顺序写回 tabs（drop / dragend 共用）。 */
  function syncTabOrder() {
    const order = [...tabStrip.querySelectorAll('.tab')].map(el => el.dataset.tabid);
    tabs.sort((a, b) => order.indexOf(a.id) - order.indexOf(b.id));
  }

  tabStrip.addEventListener('click', e => {
    const closeBtn = e.target.closest('[data-close]');
    if (closeBtn) {
      e.stopPropagation();
      closeTab(closeBtn.dataset.close);
      return;
    }
    const el = e.target.closest('.tab');
    if (el) activateTab(el.dataset.tabid);
  });

  tabStrip.addEventListener('auxclick', e => {
    if (e.button !== 1) return;
    const el = e.target.closest('.tab');
    if (!el) return;
    e.preventDefault();
    closeTab(el.dataset.tabid);
  });

  tabStrip.addEventListener('contextmenu', e => {
    const el = e.target.closest('.tab');
    if (!el) return;
    e.preventDefault();
    openTabMenu(el.dataset.tabid, e.clientX, e.clientY);
  });

  tabStrip.addEventListener('wheel', e => {
    if (Math.abs(e.deltaY) <= Math.abs(e.deltaX)) return;
    tabStrip.scrollLeft += e.deltaY;
    e.preventDefault();
  }, { passive: false });

  tabStrip.addEventListener('keydown', e => {
    if (e.key !== 'ArrowLeft' && e.key !== 'ArrowRight') return;
    const index = tabs.findIndex(tab => tab.id === activeTabId);
    if (index < 0) return;
    const step = e.key === 'ArrowRight' ? 1 : -1;
    const next = tabs[(index + step + tabs.length) % tabs.length];
    if (!next) return;
    e.preventDefault();
    activateTab(next.id);
    const el = tabStrip.querySelector('.tab.on');
    if (el) el.focus();
  });

  tabMenu.addEventListener('click', e => {
    const action = e.target.closest('[data-tab-action]');
    if (action) {
      const id = activeTabId;
      closeTabMenu();
      if (action.dataset.tabAction === 'close') closeTab(id);
      else if (action.dataset.tabAction === 'others') closeOtherTabs(id);
      else closeAllTabs();
      return;
    }
    const goto = e.target.closest('[data-goto]');
    if (goto) {
      activateTab(goto.dataset.goto);
      closeTabMenu();
    }
  });

  /* 页签「更多」按钮：内容每次展开前重建，位置 / 开关 / 键盘由 Popover 统一负责。 */
  Popover.attach($('#tabMore'), tabMenu, {
    placement: Popover.BELOW,
    beforeShow: () => renderTabMenu(tabs.find(t => t.id === activeTabId) || tabs[0])
  });

  $('#tabNewSession').addEventListener('click', newSessionTab);

  /* 文件树：目录展开/折叠、文件开页签，以及最低限度的树键盘操作（§5.2）。
     行在 DOM 里是扁平的，用 data-depth 表示层级；折叠只把后代行 hidden，
     缩进与行高不变，展开时按祖先状态统一重算可见性。 */
  (function initWorkspaceTree() {
    const tree = $('#wsTree');
    if (!tree) return;
    const rows = $$('.row', tree);
    const depth = row => Number(row.dataset.depth || 0);
    const isFolder = row => Boolean(row.dataset.dir);
    const expanded = row => row.getAttribute('aria-expanded') !== 'false';
    const visibleRows = () => rows.filter(row => !row.hidden);

    function syncVisibility() {
      const open = [];
      rows.forEach(row => {
        const d = depth(row);
        while (open.length && open[open.length - 1].depth >= d) open.pop();
        row.hidden = open.some(entry => !entry.expanded);
        if (isFolder(row)) open.push({ depth: d, expanded: expanded(row) });
      });
    }

    function setExpanded(row, value) {
      row.setAttribute('aria-expanded', String(value));
      row.classList.toggle('is-collapsed', !value);
      syncVisibility();
    }

    function toggleFolder(row) {
      setExpanded(row, !expanded(row));
    }

    function parentRow(row) {
      const d = depth(row);
      for (let i = rows.indexOf(row) - 1; i >= 0; i--) {
        if (depth(rows[i]) < d && isFolder(rows[i])) return rows[i];
      }
      return null;
    }

    function firstChild(row) {
      const next = rows[rows.indexOf(row) + 1];
      return next && depth(next) === depth(row) + 1 ? next : null;
    }

    function focusRow(row) {
      if (!row) return;
      rows.forEach(r => { r.tabIndex = r === row ? 0 : -1; });
      row.focus();
    }

    function activate(row) {
      if (isFolder(row)) toggleFolder(row);
      else if (row.dataset.file) openFileTab(row.dataset.file);
    }

    function selectOnly(row) {
      if (!row) return;
      focusRow(row);
      rows.forEach(item => item.classList.toggle('on', item === row));
    }

    tree.addEventListener('click', e => {
      const row = e.target.closest('.row');
      if (row && tree.contains(row)) {
        selectOnly(row);
      }
    });

    tree.addEventListener('dblclick', e => {
      const row = e.target.closest('.row');
      if (row && tree.contains(row)) activate(row);
    });

    tree.addEventListener('keydown', e => {
      const row = e.target.closest('.row');
      if (!row || !tree.contains(row)) return;
      const list = visibleRows();
      const i = list.indexOf(row);
      if (e.key === 'ArrowDown' || e.key === 'ArrowUp') {
        e.preventDefault();
        focusRow(list[i + (e.key === 'ArrowDown' ? 1 : -1)] || row);
      } else if (e.key === 'Home' || e.key === 'End') {
        e.preventDefault();
        focusRow(e.key === 'Home' ? list[0] : list[list.length - 1]);
      } else if (e.key === 'ArrowRight') {
        e.preventDefault();
        if (!isFolder(row)) return;
        if (!expanded(row)) setExpanded(row, true);
        else focusRow(firstChild(row));
      } else if (e.key === 'ArrowLeft') {
        e.preventDefault();
        if (isFolder(row) && expanded(row)) setExpanded(row, false);
        else focusRow(parentRow(row));
      } else if (e.key === 'Enter' || e.key === ' ') {
        e.preventDefault();
        activate(row);
      }
    });

    tree.addEventListener('focusin', e => {
      const row = e.target.closest('.row');
      if (row) rows.forEach(r => { r.tabIndex = r === row ? 0 : -1; });
    });

    rows.forEach((row, i) => {
      row.tabIndex = i === 0 ? 0 : -1;
      row.setAttribute('role', 'treeitem');
      row.setAttribute('aria-level', String(depth(row) + 1));
      if (isFolder(row)) {
        if (!row.hasAttribute('aria-expanded')) row.setAttribute('aria-expanded', 'true');
        row.classList.toggle('is-collapsed', !expanded(row));
      } else {
        row.setAttribute('aria-selected', 'false');
      }
    });
    syncVisibility();
  })();

  /* Agent sessions：单击选择，双击才打开会话页签 */
  $$('.session').forEach(item => {
    item.addEventListener('click', () => {
      $$('.session').forEach(row => row.classList.toggle('on', row === item));
    });
    item.addEventListener('dblclick', () => openSessionTab(item.dataset.sessionKey));
  });

  $('#emptyOpenFile').addEventListener('click', () => openFileTab('src/main/java/com/fablecode/acp/AcpClient.java'));

  /* 新建会话只有一个入口函数：Agent sessions 面板的「+」、面板底部 New session、
     无页签空态按钮都带 data-new-session，行为与页签栏的「+」完全一致。 */
  $$('[data-new-session]').forEach(btn => btn.addEventListener('click', newSessionTab));
