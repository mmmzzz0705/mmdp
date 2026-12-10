<script setup>
import { onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import AppHeader from '@/components/AppHeader.vue'
import { imgUrl, uploadApi, userApi } from '@/api'
import { useUserStore } from '@/stores/user'

const router = useRouter()
const store = useUserStore()

const form = reactive({ nickName: '', introduce: '', icon: '' })
const saving = ref(false)
const uploading = ref(false)
const fileInput = ref(null)

function fill() {
  form.nickName = store.profile?.nickName || ''
  form.icon = store.profile?.icon || ''
  userApi
    .info(store.profile.id)
    .then((info) => {
      form.introduce = (info && info.introduce) || ''
    })
    .catch(() => {})
}

async function onFile(e) {
  const file = e.target.files && e.target.files[0]
  if (!file) return
  uploading.value = true
  try {
    const name = await uploadApi.blog(file)
    form.icon = imgUrl(name)
    ElMessage.success('头像已上传，记得保存')
  } catch (err) {
    ElMessage.error(err.message)
  } finally {
    uploading.value = false
    e.target.value = ''
  }
}

async function save() {
  if (!form.nickName.trim()) return ElMessage.warning('昵称不能为空')
  saving.value = true
  try {
    await userApi.updateProfile({
      nickName: form.nickName.trim(),
      introduce: form.introduce,
      icon: form.icon
    })
    await store.fetchMe(true)
    ElMessage.success('保存成功')
    router.push('/me')
  } catch (e) {
    ElMessage.error(e.message)
  } finally {
    saving.value = false
  }
}

onMounted(() => {
  if (store.profile) fill()
  else store.fetchMe(true).then(fill)
})
</script>

<template>
  <div class="page">
    <AppHeader />
    <div class="container narrow">
      <div class="card box">
        <div class="head">
          <h1>编辑资料</h1>
          <p class="muted">完善资料，让更多人认识你</p>
        </div>

        <div class="row">
          <label>头像</label>
          <div class="avatar-pick">
            <el-avatar :size="64" :src="form.icon || '/imgs/icons/default-icon.png'" />
            <div>
              <el-button round :loading="uploading" @click="fileInput.click()">更换头像</el-button>
              <div class="muted hint">支持 jpg / png，建议 200×200</div>
            </div>
            <input ref="fileInput" type="file" accept="image/*" hidden @change="onFile" />
          </div>
        </div>

        <div class="row">
          <label>邮箱</label>
          <div class="static">
            <el-icon><Message /></el-icon>
            {{ store.profile?.email || '—' }}
            <span class="muted">（登录账号，暂不支持修改）</span>
          </div>
        </div>

        <div class="row">
          <label>昵称</label>
          <el-input v-model="form.nickName" maxlength="32" show-word-limit size="large" placeholder="给自己起个名字" />
        </div>

        <div class="row">
          <label>个人介绍</label>
          <el-input
            v-model="form.introduce"
            type="textarea"
            :rows="4"
            maxlength="128"
            show-word-limit
            placeholder="介绍一下自己，比如喜欢吃什么"
          />
        </div>

        <div class="footer">
          <el-button size="large" round @click="router.back()">返回</el-button>
          <el-button type="primary" size="large" round :loading="saving" @click="save">保存修改</el-button>
        </div>
      </div>
    </div>
  </div>
</template>

<style scoped>
.narrow { max-width: 720px; }
.box { margin-top: 26px; padding: 28px 32px 26px; }
.head h1 { margin: 0 0 4px; font-size: 22px; }
.head p { margin: 0 0 24px; font-size: 13px; }
.row {
  display: grid;
  grid-template-columns: 92px 1fr;
  align-items: start;
  gap: 16px;
  padding: 16px 0;
  border-bottom: 1px solid var(--border);
}
.row > label { font-size: 13.5px; color: var(--text-2); padding-top: 10px; }
.avatar-pick { display: flex; align-items: center; gap: 16px; }
.hint { font-size: 11.5px; margin-top: 6px; }
.static { display: flex; align-items: center; gap: 6px; font-size: 14px; padding-top: 10px; }
.static .muted { font-size: 12px; }
.footer { display: flex; justify-content: flex-end; gap: 12px; padding-top: 24px; }
</style>
