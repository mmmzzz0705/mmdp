<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import AppHeader from '@/components/AppHeader.vue'
import { blogApi, imgUrl, shopApi, uploadApi } from '@/api'

const route = useRoute()
const router = useRouter()

const form = reactive({ title: '', content: '' })
const files = ref([]) // { name, url }
const fileListForUpload = computed(() =>
  files.value.map((f) => ({ name: f.name, url: f.url, status: 'success' }))
)
const selectedShop = ref(null)
const submitting = ref(false)

const dialogVisible = ref(false)
const shopKeyword = ref('')
const shopOptions = ref([])
const searching = ref(false)

async function doUpload(options) {
  try {
    const name = await uploadApi.blog(options.file)
    const item = { name, url: imgUrl(name) }
    files.value.push(item)
    options.onSuccess(item)
  } catch (e) {
    ElMessage.error(e.message)
    options.onError(e)
  }
}

function removeFile(file) {
  const idx = files.value.findIndex((f) => f.url === file.url)
  if (idx > -1) {
    const [removed] = files.value.splice(idx, 1)
    uploadApi.remove(removed.name).catch(() => {})
  }
}

async function searchShops() {
  searching.value = true
  try {
    shopOptions.value = (await shopApi.ofName(shopKeyword.value.trim())) || []
  } catch (e) {
    ElMessage.error(e.message)
  } finally {
    searching.value = false
  }
}

function pickShop(s) {
  selectedShop.value = s
  dialogVisible.value = false
}

async function publish() {
  if (!form.title.trim()) return ElMessage.warning('请填写标题')
  if (!form.content.trim()) return ElMessage.warning('写点内容再发布吧')
  submitting.value = true
  try {
    await blogApi.save({
      title: form.title.trim(),
      content: form.content.trim(),
      images: files.value.map((f) => f.name).join(','),
      shopId: selectedShop.value ? selectedShop.value.id : null
    })
    ElMessage.success('发布成功')
    router.push('/me')
  } catch (e) {
    ElMessage.error(e.message)
  } finally {
    submitting.value = false
  }
}

function openDialog() {
  dialogVisible.value = true
  if (!shopOptions.value.length) searchShops()
}

onMounted(async () => {
  // 从商户详情页跳转过来时自动带上商户
  const sid = Number(route.query.shopId)
  if (!sid) return
  try {
    const s = await shopApi.detail(sid)
    if (s && s.id) selectedShop.value = s
  } catch (e) {
    // 预选商户失败不影响发布
  }
})
</script>

<template>
  <div class="page">
    <AppHeader />
    <div class="container narrow">
      <div class="card editor">
        <div class="head">
          <h1>发布探店笔记</h1>
          <p class="muted">分享真实体验，帮助更多人发现好店</p>
        </div>

        <div class="field">
          <label>图片 <span class="muted">最多 9 张</span></label>
          <el-upload
            list-type="picture-card"
            :limit="9"
            :file-list="fileListForUpload"
            :http-request="doUpload"
            :on-remove="removeFile"
            accept="image/*"
          >
            <div class="upload-slot">
              <el-icon><Plus /></el-icon>
              <span>上传</span>
            </div>
          </el-upload>
        </div>

        <div class="field">
          <label>标题</label>
          <el-input v-model="form.title" maxlength="60" show-word-limit placeholder="一句话说清亮点，更容易上首页" size="large" />
        </div>

        <div class="field">
          <label>正文</label>
          <el-input
            v-model="form.content"
            type="textarea"
            :rows="10"
            maxlength="2000"
            show-word-limit
            placeholder="最近打卡了什么地方？味道、环境、服务怎么样？"
          />
        </div>

        <div class="field">
          <label>关联商户</label>
          <div class="shop-pick" @click="openDialog">
            <template v-if="selectedShop">
              <span class="picked">{{ selectedShop.name }}</span>
              <span class="muted">{{ selectedShop.area }}</span>
              <el-icon class="edit"><Edit /></el-icon>
            </template>
            <template v-else>
              <span class="muted">选择你打卡的商户（可选）</span>
              <el-icon><ArrowRight /></el-icon>
            </template>
          </div>
        </div>

        <div class="footer">
          <el-button size="large" round @click="router.back()">取消</el-button>
          <el-button type="primary" size="large" round :loading="submitting" @click="publish">
            发布笔记
          </el-button>
        </div>
      </div>
    </div>

    <el-dialog v-model="dialogVisible" title="选择商户" width="560px">
      <el-input
        v-model="shopKeyword"
        placeholder="输入商户名称搜索"
        clearable
        @keyup.enter="searchShops"
      >
        <template #append>
          <el-button @click="searchShops">搜索</el-button>
        </template>
      </el-input>
      <div v-loading="searching" class="shop-list">
        <div v-for="s in shopOptions" :key="s.id" class="shop-item" @click="pickShop(s)">
          <div>
            <div class="s-name">{{ s.name }}</div>
            <div class="muted s-area">{{ s.area }} · {{ s.address }}</div>
          </div>
          <el-icon><ArrowRight /></el-icon>
        </div>
        <el-empty v-if="!searching && !shopOptions.length" description="没有找到商户" :image-size="70" />
      </div>
    </el-dialog>
  </div>
</template>

<style scoped>
.narrow { max-width: 860px; }
.editor { margin-top: 26px; padding: 28px 32px 26px; }
.head h1 { margin: 0 0 4px; font-size: 22px; }
.head p { margin: 0 0 22px; font-size: 13px; }
.field { margin-bottom: 22px; }
.field > label {
  display: block;
  font-size: 13.5px;
  font-weight: 600;
  margin-bottom: 8px;
  color: var(--text-2);
}
.field > label .muted { font-weight: 400; font-size: 12px; }
.upload-slot { display: flex; flex-direction: column; align-items: center; gap: 2px; font-size: 12px; }
.shop-pick {
  display: flex;
  align-items: center;
  gap: 10px;
  border: 1px solid var(--border);
  border-radius: 12px;
  padding: 14px 16px;
  cursor: pointer;
  transition: all 0.15s;
}
.shop-pick:hover { border-color: var(--brand); background: var(--brand-soft); }
.picked { font-weight: 600; }
.edit { margin-left: auto; color: var(--text-3); }
.shop-pick .el-icon:last-child { margin-left: auto; }
.footer { display: flex; justify-content: flex-end; gap: 12px; padding-top: 6px; }
.shop-list { margin-top: 14px; max-height: 360px; overflow-y: auto; }
.shop-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 12px 14px;
  border-radius: 10px;
  cursor: pointer;
  transition: background 0.15s;
}
.shop-item:hover { background: var(--brand-soft); }
.s-name { font-size: 14px; font-weight: 600; margin-bottom: 3px; }
.s-area { font-size: 12px; }
</style>
