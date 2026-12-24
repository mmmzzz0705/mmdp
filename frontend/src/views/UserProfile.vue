<script setup>
import { onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import AppHeader from '@/components/AppHeader.vue'
import BlogCard from '@/components/BlogCard.vue'
import { blogApi, followApi, userApi } from '@/api'
import { useUserStore } from '@/stores/user'

const route = useRoute()
const router = useRouter()
const store = useUserStore()

const user = ref({})
const info = ref({})
const blogs = ref([])
const followed = ref(false)
const commonFollows = ref([])
const followingList = ref([])
const fansList = ref([])
const tab = ref('notes')

async function load() {
  const id = route.params.id
  try {
    user.value = (await userApi.publicProfile(id)) || {}
    if (!user.value.id) {
      ElMessage.error('用户不存在')
      return router.replace('/')
    }
    info.value = (await userApi.info(id)) || {}
    blogs.value = (await blogApi.ofUser(id, 1)) || []
    if (store.isLogin && (!store.profile || store.profile.id !== Number(id))) {
      followed.value = await followApi.isFollow(id)
    }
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
    await followApi.follow(user.value.id, !followed.value)
    followed.value = !followed.value
    ElMessage.success(followed.value ? '已关注' : '已取消关注')
  } catch (e) {
    ElMessage.error(e.message)
  }
}

async function loadCommon() {
  if (commonFollows.value.length) return
  try {
    commonFollows.value = (await followApi.common(user.value.id)) || []
  } catch (e) {
    commonFollows.value = []
  }
}

async function loadFollowList(kind) {
  const target = kind === 'following' ? followingList : fansList
  if (target.value.length) return
  try {
    const list = kind === 'following'
      ? await followApi.following(user.value.id, 1)
      : await followApi.fans(user.value.id, 1)
    target.value = list || []
  } catch (e) {
    target.value = []
  }
}

function onTab(name) {
  if (name === 'common') loadCommon()
  if (name === 'following' || name === 'fans') loadFollowList(name)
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

onMounted(load)
</script>

<template>
  <div class="page">
    <AppHeader />
    <div class="container">
      <div class="card profile">
        <el-avatar :size="76" :src="user.icon || '/imgs/icons/default-icon.png'" class="avatar" />
        <div class="basic">
          <h1>{{ user.nickName }}</h1>
          <div class="counts">
            <span><b>{{ info.followee || 0 }}</b> 关注</span>
            <span><b>{{ info.fans || 0 }}</b> 粉丝</span>
          </div>
          <div class="introduce">{{ info.introduce || '这个人很懒，什么都没有留下' }}</div>
        </div>
        <el-button
          v-if="!store.profile || store.profile.id !== user.id"
          :type="followed ? 'default' : 'primary'"
          round
          size="large"
          @click="toggleFollow"
        >
          {{ followed ? '已关注' : '+ 关注' }}
        </el-button>
      </div>

      <div class="card content">
        <el-tabs v-model="tab" @tab-change="onTab">
          <el-tab-pane label="TA 的笔记" name="notes">
            <div v-if="blogs.length" class="grid">
              <BlogCard v-for="b in blogs" :key="b.id" :blog="b" @like="onLike" />
            </div>
            <el-empty v-else description="TA 还没有发布笔记" />
          </el-tab-pane>
          <el-tab-pane label="共同关注" name="common">
            <div v-if="commonFollows.length" class="follows">
              <div v-for="u in commonFollows" :key="u.id" class="follow-item" @click="router.push(`/user/${u.id}`)">
                <el-avatar :size="40" :src="u.icon || '/imgs/icons/default-icon.png'" />
                <span class="fname">{{ u.nickName }}</span>
                <el-icon><ArrowRight /></el-icon>
              </div>
            </div>
            <el-empty v-else description="还没有共同关注的人" />
          </el-tab-pane>

          <el-tab-pane :label="`关注 (${info.followee || 0})`" name="following">
            <div v-if="followingList.length" class="follows">
              <div v-for="u in followingList" :key="u.id" class="follow-item" @click="router.push(`/user/${u.id}`)">
                <el-avatar :size="40" :src="u.icon || '/imgs/icons/default-icon.png'" />
                <span class="fname">{{ u.nickName }}</span>
                <el-icon><ArrowRight /></el-icon>
              </div>
            </div>
            <el-empty v-else description="还没有关注任何人" />
          </el-tab-pane>

          <el-tab-pane :label="`粉丝 (${info.fans || 0})`" name="fans">
            <div v-if="fansList.length" class="follows">
              <div v-for="u in fansList" :key="u.id" class="follow-item" @click="router.push(`/user/${u.id}`)">
                <el-avatar :size="40" :src="u.icon || '/imgs/icons/default-icon.png'" />
                <span class="fname">{{ u.nickName }}</span>
                <el-icon><ArrowRight /></el-icon>
              </div>
            </div>
            <el-empty v-else description="还没有粉丝" />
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
.avatar { border: 3px solid #fff; box-shadow: 0 4px 14px rgba(20, 25, 40, 0.1); }
.basic { flex: 1; }
.basic h1 { margin: 0 0 6px; font-size: 23px; }
.introduce { color: var(--text-2); font-size: 13.5px; }
.counts { display: flex; gap: 16px; font-size: 12.5px; color: var(--text-3); margin: 0 0 6px; }
.counts b { color: var(--text-1); font-size: 14px; }
.content { margin-top: 18px; padding: 12px 24px 26px; }
.grid { display: grid; grid-template-columns: repeat(4, 1fr); gap: 16px; }
.follows { display: grid; grid-template-columns: repeat(2, 1fr); gap: 10px; }
.follow-item {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 10px 14px;
  border: 1px solid var(--border);
  border-radius: 12px;
  cursor: pointer;
  transition: all 0.15s;
}
.follow-item:hover { border-color: var(--brand); background: var(--brand-soft); }
.fname { flex: 1; font-size: 14px; }
@media (max-width: 1080px) { .grid { grid-template-columns: repeat(3, 1fr); } }
@media (max-width: 860px) {
  .grid { grid-template-columns: repeat(2, 1fr); }
  .follows { grid-template-columns: 1fr; }
}
</style>
