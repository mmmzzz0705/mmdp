<script setup>
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { notificationApi } from '@/api'
import { useUserStore } from '@/stores/user'

const router = useRouter()
const store = useUserStore()
const keyword = ref('')

const user = computed(() => store.profile)

const unread = ref(0)
const notices = ref([])
const noticeLoading = ref(false)
const noticeOpen = ref(false)
let timer = null

async function loadUnread() {
  if (!store.isLogin) {
    unread.value = 0
    return
  }
  try {
    unread.value = (await notificationApi.unreadCount()) || 0
  } catch (e) {
    unread.value = 0
  }
}

async function loadNotices() {
  noticeLoading.value = true
  try {
    notices.value = (await notificationApi.list(1)) || []
  } catch (e) {
    notices.value = []
  } finally {
    noticeLoading.value = false
  }
}

function onNoticeToggle(visible) {
  if (visible) loadNotices()
}

async function readNotice(n) {
  if (!n.isRead) {
    try {
      await notificationApi.read(n.id)
      n.isRead = 1
      unread.value = Math.max(0, unread.value - 1)
    } catch (e) {
      /* 忽略单条已读失败 */
    }
  }
  noticeOpen.value = false
  if (n.type === 'follow') router.push(`/user/${n.targetId}`)
  else if (n.targetId) router.push(`/blog/${n.targetId}`)
}

async function readAll() {
  try {
    await notificationApi.readAll()
    notices.value.forEach((n) => { n.isRead = 1 })
    unread.value = 0
  } catch (e) {
    ElMessage.error(e.message)
  }
}

onMounted(() => {
  loadUnread()
  timer = setInterval(loadUnread, 30000)
})
onBeforeUnmount(() => timer && clearInterval(timer))

function onSearch() {
  const kw = keyword.value.trim()
  if (!kw) return
  router.push({ path: '/shops', query: { name: kw } })
}

async function onCommand(cmd) {
  if (cmd === 'me') return router.push('/me')
  if (cmd === 'edit') return router.push('/me/edit')
  if (cmd === 'publish') return router.push('/blog/edit')
  if (cmd === 'logout') {
    await store.logout()
    ElMessage.success('已退出登录')
    router.push('/')
  }
}
</script>

<template>
  <header class="app-header">
    <div class="container inner">
      <router-link to="/" class="logo">
        <span class="logo-mark">点</span>
        <span class="logo-text">麦麦点评</span>
      </router-link>

      <nav class="nav">
        <router-link to="/" class="nav-item" active-class="active" exact-active-class="active">
          首页
        </router-link>
        <router-link to="/shops" class="nav-item" active-class="active">附近好店</router-link>
        <router-link to="/map" class="nav-item" active-class="active">地图找店</router-link>
        <router-link to="/rank" class="nav-item" active-class="active">热榜</router-link>
        <router-link to="/blog/edit" class="nav-item" active-class="active">发笔记</router-link>
      </nav>

      <div class="right">
        <el-input
          v-model="keyword"
          class="search"
          placeholder="搜商户、地点、笔记"
          clearable
          @keyup.enter="onSearch"
        >
          <template #prefix>
            <el-icon><Search /></el-icon>
          </template>
        </el-input>

        <template v-if="store.isLogin">
          <el-popover v-model:visible="noticeOpen" placement="bottom-end" :width="320" trigger="click" @show="onNoticeToggle">
            <template #reference>
              <button class="bell" title="消息通知">
                <el-icon><Bell /></el-icon>
                <span v-if="unread > 0" class="badge">{{ unread > 99 ? '99+' : unread }}</span>
              </button>
            </template>
            <div class="notice-head">
              <strong>消息通知</strong>
              <el-button v-if="unread > 0" link type="primary" size="small" @click="readAll">全部已读</el-button>
            </div>
            <div v-loading="noticeLoading" class="notice-list">
              <div
                v-for="n in notices"
                :key="n.id"
                class="notice-item"
                :class="{ unread: !n.isRead }"
                @click="readNotice(n)"
              >
                <el-avatar :size="30" :src="n.fromIcon || '/imgs/icons/default-icon.png'" />
                <div class="notice-body">
                  <div class="notice-text">{{ n.content }}</div>
                  <div class="notice-time">{{ String(n.createTime || '').replace('T', ' ').slice(0, 16) }}</div>
                </div>
              </div>
              <el-empty v-if="!noticeLoading && !notices.length" description="暂无通知" :image-size="54" />
            </div>
          </el-popover>
          <el-dropdown trigger="click" @command="onCommand">
            <div class="user-entry">
              <el-avatar :size="32" :src="store.avatar" />
              <span class="nickname ellipsis">{{ store.nickname || '我的' }}</span>
              <el-icon class="arrow"><ArrowDown /></el-icon>
            </div>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item command="me">个人中心</el-dropdown-item>
                <el-dropdown-item command="edit">编辑资料</el-dropdown-item>
                <el-dropdown-item command="publish">发布笔记</el-dropdown-item>
                <el-dropdown-item command="logout" divided>退出登录</el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>
        </template>
        <template v-else>
          <el-button text @click="router.push('/login')">登录</el-button>
          <el-button type="primary" round @click="router.push('/login?tab=register')">
            免费注册
          </el-button>
        </template>
      </div>
    </div>
  </header>
</template>

<style scoped>
.app-header {
  position: sticky;
  top: 0;
  z-index: 100;
  background: rgba(255, 255, 255, 0.82);
  backdrop-filter: blur(14px);
  border-bottom: 1px solid var(--border);
}
.inner {
  height: 64px;
  display: flex;
  align-items: center;
  gap: 28px;
}
.logo {
  display: flex;
  align-items: center;
  gap: 9px;
  flex-shrink: 0;
}
.logo-mark {
  width: 30px;
  height: 30px;
  border-radius: 9px;
  background: linear-gradient(135deg, var(--brand), #ff9a5c);
  color: #fff;
  font-weight: 700;
  font-size: 16px;
  display: flex;
  align-items: center;
  justify-content: center;
  box-shadow: 0 4px 12px rgba(255, 102, 51, 0.35);
}
.logo-text {
  font-size: 17px;
  font-weight: 700;
  letter-spacing: 0.2px;
}
.nav {
  display: flex;
  gap: 6px;
}
.nav-item {
  padding: 7px 14px;
  border-radius: 999px;
  color: var(--text-2);
  font-size: 14px;
  transition: all 0.15s;
}
.nav-item:hover {
  background: var(--brand-soft);
  color: var(--brand);
}
.nav-item.active {
  background: var(--brand-soft);
  color: var(--brand);
  font-weight: 600;
}
.right {
  margin-left: auto;
  display: flex;
  align-items: center;
  gap: 14px;
}
.search {
  width: 220px;
}
.user-entry {
  display: flex;
  align-items: center;
  gap: 8px;
  cursor: pointer;
  padding: 4px 8px 4px 4px;
  border-radius: 999px;
  transition: background 0.15s;
}
.user-entry:hover {
  background: #f2f3f5;
}
.nickname {
  max-width: 96px;
  font-size: 14px;
}
.arrow {
  color: var(--text-3);
  font-size: 12px;
}
.bell {
  position: relative;
  width: 36px;
  height: 36px;
  border-radius: 50%;
  border: none;
  background: transparent;
  cursor: pointer;
  display: flex;
  align-items: center;
  justify-content: center;
  color: var(--text-2);
  font-size: 18px;
}
.bell:hover { background: var(--brand-soft); color: var(--brand); }
.badge {
  position: absolute;
  top: 0;
  right: -2px;
  min-width: 16px;
  height: 16px;
  padding: 0 4px;
  border-radius: 999px;
  background: #f53f3f;
  color: #fff;
  font-size: 10px;
  line-height: 16px;
  text-align: center;
}
.notice-head { display: flex; justify-content: space-between; align-items: center; padding-bottom: 8px; border-bottom: 1px solid var(--border); }
.notice-list { max-height: 320px; overflow-y: auto; }
.notice-item { display: flex; gap: 10px; padding: 10px 4px; cursor: pointer; border-bottom: 1px solid var(--border); }
.notice-item:last-child { border-bottom: none; }
.notice-item:hover { background: var(--brand-soft); }
.notice-item.unread .notice-text { font-weight: 600; }
.notice-body { flex: 1; min-width: 0; }
.notice-text { font-size: 13px; line-height: 1.5; word-break: break-word; }
.notice-time { font-size: 11px; color: var(--text-3); margin-top: 3px; }
@media (max-width: 860px) {
  .nav { display: none; }
  .search { display: none; }
}
</style>
