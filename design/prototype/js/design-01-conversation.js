/* ============================================================
   会话流：线程切换、状态机、输入器
   由 design/ui-prototype.html 的内联脚本拆出；按文件名顺序加载，
   共享同一全局词法作用域（经典脚本，非 module）。
   ============================================================ */

  function setThread(name) {
    Object.keys(threads).forEach(k => { threads[k].hidden = (k !== name); });
    $('#chatScroll').scrollTop = 0;
    setJumpState(false, 0);
    renderConversationActivity();
  }

  /* ---------- Jump to latest（§6.4 流式追底） ----------
     用户上滚后自动跟底暂停：新内容只累计未读，不抢滚动位置。
     这个胶囊浮在会话区底部中央；可见性与未读数只有这里一套状态。 */
  const jumpLatest = $('#jumpLatest');
  const jumpLatestText = $('#jumpLatestText');
  let jumpUnread = 0;

  function setJumpState(visible, count) {
    jumpUnread = Math.max(0, count | 0);
    jumpLatest.hidden = !visible;
    jumpLatestText.textContent = jumpUnread > 0
      ? `Jump to latest · ${jumpUnread} new`
      : 'Jump to latest';
    jumpLatest.setAttribute('aria-label', jumpLatestText.textContent);
  }

  function chatAtBottom() {
    const el = $('#chatScroll');
    return el.scrollHeight - el.scrollTop - el.clientHeight <= 2;
  }

  $('#chatScroll').addEventListener('scroll', () => {
    const bottom = chatAtBottom();
    setJumpState(!bottom, bottom ? 0 : jumpUnread);
  });

  jumpLatest.addEventListener('click', () => {
    const el = $('#chatScroll');
    el.scrollTop = el.scrollHeight;
    setJumpState(false, 0);
  });

  function updateSendState() {
    const attachments = $('#composerAttachments');
    const hasAttachments = !!attachments && !attachments.hidden;
    sendBtn.disabled = currentMode === 'running' || currentMode === 'waiting'
      || (!composerInput.value.trim() && !hasAttachments);
  }

  function setComposer(mode) {
    currentMode = mode;
    const running = mode === 'running';
    const waiting = mode === 'waiting';
    const failed = mode === 'error';
    // 请求失败不是连接报废：保留输入器与 Send，直接改文案重试。
    sendBtn.hidden = running || waiting;
    stopBtn.hidden = !(running || waiting);
    // 任务期间可以写下一条草稿；发送入口单独锁住，输入区不灰显。
    composerInput.disabled = false;
    composerInput.readOnly = false;
    // 会话级 Agent 只能在空闲时改：进程已经起来了，中途换 Agent 等于换会话（§6.3）。
    // 收起必须走组件，不能自己写 hidden = true —— 否则 aria-expanded / .is-active /
    // 当前指针 / 跟随监听都留在「展开」态，键盘还会操作到隐藏的面板。
    agentChip.disabled = running || waiting;
    agentChip.title = agentChip.disabled ? 'Stop the task to change agent' : 'Agent for this session';
    if (agentChip.disabled) Popover.hide(agentPop);
    modelChip.disabled = running || waiting;
    modelChip.title = modelChip.disabled ? 'Stop the task to change model' : 'Model for this session';
    if (modelChip.disabled) Popover.hide(modelPop);
    effortChip.disabled = running || waiting;
    effortChip.title = effortChip.disabled ? 'Stop the task to change effort' : 'Effort';
    if (effortChip.disabled) Popover.hide(effortPop);
    composerHint.textContent = failed
      ? 'Request failed · edit the message and retry'
      : waiting
        ? 'Waiting for your approval'
        : running
          ? 'Task running · Stop to cancel'
          : 'Enter to send · Shift+Enter for newline';
    composerInput.placeholder = waiting
      ? 'You can draft your next message…'
      : running
        ? 'Edit your next message…'
        : 'Message OpenCode…';
    if (running || waiting) {
      stopBtn.disabled = false;
      stopBtn.innerHTML = '<svg class="ic"><use href="#i-square"></use></svg>Stop';
    }
    updateSendState();
  }

  /* ---------- Agent 活动状态（对应 Java AgentActivity 七态） ----------
     生命周期 state 决定输入器 / 审批块，activity 只决定「现在在说什么」。
     状态栏与标题栏共用同一套文案，避免三处各写一份。 */
  let agentActivity = 'ready';
  let activeTool = '';
  let activeThought = '';

  function agentActivityText() {
    if (agentActivity === 'running_tool') {
      return activeTool || 'Running tool';
    }
    const labels = {
      ready: 'Ready',
      connecting: 'Connecting...',
      waiting: 'Waiting...',
      thinking: 'Thinking...',
      responding: 'Responding...',
      waiting_approval: 'Waiting for approval',
      waiting_question: 'Waiting for your answer',
      cancelling: 'Cancelling...',
      failed: 'Failed'
    };
    return labels[agentActivity] || 'Ready';
  }

  function setStatus(state, activity, tool) {
    currentMode = state;
    if (activity) {
      agentActivity = activity;
      activeTool = tool || '';
    } else if (state === 'error') {
      agentActivity = 'failed';
    } else if (state === 'waiting') {
      agentActivity = 'waiting_approval';
    } else if (state === 'running') {
      agentActivity = 'thinking';
    } else {
      agentActivity = 'ready';
    }
    renderStatus();
  }

  /* 细粒度阶段切换（连接 / 工具 / 取消）：不改变生命周期 state。 */
  function setAgentActivity(activity, tool) {
    agentActivity = activity || 'ready';
    activeTool = tool || '';
    renderStatus();
  }

  /* 临时状态行缓存：同线程更新只换文字，不重置 loader 动画；切换线程才迁移。 */
  let activityRowEl = null;
  let activityScrollEpoch = 0;
  function renderConversationActivity() {
    const epoch = ++activityScrollEpoch;
    const thread = Object.values(threads).find(el => !el.hidden);
    if (!thread || !['connecting', 'thinking', 'running_tool', 'waiting_approval', 'waiting_question', 'cancelling'].includes(agentActivity)) {
      activityRowEl?.remove();
      return;
    }
    const scroll = $('#chatScroll');
    const top = scroll.scrollTop;
    const follow = chatAtBottom();
    if (!activityRowEl) {
      activityRowEl = document.createElement('div');
      activityRowEl.className = 'conversation-activity';
      activityRowEl.setAttribute('role', 'status');
      activityRowEl.append(document.createElement('span'));
    }
    // 活动短语用文字扫光表达「在跑」，不再放旋转图标。
    activityRowEl.classList.add('is-running');
    activityRowEl.querySelector('span').textContent = agentActivityText();
    if (activityRowEl.parentElement !== thread || thread.lastElementChild !== activityRowEl) {
      thread.append(activityRowEl);
    }
    if (follow) requestAnimationFrame(() => {
      // 状态变化或用户上滚后，排队的旧滚底回调作废。
      if (epoch === activityScrollEpoch && activityRowEl.parentElement === thread
          && !thread.hidden && Math.abs(scroll.scrollTop - top) < 1) {
        scroll.scrollTop = scroll.scrollHeight;
      }
    });
  }

  /* 分类计数在运行开始就显示；重复更新不增加调用数，新行才累加。 */
  function toolGroupCounts(group) {
    const counts = {};
    group.querySelectorAll('.tool-row .tname').forEach(el => {
      const kind = el.textContent.trim();
      counts[kind] = (counts[kind] || 0) + 1;
    });
    const parts = [];
    for (const [kind, verb, noun] of [
      ['Ran', 'ran', 'command'], ['Edit', 'edited', 'file'], ['Read', 'read', 'file'],
      ['Search', 'searched', 'time'], ['Fetch', 'fetched', 'resource'],
      ['Subagent', 'used', 'subagent'], ['Tool', 'used', 'tool']
    ]) {
      const n = counts[kind] || 0;
      if (n) parts.push(`${verb} ${n} ${noun}${n === 1 ? '' : 's'}`);
    }
    return parts.join(', ');
  }

  function renderStatus() {
    const running = currentMode === 'running';
    const waiting = currentMode === 'waiting';
    const dead = currentMode === 'error';
    const label = agentActivityText();
    document.querySelectorAll('.tool-group').forEach(group => {
      const active = !group.closest('.thread').hidden && ['running', 'waiting'].includes(currentMode);
      const counts = toolGroupCounts(group);
      const summary = group.querySelector('summary');
      // 思考时总行临时换成推理文本；工具执行 / 等待审批优先显示统计。
      const thinking = active && agentActivity === 'thinking' && !!activeThought;
      summary.classList.toggle('is-thinking', thinking);
      // 运行中的工具行扫光；思考 / 排队 / 等待审批 / 连接 / 取消中呼吸（与 Java 侧一致）。
      summary.classList.toggle('is-running', active && agentActivity === 'running_tool');
      summary.classList.toggle('is-waiting', active && (
        thinking || ['connecting', 'waiting_approval', 'waiting_question', 'cancelling'].includes(agentActivity)));
      // 汇总行只报分类计数；运行态由扫光与底部活动行表达，不再追加 `Running`。
      const groupStatus = agentActivity === 'running_tool' ? '' : label;
      summary.textContent = thinking
        ? activeThought
        : active && groupStatus ? `${counts} · ${groupStatus}` : counts;
      summary.title = thinking ? activeThought : summary.textContent;
    });
    headDot.className = 'dot' + (dead ? ' error' : running || waiting ? '' : ' ready');
    renderConversationActivity();
    tbDot.className = 'dot' + (dead ? ' error' : running || waiting ? ' busy' : ' ready');
    $('#tbState').textContent = label;
    // 状态栏只承载工作区信息：Agent 状态由会话头圆点、页签与底部活动行表达。
    sbText.textContent = 'feature/acp-session';
    $('#jumpApproval').hidden = !waiting;
  }

  function setRunState(waiting) {
    const st = $('#runState');
    if (!st) return;
    st.className = 'state' + (waiting ? ' wait' : ' run');
    const icon = $('#runStateIcon');
    icon.classList.toggle('spin', !waiting);
    icon.querySelector('use').setAttribute('href', waiting ? '#i-clock' : '#i-loader');
    $('#runStateText').textContent = waiting ? 'Waiting for approval' : 'Running';

    const act = $('#actRunDur');
    if (act) act.textContent = waiting ? 'Waiting' : 'Running';
    const actStatus = $('#actRunStatus');
    if (actStatus) actStatus.className = 's' + (waiting ? '' : ' run');
    const actIcon = $('#actRunIcon');
    if (actIcon) {
      actIcon.classList.toggle('spin', !waiting);
      actIcon.querySelector('use').setAttribute('href', waiting ? '#i-clock' : '#i-loader');
    }
  }

  /* ---------- Composer ---------- */
  composerInput.addEventListener('input', () => {
    composerInput.style.height = 'auto';
    composerInput.style.height = Math.min(composerInput.scrollHeight, 200) + 'px';
    updateSendState();
  });

  sendBtn.addEventListener('click', () => {
    if (sendBtn.disabled) return;
    composerInput.value = '';
    composerInput.style.height = 'auto';
    const attachments = $('#composerAttachments');
    if (attachments) {
      attachments.querySelectorAll('.file-chip').forEach(chip => chip.remove());
      attachments.hidden = true;
    }
    updateSendState();
  });

  /* 附件：按钮展开示意 chip，删除到空时整条收起；拖拽只切换覆盖层。 */
  const composerAttachments = $('#composerAttachments');
  const composerDrop = $('#composerDrop');
  const attachBtn = $('#attachBtn');
  if (attachBtn) {
    attachBtn.addEventListener('click', () => {
      if (!composerAttachments) return;
      composerAttachments.hidden = !composerAttachments.hidden;
      updateSendState();
    });
  }
  if (composerAttachments) {
    composerAttachments.addEventListener('click', event => {
      const remove = event.target.closest('.file-remove');
      if (!remove) return;
      remove.closest('.file-chip').remove();
      composerAttachments.hidden = composerAttachments.querySelector('.file-chip') == null;
      updateSendState();
    });
  }
  const composer = $('.composer');
  if (composer && composerDrop) {
    composer.addEventListener('dragover', event => {
      if (!event.dataTransfer.types.includes('Files')) return;
      event.preventDefault();
      composerDrop.hidden = false;
    });
    composer.addEventListener('dragleave', event => {
      if (!composer.contains(event.relatedTarget)) composerDrop.hidden = true;
    });
    composer.addEventListener('drop', event => {
      event.preventDefault();
      composerDrop.hidden = true;
      if (!composerAttachments) return;
      composerAttachments.hidden = false;
      updateSendState();
    });
  }

  stopBtn.addEventListener('click', () => {
    if (stopBtn.disabled) return;
    const wasWaiting = currentMode === 'waiting';
    stopBtn.disabled = true;
    stopBtn.innerHTML = '<svg class="ic spin"><use href="#i-loader"></use></svg>Stopping…';
    composerHint.textContent = 'Stopping · waiting for protocol confirmation';
    setTimeout(() => {
      stopBtn.disabled = false;
      stopBtn.innerHTML = '<svg class="ic"><use href="#i-square"></use></svg>Stop';
      if (wasWaiting) {
        resolveApproval('cancel');
      } else {
        composerHint.textContent = 'Task running · Stop to cancel';
      }
    }, 1800);
  });
