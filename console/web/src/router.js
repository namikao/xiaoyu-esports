import { createRouter, createWebHistory } from 'vue-router'
import { auth, checkLogin } from './api'

const routes = [
  { path: '/login', name: 'login', component: () => import('./views/Login.vue'), meta: { public: true } },
  { path: '/', redirect: '/appearance' },
  { path: '/appearance', name: 'appearance', component: () => import('./views/Appearance.vue') },
  { path: '/media', name: 'media', component: () => import('./views/Media.vue') },
  { path: '/announcements', name: 'announcements', component: () => import('./views/Announcements.vue') },
  { path: '/modules', name: 'modules', component: () => import('./views/Modules.vue') },
  { path: '/inject', name: 'inject', component: () => import('./views/InjectLibs.vue') },
  { path: '/game', name: 'game', component: () => import('./views/GameVersions.vue') },
  { path: '/service', name: 'service', component: () => import('./views/Service.vue') },
  { path: '/users', name: 'users', component: () => import('./views/Users.vue') },
  { path: '/lottery', name: 'lottery', component: () => import('./views/Lottery.vue') },
  { path: '/cards', name: 'cards', component: () => import('./views/Cards.vue') },
  { path: '/lottery-logs', name: 'lottery-logs', component: () => import('./views/LotteryLogs.vue') },
  { path: '/version', name: 'version', component: () => import('./views/Version.vue') },
  { path: '/redeems', name: 'redeems', component: () => import('./views/Redeems.vue') },
  { path: '/feedback', name: 'feedback', component: () => import('./views/Feedback.vue') },
  { path: '/chat', name: 'chat', component: () => import('./views/Chat.vue') },
  { path: '/config', name: 'config', component: () => import('./views/Config.vue') },
  { path: '/smtp', name: 'smtp', component: () => import('./views/Smtp.vue') },
  { path: '/settings', name: 'settings', component: () => import('./views/Settings.vue') },
  { path: '/:pathMatch(.*)*', redirect: '/appearance' },
]

const router = createRouter({ history: createWebHistory(), routes })

router.beforeEach(async (to) => {
  if (to.meta.public) return true
  if (!auth.checked) await checkLogin()
  if (!auth.logged) return { path: '/login', query: { next: to.fullPath } }
  return true
})

export default router
