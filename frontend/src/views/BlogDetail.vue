<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import DOMPurify from 'dompurify'
import { ElMessage } from 'element-plus'
import AppHeader from '@/components/AppHeader.vue'
import { blogApi, commentApi, favoriteApi, followApi, imgUrl, shopApi } from '@/api'
import { useUserStore } from '@/stores/user'

const route = useRoute()
const router = useRouter()
const store = useUserStore()

const blog = ref({})
const shop = ref({})
const likes = ref([])
const comments = ref([])
const commentText = ref('')
const followed = ref(false)
const favorited = ref(false)
const loading = ref(true)

const images = computed(() =>
  String(blog.value.images || '').split(',').filter(Boolean).map(imgUrl)
)
// 用户内容一律经白名单清洗后再渲染，防止存储型 XSS
const safeContent = computed(() =>
  DOMPurify.sanitize(String(blog.value.content || ''), {
    ALLOWED_TAGS: ['br', 'p', 'b', 'strong', 'em', 'i', 'u', 'ul', 'ol', 'li', 'blockquote', 'span', 'img'],
    ALLOWED_ATTR: ['src', 'alt']
  })
)
const isMine = computed(() => store.profile && blog.value.userId === store.profile.id)
const authorAvatar = computed(() => blog.value.icon || '/imgs/icons/default-icon.png')

async function load() {
  loading.value = true
  try {
    const data = await blogApi.detail(route.params.id)
    blog.value = data || {}
    if (data && data.shopId) loadShop(data.shopId)
    loadLikes(route.params.id)
    loadComments(route.params.id)
    if (store.isLogin) loadFavorite(route.params.id)
    if (store.isLogin && store.profile && store.profile.id !== data.userId) loadFollow(data.userId)
  } catch (e) {
    ElMessage.error(e.message)
  } finally {
    loading.value = false
  }
}

async function loadShop(id) {
  try {
    const s = await shopApi.detail(id)
    shop.value = s || {}
  } catch (e) {
    shop.value = {}
  }
}

async function loadLikes(id) {
  try {
    likes.value = (await blogApi.likes(id)) || []
  } catch (e) {
    likes.value = []
  }
}

async function loadFavorite(id) {
  try {
    favorited.value = await favoriteApi.is(2, id)
  } catch (e) {
    favorited.value = false
  }
}

async function toggleFavorite() {
  if (!store.isLogin) {
    ElMessage.warning('登录后才能收藏')
    router.push({ path: '/login', query: { redirect: route.fullPath } })
    return
  }
  try {
    favorited.value = await favoriteApi.toggle(2, blog.value.id)
    ElMessage.success(favorited.value ? '已收藏' : '已取消收藏')
  } catch (e) {
    ElMessage.error(e.message)
  }
}

async function loadFollow(userId) {
  try {
    followed.value = await followApi.isFollow(userId)
  } catch (e) {
    followed.value = false
  }
}

async function loadComments(id) {
  try {
    comments.value = (await commentApi.list(id)) || []
  } catch (e) {
    comments.value = []
  }
}

async function refreshBlogComments() {
  try {
    const data = await blogApi.detail(blog.value.id)
    if (data) blog.value.comments = data.comments
  } catch (e) {
    // 评论已刷新，计数更新失败不影响主流程
  }
}

async function submitComment() {
  const text = commentText.value.trim()
  if (!text) return
  if (!store.isLogin) {
    ElMessage.warning('登录后才能评论')
    router.push({ path: '/login', query: { redirect: route.fullPath } })
    return
  }
  try {
    await commentApi.save(blog.value.id, text)
    commentText.value = ''
    await loadComments(blog.value.id)
    await refreshBlogComments()
    ElMessage.success('评论成功')
  } catch (e) {
    ElMessage.error(e.message)
  }
}

async function removeComment(id) {
  try {
    await commentApi.remove(id)
    await loadComments(blog.value.id)
    await refreshBlogComments()
    ElMessage.success('已删除')
  } catch (e) {
    ElMessage.error(e.message)
  }
}

async function toggleLike() {
  if (!store.isLogin) {
    ElMessage.warning('登录后才能点赞')
    router.push({ path: '/login', query: { redirect: route.fullPath } })
    return
  }
  try {
    await blogApi.like(blog.value.id)
    const data = await blogApi.detail(blog.value.id)
    blog.value.liked = data.liked
    blog.value.isLike = data.isLike
    loadLikes(blog.value.id)
  } catch (e) {
    ElMessage.error(e.message)
  }
}

async function toggleFollow() {
  if (!store.isLogin) {
    ElMessage.warning('登录后才能关注')
    router.push({ path: '/login', query: { redirect: route.fullPath } })
    return
  }
  try {
    await followApi.follow(blog.value.userId, !followed.value)
    followed.value = !followed.value
    ElMessage.success(followed.value ? '已关注' : '已取消关注')
  } catch (e) {
    ElMessage.error(e.message)
  }
}

function toAuthor() {
  if (isMine.value) router.push('/me')
  else router.push(`/user/${blog.value.userId}`)
}

onMounted(load)
</script>

<template>
  <div class="page">
    <AppHeader />
    <div class="container">
      <el-skeleton v-if="loading" animated style="margin-top: 26px">
        <template #template>
          <el-skeleton-item variant="rect" style="height: 340px; border-radius: 18px" />
        </template>
      </el-skeleton>

      <template v-else>
        <div class="layout">
          <article class="main card">
            <div class="gallery">
              <el-carousel v-if="images.length > 1" height="420px" :interval="5000">
                <el-carousel-item v-for="(img, i) in images" :key="i">
                  <img :src="img" class="g-img" />
                </el-carousel-item>
              </el-carousel>
              <img v-else :src="images[0]" class="g-img single" />
            </div>

            <div class="body">
              <h1 class="title">{{ blog.title }}</h1>

              <div class="author">
                <el-avatar :size="42" :src="authorAvatar" @click="toAuthor" class="avatar" />
                <div class="author-info" @click="toAuthor">
                  <div class="name">{{ blog.name || '点评用户' }}</div>
                  <div class="muted time">{{ blog.createTime }}</div>
                </div>
                <el-button
                  v-if="!isMine"
                  :type="followed ? 'default' : 'primary'"
                  round
                  size="small"
                  @click="toggleFollow"
                >
                  {{ followed ? '已关注' : '+ 关注' }}
                </el-button>
              </div>

              <div class="content" v-html="safeContent"></div>

              <div v-if="shop.id" class="shop-card" @click="router.push(`/shop/${shop.id}`)">
                <img :src="imgUrl(String(shop.images || '').split(',')[0])" class="shop-img" />
                <div class="shop-info">
                  <div class="shop-name">{{ shop.name }}</div>
                  <div class="muted">{{ shop.area }} · 人均 ¥{{ shop.avgPrice }}</div>
                </div>
                <el-icon class="go"><ArrowRight /></el-icon>
              </div>

              <div class="actions">
                <div class="action-left">
                  <button class="like-btn" :class="{ active: blog.isLike }" @click="toggleLike">
                    <el-icon><Star /></el-icon>
                    <span>{{ blog.liked || 0 }} 人点赞</span>
                  </button>
                  <button class="like-btn" :class="{ active: favorited }" @click="toggleFavorite">
                    <el-icon><Collection /></el-icon>
                    <span>{{ favorited ? '已收藏' : '收藏' }}</span>
                  </button>
                </div>
                <div class="like-avatars">
                  <el-avatar
                    v-for="u in likes.slice(0, 8)"
                    :key="u.id"
                    :size="26"
                    :src="u.icon || '/imgs/icons/default-icon.png'"
                    class="mini"
                  />
                </div>
              </div>
            </div>
          </article>

          <aside class="side">
            <div class="card side-card">
              <h3>关于作者</h3>
              <el-avatar :size="56" :src="authorAvatar" />
              <div class="side-name">{{ blog.name || '点评用户' }}</div>
              <el-button round class="side-btn" @click="toAuthor">进入主页</el-button>
            </div>
          </aside>
        </div>

        <div class="card comments">
          <h2>评论 <span class="muted">({{ blog.comments || 0 }})</span></h2>

          <div v-if="store.isLogin" class="comment-form">
            <el-input
              v-model="commentText"
              type="textarea"
              :rows="2"
              maxlength="255"
              show-word-limit
              placeholder="说点什么吧…"
            />
            <el-button type="primary" size="small" :disabled="!commentText.trim()" @click="submitComment">
              发表评论
            </el-button>
          </div>
          <div v-else class="comment-login">登录后可以发表评论</div>

          <div v-for="c in comments" :key="c.id" class="comment-item">
            <el-avatar :size="34" :src="c.icon || '/imgs/icons/default-icon.png'" />
            <div class="comment-main">
              <div class="comment-meta">
                <strong>{{ c.nickname || '点评用户' }}</strong>
                <span class="muted">{{ c.createTime }}</span>
                <el-button
                  v-if="store.profile && store.profile.id === c.userId"
                  link
                  type="danger"
                  size="small"
                  @click="removeComment(c.id)"
                >删除</el-button>
              </div>
              <div class="comment-content">{{ c.content }}</div>
            </div>
          </div>

          <el-empty v-if="!comments.length" description="还没有评论，来抢沙发" :image-size="60" />
        </div>
      </template>
    </div>
  </div>
</template>

<style scoped>
.layout {
  display: grid;
  grid-template-columns: 1fr 280px;
  gap: 18px;
  margin-top: 24px;
  align-items: start;
}
.main { overflow: hidden; }
.gallery { padding: 10px 10px 0; }
.g-img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  border-radius: 12px;
  display: block;
}
.g-img.single { height: 420px; }
.body { padding: 20px 28px 26px; }
.title { margin: 0 0 16px; font-size: 24px; line-height: 1.4; letter-spacing: -0.3px; }
.author {
  display: flex;
  align-items: center;
  gap: 12px;
  padding-bottom: 18px;
  border-bottom: 1px solid var(--border);
}
.avatar { cursor: pointer; }
.author-info { cursor: pointer; flex: 1; }
.name { font-size: 14.5px; font-weight: 600; }
.time { font-size: 12px; margin-top: 2px; }
.content {
  font-size: 15px;
  line-height: 1.9;
  color: #2b3038;
  padding: 20px 0;
  word-break: break-word;
}
.content :deep(img) { max-width: 100%; border-radius: 10px; }
.shop-card {
  display: flex;
  align-items: center;
  gap: 12px;
  border: 1px solid var(--border);
  border-radius: 14px;
  padding: 10px 14px;
  cursor: pointer;
  transition: all 0.15s;
  margin-bottom: 18px;
}
.shop-card:hover { border-color: var(--brand); background: var(--brand-soft); }
.shop-img { width: 54px; height: 54px; border-radius: 10px; object-fit: cover; }
.shop-info { flex: 1; }
.shop-name { font-size: 14.5px; font-weight: 600; margin-bottom: 3px; }
.go { color: var(--text-3); }
.actions {
  display: flex;
  align-items: center;
  justify-content: space-between;
  border-top: 1px solid var(--border);
  padding-top: 16px;
}
.like-btn {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  border: 1px solid var(--border);
  background: #fff;
  color: var(--text-2);
  padding: 8px 18px;
  border-radius: 999px;
  cursor: pointer;
  font-size: 13.5px;
  transition: all 0.15s;
}
.like-btn:hover { border-color: var(--brand); color: var(--brand); }
.like-btn.active { background: var(--brand-soft); border-color: var(--brand); color: var(--brand); }
.action-left { display: flex; align-items: center; gap: 10px; }
.like-avatars { display: flex; }
.mini { margin-left: -8px; border: 2px solid #fff; }
.side { position: sticky; top: 84px; }
.side-card {
  padding: 22px 20px;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 10px;
}
.side-card h3 { margin: 0 0 6px; font-size: 15px; align-self: flex-start; }
.side-name { font-size: 14px; font-weight: 600; }
.side-btn { width: 100%; }
.comments { margin-top: 18px; padding: 22px 26px; }
.comments h2 { margin: 0 0 8px; font-size: 17px; }
.comment-form { display: flex; flex-direction: column; align-items: flex-end; gap: 8px; margin-bottom: 16px; }
.comment-login { margin-bottom: 14px; color: var(--text-3); font-size: 12px; }
.comment-item { display: flex; gap: 10px; padding: 12px 0; border-top: 1px solid var(--border); }
.comment-main { flex: 1; min-width: 0; }
.comment-meta { display: flex; align-items: center; gap: 8px; font-size: 12px; }
.comment-meta strong { font-size: 13px; color: var(--text-1); }
.comment-content { margin-top: 5px; font-size: 13px; line-height: 1.6; white-space: pre-wrap; word-break: break-word; }
@media (max-width: 900px) {
  .layout { grid-template-columns: 1fr; }
  .side { display: none; }
}
</style>
