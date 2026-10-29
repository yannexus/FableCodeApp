/* ============================================================
   会话详情浮层、工具行展开、错误块（§6/§10）
   由 design/ui-prototype.html 的内联脚本拆出；按文件名顺序加载，
   共享同一全局词法作用域（经典脚本，非 module）。
   ============================================================ */

  /* ---------- Session details popover (§6: 技术 ID 只在详情里) ---------- */
  $('#detailsBtn').addEventListener('click', e => {
    e.stopPropagation();
    $('#sessionDetailsPop').hidden = !$('#sessionDetailsPop').hidden;
  });

  /* ---------- Tool activity rows: 展开查看详情 (§10) ---------- */
  $$('.tool-row.expandable').forEach(row => {
    const line = row.querySelector('.tool-line');
    const detail = row.querySelector('.tool-detail');
    if (!line || !detail) return;
    line.addEventListener('click', () => {
      detail.hidden = !detail.hidden;
      const chevron = line.querySelector('.tw use');
      if (chevron) chevron.setAttribute('href', detail.hidden ? '#i-chevron-right' : '#i-chevron-down');
    });
  });

  /* ---------- Error block (§10.1): 展开技术详情 / 跳到日志 ---------- */
  const errorDetail = $('#errorDetail');
  const errorToggle = $('#errorDetailsToggle');
  if (errorToggle && errorDetail) {
    errorToggle.addEventListener('click', () => {
      errorDetail.hidden = !errorDetail.hidden;
      errorToggle.textContent = errorDetail.hidden ? 'Show details' : 'Hide details';
    });
  }
  $$('[data-open-logs]').forEach(b => b.addEventListener('click', () => setDrawer('logs')));
