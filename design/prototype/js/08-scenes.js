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

    showLeft(s.left || 'ws');
    setLeftEmpty(s.leftEmpty || null);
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
    modelPop.hidden = true;

    if (name === 'empty') {
      sbText.textContent = 'Ready · no messages yet';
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

    // 场景声明的文件页签：先静默打开，最后只激活其中一个。
    if (s.files) {
      s.files.forEach(path => openFileTab(path, true));
      if (s.activeFile) activateTab('file:' + s.activeFile);
    }

    $$('.scene-btn').forEach(b => b.classList.toggle('on', b.dataset.scene === name));
  }

  /* ---------- Review scene switcher ---------- */
  $$('.scene-btn').forEach(b => b.addEventListener('click', () => applyScene(b.dataset.scene)));
