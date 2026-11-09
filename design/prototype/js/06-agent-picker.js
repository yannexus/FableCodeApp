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

  agentChip.addEventListener('click', e => {
    e.stopPropagation();
    if (agentChip.disabled) return;
    agentPop.hidden = !agentPop.hidden;
    // 同 permChip / modelChip：三个浮层共用一个锚点，互斥展开。
    if (!agentPop.hidden) {
      agentPop.style.left = agentChip.offsetLeft + "px";
      permPop.hidden = true; modelPop.hidden = true;
    }
  });

  agentPop.addEventListener('click', e => {
    const item = e.target.closest('.pop-item');
    if (!item) return;
    agentPop.hidden = true;
    if (item.dataset.manageAgents !== undefined) {
      openSettings();
      showSettingsPane('agents');
      return;
    }
    if (item.dataset.agent) applyAgent(item.dataset.agent);
  });

/* ---------- Permission mode picker (§7.3：会话级权限档位) ----------
   与 Agent 选择器同一套规则：运行中 / 等待审批 / 取消中不可改（进程已起，档位属于会话）。
   档位列表来自 Agent 声明的模式；这里用 data-mode 承载 modeId，切换只回传这个 ID，
   不按名称猜语义。 */
const permChip = $('#permChip');
const permPop = $('#permPop');

/**
 * 应用权限档位：同步芯片文案、图标与警示色，并勾选对应条目。
 *
 * @param {string} mode 档位 id（回传给 Agent 的 modeId）
 */
function applyPermMode(mode) {
  const item = $(`.pop-item[data-mode="${mode}"]`, permPop);
  if (!item) return;
  const kind = item.dataset.kind || 'guarded';
  $('#permChipName').textContent = item.querySelector('.pi-t').textContent;
  const chipIcon = permChip.querySelector('svg use');
  const itemIcon = item.querySelector('.pi-ic use').getAttribute('href');
  if (chipIcon) chipIcon.setAttribute('href', itemIcon);
  const chipState = kind === 'open' ? 'is-allow-all' : 'is-guarded';
  permChip.className = 'btn btn-chip ' + chipState;
  $$('.pop-item', permPop).forEach(other => {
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
  /* 全放行时徽章换成警示文案：用户下次看到输入器就知道现在不会弹审批。 */
  $('#permFoot').textContent = kind === 'open'
    ? 'Nothing will prompt in this session. Switch back before running unfamiliar commands.'
    : 'Modes are provided by the agent. Changing the mode applies to the rest of this session.';
}

permChip.addEventListener('click', e => {
  e.stopPropagation();
  if (permChip.disabled) return;
  permPop.hidden = !permPop.hidden;
  // 三个浮层锚在输入器同一角落，同时展开会叠在一起，开一个就收另外两个。
  if (!permPop.hidden) {
    permPop.style.left = permChip.offsetLeft + "px";
    agentPop.hidden = true; modelPop.hidden = true;
  }
});

permPop.addEventListener('click', e => {
  const item = e.target.closest('.pop-item');
  if (!item) return;
  permPop.hidden = true;
  applyPermMode(item.dataset.mode);
});


/* ---------- Model picker（§6：与 Agent / 权限档位共用 .btn-chip 与 popover 形态） ----------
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

modelChip.addEventListener('click', e => {
  e.stopPropagation();
  if (modelChip.disabled) return;
  modelPop.hidden = !modelPop.hidden;
  if (!modelPop.hidden) {
    // 三个浮层共用一个锚点规则：按各自芯片 offsetLeft 对齐，避免换顺序后偏到最左边。
    modelPop.style.left = modelChip.offsetLeft + "px";
    agentPop.hidden = true;
    permPop.hidden = true;
  }
});

modelPop.addEventListener('click', e => {
  const item = e.target.closest('.pop-item');
  if (!item) return;
  modelPop.hidden = true;
  if (item.dataset.model) applyModel(item.dataset.model);
});
