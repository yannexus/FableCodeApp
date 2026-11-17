/* ============================================================
   外壳：面板开合、页签、抽屉、Git、日志抽屉
   由 design/ui-prototype.html 的内联脚本拆出；按文件名顺序加载，
   共享同一全局词法作用域（经典脚本，非 module）。
   ============================================================ */

  function setPanelRight(visible) {
    rightPanel.classList.toggle('collapsed', !visible);
    $('#actGit').classList.toggle('on', visible);
    $('#sbGit').classList.toggle('on', visible);
  }

  function switchTab(k) {
    $$('.btn-dtab').forEach(t => t.classList.toggle('on', t.dataset.tab === k));
    $('#paneOutput').hidden = k !== 'output';
    $('#paneLogs').hidden = k !== 'logs';
  }

  function setDrawer(tab) {
    if (!tab) {
      drawer.classList.add('collapsed');
      $('#sbDrawer').classList.remove('on');
      return;
    }
    drawer.classList.remove('collapsed');
    $('#sbDrawer').classList.add('on');
    switchTab(tab);
  }

  function showChat() {
    // 中央区由页签驱动：会话不再是「唯一视图」，只是当前激活的页签（§3.4）。
    const session = tabs.find(t => t.kind === 'session');
    if (session) activateTab(session.id);
    else newSessionTab();
  }

  function showLeft(view) {
    leftPanel.classList.remove('collapsed');
    wsView.hidden = (view !== 'ws');
    sessionsView.hidden = (view !== 'sessions');
    $('#actWs').classList.toggle('on', view === 'ws');
    $('#actSessions').classList.toggle('on', view === 'sessions');
    $('#actSettings').classList.remove('on');
    // 从设置页签点左栏时回到会话；点开文件页签的用户不该被拽回去。
    if (activeTabId === 'settings') showChat();
  }

  /**
   * 左面板空态：无目录时分支条与文件树一起收掉；无会话时列表收掉、只留空态。
   *
   * @param {string|null} kind 'workspace' | 'sessions' | null（都有内容）
   */
  let leftEmptyWorkspace = false;
  let gitNoRepo = false;

  function setLeftEmpty(kind) {
    const emptyWorkspace = kind === 'workspace';
    const emptySessions = kind === 'sessions';
    leftEmptyWorkspace = emptyWorkspace;
    $('#wsEmpty').hidden = !emptyWorkspace;
    $('#wsTree').hidden = emptyWorkspace;
    $('#sessionsEmpty').hidden = !emptySessions;
    $('#sessionsView .session-list').hidden = emptySessions;
    updateBranchChrome();
  }

  /* 分支条在「无目录」与「非 Git 仓库」两种情况下都隐藏（Java setSnapshot 同规则）。 */
  function updateBranchChrome() {
    const hidden = leftEmptyWorkspace || gitNoRepo;
    $('#branchBar').hidden = hidden;
    if (hidden) showBranchError('');
  }

  /* 分支切换失败摘要：空串恢复隐藏，避免残留上一次失败。 */
  function showBranchError(message) {
    const text = (message || '').trim();
    const el = $('#branchError');
    el.textContent = text;
    el.hidden = !text || $('#branchBar').hidden;
  }

  function toggleLeft(view) {
    const visible = !leftPanel.classList.contains('collapsed');
    const current = (view === 'ws' && !wsView.hidden) || (view === 'sessions' && !sessionsView.hidden);
    const inSettings = !settingsView.hidden;
    if (visible && current && !inSettings) {
      leftPanel.classList.add('collapsed');
      return;
    }
    showLeft(view);
  }

  /* ---------- Title bar（统一绑定，向下展开 + 再点收起） ---------- */
  Popover.attach($('#projectBtn'), $('#projectPop'), { placement: Popover.BELOW });

  /* ---------- Left activity bar ---------- */
  $('#actWs').addEventListener('click', () => toggleLeft('ws'));
  $('#actSessions').addEventListener('click', () => toggleLeft('sessions'));
  $('#actSettings').addEventListener('click', () => {
    if (activeTabId === 'settings') showLeft('ws');
    else openSettings();
  });

  /* ---------- Git panel ---------- */
  $('#actGit').addEventListener('click', () => setPanelRight(rightPanel.classList.contains('collapsed')));
  $('#sbGit').addEventListener('click', () => setPanelRight(rightPanel.classList.contains('collapsed')));

  /* ---------- Drawer ---------- */
  $$('.btn-dtab').forEach(t => t.addEventListener('click', () => switchTab(t.dataset.tab)));
  $('#drawerCollapse').addEventListener('click', () => setDrawer(null));
  $('#sbDrawer').addEventListener('click', () => {
    if (drawer.classList.contains('collapsed')) setDrawer('output');
    else setDrawer(null);
  });
  /* 状态栏 Logs 入口已按 v2.7 删除；日志降级提示仍是可聚焦控件，点击落到 Logs 页签。 */
  $('#logWarn').addEventListener('click', () => setDrawer('logs'));

  /* ---------- Git panel states (§8.1: 干净工作区 / 非仓库) ---------- */
  function setGitState(state) {
    const clean = state === 'clean';
    const norepo = state === 'norepo';
    gitNoRepo = norepo;
    $('#gitClean').hidden = !clean;
    $('#gitNoRepo').hidden = !norepo;
    $$('#rightPanel .git-group').forEach(g => { g.hidden = clean || norepo; });
    const top = $('#rightPanel .git-top');
    const note = $('#rightPanel .git-note');
    if (top) top.hidden = norepo;
    if (note) note.hidden = norepo;
    updateBranchChrome();
  }

  /* ---------- Logs drawer: 级别 / 通道过滤、Follow、Clear (§10) ---------- */
  const logList = $('#logList');
  const logEmpty = $('#logEmpty');
  const logCount = $('#logCount');
  const logRows = () => $$('.log-line', logList);
  const logFilters = { level: '', channel: '' };

  function refreshLogs() {
    const level = logFilters.level;
    const channel = logFilters.channel;
    const rows = logRows();
    let shown = 0;
    rows.forEach(row => {
      const match = (!level || row.dataset.lv === level) && (!channel || row.dataset.ch === channel);
      row.hidden = !match;
      if (match) shown++;
    });
    logCount.textContent = shown + ' lines';
    logEmpty.hidden = shown > 0;
    logEmpty.textContent = rows.length === 0
      ? 'View cleared. Log files on disk are untouched.'
      : 'No log entries match the current filter.';
    if ($('#logFollow').classList.contains('on') && shown > 0) {
      const pane = $('#paneLogs');
      pane.scrollTop = pane.scrollHeight;
    }
  }

  /* Follow 是手动开关：开启时滚到末尾，只有再次点击才关闭（对应 Java 侧手动 Follow）。 */
  function setLogFollow(on) {
    const follow = $('#logFollow');
    follow.classList.toggle('on', on);
    follow.setAttribute('aria-pressed', String(on));
  }

  $('#logFollow').addEventListener('click', () => {
    const on = !$('#logFollow').classList.contains('on');
    setLogFollow(on);
    if (on) {
      const pane = $('#paneLogs');
      pane.scrollTop = pane.scrollHeight;
    }
  });

  function setLogFilter(kind, value, label) {
    logFilters[kind] = value;
    const trigger = kind === 'level' ? $('#logLevelBtn') : $('#logChannelBtn');
    trigger.querySelector('.filter-label').textContent = label;
    const pop = kind === 'level' ? $('#logLevelPop') : $('#logChannelPop');
    pop.querySelectorAll('.pop-item').forEach(item =>
      item.classList.toggle('on', item.dataset.value === value));
    refreshLogs();
  }

  function bindLogFilter(kind, triggerId, popId) {
    const trigger = $(triggerId);
    const pop = $(popId);
    Popover.attach(trigger, pop, { placement: Popover.BELOW, group: 'log-filters' });
    pop.querySelectorAll('.pop-item').forEach(item => item.addEventListener('click', () => {
      setLogFilter(kind, item.dataset.value, item.querySelector('span').textContent);
      Popover.hide(pop);
    }));
  }

  bindLogFilter('level', '#logLevelBtn', '#logLevelPop');
  bindLogFilter('channel', '#logChannelBtn', '#logChannelPop');
  $('#logClear').addEventListener('click', () => {
    logRows().forEach(row => row.remove());
    refreshLogs();
  });
  /* 导出能力本版未实现：禁用而不是点了什么也不发生，更不能伪报「已生成」（§10）。 */
  $('#logExport').disabled = true;
  $('#logExport').title = 'Export diagnostics is not available in this build';
