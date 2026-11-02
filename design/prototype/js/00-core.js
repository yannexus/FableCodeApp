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
    empty: $('#threadEmpty')
  };
  const sendBtn = $('#sendBtn');
  const stopBtn = $('#stopBtn');
  const composerHint = $('#composerHint');
  const composerInput = $('#composerInput');
  const headDot = $('#headDot');
  const headState = $('#headState');
  const tbDot = $('#tbDot');
  const tbSession = $('#tbSession');
  const sbDot = $('#sbDot');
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
    long:       { size: '1440 × 900 target', thread: 'long',     mode: 'idle',    right: false, drawer: null,       settings: false, permission: false, session: 'Permission round-trip' },
    running:    { size: '1440 × 900 target', thread: 'running',  mode: 'running', right: false, drawer: 'activity', settings: false, permission: false, session: 'Refactor cancel flow' },
    permission: { size: '1440 × 900 target', thread: 'running',  mode: 'waiting', right: false, drawer: 'activity', settings: false, permission: true,  session: 'Refactor cancel flow', approval: 'standard' },
    'permission-custom': { size: '1440 × 900 target', thread: 'running', mode: 'waiting', right: false, drawer: 'activity', settings: false, permission: true, session: 'Refactor cancel flow', approval: 'custom' },
    'permission-none':   { size: '1440 × 900 target', thread: 'running', mode: 'waiting', right: false, drawer: 'activity', settings: false, permission: true, session: 'Refactor cancel flow', approval: 'none' },
    'perm-open':         { size: '1440 × 900 target', thread: 'standard', mode: 'idle', right: false, drawer: null, settings: false, permission: false, session: 'Refactor cancel flow', permMode: 'all' },
    'perm-plan':         { size: '1440 × 900 target', thread: 'standard', mode: 'idle', right: false, drawer: null, settings: false, permission: false, session: 'Refactor cancel flow', permMode: 'plan' },
    failed:     { size: '1440 × 900 target', thread: 'failed',   mode: 'error',   right: false, drawer: 'logs',     settings: false, permission: false, session: 'Refactor cancel flow', failed: true },
    git:        { size: '1440 × 900 target', thread: 'standard', mode: 'idle',    right: true,  drawer: 'logs',     settings: false, permission: false, session: 'Refactor cancel flow' },
    'git-clean':  { size: '1440 × 900 target', thread: 'standard', mode: 'idle',  right: true,  drawer: null,       settings: false, permission: false, session: 'Refactor cancel flow', gitState: 'clean' },
    'git-norepo': { size: '1440 × 900 target', thread: 'standard', mode: 'idle',  right: true,  drawer: null,       settings: false, permission: false, session: 'Refactor cancel flow', gitState: 'norepo' },
    tabs:       { size: '1440 × 900 target', thread: 'standard', mode: 'idle',    right: false, drawer: null,       settings: false, permission: false, session: 'Refactor cancel flow',
                  files: [
                    'src/main/java/com/fablecode/acp/AcpClient.java',
                    'src/main/java/com/fablecode/ui/ChatPanel.java',
                    'src/main/resources/i18n/messages_en.properties'
                  ],
                  activeFile: 'src/main/java/com/fablecode/acp/AcpClient.java' },
    settings:   { size: '1440 × 900 target', thread: 'standard', mode: 'idle',    right: false, drawer: null,       settings: true,  permission: false, session: 'Refactor cancel flow', pane: 'agents' },
    'settings-logging': { size: '1440 × 900 target', thread: 'standard', mode: 'idle', right: false, drawer: null, settings: true, permission: false, session: 'Refactor cancel flow', pane: 'logging' },
    'settings-about':   { size: '1440 × 900 target', thread: 'standard', mode: 'idle', right: false, drawer: null, settings: true, permission: false, session: 'Refactor cancel flow', pane: 'about' },
    'settings-readonly': { size: '1440 × 900 target', thread: 'standard', mode: 'idle', right: false, drawer: null, settings: true,  permission: false, session: 'Refactor cancel flow', agentsState: 'readonly' },
    'settings-dirty':    { size: '1440 × 900 target', thread: 'standard', mode: 'idle', right: false, drawer: null, settings: true,  permission: false, session: 'Refactor cancel flow', agentsState: 'dirty' },
    'settings-invalid':  { size: '1440 × 900 target', thread: 'standard', mode: 'idle', right: false, drawer: null, settings: true,  permission: false, session: 'Refactor cancel flow', agentsState: 'invalid' },
    'settings-empty':    { size: '1440 × 900 target', thread: 'standard', mode: 'idle', right: false, drawer: null, settings: true,  permission: false, session: 'Refactor cancel flow', agentsState: 'empty' }
  };
