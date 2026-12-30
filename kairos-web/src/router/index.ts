import { createRouter, createWebHistory } from 'vue-router'
import Login from '@/modules/auth/views/Login.vue'
import AdminLayout from '@/layouts/AdminLayout.vue'
import ProductList from '@/modules/product/views/ProductList.vue'
import Placeholder from '@/components/Placeholder.vue'
import { useUserStore } from '@/stores/user'

const router = createRouter({
  history: createWebHistory(import.meta.env.BASE_URL),
  routes: [
    { path: '/', redirect: '/admin/products' },
    { path: '/admin/login', name: 'admin-login', component: Login },
    {
      // 管理员登录后的页面都挂在 AdminLayout 下：
      // AdminLayout 提供侧边栏和顶栏，子页面渲染在它的 <RouterView /> 里
      path: '/admin',
      component: AdminLayout,
      redirect: '/admin/products',
      meta: { requiresAuth: true },
      children: [
        {
          path: 'products',
          name: 'admin-products',
          component: ProductList,
          meta: { requiresAuth: true, title: '商品管理' },
        },
        {
          // 活动管理页面尚未接入，先用占位页
          path: 'activities',
          name: 'admin-activities',
          component: Placeholder,
          meta: { requiresAuth: true, title: '活动管理' },
        },
        {
          // 订单管理接口尚未实现，先用占位页
          path: 'orders',
          name: 'admin-orders',
          component: Placeholder,
          meta: { requiresAuth: true, title: '订单管理' },
        },
      ],
    },
  ],
})

router.beforeEach((to) => {
  const userStore = useUserStore()

  if (to.meta.requiresAuth && !userStore.isLoggedIn) {
    return { name: 'admin-login', query: { redirect: to.fullPath } }
  }

  if (to.meta.requiresAuth && !userStore.isAdmin) {
    return { name: 'admin-login' }
  }

  if (to.name === 'admin-login' && userStore.isLoggedIn && userStore.isAdmin) {
    return { name: 'admin-products' }
  }
})

export default router
