<script setup>
import { onBeforeUnmount, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElNotification } from 'element-plus'
import { authApi } from '@/api'
import { useUserStore } from '@/stores/user'

const route = useRoute()
const router = useRouter()
const store = useUserStore()

const tab = ref(route.query.tab === 'register' ? 'register' : 'login')
const loginMode = ref('password') // password | code

const loginFormRef = ref()
const registerFormRef = ref()
const loading = ref(false)
const agreed = ref(false)

const loginForm = reactive({ email: '', password: '', code: '' })
const registerForm = reactive({ email: '', code: '', password: '', confirm: '', nickName: '' })

const emailRule = {
  required: true,
  validator: (rule, value, cb) => {
    if (!value) return cb(new Error('请输入邮箱'))
    if (!/^[a-zA-Z0-9_-]+@[a-zA-Z0-9_-]+(\.[a-zA-Z0-9_-]+)+$/.test(value)) {
      return cb(new Error('邮箱格式不正确'))
    }
    cb()
  },
  trigger: 'blur'
}

const passwordRule = {
  required: true,
  validator: (rule, value, cb) => {
    if (!value) return cb(new Error('请输入密码'))
    if (!/^\w{4,32}$/.test(value)) return cb(new Error('密码为 4~32 位字母、数字或下划线'))
    cb()
  },
  trigger: 'blur'
}

const codeRule = {
  required: true,
  validator: (rule, value, cb) => {
    if (!value) return cb(new Error('请输入验证码'))
    if (!/^[a-zA-Z\d]{6}$/.test(value)) return cb(new Error('验证码为 6 位'))
    cb()
  },
  trigger: 'blur'
}

const loginRules = {
  email: [emailRule],
  password: [passwordRule],
  code: [codeRule]
}

const registerRules = {
  email: [emailRule],
  code: [codeRule],
  password: [passwordRule],
  confirm: [
    {
      required: true,
      validator: (rule, value, cb) => {
        if (!value) return cb(new Error('请再次输入密码'))
        if (value !== registerForm.password) return cb(new Error('两次输入的密码不一致'))
        cb()
      },
      trigger: 'blur'
    }
  ]
}

/* -------- 验证码倒计时 -------- */
const countdown = ref(0)
let timer = null
const sending = ref(false)
const sentTo = ref('')

function startCountdown() {
  countdown.value = 60
  timer = setInterval(() => {
    countdown.value -= 1
    if (countdown.value <= 0) clearInterval(timer)
  }, 1000)
}
onBeforeUnmount(() => timer && clearInterval(timer))

async function sendCode(formRef, formModel) {
  try {
    const valid = await formRef.validateField('email')
    if (valid === false) {
      ElMessage.warning('请先填写正确的邮箱')
      return
    }
  } catch (e) {
    ElMessage.warning('请先填写正确的邮箱')
    return
  }

  sending.value = true
  try {
    const data = await authApi.sendEmailCode(formModel.email)
    sentTo.value = formModel.email
    startCountdown()
    if (data && data.devCode) {
      formModel.code = data.devCode
      ElNotification({
        title: '开发模式',
        message: `验证码 ${data.devCode} 已自动填入（未配置邮箱授权码时不发真实邮件）`,
        type: 'info',
        duration: 6000
      })
    } else {
      ElMessage.success(`验证码已发送至 ${formModel.email}，请查收（含垃圾箱）`)
    }
  } catch (e) {
    ElMessage.error(e.message)
  } finally {
    sending.value = false
  }
}

/** 模板里 ref 会自动解包，所以在 script 里包一层再取 .value */
function sendLoginCode() {
  return sendCode(loginFormRef.value, loginForm)
}

function sendRegisterCode() {
  return sendCode(registerFormRef.value, registerForm)
}

function afterAuth(token) {
  store.setToken(token)
  store.fetchMe(true)
  ElMessage.success(tab.value === 'register' ? '注册成功，欢迎加入' : '登录成功')
  const redirect = route.query.redirect
  router.replace(redirect ? decodeURIComponent(redirect) : '/')
}

async function submitLogin() {
  try {
    await loginFormRef.value.validate()
  } catch (e) {
    return
  }
  loading.value = true
  try {
    const token =
      loginMode.value === 'password'
        ? await authApi.loginByPassword({ email: loginForm.email, password: loginForm.password })
        : await authApi.loginByEmail({ email: loginForm.email, code: loginForm.code })
    afterAuth(token)
  } catch (e) {
    ElMessage.error(e.message)
  } finally {
    loading.value = false
  }
}

async function submitRegister() {
  try {
    await registerFormRef.value.validate()
  } catch (e) {
    return
  }
  if (!agreed.value) {
    ElMessage.warning('请先阅读并同意用户服务协议与隐私政策')
    return
  }
  loading.value = true
  try {
    const token = await authApi.register({
      email: registerForm.email,
      code: registerForm.code,
      password: registerForm.password,
      nickName: registerForm.nickName || undefined
    })
    afterAuth(token)
  } catch (e) {
    ElMessage.error(e.message)
  } finally {
    loading.value = false
  }
}

function switchTab(name) {
  tab.value = name
  loginFormRef.value && loginFormRef.value.clearValidate()
  registerFormRef.value && registerFormRef.value.clearValidate()
}
</script>

<template>
  <div class="auth-page">
    <!-- 左侧品牌区 -->
    <aside class="brand">
      <div class="blob b1"></div>
      <div class="blob b2"></div>
      <div class="brand-inner">
        <router-link to="/" class="brand-logo">
          <span class="mark">点</span>
          <span>麦麦点评</span>
        </router-link>

        <h1>发现城市里<br />每一处好去处</h1>
        <p class="slogan">真实探店笔记、限时优惠券、AI 找店助手，一次登录全都有。</p>

        <ul class="features">
          <li>
            <el-icon><Location /></el-icon>
            <div><strong>附近好店</strong><span>按距离、人气、评分筛选</span></div>
          </li>
          <li>
            <el-icon><Ticket /></el-icon>
            <div><strong>限时秒杀</strong><span>Redis 原子扣减，抢到就是赚到</span></div>
          </li>
          <li>
            <el-icon><ChatDotRound /></el-icon>
            <div><strong>AI 小助手</strong><span>一句话帮你找到想吃的</span></div>
          </li>
        </ul>
      </div>
      <div class="brand-foot">© 2026 麦麦点评 · Spring Boot 4 + Vue 3</div>
    </aside>

    <!-- 右侧表单区 -->
    <main class="panel">
      <div class="panel-card">
        <div class="panel-head">
          <h2>{{ tab === 'login' ? '欢迎回来' : '创建账号' }}</h2>
          <p>{{ tab === 'login' ? '使用邮箱登录，继续探索城市好店' : '注册后即可发布笔记、领取优惠券' }}</p>
        </div>

        <div class="switch">
          <button :class="{ active: tab === 'login' }" @click="switchTab('login')">登录</button>
          <button :class="{ active: tab === 'register' }" @click="switchTab('register')">注册</button>
          <span class="indicator" :class="tab"></span>
        </div>

        <!-- 登录 -->
        <div v-show="tab === 'login'" class="form-wrap">
          <el-radio-group v-model="loginMode" class="mode">
            <el-radio-button value="password">密码登录</el-radio-button>
            <el-radio-button value="code">验证码登录</el-radio-button>
          </el-radio-group>

          <el-form
            ref="loginFormRef"
            :model="loginForm"
            :rules="loginRules"
            label-position="top"
            size="large"
            @submit.prevent="submitLogin"
          >
            <el-form-item prop="email" label="邮箱">
              <el-input v-model="loginForm.email" placeholder="you@example.com" clearable>
                <template #prefix><el-icon><Message /></el-icon></template>
              </el-input>
            </el-form-item>

            <el-form-item v-if="loginMode === 'password'" prop="password" label="密码">
              <el-input
                v-model="loginForm.password"
                type="password"
                placeholder="请输入密码"
                show-password
              >
                <template #prefix><el-icon><Lock /></el-icon></template>
              </el-input>
            </el-form-item>

            <el-form-item v-else prop="code" label="邮箱验证码">
              <div class="code-row">
                <el-input v-model="loginForm.code" placeholder="6 位验证码" maxlength="6">
                  <template #prefix><el-icon><Key /></el-icon></template>
                </el-input>
                <el-button
                  class="code-btn"
                  :disabled="countdown > 0 || sending"
                  @click="sendLoginCode"
                >
                  {{ countdown > 0 ? `${countdown}s 后重发` : '获取验证码' }}
                </el-button>
              </div>
            </el-form-item>

            <div v-if="sentTo && loginForm.email === sentTo" class="sent-hint">
              验证码已发送至 {{ sentTo }}，请查收（含垃圾箱）
            </div>

            <el-button
              type="primary"
              size="large"
              class="submit"
              :loading="loading"
              @click="submitLogin"
            >
              登录
            </el-button>
          </el-form>

          <p class="tip">还没有账号？<a @click="switchTab('register')">立即注册</a></p>
        </div>

        <!-- 注册 -->
        <div v-show="tab === 'register'" class="form-wrap">
          <el-form
            ref="registerFormRef"
            :model="registerForm"
            :rules="registerRules"
            label-position="top"
            size="large"
            @submit.prevent="submitRegister"
          >
            <el-form-item prop="email" label="邮箱">
              <el-input v-model="registerForm.email" placeholder="you@example.com" clearable>
                <template #prefix><el-icon><Message /></el-icon></template>
              </el-input>
            </el-form-item>

            <el-form-item prop="code" label="邮箱验证码">
              <div class="code-row">
                <el-input v-model="registerForm.code" placeholder="6 位验证码" maxlength="6">
                  <template #prefix><el-icon><Key /></el-icon></template>
                </el-input>
                <el-button
                  class="code-btn"
                  :disabled="countdown > 0 || sending"
                  @click="sendRegisterCode"
                >
                  {{ countdown > 0 ? `${countdown}s 后重发` : '获取验证码' }}
                </el-button>
              </div>
            </el-form-item>

            <div v-if="sentTo && registerForm.email === sentTo" class="sent-hint">
              验证码已发送至 {{ sentTo }}，请查收（含垃圾箱）
            </div>

            <div class="grid-2">
              <el-form-item prop="password" label="密码">
                <el-input
                  v-model="registerForm.password"
                  type="password"
                  placeholder="4~32 位"
                  show-password
                >
                  <template #prefix><el-icon><Lock /></el-icon></template>
                </el-input>
              </el-form-item>
              <el-form-item prop="confirm" label="确认密码">
                <el-input
                  v-model="registerForm.confirm"
                  type="password"
                  placeholder="再次输入"
                  show-password
                >
                  <template #prefix><el-icon><Lock /></el-icon></template>
                </el-input>
              </el-form-item>
            </div>

            <el-form-item label="昵称（可选）">
              <el-input v-model="registerForm.nickName" placeholder="不填则自动生成" maxlength="32">
                <template #prefix><el-icon><User /></el-icon></template>
              </el-input>
            </el-form-item>

            <el-checkbox v-model="agreed" class="agree">
              我已阅读并同意
              <a href="javascript:void(0)">《用户服务协议》</a>与
              <a href="javascript:void(0)">《隐私政策》</a>
            </el-checkbox>

            <el-button
              type="primary"
              size="large"
              class="submit"
              :loading="loading"
              @click="submitRegister"
            >
              注册并登录
            </el-button>
          </el-form>

          <p class="tip">已有账号？<a @click="switchTab('login')">直接登录</a></p>
        </div>
      </div>
    </main>
  </div>
</template>

<style scoped>
.auth-page {
  min-height: 100vh;
  display: grid;
  grid-template-columns: 1.05fr 1fr;
  background: #fff;
}

/* 品牌区 */
.brand {
  position: relative;
  overflow: hidden;
  color: #fff;
  background: linear-gradient(145deg, #ff6a37 0%, #ff8a4c 45%, #ff9f5f 100%);
  display: flex;
  flex-direction: column;
  padding: 42px 52px;
}
.blob {
  position: absolute;
  border-radius: 50%;
  filter: blur(2px);
  opacity: 0.22;
  background: #fff;
}
.b1 { width: 420px; height: 420px; right: -140px; top: -120px; }
.b2 { width: 300px; height: 300px; left: -100px; bottom: -90px; opacity: 0.14; }
.brand-inner { position: relative; z-index: 1; }
.brand-logo {
  display: inline-flex;
  align-items: center;
  gap: 10px;
  font-size: 17px;
  font-weight: 700;
}
.mark {
  width: 32px;
  height: 32px;
  border-radius: 10px;
  background: rgba(255, 255, 255, 0.22);
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 17px;
}
.brand h1 {
  margin: 64px 0 16px;
  font-size: 42px;
  line-height: 1.22;
  letter-spacing: -0.5px;
  font-weight: 800;
}
.slogan {
  margin: 0 0 40px;
  font-size: 15px;
  line-height: 1.7;
  max-width: 380px;
  color: rgba(255, 255, 255, 0.88);
}
.features {
  list-style: none;
  padding: 0;
  margin: 0;
  display: flex;
  flex-direction: column;
  gap: 18px;
}
.features li {
  display: flex;
  gap: 12px;
  align-items: flex-start;
}
.features .el-icon {
  width: 36px;
  height: 36px;
  border-radius: 10px;
  background: rgba(255, 255, 255, 0.18);
  font-size: 18px;
  flex-shrink: 0;
}
.features strong { display: block; font-size: 14px; margin-bottom: 2px; }
.features span { font-size: 12.5px; color: rgba(255, 255, 255, 0.82); }
.brand-foot {
  position: relative;
  z-index: 1;
  margin-top: auto;
  font-size: 12px;
  color: rgba(255, 255, 255, 0.7);
}

/* 表单区 */
.panel {
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 40px 24px;
  background: #fff;
}
.panel-card { width: 100%; max-width: 420px; }
.panel-head h2 { margin: 0 0 6px; font-size: 26px; letter-spacing: -0.3px; }
.panel-head p { margin: 0 0 24px; color: var(--text-3); font-size: 13.5px; }

.switch {
  position: relative;
  display: flex;
  background: #f4f5f7;
  border-radius: 12px;
  padding: 4px;
  margin-bottom: 22px;
}
.switch button {
  flex: 1;
  border: none;
  background: none;
  padding: 9px 0;
  font-size: 14px;
  color: var(--text-2);
  cursor: pointer;
  border-radius: 9px;
  z-index: 1;
  transition: color 0.15s;
  font-weight: 500;
}
.switch button.active { color: var(--brand); font-weight: 600; }
.indicator {
  position: absolute;
  top: 4px;
  bottom: 4px;
  width: calc(50% - 4px);
  background: #fff;
  border-radius: 9px;
  box-shadow: 0 2px 8px rgba(20, 25, 40, 0.08);
  transition: transform 0.22s cubic-bezier(0.4, 0, 0.2, 1);
}
.indicator.login { transform: translateX(0); }
.indicator.register { transform: translateX(calc(100% + 8px)); }

.mode { margin-bottom: 6px; }
.form-wrap :deep(.el-form-item__label) {
  font-size: 13px;
  color: var(--text-2);
  padding-bottom: 4px;
}
.code-row { display: flex; gap: 10px; width: 100%; }
.sent-hint {
  font-size: 12.5px;
  color: var(--brand);
  margin: -10px 0 4px;
  word-break: break-all;
}
.code-btn { width: 122px; flex-shrink: 0; }
.grid-2 { display: grid; grid-template-columns: 1fr 1fr; gap: 12px; }
.submit { width: 100%; margin-top: 8px; height: 46px; font-size: 15px; border-radius: 12px; }
.tip { text-align: center; color: var(--text-3); font-size: 13px; margin-top: 18px; }
.tip a, .agree a { color: var(--brand); cursor: pointer; }
.agree { margin-bottom: 14px; font-size: 13px; }

@media (max-width: 960px) {
  .auth-page { grid-template-columns: 1fr; }
  .brand { display: none; }
  .panel { padding: 28px 18px; }
}
</style>
