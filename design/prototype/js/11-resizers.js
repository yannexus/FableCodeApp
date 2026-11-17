/* ============================================================
   工作台面板 / 抽屉尺寸调节（原型交互，不持久化）
   ------------------------------------------------------------
   范围来自 UI_DESIGN §3.2：
     左面板 256（220–360）、右面板 288（240–400）、抽屉 200（140–320，
     且 ≤ 中央区高度 35%、消息区 ≥200、输入器可见）。
   面板宽度还受中央区约束：宽屏以 480 为目标，窄窗硬底 320；动态上限为
   「可用宽 - 另一侧宽 - 硬底」，但不会低于该面板的最小值。抽屉上限同时取 320、35% 和「消息区 + 输入器」余量。

   交互：拖动 / 方向键（Shift 加速）/ Home 或双击复位。命中带默认透明，
   hover / focus-visible / 拖动时才显示 1px 强调线，所以默认截图不位移。
   和表格列宽一样不写 localStorage：原型是视觉基线，评审截图要从同一状态出发。
   ============================================================ */
(function () {
  const workbench = document.querySelector('.workbench');
  const center = document.querySelector('.center');
  const leftPanel = document.getElementById('leftPanel');
  const rightPanel = document.getElementById('rightPanel');
  const drawer = document.getElementById('drawer');
  const leftHandle = document.getElementById('leftResizer');
  const rightHandle = document.getElementById('rightResizer');
  const drawerHandle = document.getElementById('drawerResizer');
  if (!workbench || !center || !leftPanel || !rightPanel || !drawer ||
      !leftHandle || !rightHandle || !drawerHandle) return;

  const LEFT = { min: 220, max: 360, def: 256 };
  const RIGHT = { min: 240, max: 400, def: 288 };
  const DRAWER = { min: 140, max: 320, def: 200 };
  const CENTER_MIN = 320;  // 窄窗口硬底（960 场景两侧同时展开）；宽屏仍以 §3.2 的 480 为目标
  const CHAT_MIN = 200;    // §3.2：抽屉不得把消息区压到 200 以下

  const clamp = (v, lo, hi) => Math.min(Math.max(v, lo), hi);
  const shown = el => !el.classList.contains('collapsed');
  const widthOf = el => shown(el) ? el.getBoundingClientRect().width : 0;
  const panelOf = kind => kind === 'left' ? leftPanel : rightPanel;
  const configOf = kind => kind === 'left' ? LEFT : RIGHT;

  /* 工作台宽度扣掉左右两条活动栏（各 44，与标题栏关闭按钮同宽）。 */
  const freeWidth = () => workbench.clientWidth - 88; // 2 × 44

  function maxPanel(kind) {
    const cfg = configOf(kind);
    const other = kind === 'left' ? widthOf(rightPanel) : widthOf(leftPanel);
    return Math.max(cfg.min, Math.min(cfg.max, freeWidth() - other - CENTER_MIN));
  }

  function maxDrawer() {
    const composer = center.querySelector('.composer-wrap');
    const composerHeight = composer ? composer.getBoundingClientRect().height : 0;
    const thirtyFive = Math.floor(center.clientHeight * 0.35);
    const leavesChat = center.clientHeight - composerHeight - CHAT_MIN;
    return Math.max(DRAWER.min, Math.min(DRAWER.max, thirtyFive, leavesChat));
  }

  function setPanel(kind, width) {
    const cfg = configOf(kind);
    panelOf(kind).style.width = Math.round(clamp(width, cfg.min, maxPanel(kind))) + 'px';
    sync();
  }

  function setDrawerHeight(height) {
    drawer.style.height = Math.round(clamp(height, DRAWER.min, maxDrawer())) + 'px';
    sync();
  }

  function sync() {
    const lw = Math.round(widthOf(leftPanel));
    const rw = Math.round(widthOf(rightPanel));
    leftHandle.setAttribute('aria-valuemin', String(LEFT.min));
    leftHandle.setAttribute('aria-valuemax', String(Math.round(maxPanel('left'))));
    leftHandle.setAttribute('aria-valuenow', String(lw));
    rightHandle.setAttribute('aria-valuemin', String(RIGHT.min));
    rightHandle.setAttribute('aria-valuemax', String(Math.round(maxPanel('right'))));
    rightHandle.setAttribute('aria-valuenow', String(rw));
    drawerHandle.setAttribute('aria-valuemin', String(DRAWER.min));
    drawerHandle.setAttribute('aria-valuemax', String(Math.round(maxDrawer())));
    drawerHandle.setAttribute('aria-valuenow', String(Math.round(drawer.getBoundingClientRect().height)));
  }

  /* 场景切换 / 开合面板会改变可用宽；夹一次现有宽度，保证不超动态上限。 */
  function clampPanels() {
    if (shown(leftPanel)) setPanel('left', widthOf(leftPanel));
    if (shown(rightPanel)) setPanel('right', widthOf(rightPanel));
  }

  function attachResizer(handle, kind) {
    const horizontal = kind !== 'drawer';
    const unit = () => kind === 'left' || kind === 'right' ? configOf(kind) : DRAWER;
    let drag = null;

    handle.addEventListener('pointerdown', e => {
      if (e.button !== 0) return;
      e.preventDefault();
      drag = {
        startX: e.clientX,
        startY: e.clientY,
        startSize: horizontal ? widthOf(panelOf(kind)) : drawer.getBoundingClientRect().height
      };
      handle.setPointerCapture(e.pointerId);
      handle.classList.add('is-resizing');
      document.body.classList.add(horizontal ? 'is-resizing-panel' : 'is-resizing-drawer');
    });

    handle.addEventListener('pointermove', e => {
      if (!drag) return;
      if (horizontal) {
        const delta = e.clientX - drag.startX;
        setPanel(kind, drag.startSize + (kind === 'left' ? delta : -delta));
      } else {
        setDrawerHeight(drag.startSize - (e.clientY - drag.startY));
      }
    });

    const endDrag = () => {
      if (!drag) return;
      drag = null;
      handle.classList.remove('is-resizing');
      document.body.classList.remove('is-resizing-panel', 'is-resizing-drawer');
      sync();
    };
    handle.addEventListener('pointerup', endDrag);
    handle.addEventListener('pointercancel', endDrag);
    handle.addEventListener('lostpointercapture', endDrag);

    handle.addEventListener('dblclick', e => {
      e.preventDefault();
      if (horizontal) setPanel(kind, unit().def);
      else setDrawerHeight(DRAWER.def);
    });

    handle.addEventListener('keydown', e => {
      const step = e.shiftKey ? 48 : 16;
      if (e.key === 'Home') {
        e.preventDefault();
        if (horizontal) setPanel(kind, unit().def);
        else setDrawerHeight(DRAWER.def);
        return;
      }
      if (horizontal && (e.key === 'ArrowLeft' || e.key === 'ArrowRight')) {
        e.preventDefault();
        const dir = e.key === 'ArrowRight' ? 1 : -1;
        const next = widthOf(panelOf(kind)) + (kind === 'left' ? dir : -dir) * step;
        setPanel(kind, next);
      } else if (!horizontal && (e.key === 'ArrowUp' || e.key === 'ArrowDown')) {
        e.preventDefault();
        const next = drawer.getBoundingClientRect().height + (e.key === 'ArrowUp' ? step : -step);
        setDrawerHeight(next);
      }
    });
  }

  attachResizer(leftHandle, 'left');
  attachResizer(rightHandle, 'right');
  attachResizer(drawerHandle, 'drawer');

  /* 点击后下一帧再夹：场景切换 / 面板开合都在 click 或 boot 里同步完成。 */
  document.addEventListener('click', () => requestAnimationFrame(() => {
    clampPanels();
    sync();
  }));
  window.addEventListener('resize', () => {
    clampPanels();
    sync();
  });

  clampPanels();
  sync();
})();
