import http, { TOKEN_KEY } from './http'

/* ---------------- 认证 ---------------- */
export const authApi = {
  sendEmailCode: (email) => http.post('/user/email/code', null, { params: { email } }),
  register: (data) => http.post('/user/register', data),
  loginByEmail: (data) => http.post('/user/login/email', data),
  loginByPassword: (data) => http.post('/user/login/password', data),
  logout: () => http.post('/user/logout'),
  me: () => http.get('/user/me')
}

/* ---------------- 用户 ---------------- */
export const userApi = {
  get: (id) => http.get(`/user/${id}`),
  info: (id) => http.get(`/user/info/${id}`),
  updateProfile: (data) => http.put('/user/profile', data),
  sign: () => http.post('/user/sign'),
  signCount: () => http.get('/user/sign/count')
}

/* ---------------- 商户 ---------------- */
export const shopApi = {
  types: () => http.get('/shop-type/list'),
  detail: (id) => http.get(`/shop/${id}`),
  ofType: (params) => http.get('/shop/of/type', { params }),
  ofName: (name) => http.get('/shop/of/name', { params: { name } }),
  /** 地图按坐标检索附近商户，radius 单位米 */
  nearby: (params) => http.get('/shop/nearby', { params })
}

/* ---------------- 笔记 ---------------- */
export const blogApi = {
  hot: (current = 1) => http.get('/blog/hot', { params: { current } }),
  detail: (id) => http.get(`/blog/${id}`),
  likes: (id) => http.get(`/blog/likes/${id}`),
  like: (id) => http.put(`/blog/like/${id}`),
  mine: (current = 1) => http.get('/blog/of/me', { params: { current } }),
  ofUser: (id, current = 1) => http.get('/blog/of/user', { params: { id, current } }),
  followFeed: (lastId, offset = 0) =>
    http.get('/blog/of/follow', { params: { lastId, offset } }),
  save: (data) => http.post('/blog', data)
}

/* ---------------- 笔记评论 ---------------- */
export const commentApi = {
  list: (blogId) => http.get('/blog-comments/list', { params: { blogId } }),
  save: (blogId, content) => http.post('/blog-comments', { blogId, content }),
  remove: (id) => http.delete(`/blog-comments/${id}`)
}

/* ---------------- 关注 ---------------- */
export const followApi = {
  follow: (id, isFollow) => http.put(`/follow/${id}/${isFollow}`),
  isFollow: (id) => http.get(`/follow/or/not/${id}`),
  common: (id) => http.get(`/follow/common/${id}`)
}

/* ---------------- 优惠券 ---------------- */
export const voucherApi = {
  list: (shopId) => http.get(`/voucher/list/${shopId}`),
  seckill: (id) => http.post(`/voucher-order/seckill/${id}`)
}

/* ---------------- 上传 ---------------- */
export const uploadApi = {
  blog: (file) => {
    const form = new FormData()
    form.append('file', file)
    return http.post('/upload/blog', form, {
      headers: { 'Content-Type': 'multipart/form-data' }
    })
  },
  remove: (name) => http.get('/upload/blog/delete', { params: { name } })
}

/* ---------------- AI 小助手 ---------------- */
export const aiApi = {
  chat: (message, sessionId) => http.post('/ai/chat', { message, session_id: sessionId }),

  /** SSE 流式对话：逐块解析后端推送的事件，onEvent({ delta|tool|error|... }) */
  chatStream: async ({ message, sessionId, location, onEvent }) => {
    const headers = { 'Content-Type': 'application/json', Accept: 'text/event-stream' }
    const token = localStorage.getItem(TOKEN_KEY)
    if (token) headers.authorization = token

    const response = await fetch('/api/ai/chat/stream', {
      method: 'POST',
      headers,
      body: JSON.stringify({ message, session_id: sessionId, location })
    })
    if (!response.ok) throw new Error(`AI 服务返回 ${response.status}`)
    if (!response.body || !response.body.getReader) {
      throw new Error('当前浏览器不支持流式响应')
    }

    const reader = response.body.getReader()
    const decoder = new TextDecoder('utf-8')
    let buffer = ''
    while (true) {
      const { value, done } = await reader.read()
      if (done) break
      buffer += decoder.decode(value, { stream: true })
      let idx
      while ((idx = buffer.indexOf('\n\n')) >= 0) {
        const block = buffer.slice(0, idx)
        buffer = buffer.slice(idx + 2)
        for (const line of block.split('\n')) {
          if (!line.startsWith('data:')) continue
          const raw = line.slice(5).trim()
          if (!raw || raw === '[DONE]') continue
          try {
            onEvent(JSON.parse(raw))
          } catch {
            // 忽略格式异常的单个事件，不影响后续流
          }
        }
      }
    }
  }
}

/** 上传接口返回 "/blogs/1/2/x.jpg"，拼成可访问地址 */
export const imgUrl = (path) => {
  if (!path) return ''
  if (path.startsWith('http') || path.startsWith('/imgs')) return path
  return '/imgs' + path
}

/** 商户分类图标：数据库里存的是 "/types/ms.png" */
export const typeIcon = (icon) => (icon && icon.startsWith('/types') ? '/imgs' + icon : icon)
