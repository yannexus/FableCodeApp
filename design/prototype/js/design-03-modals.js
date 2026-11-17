/* ============================================================
   模态与确认框、复制反馈
   由 design/ui-prototype.html 的内联脚本拆出；按文件名顺序加载，
   共享同一全局词法作用域（经典脚本，非 module）。
   ============================================================ */

  function openModal(id) {
    const m = document.getElementById(id);
    if (!m) return;
    // 每次打开都回到 owner 居中：上一次拖走的位置不留到下一次
    // （对应 Java 侧 FxDialog 显示时复位卡片位置）。
    const modal = m.querySelector('.modal');
    if (modal) {
      modal.style.transform = '';
      modal.dataset.dx = '0';
      modal.dataset.dy = '0';
    }
    m.classList.add('is-visible');
  }
  function closeModal(id) {
    const m = document.getElementById(id);
    if (m) m.classList.remove('is-visible');
  }
  function closeAllModals() {
    $$('.modal-layer').forEach(m => m.classList.remove('is-visible'));
  }
  function closePopovers() {
    Popover.closeAll();
  }

  /* ---------- Branch bar + popover（统一绑定） ----------
     onShow 里聚焦搜索框：HTML 是同一文档，没有 JavaFX 那种「浮层窗口抢焦点后
     点击被系统吞掉」的问题，分支搜索仍可直接输入（见 design-00-core.js 差异说明）。 */
  Popover.attach($('#branchBar'), $('#branchPop'), {
    placement: Popover.BELOW,
    onShow: () => setTimeout(() => $('#branchSearch').focus(), 0)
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
    Popover.hide($('#branchPop'));
    $('#branchBar').focus();
    if (current) return;
    openConfirm(it.dataset.branch);
  }));

  /* 分支列表键盘：搜索框 ↓ 进入列表，↑/↓ 移动，Enter/Space 切换，Esc 关闭并归还焦点。 */
  const visibleBranchItems = () => $$('#branchList .bp-item').filter(it => !it.hidden);

  $('#branchSearch').addEventListener('keydown', e => {
    if (e.key === 'ArrowDown') {
      const first = visibleBranchItems()[0];
      if (first) { e.preventDefault(); first.focus(); }
    }
  });

  $$('#branchList .bp-item').forEach(it => it.addEventListener('keydown', e => {
    const items = visibleBranchItems();
    const index = items.indexOf(it);
    if (e.key === 'Enter' || e.key === ' ') {
      e.preventDefault();
      it.click();
    } else if (e.key === 'ArrowDown' || e.key === 'ArrowUp') {
      e.preventDefault();
      const next = items[index + (e.key === 'ArrowDown' ? 1 : -1)];
      if (next) next.focus();
    } else if (e.key === 'Escape') {
      e.preventDefault();
      Popover.hide($('#branchPop'));
      $('#branchBar').focus();
    }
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


  /* ---------- 子窗口标题栏拖动（对应 Java 侧 FxDialog 的可拖动窗口） ----------
     JavaFX 里拖动 / 关闭 / Alt+F4 全由 OS 窗口层负责；HTML 原型没有第二个窗口，
     用 pointer 事件模拟拖动。平移用 transform 而不是 left/top，
     免得破坏 .modal-layer 的 flex 居中；关闭按钮不参与拖动。 */
  $$('[data-window-drag]').forEach(bar => {
    const modal = bar.closest('.modal');
    if (!modal) return;
    let start = null;
    bar.addEventListener('pointerdown', e => {
      if (e.target.closest('button')) return;
      start = {
        x: e.clientX, y: e.clientY,
        dx: Number(modal.dataset.dx || 0), dy: Number(modal.dataset.dy || 0)
      };
      // 合成事件（自动化验收）没有有效 pointerId，捕获失败不影响拖动计算
      try { bar.setPointerCapture(e.pointerId); } catch (ignored) { /* noop */ }
    });
    bar.addEventListener('pointermove', e => {
      if (!start) return;
      const dx = start.dx + e.clientX - start.x;
      const dy = start.dy + e.clientY - start.y;
      modal.style.transform = 'translate(' + dx + 'px,' + dy + 'px)';
      modal.dataset.dx = dx;
      modal.dataset.dy = dy;
    });
    const stop = () => { start = null; };
    bar.addEventListener('pointerup', stop);
    bar.addEventListener('pointercancel', stop);
  });
