<script setup>
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import AppHeader from '@/components/AppHeader.vue'
import BlogCard from '@/components/BlogCard.vue'
import { blogApi, imgUrl, userApi } from '@/api'
import { useUserStore } from '@/stores/user'

const router = useRouter()
const store = useUserStore()

const info = ref({})
const blogs = ref([])
const feed = ref([])
const activeTab = ref('notes')
const signed = ref(false)
const signCount = ref(0)
const loading = ref(false)

const feedParams = ref({ minTime: Date.now() + 1, offset: 0 })
const feedLoading = ref(false)
const feedFinished = ref(false)

async function loadMe() {
  const me = await store.fetchMe(true)
  if (!me) return router.replace('/login')
  loadInfo(me.id)
  loadBlogs()
  loadSignCount()
}

async function loadInfo(id) {
  try {
    info.value = (await userApi.info(id)) || {}
  } catch (e) {
    info.value = {}
  }
}

async function loadBlogs() {
  loading.value = true
  try {
    blogs.value = (await blogApi.mine()) || []
  } catch (e) {
    ElMessage.error(e.message)
  } finally {
    loading.value = false
  }
}

async function loadSignCount() {
  try {
    signCount.value = (await userApi.signCount()) || 0
    signed.value = signCount.value > 0
  } catch (e) {
    signCount.value = 0
  }
}

async function sign() {
  try {
    await userApi.sign()
    await loadSignCount()
    ElMessage.success(`签到成功，本月已连续签到 ${signCount.value} 天`)
  } catch (e) {
    ElMessage.error(e.message)
  }
}

async function loadFeed(reset = false) {
  if (feedLoading.value) return
  if (reset) {
    feedParams.value = { minTime: Date.now() + 1, offset: 0 }
    feed.value = []
    feedFinished.value = false
  }
  if (feedFinished.value) return
  feedLoading.value = true
  try {
    const data = await blogApi.followFeed(feedParams.value.minTime, feedParams.value.offset)
    const list = (data && data.list) || []
    if (!list.length) feedFinished.value = true
    feed.value = feed.value.concat(list)
    feedParams.value = { minTime: data.minTime, offset: data.offset }
  } catch (e) {
    ElMessage.error(e.message)
    feedFinished.value = true
  } finally {
    feedLoading.value = false
  }
}

function onTab(name) {
  if (name === 'follow' && !feed.value.length) loadFeed(true)
}

async function onLike(blog) {
  try {
    await blogApi.like(blog.id)
    const d = await blogApi.detail(blog.id)
    blog.liked = d.liked
    blog.isLike = d.isLike
  } catch (e) {
    ElMessage.error(e.message)
  }
}

async function logout() {
  await store.logout()
  ElMessage.success('已退出登录')
  router.push('/')
}

onMounted(loadMe)
</script>

<template>
  <div class="page">
    <AppHeader />
    <div class="container">
      <!-- 个人信息 -->
      <div class="card profile">
        <el-avatar :size="76" :src="store.avatar" class="avatar" />
        <div class="basic">
          <div class="name-row">
            <h1>{{ store.nickname }}</h1>
            <el-tag v-if="info.level" type="warning" effect="light" round size="small">
              Lv.{{ info.level }}
            </el-tag>
          </div>
          <div class="muted email">
            <el-icon><Message /></el-icon>
            {{ store.profile?.email || '—' }}
          </div>
          <div class="introduce">{{ info.introduce || '还没有个人介绍，点右侧编辑补充一下' }}</div>
        </div>
        <div class="actions">
          <div class="sign-box">
            <div class="sign-num">{{ signCount }}</div>
            <div class="muted">本月连续签到</div>
            <el-button type="primary" round :disabled="signed" @click="sign">
              {{ signed ? '今日已签到' : '立即签到' }}
            </el-button>
          </div>
          <div class="btns">
            <el-button round @click="router.push('/me/edit')">编辑资料</el-button>
            <el-button round @click="router.push('/blog/edit')">发笔记</el-button>
            <el-button round text @click="logout">退出登录</el-button>
          </div>
        </div>
      </div>

      <!-- 内容 -->
      <div class="card content">
        <el-tabs v-model="activeTab" @tab-change="onTab">
          <el-tab-pane label="我的笔记" name="notes">
            <div v-loading="loading">
              <div v-if="blogs.length" class="grid">
                <BlogCard v-for="b in blogs" :key="b.id" :blog="b" @like="onLike" />
              </div>
              <el-empty v-else description="还没有发布过笔记">
                <el-button type="primary" round @click="router.push('/blog/edit')">去写第一篇</el-button>
              </el-empty>
            </div>
          </el-tab-pane>

          <el-tab-pane label="关注动态" name="follow">
            <div v-if="feed.length" class="grid">
              <BlogCard v-for="b in feed" :key="b.id" :blog="b" @like="onLike" />
            </div>
            <el-empty v-else-if="!feedLoading" description="关注的人还没发笔记，去首页逛逛吧" />
            <div v-if="feedLoading" class="muted" style="text-align: center; padding: 20px">加载中…</div>
            <div v-if="feedFinished && feed.length" class="end">— 已经到底啦 —</div>
          </el-tab-pane>
        </el-tabs>
      </div>
    </div>
  </div>
</template>

<style scoped>
.profile {
  margin-top: 26px;
  padding: 26px 30px;
  display: flex;
  align-items: center;
  gap: 22px;
  background: linear-gradient(120deg, #fff 40%, #fff7f3 100%);
}
.avatar { flex-shrink: 0; border: 3px solid #fff; box-shadow: 0 4px 14px rgba(20, 25, 40, 0.1); }
.basic { flex: 1; min-width: 0; }
.name-row { display: flex; align-items: center; gap: 10px; }
.name-row h1 { margin: 0; font-size: 23px; letter-spacing: -0.3px; }
.email { display: flex; align-items: center; gap: 5px; font-size: 13px; margin: 6px 0 8px; }
.introduce { color: var(--text-2); font-size: 13.5px; }
.actions { display: flex; align-items: center; gap: 24px; }
.sign-box {
  text-align: center;
  padding-right: 24px;
  border-right: 1px solid var(--border);
}
.sign-num { font-size: 26px; font-weight: 800; color: var(--brand); line-height: 1.1; }
.sign-box .muted { font-size: 11.5px; margin: 2px 0 8px; }
.btns { display: flex; flex-direction: column; gap: 8px; }
.content { margin-top: 18px; padding: 12px 24px 26px; }
.grid { display: grid; grid-template-columns: repeat(4, 1fr); gap: 16px; }
.end { text-align: center; color: var(--text-3); font-size: 12.5px; padding: 20px 0 4px; }
@media (max-width: 1080px) {
  .grid { grid-template-columns: repeat(3, 1fr); }
}
@media (max-width: 860px) {
  .profile { flex-direction: column; align-items: flex-start; }
  .actions { width: 100%; justify-content: space-between; }
  .grid { grid-template-columns: repeat(2, 1fr); }
}
</style>
