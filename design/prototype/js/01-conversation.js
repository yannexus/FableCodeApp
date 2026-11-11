/* ============================================================
   会话流：线程切换、状态机、输入器
   由 design/ui-prototype.html 的内联脚本拆出；按文件名顺序加载，
   共享同一全局词法作用域（经典脚本，非 module）。
   ============================================================ */

  function setThread(name) {
    Object.keys(threads).forEach(k => { threads[k].hidden = (k !== name); });
    $('#chatScroll').scrollTop = 0;
    setJumpState(false, 0);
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
    if (currentMode === 'running' || currentMode === 'waiting') return;
    sendBtn.disabled = !composerInput.value.trim();
  }

  function setComposer(mode) {
    currentMode = mode;
    const running = mode === 'running';
    const waiting = mode === 'waiting';
    const dead = mode === 'error';
    sendBtn.hidden = running || waiting || dead;
    stopBtn.hidden = !(running || waiting);
    composerInput.disabled = dead;
    // 会话级 Agent 只能在空闲时改：进程已经起来了，中途换 Agent 等于换会话（§6.3）。
    // 收起必须走组件，不能自己写 hidden = true —— 否则 aria-expanded / .is-active /
    // 当前指针 / 跟随监听都留在「展开」态，键盘还会操作到隐藏的面板。
    agentChip.disabled = running || waiting;
    agentChip.title = agentChip.disabled ? 'Stop the task to change agent' : 'Agent for this session';
    if (agentChip.disabled) Popover.hide(agentPop);
    modelChip.disabled = running || waiting;
    modelChip.title = modelChip.disabled ? 'Stop the task to change model' : 'Model for this session';
    if (modelChip.disabled) Popover.hide(modelPop);
    composerHint.textContent = dead
      ? 'Session closed · reconnect to continue'
      : waiting
        ? 'Waiting for your approval'
        : running
          ? 'Task running · Stop to cancel'
          : 'Enter to send · Shift+Enter for newline';
    composerInput.placeholder = dead
      ? 'Session closed'
      : waiting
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

  function setStatus(state) {
    const running = state === 'running';
    const waiting = state === 'waiting';
    const dead = state === 'error';
    headDot.className = 'dot' + (dead ? ' error' : running || waiting ? '' : ' ready');
    headState.textContent = dead ? 'Failed' : waiting ? 'Waiting for approval' : running ? 'Working' : 'Ready';
    tbDot.className = 'dot' + (dead ? ' error' : running || waiting ? ' busy' : ' ready');
    $('#tbState').textContent = dead ? 'Failed' : waiting ? 'Waiting' : running ? 'Working' : 'Ready';
    sbDot.className = 'dot' + (dead ? ' error' : running || waiting ? ' busy' : ' ready');
    sbText.textContent = dead
      ? 'Failed · Agent process exited (exit 1)'
      : waiting
        ? 'Waiting for approval · run_command'
        : running
          ? 'Working · Running mvn -q -DskipTests compile'
          : 'Ready · feature/acp-session';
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
    $('#runCaret').hidden = waiting;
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
    updateSendState();
  });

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
