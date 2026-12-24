<script setup>
import { onMounted, onBeforeUnmount, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import AppHeader from '@/components/AppHeader.vue'
import BlogCard from '@/components/BlogCard.vue'
import { blogApi, shopApi, typeIcon } from '@/api'
import { useUserStore } from '@/stores/user'

const router = useRouter()
const store = useUserStore()

const types = ref([])
const blogs = ref([])
const current = ref(1)
const loading = ref(false)
const finished = ref(false)
const keyword = ref('')

const hotTags = ['火锅', '日料', '咖啡', '烧烤', '甜品', 'KTV']
const RECENT_KEY = 'hmdp_recent_search'
const recent = ref([])
try {
  recent.value = JSON.parse(localStorage.getItem(RECENT_KEY) || '[]').slice(0, 6)
} catch {
  recent.value = []
}

function remember(kw) {
  if (!kw) return
  const next = [kw, ...recent.value.filter((x) => x !== kw)].slice(0, 6)
  recent.value = next
  try {
    localStorage.setItem(RECENT_KEY, JSON.stringify(next))
  } catch {
    // localStorage 不可用时忽略
  }
}

async function loadTypes() {
  try {
    types.value = (await shopApi.types()) || []
  } catch (e) {
    ElMessage.error(e.message)
  }
}

async function loadBlogs() {
  if (loading.value || finished.value) return
  loading.value = true
  try {
    const list = (await blogApi.hot(current.value)) || []
    if (!list.length) finished.value = true
    blogs.value = blogs.value.concat(list)
    current.value += 1
  } catch (e) {
    ElMessage.error(e.message)
  } finally {
    loading.value = false
  }
}

async function onLike(blog) {
  if (!store.isLogin) {
    ElMessage.warning('登录后才能点赞')
    router.push({ path: '/login', query: { redirect: '/' } })
    return
  }
  try {
    await blogApi.like(blog.id)
    const detail = await blogApi.detail(blog.id)
    blog.liked = detail.liked
    blog.isLike = detail.isLike
  } catch (e) {
    ElMessage.error(e.message)
  }
}

function goType(t) {
  router.push({ path: '/shops', query: { type: t.id, name: t.name } })
}

function search() {
  const kw = keyword.value.trim()
  remember(kw)
  router.push({ path: '/shops', query: kw ? { name: kw } : {} })
}

function goSearch(kw) {
  remember(kw)
  router.push({ path: '/shops', query: { name: kw } })
}

function onScroll() {
  const el = document.documentElement
  if (el.scrollTop + window.innerHeight + 240 >= el.scrollHeight) loadBlogs()
}

onMounted(() => {
  loadTypes()
  loadBlogs()
  window.addEventListener('scroll', onScroll, { passive: true })
})
onBeforeUnmount(() => window.removeEventListener('scroll', onScroll))
</script>

<template>
  <div class="page">
    <AppHeader />

    <!-- Hero -->
    <section class="hero">
      <div class="container hero-inner">
        <h1>今天，想吃点什么？</h1>
        <p class="hero-sub">本地吃喝玩乐一站式发现 · 真实探店笔记与限时优惠</p>
        <div class="hero-search">
          <el-input
            v-model="keyword"
            size="large"
            placeholder="搜索商户名称、地点或关键词"
            clearable
            @keyup.enter="search"
          >
            <template #prefix><el-icon><Search /></el-icon></template>
            <template #append>
              <el-button type="primary" @click="search">搜索</el-button>
            </template>
          </el-input>
        </div>
        <div class="tags">
          <span class="tag-label">热门：</span>
          <button v-for="t in hotTags" :key="t" class="tag" @click="goSearch(t)">
            {{ t }}
          </button>
        </div>
        <div v-if="recent.length" class="tags recent">
          <span class="tag-label">最近搜索：</span>
          <button v-for="t in recent" :key="t" class="tag" @click="goSearch(t)">
            {{ t }}
          </button>
        </div>
      </div>
    </section>

    <div class="container">
      <!-- 分类 -->
      <div class="types card">
        <button v-for="t in types" :key="t.id" class="type" @click="goType(t)">
          <span class="type-icon"><img :src="typeIcon(t.icon)" :alt="t.name" /></span>
          <span class="type-name">{{ t.name }}</span>
        </button>
      </div>

      <!-- 热门笔记 -->
      <div class="section-head">
        <h2>热门探店笔记 <span class="sub">来自真实用户的打卡分享</span></h2>
        <el-button text type="primary" @click="router.push('/blog/edit')">
          我也要写 <el-icon><ArrowRight /></el-icon>
        </el-button>
      </div>

      <div v-if="blogs.length" class="feed">
        <BlogCard v-for="b in blogs" :key="b.id" :blog="b" @like="onLike" />
      </div>

      <div v-if="loading" class="skeletons">
        <el-skeleton v-for="i in 4" :key="i" animated>
          <template #template>
            <div class="sk-card">
              <el-skeleton-item variant="image" class="sk-img" />
              <el-skeleton-item variant="text" style="width: 90%" />
              <el-skeleton-item variant="text" style="width: 60%" />
            </div>
          </template>
        </el-skeleton>
      </div>

      <el-empty v-if="!loading && !blogs.length" description="还没有笔记，去发布第一篇吧" />

      <div v-if="finished && blogs.length" class="end">— 已经到底啦 —</div>
    </div>
  </div>
</template>

<style scoped>
.hero {
  background: linear-gradient(120deg, #fff4ee 0%, #fff 45%, #fff7f2 100%);
  border-bottom: 1px solid var(--border);
  padding: 54px 0 44px;
  margin-bottom: 22px;
}
.hero-inner { text-align: center; }
.hero h1 {
  margin: 0 0 10px;
  font-size: 36px;
  letter-spacing: -0.6px;
  background: linear-gradient(100deg, #1b1f27 20%, #ff6633 95%);
  -webkit-background-clip: text;
  background-clip: text;
  color: transparent;
}
.hero-sub { margin: 0 0 26px; color: var(--text-2); font-size: 14.5px; }
.hero-search { max-width: 560px; margin: 0 auto; }
.hero-search :deep(.el-input__wrapper) { border-radius: 999px 0 0 999px; padding-left: 18px; }
.hero-search :deep(.el-input-group__append) {
  border-radius: 0 999px 999px 0;
  background: var(--brand);
  border-color: var(--brand);
  padding: 0 4px;
}
.hero-search :deep(.el-input-group__append .el-button) {
  color: #fff;
  border-radius: 999px;
  padding: 0 26px;
  min-width: 88px;
  height: 36px;
}
.tags {
  margin-top: 18px;
  display: flex;
  gap: 8px;
  justify-content: center;
  flex-wrap: wrap;
  align-items: center;
}
.tag-label { font-size: 13px; color: var(--text-3); }
.tags.recent { margin-top: 10px; }
.tag {
  border: 1px solid var(--border);
  background: #fff;
  color: var(--text-2);
  font-size: 12.5px;
  padding: 4px 12px;
  border-radius: 999px;
  cursor: pointer;
  transition: all 0.15s;
}
.tag:hover { border-color: var(--brand); color: var(--brand); background: var(--brand-soft); }

.types {
  display: grid;
  grid-template-columns: repeat(10, 1fr);
  padding: 20px 12px;
  gap: 6px;
}
.type {
  border: none;
  background: none;
  cursor: pointer;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 8px;
  padding: 8px 4px;
  border-radius: 12px;
  transition: background 0.15s;
}
.type:hover { background: var(--brand-soft); }
.type-icon {
  width: 46px;
  height: 46px;
  border-radius: 50%;
  background: #f7f8fa;
  display: flex;
  align-items: center;
  justify-content: center;
  overflow: hidden;
}
.type-icon img { width: 30px; height: 30px; object-fit: contain; }
.type-name { font-size: 12.5px; color: var(--text-2); white-space: nowrap; }

.feed {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 16px;
}
.skeletons {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 16px;
}
.sk-card { display: flex; flex-direction: column; gap: 10px; }
.sk-img { width: 100%; height: 170px; border-radius: 14px; }
.end { text-align: center; color: var(--text-3); font-size: 12.5px; padding: 34px 0 8px; }

@media (max-width: 1080px) {
  .feed, .skeletons { grid-template-columns: repeat(3, 1fr); }
  .types { grid-template-columns: repeat(5, 1fr); }
}
@media (max-width: 720px) {
  .hero h1 { font-size: 26px; }
  .feed, .skeletons { grid-template-columns: repeat(2, 1fr); }
  .types { grid-template-columns: repeat(5, 1fr); }
}
</style>
