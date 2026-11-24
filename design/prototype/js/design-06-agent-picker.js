/* ============================================================
   会话级 Agent 选择器（§6.3）
   由 design/ui-prototype.html 的内联脚本拆出；按文件名顺序加载，
   共享同一全局词法作用域（经典脚本，非 module）。
   ============================================================ */

  /* ---------- Composer agent picker (§6.3：会话级 Agent) ---------- */
  const agentChip = $('#agentChip');
  const agentPop = $('#agentPop');

  function applyAgent(name) {
    $('#agentChipName').textContent = name;
    $('#headAgent').textContent = name;
    $('#tbAgentName').textContent = name;
    $('#detailsAgent').textContent = name + ' 1.4.2';
    $$('#agentPop .pop-item[data-agent]').forEach(item => {
      const on = item.dataset.agent === name;
      item.classList.toggle('on', on);
      const existing = item.querySelector('.check');
      if (on && !existing) {
        const svg = document.createElementNS('http://www.w3.org/2000/svg', 'svg');
        svg.setAttribute('class', 'ic check');
        svg.innerHTML = '<use href="#i-check"></use>';
        item.appendChild(svg);
      } else if (!on && existing) {
        existing.remove();
      }
    });
  }

  agentPop.addEventListener('click', e => {
    const item = e.target.closest('.pop-item');
    if (!item) return;
    Popover.hide(agentPop);
    if (item.dataset.manageAgents !== undefined) {
      openSettings();
      showSettingsPane('agents');
      return;
    }
    if (item.dataset.agent) applyAgent(item.dataset.agent);
  });

/* ---------- Agent mode picker (§7.3：会话级 Agent 模式) ----------
   与 Agent 选择器同一套规则：运行中 / 等待审批 / 取消中不可改。
   列表来自 Agent 声明的模式；这里用 data-mode 承载 modeId，切换只回传这个 ID，
   不按名称猜语义。 */
const modeChip = $('#modeChip');
const modePop = $('#modePop');

/**
 * 模拟 Agent 确认模式后同步芯片与勾选，不推断权限或风险语义。
 *
 * @param {string} mode Agent 模式 ID
 */
function applyAgentMode(mode) {
  const item = $(`.pop-item[data-mode="${mode}"]`, modePop);
  if (!item) return;
  $('#modeChipName').textContent = item.querySelector('.pi-t').textContent;
  $$('.pop-item', modePop).forEach(other => {
    other.classList.toggle('on', other === item);
    const existing = other.querySelector('.pi-check');
    if (other === item && !existing) {
      const svg = document.createElementNS('http://www.w3.org/2000/svg', 'svg');
      svg.setAttribute('class', 'ic pi-check');
      svg.innerHTML = '<use href="#i-check"></use>';
      other.appendChild(svg);
    } else if (other !== item && existing) {
      existing.remove();
    }
  });
}

modePop.addEventListener('click', e => {
  const item = e.target.closest('.pop-item');
  if (!item) return;
  Popover.hide(modePop);
  applyAgentMode(item.dataset.mode);
});


/* ---------- Model picker（§6：与 Agent / 模式共用 .btn-chip 与 popover 形态） ----------
   模型列表来自 Agent 声明的 configOptions；这里用 data-model 承载 id，切换只回传 id，
   不按名称猜语义。运行中不可改，与 Agent 选择器同一约束。 */
const modelChip = $('#modelChip');
const modelPop = $('#modelPop');

/**
 * 应用模型选择：同步芯片文案并勾选对应条目。
 *
 * @param {string} model 模型 id
 */
function applyModel(model) {
  $('#modelChipName').textContent = model;
  $$('#modelPop .pop-item[data-model]').forEach(item => {
    const on = item.dataset.model === model;
    item.classList.toggle('on', on);
    const existing = item.querySelector('.check');
    if (on && !existing) {
      const svg = document.createElementNS('http://www.w3.org/2000/svg', 'svg');
      svg.setAttribute('class', 'ic check');
      svg.innerHTML = '<use href="#i-check"></use>';
      item.appendChild(svg);
    } else if (!on && existing) {
      existing.remove();
    }
  });
}

modelPop.addEventListener('click', e => {
  const item = e.target.closest('.pop-item');
  if (!item) return;
  Popover.hide(modelPop);
  if (item.dataset.model) applyModel(item.dataset.model);
});

/* ---------- Effort picker（§7.3.1：由 Agent 为当前模型声明） ----------
   档位值保持 Agent 原文（low / high / max / default）；这里用 data-effort 承载 value，
   切换只回传该值。模型切换后列表可能整体消失，真实实现必须以 Agent 返回为准。 */
const effortChip = $('#effortChip');
const effortPop = $('#effortPop');

/**
 * 应用思考强度选择：同步芯片文案并勾选对应条目。
 *
 * @param {string} value 档位值
 */
function applyEffort(value) {
  const item = $(`.pop-item[data-effort="${value}"]`, effortPop);
  if (!item) return;
  $('#effortChipName').textContent = item.querySelector('span').textContent;
  $$('.pop-item', effortPop).forEach(other => {
    other.classList.toggle('on', other === item);
    const existing = other.querySelector('.check');
    if (other === item && !existing) {
      const svg = document.createElementNS('http://www.w3.org/2000/svg', 'svg');
      svg.setAttribute('class', 'ic check');
      svg.innerHTML = '<use href="#i-check"></use>';
      other.appendChild(svg);
    } else if (other !== item && existing) {
      existing.remove();
    }
  });
}

effortPop.addEventListener('click', e => {
  const item = e.target.closest('.pop-item');
  if (!item) return;
  Popover.hide(effortPop);
  if (item.dataset.effort) applyEffort(item.dataset.effort);
});

/* ---------- 统一绑定（对应 Java 侧 FPopover.attach） ----------
   四个芯片都从**正上方**展开、卡片左缘与芯片左缘对齐、同组互斥；
   点一下展开、再点一下收起，位置/开关/键盘全在 design-00-core.js 的 Popover 里，
   调用点不再写 hidden = !hidden，也不再手算 offsetLeft。 */
Popover.attach(agentChip, agentPop, { placement: Popover.ABOVE, group: 'composer' });
Popover.attach(modelChip, modelPop, { placement: Popover.ABOVE, group: 'composer' });
Popover.attach(effortChip, effortPop, { placement: Popover.ABOVE, group: 'composer' });
Popover.attach(modeChip, modePop, { placement: Popover.ABOVE, group: 'composer' });
