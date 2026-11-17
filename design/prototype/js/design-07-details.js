/* ============================================================
   会话详情浮层、工具行展开、错误块（§6/§10）
   由 design/ui-prototype.html 的内联脚本拆出；按文件名顺序加载，
   共享同一全局词法作用域（经典脚本，非 module）。
   ============================================================ */

  /* ---------- Session details popover (§6: 技术 ID 只在详情里) ----------
     向下展开、左缘与 Details 按钮对齐、再点收起，全部由 Popover 组件负责。 */
  Popover.attach($('#detailsBtn'), $('#sessionDetailsPop'), { placement: Popover.BELOW });

  /* 连续工具组：原生 details 提供鼠标/键盘折叠，默认收起。 */
  $$('.tool-rows').forEach(rows => {
    const group = document.createElement('details');
    group.className = 'tool-group';
    const summary = document.createElement('summary');
    summary.className = 'tool-summary';
    summary.textContent = '';
    rows.before(group);
    group.append(summary, rows);
    summary.textContent = toolGroupCounts(group);
    new MutationObserver(() => renderStatus()).observe(rows, { childList: true, subtree: true });
    const message = group.closest('.msg');
    if (message && message.querySelector('.msg-body')?.children.length === 1) {
      message.querySelector('.msg-head')?.remove();
    }
  });

  /* 非详情参数固定单行；原始多行脚本保留在 detail，tooltip 可查看完整参数。 */
  $$('.tool-line .targ').forEach(arg => {
    arg.title = arg.textContent;
    arg.textContent = arg.textContent.replace(/(?:\r\n|[\r\n\t\u0085\u2028\u2029])+/g, ' ');
  });

  /* ---------- Tool activity rows: 展开查看详情 (§10) ---------- */
  $$('.tool-row.expandable').forEach(row => {
    const line = row.querySelector('.tool-line');
    const detail = row.querySelector('.tool-detail');
    if (!line || !detail) return;
    detail.hidden = true;
    line.addEventListener('click', () => {
      detail.hidden = !detail.hidden;
      const chevron = line.querySelector('.tw use');
      if (chevron) chevron.setAttribute('href', detail.hidden ? '#i-chevron-right' : '#i-chevron-down');
    });
  });

  /* ---------- Error block (§10.1): 跳到日志 ---------- */
  $$('[data-open-logs]').forEach(b => b.addEventListener('click', () => setDrawer('logs')));
