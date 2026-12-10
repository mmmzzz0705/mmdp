<script setup>
import { nextTick, ref } from 'vue'
import { aiApi } from '@/api'

const SESSION_KEY = 'hmdp_ai_session'
const LOCATION_KEY = 'hmdp_ai_location'
const WELCOME = '你好，我是点评小助手 🐈\n可以帮你找店、查优惠券、看附近有什么，直接说需求就行。'
const TOOL_LABELS = {
  list_shop_types: '分类',
  search_shops: '商户',
  list_shops_by_type: '分类商户',
  get_shop_detail: '商户详情',
  nearby_shops: '附近商户',
  recommend_by_taste: '口味匹配',
  list_vouchers: '优惠券',
  claim_voucher: '领券',
  search_blogs: '探店笔记'
}

const open = ref(false)
const input = ref('')
const sending = ref(false)
const messages = ref([])
const bodyRef = ref(null)
const inputRef = ref(null)

let cachedLocation = null
try {
  cachedLocation = JSON.parse(localStorage.getItem(LOCATION_KEY) || 'null')
} catch {
  cachedLocation = null
}

function getSession() {
  let s = localStorage.getItem(SESSION_KEY)
  if (!s) {
    s = 'web_' + Date.now() + '_' + Math.random().toString(36).slice(2, 8)
    localStorage.setItem(SESSION_KEY, s)
  }
  return s
}

/** 浏览器定位：缓存结果，最多等 3 秒；拒绝授权或超时则返回 null，不阻塞对话 */
function getLocation() {
  if (cachedLocation) return Promise.resolve(cachedLocation)
  if (!navigator.geolocation) return Promise.resolve(null)
  return new Promise((resolve) => {
    let settled = false
    const timer = setTimeout(() => finish(null), 3000)
    function finish(loc) {
      if (settled) return
      settled = true
      clearTimeout(timer)
      cachedLocation = loc
      if (loc) {
        try {
          localStorage.setItem(LOCATION_KEY, JSON.stringify(loc))
        } catch {
          // localStorage 不可用时忽略，定位仍随本次请求带上
        }
      }
      resolve(loc)
    }
    navigator.geolocation.getCurrentPosition(
      (pos) => finish({ lng: pos.coords.longitude, lat: pos.coords.latitude }),
      () => finish(null),
      { enableHighAccuracy: false, timeout: 3000, maximumAge: 600000 }
    )
  })
}

async function scrollBottom() {
  await nextTick()
  if (bodyRef.value) bodyRef.value.scrollTop = bodyRef.value.scrollHeight
}

function toggle() {
  open.value = !open.value
  if (open.value) {
    if (!messages.value.length) messages.value.push({ role: 'bot', text: WELCOME })
    getLocation() // 提前预热定位，首次提问不必等授权弹窗
    scrollBottom()
    nextTick(() => inputRef.value && inputRef.value.focus())
  }
}

async function send() {
  const text = input.value.trim()
  if (!text || sending.value) return
  sending.value = true
  input.value = ''
  messages.value.push({ role: 'user', text })
  const reply = { role: 'bot', text: '正在查询…', typing: true }
  messages.value.push(reply)
  scrollBottom()
  try {
    const location = cachedLocation || await getLocation()
    let acc = ''
    let started = false
    await aiApi.chatStream({
      message: text,
      sessionId: getSession(),
      location,
      onEvent: (ev) => {
        if (ev.session_id) localStorage.setItem(SESSION_KEY, ev.session_id)
        if (ev.delta) {
          if (!started) {
            reply.text = ''
            started = true
          }
          acc += ev.delta
          reply.text = acc
          scrollBottom()
        } else if (ev.tool && !started) {
          reply.text = `正在查询${TOOL_LABELS[ev.tool] || '数据'}…`
        } else if (ev.error) {
          if (!started) {
            reply.text = ''
            started = true
          }
          acc += `\n${ev.error}`
          reply.text = acc
        }
      }
    })
    if (!acc) reply.text = '抱歉，没有拿到回复，请重试。'
  } catch (e) {
    reply.text = e.message || 'AI 助手暂时不可用，请稍后再试。'
  } finally {
    reply.typing = false
    sending.value = false
    scrollBottom()
  }
}
</script>

<template>
  <div class="ai">
    <transition name="pop">
      <div v-show="open" class="panel">
        <div class="head">
          <div>
            <strong>点评小助手</strong>
            <span class="tag">AI</span>
          </div>
          <button class="close" @click="open = false">×</button>
        </div>
        <div ref="bodyRef" class="body">
          <div v-for="(m, i) in messages" :key="i" class="msg" :class="m.role">
            <div class="bubble" :class="{ typing: m.typing }">{{ m.text }}</div>
          </div>
        </div>
        <div class="foot">
          <textarea
            ref="inputRef"
            v-model="input"
            rows="1"
            placeholder="想吃点什么？比如「附近有什么火锅」"
            @keydown.enter.exact.prevent="send"
          />
          <el-button type="primary" :disabled="sending" @click="send">发送</el-button>
        </div>
      </div>
    </transition>

    <button class="fab" title="点评小助手" @click="toggle">
      <el-icon><ChatDotRound /></el-icon>
    </button>
  </div>
</template>

<style scoped>
.fab {
  position: fixed;
  right: 26px;
  bottom: 26px;
  width: 54px;
  height: 54px;
  border-radius: 50%;
  border: none;
  cursor: pointer;
  color: #fff;
  font-size: 24px;
  display: flex;
  align-items: center;
  justify-content: center;
  background: linear-gradient(135deg, var(--brand), #ff9a5c);
  box-shadow: 0 10px 26px rgba(255, 102, 51, 0.42);
  transition: transform 0.18s ease;
  z-index: 900;
}
.fab:hover { transform: scale(1.07); }

.panel {
  position: fixed;
  right: 26px;
  bottom: 94px;
  width: 380px;
  height: 552px;
  max-height: calc(100vh - 140px);
  background: #fff;
  border-radius: 16px;
  box-shadow: var(--shadow-float);
  display: flex;
  flex-direction: column;
  overflow: hidden;
  z-index: 901;
  border: 1px solid var(--border);
}
.head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 14px 16px;
  background: linear-gradient(135deg, var(--brand), #ff8f5c);
  color: #fff;
}
.head strong { font-size: 15px; }
.tag {
  margin-left: 8px;
  font-size: 11px;
  padding: 1px 6px;
  border-radius: 6px;
  background: rgba(255, 255, 255, 0.25);
}
.close {
  background: none;
  border: none;
  color: #fff;
  font-size: 22px;
  line-height: 1;
  cursor: pointer;
}
.body {
  flex: 1;
  overflow-y: auto;
  padding: 14px;
  background: #f7f8fa;
}
.msg {
  display: flex;
  margin-bottom: 12px;
}
.msg.user { justify-content: flex-end; }
.bubble {
  max-width: 78%;
  padding: 9px 12px;
  border-radius: 12px;
  font-size: 13px;
  line-height: 1.65;
  white-space: pre-wrap;
  word-break: break-word;
}
.msg.bot .bubble {
  background: #fff;
  border: 1px solid var(--border);
  border-top-left-radius: 3px;
  color: var(--text-1);
}
.msg.user .bubble {
  background: var(--brand);
  color: #fff;
  border-top-right-radius: 3px;
}
.typing { color: var(--text-3); }
.foot {
  display: flex;
  gap: 8px;
  padding: 10px;
  border-top: 1px solid var(--border);
}
.foot textarea {
  flex: 1;
  resize: none;
  border: 1px solid var(--border);
  border-radius: 10px;
  padding: 8px 12px;
  font-size: 13px;
  font-family: inherit;
  outline: none;
  max-height: 76px;
}
.foot textarea:focus { border-color: var(--brand); }

.pop-enter-active, .pop-leave-active { transition: opacity 0.16s ease, transform 0.16s ease; }
.pop-enter-from, .pop-leave-to { opacity: 0; transform: translateY(10px) scale(0.98); }

@media (max-width: 480px) {
  .panel { right: 10px; left: 10px; width: auto; bottom: 86px; }
}
</style>
