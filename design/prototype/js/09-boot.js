/* ============================================================
   外部点击 / Esc 关闭、启动入口
   由 design/ui-prototype.html 的内联脚本拆出；按文件名顺序加载，
   共享同一全局词法作用域（经典脚本，非 module）。
   ============================================================ */

  /* ---------- Dismiss on outside click / Escape ---------- */
  document.addEventListener('click', e => {
    if (!e.target.closest('#projectPop') && !e.target.closest('#projectBtn')) $('#projectPop').hidden = true;
    if (!e.target.closest('#branchPop') && !e.target.closest('#branchBar')) $('#branchPop').hidden = true;
    if (!e.target.closest('#sessionDetailsPop') && !e.target.closest('#detailsBtn')) $('#sessionDetailsPop').hidden = true;
    if (!e.target.closest('#agentPop') && !e.target.closest('#agentChip')) $('#agentPop').hidden = true;
    if (!e.target.closest('#permPop') && !e.target.closest('#permChip')) $('#permPop').hidden = true;
    if (!e.target.closest('#modelPop') && !e.target.closest('#modelChip')) $('#modelPop').hidden = true;
  });

  document.addEventListener('keydown', e => {
    if (e.key !== 'Escape') return;
    closeAllModals();
    $('#projectPop').hidden = true;
    $('#branchPop').hidden = true;
    $('#sessionDetailsPop').hidden = true;
    $('#agentPop').hidden = true;
    $('#permPop').hidden = true;
    $('#branchSearch').value = '';
  });

  /* 初始场景：支持用 URL hash 直接打开某个评审场景（如 ...#settings-readonly），
     便于逐个状态截图评审，也便于自动化核对。 */
  (function () {
    const hash = (location.hash || '').replace('#', '');
    applyScene(SCENES[hash] ? hash : 'standard');
    // 顶层暴露一个切换入口，供外部脚本与本页场景按钮共用（IIFE 内的函数外部访问不到）。
    window.applyScene = applyScene;
  })();
