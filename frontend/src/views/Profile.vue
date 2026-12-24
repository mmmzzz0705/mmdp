<script setup>
import { onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import AppHeader from '@/components/AppHeader.vue'
import BlogCard from '@/components/BlogCard.vue'
import ShopCard from '@/components/ShopCard.vue'
import { blogApi, favoriteApi, imgUrl, orderApi, reviewApi, userApi } from '@/api'
import { useUserStore } from '@/stores/user'

const route = useRoute()
const router = useRouter()
const store = useUserStore()

const info = ref({})
const blogs = ref([])
const feed = ref([])
const activeTab = ref(['orders', 'favorites'].includes(route.query.tab) ? route.query.tab : 'notes')
const signed = ref(false)
const signCount = ref(0)
const credits = ref(0)
const loading = ref(false)
const orders = ref([])
const ordersLoading = ref(false)
const ORDER_STATUS = { 1: '待支付', 2: '待使用', 3: '已核销', 4: '已取消', 5: '退款中', 6: '已退款' }

const favType = ref(1)
const favShops = ref([])
const favBlogs = ref([])
const favLoading = ref(false)

const reviewDialog = ref(false)
const reviewTarget = ref(null)
const reviewForm = reactive({ score: 5, tasteScore: 5, envScore: 5, serviceScore: 5, content: '' })
const reviewSubmitting = ref(false)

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
    const data = (await userApi.signStatus()) || {}
    signed.value = !!data.signedToday
    signCount.value = data.streak || 0
    credits.value = data.credits || 0
  } catch (e) {
    signCount.value = 0
    credits.value = 0
  }
}

async function sign() {
  try {
    const total = await userApi.sign()
    await loadSignCount()
    ElMessage.success(`签到成功，积分 +5，当前积分 ${total ?? credits.value}`)
  } catch (e) {
    ElMessage.error(e.message)
  }
}

async function loadFavorites() {
  favLoading.value = true
  try {
    if (favType.value === 1) favShops.value = (await favoriteApi.list(1)) || []
    else favBlogs.value = (await favoriteApi.list(2)) || []
  } catch (e) {
    ElMessage.error(e.message)
  } finally {
    favLoading.value = false
  }
}

function openReview(o) {
  reviewTarget.value = o
  reviewForm.score = 5
  reviewForm.tasteScore = 5
  reviewForm.envScore = 5
  reviewForm.serviceScore = 5
  reviewForm.content = ''
  reviewDialog.value = true
}

async function submitReview() {
  if (!reviewTarget.value) return
  reviewSubmitting.value = true
  try {
    await reviewApi.save({
      shopId: reviewTarget.value.shopId,
      orderId: reviewTarget.value.id,
      score: reviewForm.score,
      tasteScore: reviewForm.tasteScore,
      envScore: reviewForm.envScore,
      serviceScore: reviewForm.serviceScore,
      content: reviewForm.content
    })
    ElMessage.success('评价发布成功，感谢分享')
    reviewDialog.value = false
    loadOrders()
  } catch (e) {
    ElMessage.error(e.message)
  } finally {
    reviewSubmitting.value = false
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
    if (!list.length) {
      feedFinished.value = true
      return
    }
    feed.value = feed.value.concat(list)
    feedParams.value = { minTime: data.minTime, offset: data.offset }
  } catch (e) {
    ElMessage.error(e.message)
    feedFinished.value = true
  } finally {
    feedLoading.value = false
  }
}

async function loadOrders() {
  ordersLoading.value = true
  try {
    orders.value = (await orderApi.my({ pageSize: 50 })) || []
  } catch (e) {
    ElMessage.error(e.message)
  } finally {
    ordersLoading.value = false
  }
}

async function useOrder(o) {
  try {
    await ElMessageBox.confirm(`确认核销「${o.title}」？核销后不可退款`, '核销确认', { type: 'warning' })
  } catch {
    return
  }
  try {
    await orderApi.use(o.id)
    ElMessage.success('核销成功')
    loadOrders()
  } catch (e) {
    ElMessage.error(e.message)
  }
}

async function cancelOrder(o) {
  const paid = o.status === 2
  try {
    await ElMessageBox.confirm(
      paid ? '确认申请退款？退款后优惠券失效' : '确认取消该订单？',
      paid ? '退款确认' : '取消确认',
      { type: 'warning' }
    )
  } catch {
    return
  }
  try {
    await orderApi.cancel(o.id)
    ElMessage.success(paid ? '退款成功' : '已取消')
    loadOrders()
  } catch (e) {
    ElMessage.error(e.message)
  }
}

function onTab(name) {
  if (name === 'follow' && !feed.value.length) loadFeed(true)
  if (name === 'orders') loadOrders()
  if (name === 'favorites') loadFavorites()
}

function switchFavType(t) {
  favType.value = t
  loadFavorites()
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

onMounted(() => {
  loadMe()
  if (activeTab.value === 'orders') loadOrders()
  if (activeTab.value === 'favorites') loadFavorites()
})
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
              {{ signed ? '今日已签到' : '签到 +5 积分' }}
            </el-button>
            <div class="credits muted">积分 {{ credits }}</div>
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

          <el-tab-pane label="我的券包" name="orders">
            <div v-loading="ordersLoading" class="orders">
              <div v-for="o in orders" :key="o.id" class="order-card">
                <img :src="imgUrl(String(o.shopImages || '').split(',')[0])" class="order-img" alt="" />
                <div class="order-main">
                  <div class="order-title">
                    <span>{{ o.title }}</span>
                    <el-tag size="small" :type="o.status === 2 ? 'success' : 'info'" effect="light" round>
                      {{ ORDER_STATUS[o.status] || '未知' }}
                    </el-tag>
                  </div>
                  <div class="muted order-sub">{{ o.shopName || '—' }} · 实付 ¥{{ ((o.payValue || 0) / 100).toFixed(2) }}</div>
                  <div v-if="o.status === 2 && o.redeemCode" class="redeem">核销码 <b>{{ o.redeemCode }}</b></div>
                </div>
                <div class="order-actions">
                  <el-button v-if="o.status === 2" type="primary" size="small" round @click="useOrder(o)">核销</el-button>
                  <el-button v-if="o.status === 1 || o.status === 2" size="small" round @click="cancelOrder(o)">
                    {{ o.status === 2 ? '退款' : '取消' }}
                  </el-button>
                  <el-button v-if="o.status === 3 && !o.reviewed" type="warning" size="small" round @click="openReview(o)">
                    写评价
                  </el-button>
                  <el-tag v-if="o.status === 3 && o.reviewed" size="small" type="success" effect="plain" round>已评价</el-tag>
                  <el-button size="small" text @click="router.push(`/shop/${o.shopId}`)">去商户</el-button>
                </div>
              </div>
              <el-empty v-if="!ordersLoading && !orders.length" description="券包还是空的，去挑张券吧">
                <el-button type="primary" round @click="router.push('/shops')">逛逛好店</el-button>
              </el-empty>
            </div>
          </el-tab-pane>

          <el-tab-pane label="我的收藏" name="favorites">
            <div class="fav-bar">
              <el-radio-group :model-value="favType" size="small" @change="switchFavType">
                <el-radio-button :value="1">收藏的商户</el-radio-button>
                <el-radio-button :value="2">收藏的笔记</el-radio-button>
              </el-radio-group>
            </div>
            <div v-loading="favLoading">
              <template v-if="favType === 1">
                <div v-if="favShops.length" class="list">
                  <ShopCard v-for="s in favShops" :key="s.id" :shop="s" />
                </div>
                <el-empty v-else-if="!favLoading" description="还没有收藏商户" />
              </template>
              <template v-else>
                <div v-if="favBlogs.length" class="grid">
                  <BlogCard v-for="b in favBlogs" :key="b.id" :blog="b" @like="onLike" />
                </div>
                <el-empty v-else-if="!favLoading" description="还没有收藏笔记" />
              </template>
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

    <el-dialog v-model="reviewDialog" title="评价本次消费" width="520px">
      <div class="rv-form">
        <div class="rv-row">
          <span>总体评分</span>
          <el-rate v-model="reviewForm.score" show-text :texts="['很差', '较差', '一般', '满意', '超赞']" />
        </div>
        <div class="rv-row">
          <span>口味</span>
          <el-rate v-model="reviewForm.tasteScore" />
        </div>
        <div class="rv-row">
          <span>环境</span>
          <el-rate v-model="reviewForm.envScore" />
        </div>
        <div class="rv-row">
          <span>服务</span>
          <el-rate v-model="reviewForm.serviceScore" />
        </div>
        <el-input
          v-model="reviewForm.content"
          type="textarea"
          :rows="4"
          maxlength="1000"
          show-word-limit
          placeholder="说说这次体验怎么样（口味、环境、服务…）"
        />
      </div>
      <template #footer>
        <el-button round @click="reviewDialog = false">取消</el-button>
        <el-button type="primary" round :loading="reviewSubmitting" @click="submitReview">发布评价</el-button>
      </template>
    </el-dialog>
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
.orders { display: flex; flex-direction: column; gap: 12px; padding-top: 6px; }
.order-card {
  display: flex;
  align-items: center;
  gap: 14px;
  border: 1px solid var(--border);
  border-radius: 14px;
  padding: 12px 14px;
}
.order-img { width: 64px; height: 64px; border-radius: 10px; object-fit: cover; background: #f1f2f4; flex-shrink: 0; }
.order-main { flex: 1; min-width: 0; }
.order-title { display: flex; align-items: center; gap: 8px; font-weight: 600; font-size: 14.5px; }
.order-sub { font-size: 12.5px; margin-top: 4px; }
.redeem { font-size: 12.5px; margin-top: 6px; color: var(--brand); }
.redeem b { letter-spacing: 2px; }
.order-actions { display: flex; align-items: center; gap: 6px; flex-wrap: wrap; justify-content: flex-end; }
.credits { margin-top: 6px; font-size: 11.5px; color: var(--brand); }
.fav-bar { padding: 4px 0 14px; }
.list { display: grid; grid-template-columns: repeat(2, 1fr); gap: 14px; }
.rv-form { display: flex; flex-direction: column; gap: 12px; }
.rv-row { display: grid; grid-template-columns: 72px 1fr; align-items: center; font-size: 13.5px; color: var(--text-2); }
.end { text-align: center; color: var(--text-3); font-size: 12.5px; padding: 20px 0 4px; }
@media (max-width: 1080px) {
  .grid { grid-template-columns: repeat(3, 1fr); }
}
@media (max-width: 860px) {
  .profile { flex-direction: column; align-items: flex-start; }
  .actions { width: 100%; justify-content: space-between; }
  .grid { grid-template-columns: repeat(2, 1fr); }
  .list { grid-template-columns: 1fr; }
}
</style>
