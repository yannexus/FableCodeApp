/* ============================================================
   外部点击 / Esc 关闭、启动入口
   由 design/ui-prototype.html 的内联脚本拆出；按文件名顺序加载，
   共享同一全局词法作用域（经典脚本，非 module）。
   ============================================================ */

  /* ---------- Dismiss on outside click / Escape ----------
     点外部关闭、Esc、↑↓/Home/End、再点触发按钮收起，全部由 design-00-core.js 的
     Popover 组件统一处理（对应 Java 侧 FPopover 的场景 MOUSE_PRESSED / KEY_PRESSED 过滤器）。
     这里只补「Esc 同时关弹窗」和分支搜索框的复位。 */
  document.addEventListener('keydown', e => {
    if (e.key !== 'Escape') return;
    closeAllModals();
    Popover.closeAll();
    $('#branchSearch').value = '';
  });

  /* 评审两张图（对应 Java 侧 -Dfablecode.shot 的 <scene>-dialog1.png）：
     ?view=main   主图：只保留「模态打开时内容区压暗」，子窗口不在主场景里
     ?view=dialog  默认：显示子窗口本体
     两者与 #<scene> 组合使用，例如 ...?view=main#settings-invalid。 */
  function setProtoView(view) {
    body.classList.toggle('proto-view-main', view === 'main');
  }
  window.setProtoView = setProtoView;
  setProtoView(new URLSearchParams(location.search).get('view') || 'dialog');

  /* 初始场景：支持用 URL hash 直接打开某个评审场景（如 ...#settings-readonly），
     便于逐个状态截图评审，也便于自动化核对。 */
  (function () {
    const hash = (location.hash || '').replace('#', '');
    applyScene(SCENES[hash] ? hash : 'standard');
    // 顶层暴露一个切换入口，供外部脚本与本页场景按钮共用（IIFE 内的函数外部访问不到）。
    window.applyScene = applyScene;
  })();
