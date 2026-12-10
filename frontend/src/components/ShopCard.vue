<script setup>
import { computed } from 'vue'
import { useRouter } from 'vue-router'
import { imgUrl } from '@/api'

const props = defineProps({
  shop: { type: Object, required: true }
})
const router = useRouter()

const cover = computed(() => imgUrl(String(props.shop.images || '').split(',')[0]))
const score = computed(() => Number(props.shop.score || 0) / 10)

function formatDistance(d) {
  if (d == null || d === '') return ''
  const n = Number(d)
  if (Number.isNaN(n)) return ''
  return n < 1000 ? `${n.toFixed(0)}m` : `${(n / 1000).toFixed(1)}km`
}
</script>

<template>
  <article class="shop-card card" @click="router.push(`/shop/${shop.id}`)">
    <div class="cover"><img :src="cover" :alt="shop.name" loading="lazy" /></div>
    <div class="body">
      <div class="top">
        <h3 class="name ellipsis">{{ shop.name }}</h3>
        <span class="price">¥{{ shop.avgPrice }}<small>/人</small></span>
      </div>
      <div class="rate">
        <el-rate :model-value="score" disabled allow-half size="small" />
        <span class="score">{{ score.toFixed(1) }}</span>
        <span class="comments">{{ shop.comments }}条评价</span>
      </div>
      <div class="meta">
        <span class="area">{{ shop.area }}</span>
        <span v-if="formatDistance(shop.distance)" class="distance">
          · {{ formatDistance(shop.distance) }}
        </span>
      </div>
      <div class="address ellipsis">
        <el-icon><Location /></el-icon>
        <span>{{ shop.address }}</span>
      </div>
    </div>
  </article>
</template>

<style scoped>
.shop-card {
  display: flex;
  gap: 14px;
  padding: 12px;
  cursor: pointer;
  transition: transform 0.18s ease, box-shadow 0.18s ease;
}
.shop-card:hover {
  transform: translateY(-2px);
  box-shadow: var(--shadow-float);
}
.cover {
  width: 148px;
  height: 118px;
  border-radius: 12px;
  overflow: hidden;
  flex-shrink: 0;
  background: #f1f2f4;
}
.cover img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}
.body {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 7px;
}
.top {
  display: flex;
  align-items: baseline;
  gap: 10px;
}
.name {
  margin: 0;
  font-size: 16px;
  font-weight: 650;
  flex: 1;
  min-width: 0;
}
.price {
  color: var(--brand);
  font-weight: 600;
  font-size: 15px;
  white-space: nowrap;
}
.price small {
  color: var(--text-3);
  font-weight: 400;
  font-size: 12px;
}
.rate {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 12px;
  color: var(--text-3);
}
.score {
  color: var(--brand);
  font-weight: 600;
}
.meta {
  font-size: 12px;
  color: var(--text-2);
}
.address {
  display: flex;
  align-items: center;
  gap: 4px;
  font-size: 12px;
  color: var(--text-3);
  max-width: 100%;
}
@media (max-width: 640px) {
  .cover { width: 104px; height: 92px; }
  .name { font-size: 15px; }
}
</style>
