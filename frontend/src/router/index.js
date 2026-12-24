import { createRouter, createWebHistory } from 'vue-router'
import { useUserStore } from '@/stores/user'

const routes = [
  { path: '/', name: 'home', component: () => import('@/views/Home.vue') },
  { path: '/login', name: 'login', component: () => import('@/views/Login.vue') },
  { path: '/shops', name: 'shops', component: () => import('@/views/ShopList.vue') },
  { path: '/map', name: 'mapExplore', component: () => import('@/views/MapExplore.vue') },
  { path: '/rank', name: 'rank', component: () => import('@/views/Rank.vue') },
  { path: '/shop/:id', name: 'shopDetail', component: () => import('@/views/ShopDetail.vue') },
  { path: '/blog/:id', name: 'blogDetail', component: () => import('@/views/BlogDetail.vue') },
  {
    path: '/blog/edit',
    name: 'blogEdit',
    component: () => import('@/views/BlogEdit.vue'),
    meta: { auth: true }
  },
  { path: '/me', name: 'me', component: () => import('@/views/Profile.vue'), meta: { auth: true } },
  {
    path: '/me/edit',
    name: 'meEdit',
    component: () => import('@/views/ProfileEdit.vue'),
    meta: { auth: true }
  },
  { path: '/user/:id', name: 'user', component: () => import('@/views/UserProfile.vue') },
  { path: '/:pathMatch(.*)*', name: 'notFound', component: () => import('@/views/NotFound.vue') }
]

const router = createRouter({
  history: createWebHistory(),
  routes,
  scrollBehavior: () => ({ top: 0 })
})

router.beforeEach((to) => {
  const store = useUserStore()
  if (to.meta.auth && !store.isLogin) {
    return { path: '/login', query: { redirect: to.fullPath } }
  }
  if (to.name === 'login' && store.isLogin) {
    return { path: '/' }
  }
  return true
})

export default router
