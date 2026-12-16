import { createRouter, createWebHistory } from 'vue-router'
import Login from '@/views/admin/login.vue'
import ProductList from '@/views/admin/ProductList.vue'
import { useUserStore } from '@/stores/user'
const router = createRouter({
  history: createWebHistory(import.meta.env.BASE_URL),
  routes: [
      { path: '/', redirect: '/admin/products' },
      { path: '/admin/login', name: 'admin-login', component: Login },
      {
        path: '/admin/products',
        name: 'admin-products',
        component: ProductList,
        meta: { requiresAuth: true },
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

  if (
      to.name === 'admin-login' &&
      userStore.isLoggedIn &&
      userStore.isAdmin
  ) {
      return { name: 'admin-products' }
  }
})

export default router
