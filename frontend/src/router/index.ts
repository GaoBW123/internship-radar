import { createRouter, createWebHashHistory } from 'vue-router'
import PublicLayout from '../layouts/PublicLayout.vue'
import AdminLayout from '../layouts/AdminLayout.vue'

const router = createRouter({
  history: createWebHashHistory(),
  routes: [
    {
      path: '/',
      component: PublicLayout,
      children: [
        {
          path: '',
          name: 'home',
          component: () => import('../views/HomeView.vue'),
          meta: { title: '实习雷达' },
        },
        {
          path: 'subscribe/confirm',
          name: 'subscribe-confirm',
          component: () => import('../views/SubscribeConfirmView.vue'),
          meta: { title: '确认订阅' },
        },
        {
          path: 'subscribe/manage',
          name: 'subscribe-manage',
          component: () => import('../views/SubscribeManageView.vue'),
          meta: { title: '管理订阅' },
        },
      ],
    },
    {
      path: '/admin',
      component: AdminLayout,
      children: [
        {
          path: '',
          name: 'admin-overview',
          component: () => import('../views/AdminOverviewView.vue'),
          meta: { title: '管理概览', subtitle: '订阅、采集与发送情况' },
        },
        {
          path: 'crawl',
          name: 'admin-crawl',
          component: () => import('../views/CrawlView.vue'),
          meta: { title: '采集任务', subtitle: '百度与网易官网采集运行情况' },
        },
        {
          path: 'deliveries',
          name: 'admin-deliveries',
          component: () => import('../views/DeliveriesView.vue'),
          meta: { title: '发送记录', subtitle: '邮件触达状态与失败重试' },
        },
        {
          path: 'subscribers',
          name: 'admin-subscribers',
          component: () => import('../views/SubscribersView.vue'),
          meta: { title: '订阅者', subtitle: '用户邮箱、确认状态与关注条件' },
        },
        {
          path: 'monitor',
          name: 'admin-monitor',
          component: () => import('../views/MonitorView.vue'),
          meta: { title: '运行监控', subtitle: '缓存、消息队列与故障演练' },
        },
      ],
    },
    { path: '/jobs', redirect: '/' },
    { path: '/rules', redirect: '/admin/subscribers' },
    { path: '/deliveries', redirect: '/admin/deliveries' },
    { path: '/crawl', redirect: '/admin/crawl' },
    { path: '/monitor', redirect: '/admin/monitor' },
    { path: '/dashboard', redirect: '/admin' },
    { path: '/:pathMatch(.*)*', redirect: '/' },
  ],
  scrollBehavior: () => ({ top: 0 }),
})

router.afterEach((to) => {
  const title = (to.meta.title as string) || '实习雷达'
  document.title = title === '实习雷达' ? title : `${title} - 实习雷达`
})

export default router
