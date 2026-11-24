/* ============================================================
   共享工具、DOM 引用、会话级状态与场景表数据
   由 design/ui-prototype.html 的内联脚本拆出；按文件名顺序加载，
   共享同一全局词法作用域（经典脚本，非 module）。
   ============================================================ */

  const $ = (s, r = document) => r.querySelector(s);
  const $$ = (s, r = document) => Array.from(r.querySelectorAll(s));

  const body = document.body;
  const chatView = $('#chatView');
  const settingsView = $('#settingsView');
  const leftPanel = $('#leftPanel');
  const rightPanel = $('#rightPanel');
  const drawer = $('#drawer');
  const wsView = $('#wsView');
  const sessionsView = $('#sessionsView');
  const threads = {
    standard: $('#threadStandard'),
    long: $('#threadLong'),
    running: $('#threadRunning'),
    failed: $('#threadFailed'),
    notes: $('#threadNotes'),
    empty: $('#threadEmpty')
  };
  const sendBtn = $('#sendBtn');
  const stopBtn = $('#stopBtn');
  const composerHint = $('#composerHint');
  const composerInput = $('#composerInput');
  const headDot = $('#headDot');
  const tbDot = $('#tbDot');
  const tbSession = $('#tbSession');
  const sbText = $('#sbText');
  const sceneSize = $('#sceneSize');

  let currentScene = 'standard';
  let currentMode = 'idle';

  const SCENES = {
    standard:   { size: '1440 × 900 target', thread: 'standard', mode: 'idle',    right: false, drawer: null,       settings: false, permission: false, session: 'Refactor cancel flow' },
    small:      { size: '960 × 640',         thread: 'standard', mode: 'idle',    right: false, drawer: null,       settings: false, permission: false, session: 'Refactor cancel flow', small: true },
    empty:      { size: '1440 × 900 target', thread: 'empty',    mode: 'idle',    right: false, drawer: null,       settings: false, permission: false, session: 'New session' },
    'no-project':  { size: '1440 × 900 target', thread: 'empty',  mode: 'idle',    right: false, drawer: null,       settings: false, permission: false, session: 'New session', leftEmpty: 'workspace' },
    'no-sessions': { size: '1440 × 900 target', thread: 'empty',  mode: 'idle',    right: false, drawer: null,       settings: false, permission: false, session: 'New session', left: 'sessions', leftEmpty: 'sessions' },
    project:    { size: '1440 × 900 target', thread: 'standard', mode: 'idle',    right: false, drawer: null,       settings: false, permission: false, session: 'Refactor cancel flow' },
    long:       { size: '1440 × 900 target', thread: 'long',     mode: 'idle',    right: false, drawer: null,       settings: false, permission: false, session: 'Permission round-trip' },
    running:    { size: '1440 × 900 target', thread: 'running',  mode: 'running', right: false, drawer: 'output', settings: false, permission: false, session: 'Refactor cancel flow', activity: 'running_tool', tool: 'Running...' },
    jump:       { size: '1440 × 900 target', thread: 'running',  mode: 'running', right: false, drawer: 'output', settings: false, permission: false, session: 'Refactor cancel flow', jump: 2, activity: 'running_tool', tool: 'Running...' },
    permission: { size: '1440 × 900 target', thread: 'running',  mode: 'waiting', right: false, drawer: 'output', settings: false, permission: true,  session: 'Refactor cancel flow', approval: 'standard' },
    'permission-custom': { size: '1440 × 900 target', thread: 'running', mode: 'waiting', right: false, drawer: 'output', settings: false, permission: true, session: 'Refactor cancel flow', approval: 'custom' },
    'permission-none':   { size: '1440 × 900 target', thread: 'running', mode: 'waiting', right: false, drawer: 'output', settings: false, permission: true, session: 'Refactor cancel flow', approval: 'none' },
    question:   { size: '1440 × 900 target', thread: 'running', mode: 'waiting', right: false, drawer: 'output', settings: false, permission: false, question: true, session: 'Refactor cancel flow' },
    'mode-build':        { size: '1440 × 900 target', thread: 'standard', mode: 'idle', right: false, drawer: null, settings: false, permission: false, session: 'Refactor cancel flow', agentMode: 'build' },
    'mode-plan':         { size: '1440 × 900 target', thread: 'standard', mode: 'idle', right: false, drawer: null, settings: false, permission: false, session: 'Refactor cancel flow', agentMode: 'plan' },
    failed:     { size: '1440 × 900 target', thread: 'failed',   mode: 'error',   right: false, drawer: 'logs',     settings: false, permission: false, session: 'Refactor cancel flow', failed: true },
    thinking:   { size: '1440 × 900 target', thread: 'standard', mode: 'running', right: false, drawer: null,       settings: false, permission: false, session: 'Refactor cancel flow', activity: 'thinking', thought: 'The failing case is in the cancel path; checking the guard before editing.' },
    notes:      { size: '1440 × 900 target', thread: 'notes',    mode: 'idle',    right: false, drawer: null,       settings: false, permission: false, session: 'Refactor cancel flow' },
    git:        { size: '1440 × 900 target', thread: 'standard', mode: 'idle',    right: true,  drawer: 'logs',     settings: false, permission: false, session: 'Refactor cancel flow' },
    'git-clean':  { size: '1440 × 900 target', thread: 'standard', mode: 'idle',  right: true,  drawer: null,       settings: false, permission: false, session: 'Refactor cancel flow', gitState: 'clean' },
    'git-norepo': { size: '1440 × 900 target', thread: 'standard', mode: 'idle',  right: true,  drawer: null,       settings: false, permission: false, session: 'Refactor cancel flow', gitState: 'norepo' },
    'branch-error': { size: '1440 × 900 target', thread: 'standard', mode: 'idle', right: false, drawer: null,      settings: false, permission: false, session: 'Refactor cancel flow', branchError: 'Could not switch to branch release/0.1: The repository changed. Refresh and select the branch again.' },
    tabs:       { size: '1440 × 900 target', thread: 'standard', mode: 'idle',    right: false, drawer: null,       settings: false, permission: false, session: 'Refactor cancel flow',
                  files: [
                    'src/main/java/com/fablecode/acp/AcpClient.java',
                    'src/main/java/com/fablecode/ui/ChatPanel.java',
                    'src/main/resources/i18n/messages_en.properties'
                  ],
                  activeFile: 'src/main/java/com/fablecode/acp/AcpClient.java' },
    settings:   { size: '1440 × 900 target', thread: 'standard', mode: 'idle',    right: false, drawer: null,       settings: true,  permission: false, session: 'Refactor cancel flow', pane: 'agents' },
    'settings-logging': { size: '1440 × 900 target', thread: 'standard', mode: 'idle', right: false, drawer: null, settings: true, permission: false, session: 'Refactor cancel flow', pane: 'logging' },
    'settings-git':     { size: '1440 × 900 target', thread: 'standard', mode: 'idle', right: false, drawer: null, settings: true, permission: false, session: 'Refactor cancel flow', pane: 'git' },
    'settings-about':   { size: '1440 × 900 target', thread: 'standard', mode: 'idle', right: false, drawer: null, settings: true, permission: false, session: 'Refactor cancel flow', pane: 'about' },
    'settings-readonly': { size: '1440 × 900 target', thread: 'standard', mode: 'idle', right: false, drawer: null, settings: true,  permission: false, session: 'Refactor cancel flow', agentsState: 'readonly' },
    'settings-dirty':    { size: '1440 × 900 target', thread: 'standard', mode: 'idle', right: false, drawer: null, settings: true,  permission: false, session: 'Refactor cancel flow', agentsState: 'dirty' },
    'settings-invalid':  { size: '1440 × 900 target', thread: 'standard', mode: 'idle', right: false, drawer: null, settings: true,  permission: false, session: 'Refactor cancel flow', agentsState: 'invalid' },
    'settings-empty':    { size: '1440 × 900 target', thread: 'standard', mode: 'idle', right: false, drawer: null, settings: true,  permission: false, session: 'Refactor cancel flow', agentsState: 'empty' },
    'settings-check-ok':  { size: '1440 × 900 target', thread: 'standard', mode: 'idle', right: false, drawer: null, settings: true,  permission: false, session: 'Refactor cancel flow', agentsState: 'check-ok' },
    'settings-check-fail':{ size: '1440 × 900 target', thread: 'standard', mode: 'idle', right: false, drawer: null, settings: true,  permission: false, session: 'Refactor cancel flow', agentsState: 'check-fail' }
  };

/* ============================================================
   浮层组件（对应 Java 侧 ui/components/FPopover，2026-11-10 同步）
   ------------------------------------------------------------
   「触发按钮 + 面板」是一个组件：attach(trigger, pop, {placement, group, beforeShow})
   把展开方向、位置、互斥、开关、键盘导航收在一处。调用点不再写 hidden = !hidden、
   不再手算 offsetLeft / top、不再各自注册「点外部关闭」。

   与 JavaFX 版的两处差异（DOM 语义不同，观感一致）：
   - JavaFX 的 DropShadow 会放大节点可命中区域（实测卡片 346 高、命中区 379 高），
     会把阴影撑到触发按钮上吃掉点击，所以必须拆到 mouseTransparent 的独立层；
     CSS box-shadow 不参与命中测试，可直接挂在 .popover 上，无需拆层。
   - JavaFX 浮层窗口抢焦点后，Windows 会把后续点击判给 popup、触发按钮收不到；
     DOM 是同一文档、没有窗口焦点问题，分支搜索框仍可直接聚焦。
     相同点是「当前行不靠真焦点」：用 .is-active 高亮 + 场景级键盘导航。
   ============================================================ */
const Popover = (() => {
  const GAP = 4;                       // 卡片与锚点的纵向间距（Java 侧 SHOW_GAP）
  const ABOVE = 'above', BELOW = 'below';
  const entries = [];
  let active = null;
  let observer = null;

  /**
   * 把面板绑到触发按钮。
   *
   * @param {Element} trigger 触发按钮
   * @param {Element} pop     面板（会被移到窗口根节点）
   * @param {object}  options placement / group / beforeShow / onShow
   * @returns {object|null} 绑定记录
   */
  function attach(trigger, pop, options = {}) {
    if (!trigger || !pop) return null;
    const entry = {
      trigger, pop,
      placement: options.placement || BELOW,
      group: options.group || null,
      beforeShow: options.beforeShow || null,
      onShow: options.onShow || null,
      activeIndex: 0,
      atPoint: null
    };
    // 场景内浮层：挂到窗口根节点，不再依赖各自祖先的 position / overflow。
    // 对应 Java 侧「FPopover 挂到窗口根 Pane，收起即摘掉」。
    if (pop.parentNode !== document.body) document.body.appendChild(pop);
    entries.push(entry);
    trigger.setAttribute('aria-expanded', 'false');
    trigger.addEventListener('click', e => {
      e.stopPropagation();
      if (trigger.disabled) return;
      toggle(entry);                 // 再点一次收起，逻辑只在组件里
    });
    pop.addEventListener('click', e => e.stopPropagation());
    pop.addEventListener('mouseover', e => {
      const item = e.target.closest('.pop-item, .bp-item, .tm-item');
      if (!item || active !== entry) return;
      const list = itemList(entry);
      const index = list.indexOf(item);
      if (index >= 0) markActive(entry, index);
    });
    return entry;
  }

  /** 可用菜单行（当前行高亮的候选）。 */
  function itemList(entry) {
    return Array.from(entry.pop.querySelectorAll('.pop-item, .bp-item, .tm-item'))
      .filter(el => !el.hidden && !el.classList.contains('is-disabled'));
  }

  /** 只高亮一行，不 requestFocus()（见文件头说明）。 */
  function markActive(entry, index) {
    const list = itemList(entry);
    list.forEach(el => el.classList.remove('is-active'));
    if (!list.length) return;
    entry.activeIndex = (index + list.length) % list.length;
    list[entry.activeIndex].classList.add('is-active');
  }

  function clearActive(entry) {
    itemList(entry).forEach(el => el.classList.remove('is-active'));
    entry.activeIndex = 0;
  }

  /**
   * 展开（point 非空时按屏幕坐标定位，用于右键菜单）。
   */
  function show(entry, point) {
    if (!entry) return;
    entries.forEach(other => {
      if (other === entry || other.pop.hidden) return;
      const sameGroup = entry.group && other.group === entry.group;
      // 同组必互斥；任一方没分组时也收起，避免两个来源的浮层叠在一起。
      if (sameGroup || !other.group || !entry.group) close(other);
    });
    if (entry.beforeShow) entry.beforeShow();
    entry.atPoint = point || null;
    entry.pop.hidden = false;
    // 摘掉 [hidden] 后强制一次同步布局：否则紧接着量 getBoundingClientRect()
    // 有可能还是 0×0，按 0 高度算出的 top 会被夹到窗口底部，卡片跳到芯片下方。
    void entry.pop.offsetHeight;
    entry.trigger.setAttribute('aria-expanded', 'true');
    active = entry;
    place(entry);
    markActive(entry, 0);
    if (entry.onShow) entry.onShow();
    // 首帧文本排版未定稿（Java 侧实测高度差 28px，间距会从 4 漂到 32）
    // → 连着两帧按定稿尺寸再摆，期间浏览器不会绘制中间态。
    requestAnimationFrame(() => {
      if (active !== entry) return;
      place(entry);
      requestAnimationFrame(() => { if (active === entry) place(entry); });
    });
    startFollow(entry);
  }

  function close(entry) {
    if (!entry) return;
    // 不能因 pop 已经 hidden 就提前 return：外部代码可能直接写过 hidden = true，
    // 那样 aria-expanded / .is-active / active 指针 / 跟随监听都会残留，
    // 键盘导航还会作用在已经隐藏的面板上。收起必须是幂等的状态归零。
    entry.pop.hidden = true;
    entry.trigger.setAttribute('aria-expanded', 'false');
    clearActive(entry);
    if (active === entry) { active = null; stopFollow(); }
  }

  /** 收起指定面板（菜单项被选中后调用）。 */
  function hide(pop) {
    const entry = entries.find(e => e.pop === pop);
    if (entry) close(entry);
    else if (pop) pop.hidden = true;   // 尚未 attach 时的兜底（脚本加载早期）
  }
  function toggle(entry) { if (entry) entry.pop.hidden ? show(entry) : close(entry); }
  function closeAll() { entries.slice().forEach(close); }
  function isOpen(pop) { const e = entries.find(x => x.pop === pop); return !!e && !e.pop.hidden; }

  /** 在屏幕坐标处展开（右键菜单）。 */
  function openAt(pop, x, y, placement) {
    const entry = entries.find(e => e.pop === pop);
    if (!entry) return;
    if (placement) entry.placement = placement;
    show(entry, { x, y });
  }

  /**
   * 唯一的定位实现：卡片左缘与锚点左缘对齐、纵向 4px；
   * 首选方向放不下就翻到另一侧，再夹进窗口。
   */
  function place(entry) {
    const pop = entry.pop;
    // 必须量 getBoundingClientRect()：offsetWidth/Height 会四舍五入成整数，
    // 而卡片真实高度常带 .5（两行描述 + 行高），用整数反推 top 会多出 0.5px，
    // 间距就从 4 变成 4.5。对应 Java 侧「量 card.localToScene(layoutBounds)，
    // 不能用窗口尺寸反推」。
    const size = pop.getBoundingClientRect();
    const w = size.width, h = size.height;
    // 布局没定稿就别写坐标（否则会把卡片夹到屏幕边），交给下一帧
    if (w <= 0 || h <= 0) return;
    let left, anchorTop, anchorBottom;
    if (entry.atPoint) {
      left = entry.atPoint.x;
      anchorTop = anchorBottom = entry.atPoint.y;
    } else {
      const r = entry.trigger.getBoundingClientRect();
      left = r.left; anchorTop = r.top; anchorBottom = r.bottom;
    }
    let top = entry.placement === ABOVE ? anchorTop - GAP - h : anchorBottom + GAP;
    if (entry.placement === ABOVE && top < 0) top = anchorBottom + GAP;
    else if (entry.placement === BELOW && top + h > window.innerHeight) top = anchorTop - GAP - h;
    left = Math.max(0, Math.min(left, window.innerWidth - w));
    top = Math.max(0, Math.min(top, window.innerHeight - h));
    pop.style.position = 'fixed';
    // 不取整：锚点 rect 常带 .5，round 之后卡片底边会离锚点 4.5px
    pop.style.left = left + 'px';
    pop.style.top = top + 'px';
    pop.style.right = 'auto';
    pop.style.bottom = 'auto';
  }

  /** 跟着锚点走：窗口缩放、输入器长高、侧栏折叠都不会让卡片脱离锚点。 */
  function startFollow(entry) {
    stopFollow();
    if (window.ResizeObserver) {
      observer = new ResizeObserver(() => { if (active === entry) place(entry); });
      observer.observe(entry.trigger);
      observer.observe(document.body);
    }
  }
  function stopFollow() {
    if (observer) { observer.disconnect(); observer = null; }
  }

  window.addEventListener('resize', () => { if (active) place(active); });
  window.addEventListener('scroll', () => { if (active) place(active); }, true);

  /** 点外部关闭：触发按钮与面板内部都已 stopPropagation，不会走到这里。 */
  document.addEventListener('click', () => { if (active) closeAll(); });

  /** 键盘导航挂在场景上，浮层自己不持有焦点。 */
  document.addEventListener('keydown', e => {
    if (!active) return;
    if (e.key === 'Escape') { close(active); return; }
    const list = itemList(active);
    if (!list.length) return;
    let next = null;
    if (e.key === 'ArrowDown') next = active.activeIndex + 1;
    else if (e.key === 'ArrowUp') next = active.activeIndex - 1;
    else if (e.key === 'Home') next = 0;
    else if (e.key === 'End') next = list.length - 1;
    else if (e.key === 'Enter' || e.key === ' ') {
      // 别把主窗口里的输入 / 按钮操作吃掉
      const focus = document.activeElement;
      if (focus && focus.closest('input, textarea')) return;
      list[active.activeIndex].click();
      e.preventDefault();
      return;
    }
    if (next !== null) { markActive(active, next); e.preventDefault(); }
  });

  return { ABOVE, BELOW, GAP, version: 4, attach, show, hide, closeAll, isOpen, openAt };
})();
