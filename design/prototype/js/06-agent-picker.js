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
    // 同 permChip：两个浮层共用一个锚点，互斥展开。
    if (!agentPop.hidden) permPop.hidden = true;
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
  // 两个浮层锚在输入器同一角落，同时展开会叠在一起，开一个就收另一个。
  if (!permPop.hidden) agentPop.hidden = true;
});

permPop.addEventListener('click', e => {
  const item = e.target.closest('.pop-item');
  if (!item) return;
  permPop.hidden = true;
  applyPermMode(item.dataset.mode);
});

