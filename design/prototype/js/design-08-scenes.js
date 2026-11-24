/* ============================================================
   评审场景表与 applyScene 状态编排
   由 design/ui-prototype.html 的内联脚本拆出；按文件名顺序加载，
   共享同一全局词法作用域（经典脚本，非 module）。
   ============================================================ */

  function applyScene(name) {
    const s = SCENES[name];
    if (!s) return;
    currentScene = name;
    body.classList.toggle('is-small', !!s.small);
    sceneSize.textContent = s.size;

    closeAllModals();
    closePopovers();
    // 评审场景要可复现：每次从空页签栏开始，再按场景声明重建（§3.4）。
    resetTabs();

    // 页签是中央区的唯一入口：场景先落到会话页签上，再决定是否追加文件/设置页签。
    const tab = ensureSessionTab(s.session);
    tab.thread = s.thread;
    tab.mode = s.mode;
    activateTab(tab.id);
    // 细粒度 Agent 阶段（Running Edit / Thinking / Cancelling）：页签状态只给生命周期。
    activeThought = s.thought || '';
    if (s.activity) setAgentActivity(s.activity, s.tool);

    showLeft(s.left || 'ws');
    setLeftEmpty(s.leftEmpty || null);
    setPanelRight(!!s.right);
    setDrawer(s.drawer || null);
    setGitState(s.gitState || null);
    showBranchError(s.branchError || '');
    $('#logWarn').hidden = !s.failed;
    refreshLogs();

    resetApproval();
    resetQuestion();
    setRunState(false);
    applyAgentMode(s.agentMode || 'build');

    if (name === 'empty') {
      sbText.textContent = 'No messages yet';
    }

    if (s.settings) {
      openSettings(s.pane || 'agents');
      setAgentsState(s.agentsState || 'normal');
      syncAgentToolbar();
      if (s.agentsState === 'invalid') {
        // 同步打开：applyScene 入口处会 closeAllModals()，用 setTimeout 会被那一步关掉。
        showAgentEditInvalid();
      }
    }

    if (name === 'permission' || s.permission) {
      setRunState(true);
      renderApprovalOptions(APPROVAL_PRESETS[s.approval || 'standard']);
      showApproval();
      setTimeout(() => {
        const el = $('#approvalActive');
        if (el && !el.hidden) el.scrollIntoView({ block: 'nearest' });
      }, 0);
    }

    if (s.question) {
      setRunState(true);
      setAgentActivity('waiting_question');
      showQuestion();
      setTimeout(() => {
        const el = $('#questionActive');
        if (el && !el.hidden) el.scrollIntoView({ block: 'nearest' });
      }, 0);
    }

    // 场景声明的文件页签：先静默打开，最后只激活其中一个。
    if (s.files) {
      s.files.forEach(path => openFileTab(path, true));
      if (s.activeFile) activateTab('file:' + s.activeFile);
    }

    // 上滚 / 未读场景：等布局完成后把消息区滚到中段并亮出 Jump to latest。
    if (s.jump) {
      setTimeout(() => {
        const el = $('#chatScroll');
        el.scrollTop = Math.max(0, el.scrollHeight - el.clientHeight - 120);
        setJumpState(true, s.jump);
      }, 0);
    } else {
      setJumpState(false, 0);
    }

    // 项目浮层场景：布局完成后点一次触发按钮，展开「Recent」工作区列表。
    if (name === 'project') {
      setTimeout(() => $('#projectBtn').click(), 0);
    }

    $$('.scene-btn').forEach(b => b.classList.toggle('on', b.dataset.scene === name));
  }

  /* ---------- Review scene switcher ---------- */
  $$('.scene-btn').forEach(b => b.addEventListener('click', () => applyScene(b.dataset.scene)));
