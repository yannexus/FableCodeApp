/* ============================================================
   模态与确认框、复制反馈
   由 design/ui-prototype.html 的内联脚本拆出；按文件名顺序加载，
   共享同一全局词法作用域（经典脚本，非 module）。
   ============================================================ */

  function openModal(id) {
    const m = document.getElementById(id);
    if (m) m.classList.add('is-visible');
  }
  function closeModal(id) {
    const m = document.getElementById(id);
    if (m) m.classList.remove('is-visible');
  }
  function closeAllModals() {
    $$('.modal-layer').forEach(m => m.classList.remove('is-visible'));
  }
  function closePopovers() {
    $('#projectPop').hidden = true;
    $('#branchPop').hidden = true;
  }

  /* ---------- Branch bar + popover ---------- */
  $('#branchBar').addEventListener('click', e => {
    e.stopPropagation();
    $('#branchPop').hidden = !$('#branchPop').hidden;
    $('#projectPop').hidden = true;
    if (!$('#branchPop').hidden) setTimeout(() => $('#branchSearch').focus(), 0);
  });

  $('#branchSearch').addEventListener('input', e => {
    const q = e.target.value.trim().toLowerCase();
    let shown = 0;
    $$('#branchList .bp-item').forEach(it => {
      const match = it.dataset.branch.toLowerCase().includes(q);
      it.hidden = !match;
      if (match) shown++;
    });
    $('#branchEmpty').hidden = shown > 0;
  });

  $('#branchClear').addEventListener('click', () => {
    $('#branchSearch').value = '';
    $('#branchSearch').dispatchEvent(new Event('input'));
    $('#branchSearch').focus();
  });

  $$('#branchList .bp-item').forEach(it => it.addEventListener('click', () => {
    const current = it.classList.contains('on');
    $('#branchPop').hidden = true;
    if (current) return;
    openConfirm(it.dataset.branch);
  }));

  let confirmHandler = null;

  /**
   * 通用确认对话框：分支切换（§8.3）与删除 Agent（§9.2）共用同一套结构。
   *
   * @param {object} config title / sub / compare / note / extra / blocked / confirmLabel / onConfirm
   */
  function showConfirm(config) {
    $('#confirmTitle').textContent = config.title;
    $('#confirmSub').textContent = config.sub || '';
    const compare = $('#confirmCompare');
    compare.hidden = !config.compare;
    if (config.compare) $('#confirmTarget').textContent = config.compare.to;
    const dashNote = $('#confirmDashNote');
    dashNote.hidden = !config.note;
    if (config.note) dashNote.querySelector('span').innerHTML = config.note;
    const extra = $('#confirmExtraNote');
    extra.hidden = !config.extra;
    if (config.extra) $('#confirmExtraText').innerHTML = config.extra;
    $('#confirmRunning').hidden = !config.blocked;
    const action = $('#confirmAction');
    action.textContent = config.confirmLabel || 'Confirm';
    action.className = 'btn' + (config.danger ? ' btn-confirm-danger' : '');
    action.disabled = !!config.blocked;
    confirmHandler = config.onConfirm || null;
    openModal('confirmModal');
  }

  $('#confirmAction').addEventListener('click', () => {
    const handler = confirmHandler;
    confirmHandler = null;
    closeModal('confirmModal');
    if (handler) handler();
  });

  function openConfirm(target) {
    const running = currentScene === 'running' || currentScene === 'permission';
    showConfirm({
      title: 'Switch branch?',
      sub: 'The workspace has uncommitted changes.',
      compare: { to: target },
      note: '<b>3 uncommitted files.</b> Switching does not stash or commit them. They may carry over to the target branch.',
      blocked: running,
      confirmLabel: 'Switch branch'
    });
  }

  /* ---------- Modal close ---------- */
  $$('[data-close]').forEach(b => b.addEventListener('click', () => {
    const layer = b.closest('.modal-layer');
    if (layer) layer.classList.remove('is-visible');
  }));
  $$('.modal-layer').forEach(layer => layer.addEventListener('click', e => {
    if (e.target === layer) layer.classList.remove('is-visible');
  }));

  /* ---------- Copy feedback ---------- */
  $$('[data-copy]').forEach(btn => btn.addEventListener('click', () => {
    const label = btn.querySelector('span');
    if (!label) return;
    const old = label.textContent;
    label.textContent = 'Copied';
    setTimeout(() => { label.textContent = old; }, 1600);
  }));

  $$('[data-copy-icon]').forEach(btn => btn.addEventListener('click', () => {
    const old = btn.title;
    btn.title = 'Copied';
    setTimeout(() => { btn.title = old; }, 1600);
  }));
