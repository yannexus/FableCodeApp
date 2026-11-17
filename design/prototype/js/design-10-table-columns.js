/* ============================================================
   Agents 表格列宽调节（原型交互，不持久化）
   ------------------------------------------------------------
   列宽唯一真源是 <colgroup> 里的 <col style="width:x%">；table-layout:fixed
   保证它真的生效。拖动表头把手时只在「当前列 + 相邻右列」之间重新分配百分比，
   两列之和恒定，因此表格总宽始终是 100%，不会撑破 .settings-inner。

   交互：拖拽 / 左右方向键（Shift 加速）/ 双击或 Home 复位整表。
   列宽刻意不写入 localStorage：原型是视觉基线，评审截图必须每次都从同一状态出发。
   本文件在 design-09-boot.js 之后加载，此时 DOM 与场景已初始化；场景切换不会重建
   colgroup 或 thead，因此拖动结果会保留到刷新为止。
   ============================================================ */
(function () {
  const table = document.getElementById('agentTable');
  if (!table) return;

  const cols = Array.from(table.querySelectorAll('colgroup col'));
  const handles = Array.from(table.querySelectorAll('.col-resizer'));
  const defaults = cols.map(col => parseFloat(col.style.width) || 0);
  const MIN = 8; // 百分比；840px 内容宽约 67px，够放表头文字

  const clamp = (v, lo, hi) => Math.min(Math.max(v, lo), hi);
  const widthOf = i => parseFloat(cols[i].style.width) || 0;

  /* 在相邻两列之间重新分配，保持两列总和不变。 */
  function setPair(i, a) {
    const total = widthOf(i) + widthOf(i + 1);
    const next = clamp(a, MIN, total - MIN);
    cols[i].style.width = next.toFixed(2) + '%';
    cols[i + 1].style.width = (total - next).toFixed(2) + '%';
    syncAria(i, next, total);
  }

  /* aria 值只由本文件写入：MIN 是常量、列宽是 colgroup，HTML 里不写死任何数值，
     避免两处数字不同步。total 缺省时按当前 colgroup 现算。 */
  function syncAria(i, width, total) {
    const handle = handles[i];
    if (!handle || i + 1 >= cols.length) return;
    const pair = total === undefined ? widthOf(i) + widthOf(i + 1) : total;
    handle.setAttribute('aria-valuemin', String(MIN));
    handle.setAttribute('aria-valuenow', String(Math.round(width === undefined ? widthOf(i) : width)));
    handle.setAttribute('aria-valuemax', String(Math.round(pair - MIN)));
  }

  function resetAll() {
    cols.forEach((col, i) => { col.style.width = defaults[i] + '%'; });
    handles.forEach((_, i) => syncAria(i));
  }

  /* 首屏对齐一次：静态 HTML 不写 aria 数值，这里补齐 */
  handles.forEach((_, i) => syncAria(i));

  let drag = null;

  handles.forEach((handle, i) => {
    if (i + 1 >= cols.length) return; // 最后一列没有右侧可分配的邻居
    const th = handle.closest('th');

    handle.addEventListener('pointerdown', e => {
      if (e.button !== 0) return;
      e.preventDefault();
      drag = {
        i,
        startX: e.clientX,
        startA: widthOf(i),
        total: widthOf(i) + widthOf(i + 1),
        tableWidth: table.getBoundingClientRect().width
      };
      handle.setPointerCapture(e.pointerId);
      th.classList.add('is-resizing');
      document.body.classList.add('is-col-resizing');
    });

    handle.addEventListener('pointermove', e => {
      if (!drag || drag.i !== i) return;
      const deltaPct = (e.clientX - drag.startX) / drag.tableWidth * 100;
      setPair(i, clamp(drag.startA + deltaPct, MIN, drag.total - MIN));
    });

    const endDrag = () => {
      if (!drag || drag.i !== i) return;
      drag = null;
      th.classList.remove('is-resizing');
      document.body.classList.remove('is-col-resizing');
    };
    handle.addEventListener('pointerup', endDrag);
    handle.addEventListener('pointercancel', endDrag);
    handle.addEventListener('lostpointercapture', endDrag);

    handle.addEventListener('dblclick', e => { e.preventDefault(); resetAll(); });

    handle.addEventListener('keydown', e => {
      const step = e.shiftKey ? 5 : 2;
      if (e.key === 'ArrowLeft' || e.key === 'ArrowRight') {
        e.preventDefault();
        const total = widthOf(i) + widthOf(i + 1);
        setPair(i, clamp(widthOf(i) + (e.key === 'ArrowRight' ? step : -step), MIN, total - MIN));
      } else if (e.key === 'Home') {
        e.preventDefault();
        resetAll();
      }
    });
  });

  /* 定宽列会截断长 URL：被截断的单元格给出原生 tooltip，动态新增的行也覆盖。 */
  table.addEventListener('pointerover', e => {
    const td = e.target.closest('td');
    if (td && !td.title && td.scrollWidth > td.clientWidth) td.title = td.textContent.trim();
  });
})();
