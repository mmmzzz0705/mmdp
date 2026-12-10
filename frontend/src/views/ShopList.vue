<script setup>
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import AppHeader from '@/components/AppHeader.vue'
import ShopCard from '@/components/ShopCard.vue'
import { shopApi } from '@/api'
import { defaultCity } from '@/utils/cities'

const route = useRoute()
const router = useRouter()

const types = ref([])
const shops = ref([])
const loading = ref(false)
const finished = ref(false)
const current = ref(1)
const sortBy = ref('default')

// 地图页传入坐标时按地点检索；否则沿用默认位置
const location = computed(() => {
  const x = Number(route.query.x)
  const y = Number(route.query.y)
  return Number.isFinite(x) && Number.isFinite(y) && x > 0 && y > 0
    ? { x, y, name: route.query.city || defaultCity.name }
    : { x: defaultCity.x, y: defaultCity.y, name: defaultCity.name }
})
const hasGeoQuery = computed(() => Number(route.query.x) > 0 && Number(route.query.y) > 0)
const cityName = computed(() => route.query.city || defaultCity.name)

const typeId = computed(() => Number(route.query.type || 0))
const typeName = computed(() => route.query.name || '')
const isSearch = computed(() => !typeId.value && !!typeName.value)

const sortedShops = computed(() => {
  const list = shops.value.slice()
  if (sortBy.value === 'comments') list.sort((a, b) => (b.comments || 0) - (a.comments || 0))
  if (sortBy.value === 'score') list.sort((a, b) => (b.score || 0) - (a.score || 0))
  return list
})

async function loadTypes() {
  try {
    types.value = (await shopApi.types()) || []
  } catch (e) {
    /* 分类加载失败不阻塞列表 */
  }
}

async function loadShops(reset = false) {
  if (loading.value) return
  if (reset) {
    shops.value = []
    current.value = 1
    finished.value = false
  }
  if (finished.value) return
  loading.value = true
  try {
    let list = []
    if (isSearch.value) {
      list = (await shopApi.ofName(typeName.value)) || []
    } else if (hasGeoQuery.value) {
      list = (await shopApi.nearby({
        x: location.value.x,
        y: location.value.y,
        radius: 10000,
        current: current.value,
        pageSize: 10
      })) || []
    } else if (typeId.value) {
      list = (await shopApi.ofType({ typeId: typeId.value, current: current.value, ...location.value })) || []
    } else {
      list = (await shopApi.ofName('')) || []
    }
    if (!list.length) finished.value = true
    shops.value = shops.value.concat(list)
    current.value += 1
  } catch (e) {
    ElMessage.error(e.message)
    finished.value = true
  } finally {
    loading.value = false
  }
}

function changeType(id) {
  const t = types.value.find((x) => x.id === id)
  router.push({ path: '/shops', query: id ? { type: id, name: t ? t.name : '' } : {} })
}

function onScroll() {
  const el = document.documentElement
  if (el.scrollTop + window.innerHeight + 200 >= el.scrollHeight) loadShops()
}

watch(
  () => route.fullPath,
  () => loadShops(true)
)

onMounted(() => {
  loadTypes()
  loadShops(true)
  window.addEventListener('scroll', onScroll, { passive: true })
})
onBeforeUnmount(() => window.removeEventListener('scroll', onScroll))
</script>

<template>
  <div class="page">
    <AppHeader />
    <div class="container">
      <div class="head">
        <div>
          <h1>{{ isSearch ? `“${typeName}” 的搜索结果` : typeName || '全部好店' }}</h1>
          <p class="muted">{{ cityName }} · 共 {{ sortedShops.length }} 家</p>
        </div>
        <div class="controls">
          <el-button @click="router.push({ path: '/map', query: { city: cityName, x: location.x, y: location.y } })">
            地图找店
          </el-button>
          <el-select
            :model-value="typeId"
            placeholder="全部分类"
            class="type-select"
            @change="changeType"
          >
            <el-option label="全部分类" :value="0" />
            <el-option v-for="t in types" :key="t.id" :label="t.name" :value="t.id" />
          </el-select>
          <el-radio-group v-model="sortBy" class="sort">
            <el-radio-button value="default">综合</el-radio-button>
            <el-radio-button value="comments">人气</el-radio-button>
            <el-radio-button value="score">评分</el-radio-button>
          </el-radio-group>
        </div>
      </div>

      <div class="list">
        <ShopCard v-for="s in sortedShops" :key="s.id" :shop="s" />
      </div>

      <div v-if="loading" class="loading">
        <el-skeleton v-for="i in 2" :key="i" animated>
          <template #template>
            <el-skeleton-item variant="rect" style="height: 142px; border-radius: 18px" />
          </template>
        </el-skeleton>
      </div>

      <el-empty v-if="!loading && !sortedShops.length" description="没有找到相关商户，换个关键词试试" />
      <div v-if="finished && sortedShops.length" class="end">— 已经到底啦 —</div>
    </div>
  </div>
</template>

<style scoped>
.head {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 16px;
  margin: 26px 0 18px;
  flex-wrap: wrap;
}
.head h1 { margin: 0 0 4px; font-size: 24px; letter-spacing: -0.3px; }
.head p { margin: 0; font-size: 13px; }
.controls { display: flex; gap: 12px; align-items: center; flex-wrap: wrap; }
.type-select { width: 148px; }
.list {
  display: grid;
  grid-template-columns: repeat(2, 1fr);
  gap: 14px;
}
.loading { display: grid; grid-template-columns: repeat(2, 1fr); gap: 14px; margin-top: 14px; }
.end { text-align: center; color: var(--text-3); font-size: 12.5px; padding: 30px 0; }
@media (max-width: 820px) {
  .list, .loading { grid-template-columns: 1fr; }
}
</style>
