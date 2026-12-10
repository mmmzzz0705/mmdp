<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import AppHeader from '@/components/AppHeader.vue'
import CityMap from '@/components/CityMap.vue'
import { shopApi, imgUrl } from '@/api'
import { cities, defaultCity, findCity, formatCoord } from '@/utils/cities'

const route = useRoute()
const router = useRouter()

const mapRef = ref(null)
const city = ref(findCity(route.query.city))
const location = ref({
  x: Number(route.query.x) || defaultCity.x,
  y: Number(route.query.y) || defaultCity.y,
  name: route.query.city || defaultCity.name
})
const placeInfo = ref({ address: '', city: '', district: '' })
const keyword = ref('')
const suggestions = ref([])
const radius = ref(10000)
const typeId = ref(null)
const types = ref([])
const shops = ref([])
const activeId = ref(null)
const loading = ref(false)
const searched = ref(false)

const typeName = computed(() => types.value.find((t) => Number(t.id) === Number(typeId.value))?.name || '')
const currentLabel = computed(() => placeInfo.value.district || city.value.name || '当前位置')
const cover = (shop) => imgUrl(String(shop.images || '').split(',')[0])
const score = (shop) => (Number(shop.score || 0) / 10).toFixed(1)
const distance = (d) => (d == null ? '' : d < 1000 ? `${d.toFixed(0)}m` : `${(d / 1000).toFixed(1)}km`)

function applyLocation(loc) {
  const x = Number(loc.x)
  const y = Number(loc.y)
  if (!Number.isFinite(x) || !Number.isFinite(y)) return
  location.value = { x, y, name: loc.name || loc.title || '地图中心' }
  activeId.value = null
  mapRef.value?.setCenter(x, y, 13)
  resolveAddress(x, y)
  loadShops()
}

async function resolveAddress(x, y) {
  const info = await mapRef.value?.getAddress(x, y)
  placeInfo.value = info && info.address
    ? info
    : { address: `${city.value.name} · ${formatCoord(y)}°N, ${formatCoord(x)}°E`, city: city.value.name, district: '' }
}

async function loadShops() {
  loading.value = true
  searched.value = true
  try {
    shops.value = (await shopApi.nearby({
      x: location.value.x,
      y: location.value.y,
      radius: radius.value,
      typeId: typeId.value || undefined,
      current: 1,
      pageSize: 30
    })) || []
  } catch (e) {
    shops.value = []
    ElMessage.error(e.message)
  } finally {
    loading.value = false
  }
}

function chooseCity(name) {
  const c = findCity(name)
  city.value = c
  keyword.value = ''
  suggestions.value = []
  placeInfo.value = { address: '', city: c.name, district: '' }
  applyLocation({ x: c.x, y: c.y, name: c.name })
}

async function fetchSuggestions(query, cb) {
  const kw = query.trim()
  if (!kw) return cb([])
  const list = await mapRef.value?.suggest(kw, city.value.name)
  suggestions.value = list || []
  cb((list || []).map((p) => ({ ...p, value: p.title })))
}

function chooseSuggestion(item) {
  if (!Number.isFinite(item.x)) return
  keyword.value = item.title
  suggestions.value = []
  applyLocation({ x: item.x, y: item.y, name: item.title, address: item.address })
  if (item.city) {
    const matched = cities.find((c) => item.city.includes(c.name))
    if (matched) city.value = matched
  }
}

function searchHere() {
  const center = mapRef.value?.getCenter()
  if (center) applyLocation({ ...center, name: '地图中心' })
}

function focusShop(id) {
  activeId.value = id
  const shop = shops.value.find((s) => Number(s.id) === Number(id))
  if (shop) mapRef.value?.setCenter(shop.x, shop.y, 15)
}

function openShop(id) {
  router.push(`/shop/${id}`)
}

onMounted(async () => {
  try {
    types.value = (await shopApi.types()) || []
  } catch (e) {
    // 分类不是地图页必选项
  }
  applyLocation({ ...location.value })
})
</script>

<template>
  <div class="page">
    <AppHeader />
    <div class="container map-page">
      <div class="head">
        <div>
          <h1>地图找店</h1>
          <p class="muted">切换城市或搜索地点，地图上查看附近商户</p>
        </div>
        <div class="city-picker">
          <el-select :model-value="city.name" placeholder="选择城市" @change="chooseCity">
            <el-option v-for="c in cities" :key="c.name" :label="c.name" :value="c.name" />
          </el-select>
        </div>
      </div>

      <div class="toolbar card">
        <el-autocomplete
          v-model="keyword"
          class="place-search"
          :fetch-suggestions="fetchSuggestions"
          placeholder="搜索城市地标、商圈或地址"
          clearable
          @select="chooseSuggestion"
        >
          <template #prefix><el-icon><Search /></el-icon></template>
        </el-autocomplete>
        <el-select v-model="typeId" placeholder="全部分类" class="type-select" @change="loadShops">
          <el-option label="全部分类" :value="null" />
          <el-option v-for="t in types" :key="t.id" :label="t.name" :value="t.id" />
        </el-select>
        <el-select v-model="radius" class="radius-select" @change="loadShops">
          <el-option label="1 公里内" :value="1000" />
          <el-option label="3 公里内" :value="3000" />
          <el-option label="5 公里内" :value="5000" />
          <el-option label="10 公里内" :value="10000" />
          <el-option label="全城 50 公里" :value="50000" />
        </el-select>
        <el-button type="primary" @click="searchHere">查看此区域</el-button>
      </div>

      <div class="layout">
        <aside class="side">
          <div class="place-info card">
            <div class="place-head">
              <el-icon><Location /></el-icon>
              <strong>{{ location.name }}</strong>
              <el-tag v-if="typeName" size="small" effect="plain">{{ typeName }}</el-tag>
            </div>
            <div class="muted address">{{ placeInfo.address || '正在获取地点信息…' }}</div>
            <div class="coords">GCJ-02 · {{ formatCoord(location.y) }}, {{ formatCoord(location.x) }}</div>
          </div>

          <div class="result-head">
            <span>附近商户 · {{ shops.length }} 家</span>
            <span class="muted">{{ currentLabel }}</span>
          </div>

          <div v-if="loading" class="skeletons">
            <el-skeleton v-for="i in 3" :key="i" animated>
              <template #template>
                <el-skeleton-item variant="rect" style="height: 88px; border-radius: 14px" />
              </template>
            </el-skeleton>
          </div>

          <div class="shop-list">
            <article
              v-for="s in shops"
              :key="s.id"
              class="mini-shop card"
              :class="{ active: activeId === s.id }"
              @click="focusShop(s.id)"
              @dblclick="openShop(s.id)"
            >
              <img :src="cover(s)" :alt="s.name" />
              <div class="mini-body">
                <div class="mini-title">
                  <span class="ellipsis">{{ s.name }}</span>
                  <b>{{ score(s) }}</b>
                </div>
                <div class="mini-meta">
                  <span>¥{{ s.avgPrice }}/人</span>
                  <span v-if="distance(s.distance)" class="dist">{{ distance(s.distance) }}</span>
                  <span class="ellipsis">{{ s.address }}</span>
                </div>
              </div>
              <button class="go" @click.stop="openShop(s.id)">详情</button>
            </article>
          </div>

          <el-empty v-if="!loading && searched && !shops.length" description="该区域暂无商户，试试切换城市或扩大范围" />
        </aside>

        <main class="map-area">
          <CityMap
            ref="mapRef"
            :location="location"
            :shops="shops"
            :active-id="activeId"
            @select-shop="focusShop"
          />
          <div class="map-tip">拖拽地图后点「查看此区域」，可重新获取当前位置附近的商户</div>
        </main>
      </div>
    </div>
  </div>
</template>

<style scoped>
.map-page { padding-bottom: 40px; }
.head { display: flex; justify-content: space-between; align-items: flex-end; margin: 26px 0 16px; gap: 16px; }
.head h1 { margin: 0 0 4px; font-size: 24px; }
.head p { margin: 0; font-size: 13px; }
.city-picker :deep(.el-select) { width: 150px; }
.toolbar { display: flex; gap: 10px; padding: 12px; margin-bottom: 16px; flex-wrap: wrap; }
.place-search { width: 300px; }
.type-select { width: 150px; }
.radius-select { width: 150px; }
.layout { display: grid; grid-template-columns: 400px 1fr; gap: 16px; align-items: start; }
.place-info { padding: 14px 16px; margin-bottom: 12px; }
.place-head { display: flex; align-items: center; gap: 8px; font-size: 15px; margin-bottom: 6px; }
.place-head .el-icon { color: var(--brand); }
.address { font-size: 12.5px; line-height: 1.5; }
.coords { font-size: 11.5px; color: var(--text-3); margin-top: 6px; }
.result-head { display: flex; justify-content: space-between; font-size: 13px; font-weight: 600; padding: 4px 2px 10px; }
.result-head .muted { font-weight: 400; }
.skeletons { display: grid; gap: 8px; }
.shop-list { display: grid; gap: 10px; }
.mini-shop { display: flex; align-items: center; gap: 10px; padding: 9px; cursor: pointer; transition: border-color 0.15s; }
.mini-shop:hover, .mini-shop.active { border-color: var(--brand); }
.mini-shop img { width: 68px; height: 68px; border-radius: 10px; object-fit: cover; flex-shrink: 0; background: #f1f2f4; }
.mini-body { flex: 1; min-width: 0; }
.mini-title { display: flex; justify-content: space-between; gap: 8px; font-size: 14px; font-weight: 600; }
.mini-title b { color: var(--brand); }
.mini-meta { display: flex; gap: 6px; align-items: center; font-size: 12px; color: var(--text-3); margin-top: 6px; }
.mini-meta .dist { color: var(--brand); }
.mini-meta .ellipsis { flex: 1; min-width: 0; }
.go { border: 1px solid var(--border); background: #fff; color: var(--text-2); font-size: 12px; padding: 5px 8px; border-radius: 8px; cursor: pointer; }
.go:hover { color: var(--brand); border-color: var(--brand); }
.map-area { position: sticky; top: 84px; }
.map-tip { font-size: 12px; color: var(--text-3); margin-top: 8px; }
@media (max-width: 1080px) {
  .layout { grid-template-columns: 1fr; }
  .map-area { position: static; }
  .place-search { width: 100%; }
}
</style>
