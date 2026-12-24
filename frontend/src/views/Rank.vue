<script setup>
import { onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import AppHeader from '@/components/AppHeader.vue'
import ShopCard from '@/components/ShopCard.vue'
import { shopApi } from '@/api'

const types = ref([])
const typeId = ref(null)
const shops = ref([])
const loading = ref(false)

async function loadTypes() {
  try {
    types.value = (await shopApi.types()) || []
  } catch (e) {
    types.value = []
  }
}

async function loadRank() {
  loading.value = true
  try {
    shops.value = (await shopApi.rank({ typeId: typeId.value || undefined, limit: 20 })) || []
  } catch (e) {
    ElMessage.error(e.message)
    shops.value = []
  } finally {
    loading.value = false
  }
}

function chooseType(id) {
  typeId.value = id
  loadRank()
}

onMounted(() => {
  loadTypes()
  loadRank()
})
</script>

<template>
  <div class="page">
    <AppHeader />
    <div class="container">
      <div class="head">
        <div>
          <h1>城市热榜</h1>
          <p class="muted">评分 60% + 销量 25% + 评价数 15% 综合计算，每日更新</p>
        </div>
      </div>

      <div class="filters card">
        <button class="chip" :class="{ active: !typeId }" @click="chooseType(null)">全部</button>
        <button
          v-for="t in types"
          :key="t.id"
          class="chip"
          :class="{ active: typeId === t.id }"
          @click="chooseType(t.id)"
        >
          {{ t.name }}
        </button>
      </div>

      <div v-loading="loading" class="rank-list">
        <div v-for="(s, i) in shops" :key="s.id" class="rank-item">
          <div class="rank-no" :class="{ top: i < 3 }">{{ i + 1 }}</div>
          <ShopCard :shop="s" class="rank-card" />
        </div>
      </div>
      <el-empty v-if="!loading && !shops.length" description="该分类暂无上榜商户" />
    </div>
  </div>
</template>

<style scoped>
.head { margin: 26px 0 16px; }
.head h1 { margin: 0 0 4px; font-size: 24px; }
.head p { margin: 0; font-size: 13px; }
.filters { display: flex; gap: 8px; padding: 12px 14px; margin-bottom: 16px; flex-wrap: wrap; }
.chip {
  border: 1px solid var(--border);
  background: #fff;
  color: var(--text-2);
  font-size: 13px;
  padding: 5px 14px;
  border-radius: 999px;
  cursor: pointer;
}
.chip:hover, .chip.active { border-color: var(--brand); color: var(--brand); background: var(--brand-soft); }
.rank-list { display: grid; grid-template-columns: repeat(2, 1fr); gap: 14px; }
.rank-item { display: flex; align-items: stretch; gap: 10px; }
.rank-no {
  width: 34px;
  flex-shrink: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 20px;
  font-weight: 800;
  color: var(--text-3);
}
.rank-no.top { color: var(--brand); }
.rank-card { flex: 1; min-width: 0; }
@media (max-width: 820px) {
  .rank-list { grid-template-columns: 1fr; }
}
</style>
