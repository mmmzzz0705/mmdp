/* 点评小助手 —— 浮动聊天窗（原生 JS，无框架依赖） */
(function () {
  var API = '/api/ai/chat';
  var SESSION_KEY = 'hmdp_ai_session';
  var WELCOME = '你好，我是点评小助手 🐈\n可以帮你找店、查优惠券、看附近有什么，直接说需求就行。';

  function getSession() {
    var s = localStorage.getItem(SESSION_KEY);
    if (!s) {
      s = 'web_' + Date.now() + '_' + Math.random().toString(36).slice(2, 8);
      localStorage.setItem(SESSION_KEY, s);
    }
    return s;
  }

  var css = ''
    + '.ai-fab{position:fixed;right:24px;bottom:24px;width:56px;height:56px;border-radius:50%;'
    + 'background:linear-gradient(135deg,#ff6633,#ff8f66);color:#fff;border:none;cursor:pointer;'
    + 'box-shadow:0 6px 20px rgba(255,102,51,.4);font-size:24px;z-index:9998;display:flex;'
    + 'align-items:center;justify-content:center;transition:transform .2s}'
    + '.ai-fab:hover{transform:scale(1.08)}'
    + '.ai-panel{position:fixed;right:24px;bottom:92px;width:380px;height:560px;max-height:calc(100vh - 130px);'
    + 'background:#fff;border-radius:14px;box-shadow:0 12px 40px rgba(0,0,0,.18);z-index:9999;'
    + 'display:none;flex-direction:column;overflow:hidden;font-family:-apple-system,"PingFang SC","Microsoft YaHei",sans-serif}'
    + '.ai-panel.open{display:flex}'
    + '.ai-head{background:linear-gradient(135deg,#ff6633,#ff8f66);color:#fff;padding:14px 16px;'
    + 'display:flex;align-items:center;justify-content:space-between;font-size:15px;font-weight:600}'
    + '.ai-head small{font-weight:400;opacity:.85;font-size:12px;margin-left:6px}'
    + '.ai-close{background:none;border:none;color:#fff;font-size:20px;cursor:pointer;line-height:1;padding:0 4px}'
    + '.ai-body{flex:1;overflow-y:auto;padding:14px;background:#f7f7f8}'
    + '.ai-msg{display:flex;margin-bottom:12px;align-items:flex-start}'
    + '.ai-msg.user{justify-content:flex-end}'
    + '.ai-bubble{max-width:78%;padding:9px 12px;border-radius:10px;font-size:13px;line-height:1.6;'
    + 'white-space:pre-wrap;word-break:break-word}'
    + '.ai-msg.bot .ai-bubble{background:#fff;color:#333;border:1px solid #eee;border-top-left-radius:2px}'
    + '.ai-msg.user .ai-bubble{background:#ff6633;color:#fff;border-top-right-radius:2px}'
    + '.ai-typing{display:inline-block;color:#999;font-size:12px}'
    + '.ai-foot{border-top:1px solid #eee;padding:10px;display:flex;gap:8px;background:#fff}'
    + '.ai-input{flex:1;border:1px solid #e0e0e0;border-radius:20px;padding:9px 14px;font-size:13px;'
    + 'outline:none;resize:none;max-height:80px;font-family:inherit}'
    + '.ai-input:focus{border-color:#ff6633}'
    + '.ai-send{background:#ff6633;color:#fff;border:none;border-radius:20px;padding:0 18px;'
    + 'font-size:13px;cursor:pointer;white-space:nowrap}'
    + '.ai-send:disabled{background:#ffb599;cursor:not-allowed}'
    + '@media(max-width:480px){.ai-panel{right:8px;left:8px;width:auto;bottom:80px}}';

  var style = document.createElement('style');
  style.textContent = css;
  document.head.appendChild(style);

  var fab = document.createElement('button');
  fab.className = 'ai-fab';
  fab.title = '点评小助手';
  fab.textContent = '💬';

  var panel = document.createElement('div');
  panel.className = 'ai-panel';
  panel.innerHTML = ''
    + '<div class="ai-head"><span>点评小助手<small>AI</small></span><button class="ai-close">×</button></div>'
    + '<div class="ai-body"></div>'
    + '<div class="ai-foot">'
    + '<textarea class="ai-input" rows="1" placeholder="想吃点什么？比如「附近有什么火锅」"></textarea>'
    + '<button class="ai-send">发送</button>'
    + '</div>';

  document.body.appendChild(fab);
  document.body.appendChild(panel);

  var body = panel.querySelector('.ai-body');
  var input = panel.querySelector('.ai-input');
  var sendBtn = panel.querySelector('.ai-send');
  var sending = false;

  function addMsg(role, text) {
    var row = document.createElement('div');
    row.className = 'ai-msg ' + role;
    var bubble = document.createElement('div');
    bubble.className = 'ai-bubble';
    bubble.textContent = text;
    row.appendChild(bubble);
    body.appendChild(row);
    body.scrollTop = body.scrollHeight;
    return bubble;
  }

  function send() {
    var text = input.value.trim();
    if (!text || sending) return;
    sending = true;
    sendBtn.disabled = true;
    input.value = '';
    addMsg('user', text);
    var tip = addMsg('bot', '正在查询…');
    tip.classList.add('ai-typing');

    fetch(API, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ message: text, session_id: getSession() })
    })
      .then(function (r) { return r.json(); })
      .then(function (d) {
        tip.classList.remove('ai-typing');
        if (d && d.reply) {
          tip.textContent = d.reply;
        } else {
          tip.textContent = (d && d.errorMsg) || '抱歉，服务暂时不可用。';
        }
      })
      .catch(function () {
        tip.classList.remove('ai-typing');
        tip.textContent = '网络异常，请稍后再试。';
      })
      .finally(function () {
        sending = false;
        sendBtn.disabled = false;
        body.scrollTop = body.scrollHeight;
      });
  }

  fab.addEventListener('click', function () {
    panel.classList.toggle('open');
    if (panel.classList.contains('open')) {
      if (!body.children.length) addMsg('bot', WELCOME);
      input.focus();
    }
  });
  panel.querySelector('.ai-close').addEventListener('click', function () {
    panel.classList.remove('open');
  });
  sendBtn.addEventListener('click', send);
  input.addEventListener('keydown', function (e) {
    if (e.key === 'Enter' && !e.shiftKey) {
      e.preventDefault();
      send();
    }
  });
  input.addEventListener('input', function () {
    input.style.height = 'auto';
    input.style.height = Math.min(input.scrollHeight, 80) + 'px';
  });
})();
