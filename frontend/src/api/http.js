import axios from 'axios'

export const TOKEN_KEY = 'hmdp_token'

const http = axios.create({
  baseURL: '/api',
  timeout: 15000
})

http.interceptors.request.use((config) => {
  const token = localStorage.getItem(TOKEN_KEY)
  if (token) config.headers.authorization = token
  return config
})

http.interceptors.response.use(
  (response) => {
    const body = response.data
    if (body && body.success === false) {
      return Promise.reject(new Error(body.errorMsg || '请求失败'))
    }
    // 直接返回后端的 data，页面拿到的就是业务数据
    return body ? body.data : null
  },
  (error) => {
    const status = error.response && error.response.status
    if (status === 401) {
      localStorage.removeItem(TOKEN_KEY)
      const current = window.location.pathname + window.location.search
      if (!current.startsWith('/login')) {
        window.location.href = '/login?redirect=' + encodeURIComponent(current)
      }
      return Promise.reject(new Error('请先登录'))
    }
    const msg =
      (error.response && error.response.data && error.response.data.errorMsg) ||
      (error.code === 'ECONNABORTED' ? '请求超时，请稍后重试' : '服务器开小差了，请稍后再试')
    return Promise.reject(new Error(msg))
  }
)

export default http
