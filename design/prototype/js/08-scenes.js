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

    showChat();
    setThread(s.thread);
    setComposer(s.mode);
    setStatus(s.mode);
    tbSession.textContent = s.session;
    $('#sessionTitle').textContent = s.session;

    showLeft('ws');
    setPanelRight(!!s.right);
    setDrawer(s.drawer || null);
    setGitState(s.gitState || null);
    $('#logWarn').hidden = !s.failed;
    $('#sessionDetailsPop').hidden = true;
    refreshLogs();

    resetApproval();
    setRunState(false);
    applyPermMode(s.permMode || 'edits');
    permPop.hidden = true;

    if (name === 'empty') {
      sbText.textContent = 'Ready · no messages yet';
    }

    if (s.settings) {
      openSettings();
      if (s.pane) showSettingsPane(s.pane);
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

    $$('.scene-btn').forEach(b => b.classList.toggle('on', b.dataset.scene === name));
  }

  /* ---------- Review scene switcher ---------- */
  $$('.scene-btn').forEach(b => b.addEventListener('click', () => applyScene(b.dataset.scene)));
