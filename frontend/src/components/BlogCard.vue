<script setup>
import { computed } from 'vue'
import { useRouter } from 'vue-router'
import { imgUrl } from '@/api'

const props = defineProps({
  blog: { type: Object, required: true }
})
const emit = defineEmits(['like'])
const router = useRouter()

const cover = computed(() => {
  const images = props.blog.images || ''
  return imgUrl(String(images).split(',')[0])
})
const authorAvatar = computed(() => props.blog.icon || '/imgs/icons/default-icon.png')

function open() {
  router.push(`/blog/${props.blog.id}`)
}
</script>

<template>
  <article class="blog-card card" @click="open">
    <div class="cover">
      <img :src="cover" :alt="blog.title" loading="lazy" />
    </div>
    <div class="body">
      <h3 class="title clamp-2">{{ blog.title }}</h3>
      <div class="foot">
        <div class="author">
          <el-avatar :size="22" :src="authorAvatar" />
          <span class="name ellipsis">{{ blog.name || '点评用户' }}</span>
        </div>
        <button class="like" :class="{ active: blog.isLike }" @click.stop="emit('like', blog)">
          <el-icon><Star /></el-icon>
          <span>{{ blog.liked ?? 0 }}</span>
        </button>
      </div>
    </div>
  </article>
</template>

<style scoped>
.blog-card {
  overflow: hidden;
  cursor: pointer;
  transition: transform 0.18s ease, box-shadow 0.18s ease;
  display: flex;
  flex-direction: column;
}
.blog-card:hover {
  transform: translateY(-3px);
  box-shadow: var(--shadow-float);
}
.cover {
  aspect-ratio: 4 / 3;
  background: #f1f2f4;
  overflow: hidden;
}
.cover img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  transition: transform 0.3s ease;
}
.blog-card:hover .cover img {
  transform: scale(1.04);
}
.body {
  padding: 12px 14px 14px;
  display: flex;
  flex-direction: column;
  gap: 12px;
  flex: 1;
}
.title {
  margin: 0;
  font-size: 14px;
  line-height: 1.5;
  font-weight: 600;
  min-height: 42px;
}
.foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-top: auto;
}
.author {
  display: flex;
  align-items: center;
  gap: 6px;
  min-width: 0;
}
.name {
  font-size: 12px;
  color: var(--text-3);
  max-width: 90px;
}
.like {
  display: flex;
  align-items: center;
  gap: 4px;
  border: none;
  background: none;
  color: var(--text-3);
  font-size: 12px;
  cursor: pointer;
  padding: 2px 4px;
  border-radius: 6px;
}
.like:hover { background: var(--brand-soft); color: var(--brand); }
.like.active { color: var(--brand); }
</style>
