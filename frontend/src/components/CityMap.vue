<script setup>
import { onBeforeUnmount, onMounted, ref, shallowRef, watch } from 'vue'

const props = defineProps({
  location: { type: Object, required: true },
  shops: { type: Array, default: () => [] },
  activeId: { type: [Number, String], default: null }
})
const emit = defineEmits(['select-shop'])

const mapEl = ref(null)
const map = shallowRef(null)
const markerLayer = shallowRef(null)
const ready = ref(false)
const sdkFailed = ref(false)

const pin = (color) =>
  'data:image/svg+xml;charset=utf-8,' +
  encodeURIComponent(
    `<svg xmlns="http://www.w3.org/2000/svg" width="32" height="40" viewBox="0 0 32 40"><path d="M16 0C7.2 0 0 7.2 0 16c0 11 16 24 16 24s16-13 16-24C32 7.2 24.8 0 16 0z" fill="${color}"/><circle cx="16" cy="15" r="6" fill="#fff"/></svg>`
  )

function renderMarkers() {
  if (!markerLayer.value || !window.TMap) return
  const geometries = props.shops
    .filter((s) => s.x != null && s.y != null)
    .map((s) => ({
      id: String(s.id),
      styleId: String(s.id) === String(props.activeId) ? 'active' : 'shop',
      position: new window.TMap.LatLng(s.y, s.x)
    }))
  markerLayer.value.setGeometries(geometries)
}

onMounted(() => {
  const TMap = window.TMap
  if (!TMap || !mapEl.value) {
    sdkFailed.value = true
    return
  }
  try {
    map.value = new TMap.Map(mapEl.value, {
      center: new TMap.LatLng(props.location.y, props.location.x),
      zoom: 13
    })
    markerLayer.value = new TMap.MultiMarker({
      map: map.value,
      styles: {
        shop: new TMap.MarkerStyle({ width: 32, height: 40, src: pin('#FF6633') }),
        active: new TMap.MarkerStyle({ width: 32, height: 40, src: pin('#1B4DFF') })
      },
      geometries: []
    })
    markerLayer.value.on('click', (evt) => {
      if (evt && evt.geometry && evt.geometry.id) emit('select-shop', Number(evt.geometry.id))
    })
    ready.value = true
    renderMarkers()
  } catch (e) {
    sdkFailed.value = true
  }
})

onBeforeUnmount(() => {
  markerLayer.value = null
  map.value = null
})

watch(
  () => [props.location.x, props.location.y],
  ([x, y]) => {
    if (ready.value && map.value) map.value.setCenter(new window.TMap.LatLng(y, x))
  }
)
watch(() => [props.shops, props.activeId], renderMarkers, { deep: false })

/** 关键词地点提示；传入城市名时固定在该城市检索 */
async function suggest(keyword, region) {
  if (!ready.value || !window.TMap.service) return []
  try {
    const svc = new window.TMap.service.Suggestion({
      pageSize: 8,
      region: region || '',
      regionFix: !!region
    })
    const res = await svc.getSuggestions({ keyword, addressFormat: 'short' })
    return (res && res.data ? res.data : []).map((p) => {
      const loc = p.location || {}
      const lng = typeof loc.getLng === 'function' ? loc.getLng() : loc.lng
      const lat = typeof loc.getLat === 'function' ? loc.getLat() : loc.lat
      const ad = p.ad_info || {}
      return {
        id: p.id,
        title: p.title,
        address: p.address || '',
        x: Number(lng),
        y: Number(lat),
        city: p.city || ad.city || '',
        district: ad.district || ''
      }
    }).filter((p) => Number.isFinite(p.x) && Number.isFinite(p.y))
  } catch (e) {
    return []
  }
}

/** 逆地址解析：地图坐标 -> 行政区/详细地址 */
async function getAddress(x, y) {
  if (!ready.value || !window.TMap.service) return null
  try {
    const res = await new window.TMap.service.Geocoder().getAddress({
      location: new window.TMap.LatLng(y, x)
    })
    const r = (res && res.result) || {}
    const comp = r.address_component || {}
    return { address: r.address || '', city: comp.city || '', district: comp.district || '' }
  } catch (e) {
    return null
  }
}

function getCenter() {
  if (!ready.value || !map.value) return null
  const c = map.value.getCenter()
  if (!c) return null
  const lng = typeof c.getLng === 'function' ? c.getLng() : c.lng
  const lat = typeof c.getLat === 'function' ? c.getLat() : c.lat
  return { x: Number(lng), y: Number(lat) }
}

function setCenter(x, y, zoom) {
  if (!ready.value || !map.value) return
  map.value.setCenter(new window.TMap.LatLng(y, x))
  if (zoom) map.value.setZoom(zoom)
}

defineExpose({ suggest, getAddress, getCenter, setCenter, ready, sdkFailed })
</script>

<template>
  <div class="map-wrap">
    <div ref="mapEl" class="map-canvas"></div>
    <div v-if="sdkFailed" class="map-fallback">
      地图 SDK 未加载：当前环境未注入地图代理。城市与地点检索仍可使用，商户列表按所选坐标展示。
    </div>
  </div>
</template>

<style scoped>
.map-wrap { position: relative; height: 480px; border-radius: 16px; overflow: hidden; background: #eef1f5; }
.map-canvas { width: 100%; height: 100%; }
.map-fallback {
  position: absolute;
  left: 16px;
  right: 16px;
  bottom: 16px;
  padding: 10px 14px;
  border-radius: 10px;
  background: rgba(255, 255, 255, 0.94);
  color: var(--text-2);
  font-size: 12.5px;
  box-shadow: var(--shadow);
}
</style>
