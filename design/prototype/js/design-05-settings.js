/* ============================================================
   设置页：分区切换、Logging、Agents 增删改查（§9）
   由 design/ui-prototype.html 的内联脚本拆出；按文件名顺序加载，
   共享同一全局词法作用域（经典脚本，非 module）。
   ============================================================ */

  const settingsPanes = $$('.settings-inner');
  const settingsNavItems = $$('.settings-nav .nav-item');

  function showSettingsPane(name) {
    settingsPanes.forEach(pane => {
      pane.hidden = pane.dataset.pane !== name;
    });
    settingsNavItems.forEach(item => item.classList.toggle('on', item.dataset.pane === name));
    // 记住当前分区，页签切走再回来仍停在原处。
    const settingsTab = tabs.find(tab => tab.id === 'settings');
    if (settingsTab) settingsTab.pane = name;
    const label = { agents: 'Agents', logging: 'Logging', git: 'Git', about: 'About' }[name] || 'Agents';
    sbText.textContent = 'Settings \u00b7 ' + label;
  }

  settingsNavItems.forEach(item => item.addEventListener('click', () => showSettingsPane(item.dataset.pane)));

  /* Logging settings: every edit only marks the pane dirty (§9.3: no success toast). */
  const loggingPane = settingsPanes.find(pane => pane.dataset.pane === 'logging');
  const markLoggingDirty = () => {
    const flag = loggingPane.querySelector('[data-unsaved]');
    const save = loggingPane.querySelector('[data-save]');
    if (flag) {
      flag.hidden = false;
    }
    if (save) {
      save.disabled = false;
    }
  };
  loggingPane.querySelectorAll('.switch').forEach(sw => sw.addEventListener('click', () => {
    const on = !sw.classList.contains('on');
    sw.classList.toggle('on', on);
    sw.setAttribute('aria-pressed', on ? 'true' : 'false');
    markLoggingDirty();
  }));
  loggingPane.querySelectorAll('.segmented').forEach(group => {
    group.querySelectorAll('button').forEach(btn => btn.addEventListener('click', () => {
      group.querySelectorAll('button').forEach(other => other.classList.remove('on'));
      btn.classList.add('on');
      markLoggingDirty();
    }));
  });
  loggingPane.querySelectorAll('.input').forEach(input => input.addEventListener('input', markLoggingDirty));
  /* Cancel：丢弃未保存改动。真实实现里值要回滚到上次保存的状态，原型只需复位脏标记，
     并且和 Save 一样不给任何「已取消」的提示（§9.3：不给无意义的成功反馈）。 */
  loggingPane.querySelector('[data-cancel]').addEventListener('click', () => {
    loggingPane.querySelector('[data-unsaved]').hidden = true;
    loggingPane.querySelector('[data-save]').disabled = true;
  });
  loggingPane.querySelector('[data-save]').addEventListener('click', () => {
    loggingPane.querySelector('[data-unsaved]').hidden = true;
    loggingPane.querySelector('[data-save]').disabled = true;
  });

  /* Git settings: same dirty-only contract as Logging (§9.3); in the app Save applies immediately. */
  const gitPane = settingsPanes.find(pane => pane.dataset.pane === 'git');
  const markGitDirty = () => {
    const flag = gitPane.querySelector('[data-unsaved]');
    const save = gitPane.querySelector('[data-save]');
    if (flag) {
      flag.hidden = false;
    }
    if (save) {
      save.disabled = false;
    }
  };
  gitPane.querySelectorAll('.switch').forEach(sw => sw.addEventListener('click', () => {
    const on = !sw.classList.contains('on');
    sw.classList.toggle('on', on);
    sw.setAttribute('aria-pressed', on ? 'true' : 'false');
    markGitDirty();
  }));
  gitPane.querySelectorAll('.input').forEach(input => input.addEventListener('input', markGitDirty));
  gitPane.querySelector('[data-cancel]').addEventListener('click', () => {
    gitPane.querySelector('[data-unsaved]').hidden = true;
    gitPane.querySelector('[data-save]').disabled = true;
  });
  gitPane.querySelector('[data-save]').addEventListener('click', () => {
    gitPane.querySelector('[data-unsaved]').hidden = true;
    gitPane.querySelector('[data-save]').disabled = true;
  });

  function openSettings(pane) {
    // 设置也是一个页签：切走再回来还在，和会话页签平级（§3.4 / §9.1）。
    openTab({ id: 'settings', kind: 'settings', title: 'Settings', pane: pane || 'agents' });
    setDrawer(null);
    setPanelRight(false);
    leftPanel.classList.add('collapsed');
    $('#actWs').classList.remove('on');
    $('#actSessions').classList.remove('on');
    $('#actSettings').classList.add('on');
    sbDot.className = 'dot ready';
    showSettingsPane(pane || 'agents');
  }

  /* ---------- Agents pane state variants (read-only / unsaved / invalid / empty) ---------- */
  const agentsPane = document.querySelector('.settings-inner[data-pane="agents"]');
  const agentsTable = agentsPane.querySelector('.agent-table');
  const agentsToolbar = agentsPane.querySelector('.settings-toolbar');
  const agentsBanner = agentsPane.querySelector('.readonly-banner');
  // 注意：Agents 页用的是 #unsaved / #saveAgents（Logging 页才是 data-unsaved / data-save）。
  const agentsUnsaved = agentsPane.querySelector('#unsaved');
  const agentsSave = agentsPane.querySelector('#saveAgents');
  const agentsBadge = agentsPane.querySelector('.config-row .badge');

  function setAgentsState(state) {
    const readOnly = state === 'readonly';
    agentsBanner.hidden = !readOnly;
    // 只读时目录打不开：Open 换成 Copy path（横幅承诺「仍可复制路径」），Reload 保留。
    const rowActions = agentsPane.querySelectorAll('.config-row .btn-mini');
    if (rowActions.length >= 2) {
      const openBtn = rowActions[rowActions.length - 1];
      openBtn.textContent = readOnly ? 'Copy path' : 'Open';
      openBtn.disabled = false;
    }
    agentsTable.classList.toggle('is-locked', readOnly);
    agentsToolbar.classList.toggle('is-locked', readOnly);
    agentsToolbar.querySelectorAll('button').forEach(b => { b.disabled = readOnly; });
    agentsTable.querySelectorAll('.switch').forEach(sw => { sw.disabled = readOnly; });
    if (agentsBadge) {
      agentsBadge.className = readOnly ? 'badge locked' : 'badge user';
      agentsBadge.textContent = readOnly ? 'Read-only' : 'User file';
    }
    const empty = state === 'empty';
    agentsTable.hidden = empty;
    // 外层 wrap 也要一起隐藏，否则空态会留下一个带边框的空框。
    const tableWrap = agentsTable.closest('.agent-table-wrap');
    if (tableWrap) tableWrap.hidden = empty;
    agentsPane.querySelector('#agentEmpty').hidden = !empty;
    const dirty = state === 'dirty' || state === 'invalid';
    agentsUnsaved.hidden = !dirty;
    agentsSave.disabled = !dirty;
    // 结果行：check-ok / check-fail 场景展示探测结果，其它状态隐藏，避免残留上一次结果。
    const check = state === 'check-ok' || state === 'check-fail';
    const listCheck = agentsPane.querySelector('#agentListCheck');
    if (check) {
      setCheckResult(listCheck, state === 'check-ok' ? 'ok' : 'fail',
        state === 'check-ok'
          ? 'Found at C:\\FableCode\\opencode.cmd'
          : 'opencode was not found on PATH.');
    } else {
      listCheck.hidden = true;
    }
  }

  /* 字段校验态：错误显示在字段下方，弹窗保持打开、输入保留（§9.2）。
     注意：编辑弹窗是文档级的 overlay，不在 .settings-inner 里，必须从 document 查。 */
  function showAgentEditInvalid() {
    document.getElementById('agentId').value = '';
    document.getElementById('agentId').classList.add('is-error');
    document.getElementById('agentIdError').hidden = false;
    document.getElementById('agentCmd').value = 'opencode';
    document.getElementById('agentCmd').classList.remove('is-error');
    document.getElementById('agentCmdError').hidden = true;
    openModal('agentEditModal');
  }

  /* ---------- Settings ---------- */
  /* ---------- Agent list: Add / Edit / Delete / Set default / Check command (§9.2) ---------- */
  const AGENT_ID_RE = /^[a-z0-9][a-z0-9_-]{0,63}$/;
  const agentModal = $('#agentEditModal');
  let agentMode = 'edit';

  const agentRows = () => $$('#agentRows tr');
  const selectedAgentRow = () => document.querySelector('#agentRows tr.on');

  function markAgentsDirty() {
    agentsUnsaved.hidden = false;
    agentsSave.disabled = false;
  }

  /* 没有选中行（或列表为空）时，与「选中项」相关的操作不可用，而不是点了没反应。 */
  /**
   * 没有选中行时，与「选中项」相关的操作不可用，而不是点了没反应（§9.2）。
   * 只读态（配置来自团队文件）下整排按钮本来就锁死，这里不能把它解锁。
   */
  function syncAgentToolbar() {
    const table = selectedAgentRow() ? selectedAgentRow().closest('table') : null;
    const selectableRow = !!table && !table.hidden && agentRows().length > 0
      && !agentsToolbar.classList.contains('is-locked');
    ['#editAgentBtn', '#deleteAgentBtn', '#defaultAgentBtn', '#checkCmdBtn'].forEach(selector => {
      const button = $(selector);
      if (button) button.disabled = !selectableRow;
    });
  }

  function clearAgentErrors() {
    ['#agentIdError', '#agentCmdError', '#agentBaseUrlError'].forEach(sel => {
      const el = $(sel);
      if (el) el.hidden = true;
    });
    ['#agentId', '#agentCmd', '#agentBaseUrl'].forEach(sel => {
      const el = $(sel);
      if (el) el.classList.remove('is-error');
    });
  }

  /* ---------- Transport 切换（§9.2 / ADR-018）----------
     同一个弹窗两套字段组：本机 CLI 与远程服务共用，不各做一套。
     切换时保留公共字段（id / name / enabled），清空另一组专属字段，避免把 command 带进 http 条目。 */
  let agentTransport = 'stdio';

  function setTransport(kind, opts) {
    const options = opts || {};
    agentTransport = kind === 'http' ? 'http' : 'stdio';
    $$('#agentTransport button').forEach(b => b.classList.toggle('on', b.dataset.transport === agentTransport));
    $('#groupStdio').hidden = agentTransport !== 'stdio';
    $('#groupHttp').hidden = agentTransport !== 'http';
    clearAgentErrors();
    if (options.clearOther) {
      if (agentTransport === 'stdio') {
        $('#agentBaseUrl').value = '';
        $('#agentModel').value = '';
      } else {
        $('#agentCmd').value = '';
        $('#agentArgs').value = '';
      }
    }
  }

  $$('#agentTransport button').forEach(btn => btn.addEventListener('click', () => {
    if (btn.dataset.transport === agentTransport) return;
    setTransport(btn.dataset.transport, { clearOther: true });
  }));

  /* ---------- Protocol 选择联动 ----------
     三种 wire format 的认证方式与必需头不同：Chat Completions / Responses 用 Bearer，
     Anthropic Messages 用 x-api-key 且必须带 anthropic-version。选协议时给出提示并预置
     对应认证方式，避免用户按「Bearer」去连 Anthropic 端点（必然 401）。 */
  const PROTOCOL_HINTS = {
    'openai-chat': 'OpenAI Chat Completions. Auth: Authorization: Bearer.',
    'openai-responses': 'OpenAI Responses API. Auth: Authorization: Bearer. Body uses input[] and a semantic event stream.',
    'anthropic-messages': 'Anthropic Messages. Auth: x-api-key plus a required anthropic-version header.'
  };

  /* 三种格式各有一条提示；未知值回落到通用说明，不留空白。 */
  function syncProtocolHint() {
    const hint = $('#agentHttpProtocolHint');
    if (!hint) return;
    hint.textContent = PROTOCOL_HINTS[$('#agentHttpProtocol').value]
      || 'Wire format of the endpoint. Determines request/response shape.';
  }

  const httpProtocol = $('#agentHttpProtocol');
  httpProtocol.addEventListener('change', () => {
    syncProtocolHint();
    /* 仅当用户还没手动改过认证方式时才预置：切协议不该覆盖已有选择。 */
    const authType = $('#agentAuthType');
    if (!authType.dataset.touched) {
      authType.value = httpProtocol.value === 'anthropic-messages' ? 'api-key' : 'bearer';
    }
    $('#agentAuthHint').textContent = authType.value === 'api-key'
      ? 'Sent as x-api-key. Environment variable name only — never written to disk.'
      : 'Environment variable name only — the key itself is never written to disk.';
  });

  $('#agentAuthType').addEventListener('change', e => {
    e.target.dataset.touched = '1';
    $('#agentAuthHint').textContent = e.target.value === 'api-key'
      ? 'Sent as x-api-key. Environment variable name only — never written to disk.'
      : 'Environment variable name only — the key itself is never written to disk.';
  });

  /* HTTP 连接探测：只做一次轻量握手，不发起真实对话（§9.2）。 */
  $('#agentTestConn').addEventListener('click', () => {
    const target = $('#agentEndpointCheck');
    const url = $('#agentBaseUrl').value.trim();
    if (!/^https?:\/\/[^\s]+$/i.test(url)) {
      setCheckResult(target, 'fail', 'Enter an absolute http(s) URL first.');
      return;
    }
    setCheckResult(target, '', 'Contacting…');
    setTimeout(() => {
      setCheckResult(target, 'ok', 'Reachable: ' + url.replace(/\/$/, '') + '/models · 302 ms');
    }, 520);
  });

  function setCheckResult(el, state, text) {
    el.hidden = false;
    el.className = 'check-result' + (state ? ' ' + state : '');
    const icon = state === 'ok' ? '#i-check-circle' : state === 'fail' ? '#i-alert-circle' : '#i-loader';
    el.innerHTML = '<svg class="ic' + (state ? '' : ' spin') + '"><use href="' + icon + '"/></svg><span>' + text + '</span>';
  }

  /* 只探测可执行性，不调用模型（§9.2）。 */
  function probeCommand(command, target) {
    if (!command) {
      setCheckResult(target, 'fail', 'Enter a command first.');
      return;
    }
    setCheckResult(target, '', 'Checking…');
    setTimeout(() => {
      const binary = command.split(/[\\/]/).pop();
      const known = ['opencode', 'qwen', 'claude-code'].includes(binary);
      setCheckResult(target, known ? 'ok' : 'fail',
        known ? 'Found: ' + binary + ' (resolved from PATH)' : 'Not found: ' + binary);
    }, 420);
  }

  function openAgentModal(mode) {
    agentMode = mode;
    const add = mode === 'add';
    if (!add && !selectedAgentRow()) return;
    $('#editTitle').textContent = add ? 'Add agent' : 'Edit agent';
    $('#editSub').textContent = add
      ? 'The entry is appended to the list; nothing is written to disk until you save.'
      : 'Fields are validated before saving.';
    $('#agentSave').textContent = add ? 'Add agent' : 'Save agent';
    clearAgentErrors();
    $('#agentCheckResult').hidden = true;
    $('#agentEndpointCheck').hidden = true;
    if (add) {
      $('#agentId').value = '';
      $('#agentName').value = '';
      $('#agentCmd').value = '';
      $('#agentArgs').value = '';
      $('#agentBaseUrl').value = '';
      $('#agentModel').value = '';
      setTransport('stdio');
      const sw = agentModal.querySelector('.switch');
      sw.classList.add('on');
      sw.setAttribute('aria-pressed', 'true');
    } else {
      const row = selectedAgentRow();
      $('#agentId').value = row.dataset.id || '';
      $('#agentName').value = row.dataset.name || '';
      /* 行上带 data-transport；http 条目没有 command，字段各归各组（§9.2）。 */
      const kind = row.dataset.transport || 'stdio';
      setTransport(kind);
      if (kind === 'http') {
        $('#agentBaseUrl').value = row.dataset.url || '';
        $('#agentModel').value = row.dataset.model || '';
      } else {
        $('#agentCmd').value = row.dataset.cmd || '';
        $('#agentArgs').value = row.dataset.args || '';
      }
    }
    openModal('agentEditModal');
    setTimeout(() => $('#agentId').focus(), 0);
  }

  function wireAgentRow(row) {
    row.addEventListener('click', () => {
      agentRows().forEach(other => other.classList.remove('on'));
      row.classList.add('on');
    });
    const sw = row.querySelector('.switch');
    if (sw) {
      sw.addEventListener('click', e => {
        e.stopPropagation();
        const on = sw.classList.toggle('on');
        sw.setAttribute('aria-pressed', on ? 'true' : 'false');
        markAgentsDirty();
      });
    }
  }

  /**
   * 表格「Endpoint」列的文本：stdio 显示命令行，http 显示 baseUrl 与协议。
   * 两种形态都有内容，不出现空白或 `—`（§9.2）。
   *
   * @param {object} entry { transport, cmd, args, url, protocol }
   * @returns {string} 单元格文本
   */
  function agentCellText(entry) {
    if (entry.transport === 'http') {
      return entry.url + (entry.protocol ? ' \u00b7 ' + entry.protocol : '');
    }
    return entry.args ? entry.cmd + ' ' + entry.args : entry.cmd;
  }

  function saveAgent() {
    const id = $('#agentId').value.trim();
    const displayName = $('#agentName').value.trim() || id;
    const command = $('#agentCmd').value.trim();
    const args = $('#agentArgs').value.trim();
    const editing = agentMode === 'edit' ? selectedAgentRow() : null;
    let valid = true;
    clearAgentErrors();

    if (!AGENT_ID_RE.test(id)) {
      $('#agentId').classList.add('is-error');
      $('#agentIdError').hidden = false;
      $('#agentIdError').querySelector('span').textContent = id
        ? 'ID must match ^[a-z0-9][a-z0-9_-]{0,63}$.'
        : 'ID is required.';
      valid = false;
    } else if (agentRows().some(row => row !== editing && row.dataset.id === id)) {
      $('#agentId').classList.add('is-error');
      $('#agentIdError').hidden = false;
      $('#agentIdError').querySelector('span').textContent = 'This ID is already used by another agent.';
      valid = false;
    }
    /* 必填项按 transport 分别校验：stdio 要 command，http 要合法 baseUrl（§9.1）。 */
    const baseUrl = agentTransport === 'http' ? $('#agentBaseUrl').value.trim() : '';
    if (agentTransport === 'stdio' && !command) {
      $('#agentCmd').classList.add('is-error');
      $('#agentCmdError').hidden = false;
      valid = false;
    }
    if (agentTransport === 'http' && !/^https?:\/\/[^\s]+$/i.test(baseUrl)) {
      $('#agentBaseUrl').classList.add('is-error');
      $('#agentBaseUrlError').hidden = false;
      $('#agentBaseUrlError').querySelector('span').textContent = baseUrl
        ? 'Must be an absolute http(s) URL.'
        : 'Base URL is required.';
      valid = false;
    }
    if (!valid) return;

    const entry = {
      transport: agentTransport,
      cmd: agentTransport === 'stdio' ? command : '',
      args: agentTransport === 'stdio' ? args : '',
      url: baseUrl.replace(/\/$/, ''),
      protocol: agentTransport === 'http' ? $('#agentHttpProtocol').value : $('#agentProtocol').value,
      model: agentTransport === 'http' ? $('#agentModel').value.trim() : ''
    };
    const cellText = agentCellText(entry);

    if (editing) {
      editing.dataset.id = id;
      editing.dataset.name = displayName;
      editing.dataset.transport = entry.transport;
      editing.dataset.cmd = entry.cmd;
      editing.dataset.args = entry.args;
      editing.dataset.url = entry.url;
      editing.dataset.model = entry.model;
      editing.children[0].textContent = displayName;
      editing.children[1].textContent = id;
      editing.children[2].textContent = cellText;
    } else {
      const row = document.createElement('tr');
      row.dataset.id = id;
      row.dataset.name = displayName;
      row.dataset.transport = entry.transport;
      row.dataset.cmd = entry.cmd;
      row.dataset.args = entry.args;
      row.dataset.url = entry.url;
      row.dataset.model = entry.model;
      row.innerHTML = '<td>' + displayName + '</td>'
        + '<td class="mono">' + id + '</td>'
        + '<td class="mono">' + cellText + '</td>'
        + '<td><span class="radio-dot"></span></td>'
        + '<td><button class="switch on" aria-pressed="true" aria-label="Enable ' + displayName + '"></button></td>';
      agentRows().forEach(other => other.classList.remove('on'));
      row.classList.add('on');
      wireAgentRow(row);
      $('#agentRows').appendChild(row);
    }
    markAgentsDirty();
    syncAgentToolbar();
    closeModal('agentEditModal');
  }

  $('#addAgentBtn').addEventListener('click', () => openAgentModal('add'));
  $('#editAgentBtn').addEventListener('click', () => openAgentModal('edit'));
  $('#agentSave').addEventListener('click', saveAgent);
  $('#agentCmdCheck').addEventListener('click', () => probeCommand($('#agentCmd').value.trim(), $('#agentCheckResult')));

  $('#checkCmdBtn').addEventListener('click', () => {
    const row = selectedAgentRow();
    if (!row) return;
    probeCommand(row.dataset.cmd || '', $('#agentListCheck'));
  });

  $('#defaultAgentBtn').addEventListener('click', () => {
    const row = selectedAgentRow();
    if (!row) return;
    agentRows().forEach(other => other.querySelector('.radio-dot').classList.remove('on'));
    row.querySelector('.radio-dot').classList.add('on');
    markAgentsDirty();
  });

  $('#deleteAgentBtn').addEventListener('click', () => {
    const row = selectedAgentRow();
    if (!row) return;
    const name = row.dataset.name || row.dataset.id;
    showConfirm({
      title: 'Delete agent?',
      sub: 'The entry is removed from the list when you save.',
      extra: '<b>' + name + '</b> will no longer be available in the agent picker.',
      confirmLabel: 'Delete agent',
      danger: true,
      onConfirm: () => {
        row.remove();
        const first = agentRows()[0];
        if (first) {
          first.classList.add('on');
        } else {
          // 删空了就落到空态，而不是留一张没有行的表（§9.2）。
          agentsTable.hidden = true;
          agentsPane.querySelector('#agentEmpty').hidden = false;
        }
        markAgentsDirty();
        syncAgentToolbar();
      }
    });
  });

  agentRows().forEach(wireAgentRow);
  $('#saveAgents').addEventListener('click', () => {
    $('#unsaved').hidden = true;
    $('#saveAgents').disabled = true;
  });
  agentsPane.querySelector('[data-cancel]').addEventListener('click', () => {
    $('#unsaved').hidden = true;
    $('#saveAgents').disabled = true;
  });

  $$('.modal .switch').forEach(sw => sw.addEventListener('click', () => {
    const on = sw.classList.toggle('on');
    sw.setAttribute('aria-pressed', on ? 'true' : 'false');
  }));
