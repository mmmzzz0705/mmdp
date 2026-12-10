<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import AppHeader from '@/components/AppHeader.vue'
import { imgUrl, shopApi, voucherApi } from '@/api'
import { useUserStore } from '@/stores/user'

const route = useRoute()
const router = useRouter()
const store = useUserStore()

const shop = ref({})
const vouchers = ref([])
const loading = ref(true)

const images = computed(() => {
  const raw = shop.value.images || ''
  return String(raw).split(',').filter(Boolean).map(imgUrl)
})
const score = computed(() => Number(shop.value.score || 0) / 10)

const activeVouchers = computed(() =>
  vouchers.value.filter((v) => !v.endTime || new Date(v.endTime).getTime() >= Date.now())
)

/** 后端金额单位是分 */
function yuan(v) {
  const n = Number(v || 0) / 100
  return Number.isInteger(n) ? String(n) : n.toFixed(2)
}

function fmtTime(t) {
  if (!t) return '长期有效'
  const d = new Date(t)
  const p = (n) => String(n).padStart(2, '0')
  return `${d.getMonth() + 1}月${d.getDate()}日 ${p(d.getHours())}:${p(d.getMinutes())}`
}

function isNotBegin(v) {
  return !!v.beginTime && new Date(v.beginTime).getTime() > Date.now()
}

async function load() {
  const id = route.params.id
  loading.value = true
  try {
    const data = await shopApi.detail(id)
    shop.value = data || {}
  } catch (e) {
    ElMessage.error(e.message)
  } finally {
    loading.value = false
  }
  try {
    vouchers.value = (await voucherApi.list(id)) || []
  } catch (e) {
    vouchers.value = []
  }
}

async function seckill(v) {
  if (!store.isLogin) {
    ElMessage.warning('请先登录')
    router.push({ path: '/login', query: { redirect: route.fullPath } })
    return
  }
  if (isNotBegin(v)) return ElMessage.warning('抢购尚未开始')
  if (v.stock < 1) return ElMessage.warning('库存不足，请刷新后再试')
  try {
    const orderId = await voucherApi.seckill(v.id)
    ElMessage.success(`抢购成功，订单号 ${orderId}`)
    load()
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
      <el-skeleton v-if="loading" animated style="margin-top: 26px">
        <template #template>
          <el-skeleton-item variant="rect" style="height: 320px; border-radius: 18px" />
        </template>
      </el-skeleton>

      <template v-else>
        <div class="layout">
          <div class="main">
            <!-- 图片 -->
            <div class="card gallery">
              <el-carousel v-if="images.length > 1" height="380px" :interval="4500" indicator-position="outside">
                <el-carousel-item v-for="(img, i) in images" :key="i">
                  <img :src="img" class="gallery-img" />
                </el-carousel-item>
              </el-carousel>
              <img v-else :src="images[0]" class="gallery-single" />
            </div>

            <!-- 基本信息 -->
            <div class="card info">
              <div class="title-row">
                <h1>{{ shop.name }}</h1>
                <el-tag v-if="shop.area" effect="plain" round>{{ shop.area }}</el-tag>
              </div>
              <div class="rate-row">
                <el-rate :model-value="score" disabled allow-half show-score score-template="{value}" />
                <span class="muted">{{ shop.comments }} 条评价</span>
                <span class="divider">|</span>
                <span class="price">人均 ¥{{ shop.avgPrice }}</span>
              </div>
              <div class="meta-row">
                <el-icon><Location /></el-icon>
                <span>{{ shop.address }}</span>
              </div>
              <div class="meta-row">
                <el-icon><Clock /></el-icon>
                <span>营业时间 {{ shop.openHours || '—' }}</span>
              </div>
            </div>

            <!-- 优惠券 -->
            <div class="card vouchers">
              <div class="v-head">
                <h2>代金券</h2>
                <span class="muted">限时抢购，手慢无</span>
              </div>

              <div v-if="activeVouchers.length" class="v-list">
                <div v-for="v in activeVouchers" :key="v.id" class="voucher">
                  <div class="v-left">
                    <div class="v-title">{{ v.title }}</div>
                    <div class="v-sub muted">{{ v.subTitle }}</div>
                    <div class="v-price">
                      <span class="cur">¥</span>{{ yuan(v.payValue) }}
                      <span class="origin">¥{{ yuan(v.actualValue) }}</span>
                    </div>
                  </div>
                  <div class="v-right">
                    <div v-if="v.beginTime || v.endTime" class="v-time muted">
                      {{ fmtTime(v.beginTime) }} - {{ fmtTime(v.endTime) }}
                    </div>
                    <el-button
                      v-if="v.type"
                      type="primary"
                      round
                      :disabled="isNotBegin(v) || v.stock < 1"
                      @click="seckill(v)"
                    >
                      {{ isNotBegin(v) ? '未开始' : v.stock < 1 ? '已抢光' : '立即抢购' }}
                    </el-button>
                    <el-button v-else round>到店购买</el-button>
                    <div v-if="v.type" class="v-stock muted">剩余 {{ v.stock }} 张</div>
                  </div>
                </div>
              </div>
              <el-empty v-else description="该商户暂无可用优惠券" :image-size="80" />
            </div>

            <!-- 评价 -->
            <div class="card reviews">
              <div class="v-head">
                <h2>网友评价</h2>
              </div>
              <el-empty description="还没有评价，期待你的第一条分享" :image-size="80" />
            </div>
          </div>

          <!-- 右侧操作栏 -->
          <aside class="side">
            <div class="card side-card">
              <div class="side-score">{{ score.toFixed(1) }}</div>
              <el-rate :model-value="score" disabled allow-half />
              <p class="muted">{{ shop.comments }} 人评价过</p>
              <el-button type="primary" size="large" round class="side-btn" @click="router.push('/blog/edit')">
                写笔记推荐
              </el-button>
              <el-button size="large" round class="side-btn" @click="router.push('/')">
                返回首页
              </el-button>
            </div>
          </aside>
        </div>
      </template>
    </div>
  </div>
</template>

<style scoped>
.layout {
  display: grid;
  grid-template-columns: 1fr 300px;
  gap: 18px;
  margin-top: 24px;
  align-items: start;
}
.main { display: flex; flex-direction: column; gap: 16px; min-width: 0; }
.gallery { overflow: hidden; padding: 10px; }
.gallery-img, .gallery-single {
  width: 100%;
  height: 100%;
  object-fit: cover;
  border-radius: 12px;
  display: block;
}
.gallery-single { height: 380px; }
.info { padding: 22px 24px; }
.title-row { display: flex; align-items: center; gap: 10px; flex-wrap: wrap; }
.title-row h1 { margin: 0; font-size: 25px; letter-spacing: -0.3px; }
.rate-row {
  display: flex;
  align-items: center;
  gap: 10px;
  margin: 12px 0 16px;
  font-size: 13px;
}
.divider { color: var(--border); }
.price { color: var(--brand); font-weight: 600; }
.meta-row {
  display: flex;
  align-items: center;
  gap: 8px;
  color: var(--text-2);
  font-size: 13.5px;
  margin-top: 8px;
}
.vouchers, .reviews { padding: 20px 24px 24px; }
.v-head {
  display: flex;
  align-items: baseline;
  gap: 10px;
  margin-bottom: 14px;
}
.v-head h2 { margin: 0; font-size: 17px; }
.v-head .muted { font-size: 12.5px; }
.v-list { display: flex; flex-direction: column; gap: 12px; }
.voucher {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 16px;
  border: 1px solid var(--border);
  border-radius: 14px;
  padding: 16px 18px;
  background: linear-gradient(100deg, #fff8f4 0%, #fff 55%);
}
.v-title { font-size: 15px; font-weight: 600; }
.v-sub { font-size: 12.5px; margin: 3px 0 8px; }
.v-price { font-size: 24px; font-weight: 700; color: var(--brand); }
.v-price .cur { font-size: 14px; margin-right: 2px; }
.v-price .origin {
  font-size: 12px;
  color: var(--text-3);
  text-decoration: line-through;
  margin-left: 8px;
  font-weight: 400;
}
.v-right { text-align: right; display: flex; flex-direction: column; align-items: flex-end; gap: 6px; }
.v-time { font-size: 12px; }
.v-stock { font-size: 12px; }
.side { position: sticky; top: 84px; }
.side-card {
  padding: 24px 20px;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 6px;
}
.side-score { font-size: 40px; font-weight: 800; color: var(--brand); line-height: 1.1; }
.side-card .muted { font-size: 12.5px; margin: 2px 0 12px; }
.side-btn { width: 100%; margin: 4px 0 0 !important; }
@media (max-width: 900px) {
  .layout { grid-template-columns: 1fr; }
  .side { position: static; }
}
</style>
