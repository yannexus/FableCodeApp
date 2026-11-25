/* ============================================================
   权限审批：选项渲染、决策结果（§7.2）
   由 design/ui-prototype.html 的内联脚本拆出；按文件名顺序加载，
   共享同一全局词法作用域（经典脚本，非 module）。
   ============================================================ */

  function resetApproval() {
    $('#approvalActive').hidden = true;
    $('#approvalResult').hidden = true;
  }

  function showApproval() {
    $('#approvalActive').hidden = false;
    $('#approvalResult').hidden = true;
  }

  /* ---------- Permission options (§7.2：展示协议实际返回的 options，保留 optionId) ---------- */
  const APPROVAL_PRESETS = {
    standard: [
      { optionId: 'reject_once', label: 'Reject', kind: 'reject' },
      { optionId: 'allow_always', label: 'Always allow', kind: 'allow-always' },
      { optionId: 'allow_once', label: 'Allow once', kind: 'allow-once', primary: true }
    ],
    // Agent 返回了应用不认识的选项：按原始名称原样展示，optionId 照旧保留，不翻译、不推断安全性。
    custom: [
      { optionId: 'reject_once', label: 'Reject', kind: 'reject' },
      { optionId: 'allow_always', label: 'Always allow', kind: 'allow-always' },
      { optionId: 'allow_for_folder', label: 'Allow for this folder', kind: 'unknown' },
      { optionId: 'allow_once', label: 'Allow once', kind: 'allow-once', primary: true }
    ],
    // 无有效选项：只能取消，不虚构批准 / 拒绝。
    none: []
  };

  const DECISION_RESULT = {
    'allow-once':   { title: 'Allowed once',      icon: '#i-check-circle', neutral: false, status: 'running', run: 'Running' },
    'allow-always': { title: 'Always allowed',    icon: '#i-check-circle', neutral: true,  status: 'running', run: 'Running' },
    'reject':       { title: 'Rejected',          icon: '#i-x',            neutral: true,  status: 'idle',    run: 'Rejected' },
    'cancel':       { title: 'Request cancelled', icon: '#i-x',            neutral: true,  status: 'idle',    run: 'Cancelled' }
  };

  let approvalOptions = [];

  /**
   * 渲染审批选项：只画协议给出的项，主行动由 option 自己声明（不是按位置猜）。
   *
   * @param {Array} list 选项列表（optionId / label / kind / primary）
   */
  function renderApprovalOptions(list) {
    approvalOptions = list || [];
    const box = $('#approvalOptions');
    box.innerHTML = '';
    const note = $('#approvalNoteText');
    if (note) {
      note.innerHTML = approvalOptions.length
        ? 'This command runs in your workspace. <b>Allow once</b> approves only this request; <b>Always allow</b> applies to this tool for the rest of the session.'
        : 'The agent returned no options, so this request can only be cancelled. Nothing is executed.';
    }
    // 无选项时操作行只留 Cancel；说明已由上方的 note 给出，不再重复第二句。
    if (!approvalOptions.length) return;
    approvalOptions.forEach(option => {
      const btn = document.createElement('button');
      btn.className = 'btn' + (option.primary ? ' btn-primary' : '');
      btn.dataset.decision = 'option';
      btn.dataset.optionId = option.optionId;
      btn.textContent = option.label;
      box.appendChild(btn);
    });
  }

  function resolveApproval(decision, optionId) {
    const option = approvalOptions.find(item => item.optionId === optionId);
    const kind = decision === 'cancel' ? 'cancel' : (option ? option.kind : 'cancel');
    const d = DECISION_RESULT[kind] || DECISION_RESULT.cancel;
    $('#approvalActive').hidden = true;
    const res = $('#approvalResult');
    res.className = 'approval-result' + (d.neutral ? ' neutral' : '');
    res.hidden = false;
    $('#approvalResultTitle').textContent = d.title;
    // 结果行只写「哪个请求」，决定的语义已经由标题表达，不重复一次选项名。
    $('#approvalResultSub').textContent = 'run_command · mvn -q -DskipTests compile';
    $('#approvalResultIcon').classList.toggle('neutral', d.neutral);
    $('#approvalResultIcon').querySelector('use').setAttribute('href', d.icon);

    setRunState(false);
    if (d.run !== 'Running') {
      const st = $('#runState');
      st.className = 'state';
      const icon = $('#runStateIcon');
      icon.classList.remove('spin');
      icon.querySelector('use').setAttribute('href', '#i-x');
      $('#runStateText').textContent = d.run;

      const act = $('#actRunDur');
      if (act) act.textContent = d.run;
      const actStatus = $('#actRunStatus');
      if (actStatus) actStatus.className = 's';
      const actIcon = $('#actRunIcon');
      if (actIcon) {
        actIcon.classList.remove('spin');
        actIcon.querySelector('use').setAttribute('href', '#i-x');
      }
    }

    setStatus(d.status);
    setComposer(d.status === 'running' ? 'running' : 'idle');
  }

  /* ---------- Inline permission decisions (§7.2) ---------- */
  $('#approvalActive').addEventListener('click', e => {
    const button = e.target.closest('[data-decision]');
    if (!button) return;
    resolveApproval(button.dataset.decision, button.dataset.optionId);
  });
  /* 方向键在选项间移动；Enter 只激活已聚焦的按钮，Tab 顺序先 Cancel 再授权项。 */
  $('#approvalActive').addEventListener('keydown', e => {
    if (e.key !== 'ArrowLeft' && e.key !== 'ArrowRight') return;
    const options = $$('#approvalOptions .btn');
    const index = options.indexOf(document.activeElement);
    if (index < 0) return;
    e.preventDefault();
    const next = e.key === 'ArrowRight'
      ? Math.min(index + 1, options.length - 1)
      : Math.max(index - 1, 0);
    options[next].focus();
  });

  $('#jumpApproval').addEventListener('click', () => {
    const el = $('#approvalActive');
    if (el && !el.hidden) el.scrollIntoView({ block: 'center' });
  });

  /* ---------- Inline question（question 工具 / ACP elicitation） ---------- */
  function resetQuestion() {
    $('#questionActive').hidden = true;
    $('#questionResult').hidden = true;
  }

  function showQuestion() {
    $('#questionActive').hidden = false;
    $('#questionResult').hidden = true;
  }

  function resolveQuestion(decision) {
    const answered = decision === 'answer';
    $('#questionActive').hidden = true;
    const res = $('#questionResult');
    res.hidden = false;
    res.classList.toggle('neutral', !answered);
    $('#questionResultTitle').textContent = answered ? 'Answered' : 'Cancelled';
    const icon = $('#questionResultIcon');
    icon.classList.toggle('neutral', !answered);
    icon.querySelector('use').setAttribute('href', answered ? '#i-check-circle' : '#i-x');
    setRunState(false);
    setStatus(answered ? 'running' : 'idle');
    setComposer(answered ? 'running' : 'idle');
  }

  $('#questionActive').addEventListener('click', e => {
    const option = e.target.closest('[data-qoption]');
    if (option) {
      // 单选：radio 圆点互斥点亮（多选场景可按需改为 toggle）。
      $$('#questionActive [data-qoption]').forEach(b => b.querySelector('.radio-dot')?.classList.remove('on'));
      option.querySelector('.radio-dot')?.classList.add('on');
      return;
    }
    const button = e.target.closest('[data-qdecision]');
    if (button) resolveQuestion(button.dataset.qdecision);
  });
