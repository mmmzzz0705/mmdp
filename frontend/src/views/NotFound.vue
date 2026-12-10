<script setup>
import { useRouter } from 'vue-router'
const router = useRouter()
</script>

<template>
  <div class="nf">
    <div class="code">404</div>
    <p>页面走丢了，去首页看看有什么好吃的吧</p>
    <el-button type="primary" round size="large" @click="router.push('/')">回到首页</el-button>
  </div>
</template>

<style scoped>
.nf {
  min-height: 100vh;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 14px;
  background: #fff;
}
.code {
  font-size: 96px;
  font-weight: 800;
  background: linear-gradient(120deg, var(--brand), #ffb185);
  -webkit-background-clip: text;
  background-clip: text;
  color: transparent;
  line-height: 1;
}
.nf p { color: var(--text-2); margin: 0 0 6px; }
</style>
