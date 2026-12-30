<script setup lang="ts">
  import { computed } from 'vue'
  import { useRoute, useRouter } from 'vue-router'
  import { ElMessage, ElMessageBox } from 'element-plus'
  import { logout } from '@/modules/auth/api'
  import { useUserStore } from '@/stores/user'

  const route = useRoute()
  const router = useRouter()
  const userStore = useUserStore()

  // 当前高亮的菜单：取路由 meta.menu，没有就用路由路径
  const activeMenu = computed(() => (route.meta.menu as string) || route.path)

  // 顶部显示的昵称，没有昵称时退回用户名
  const displayName = computed(() => userStore.user?.nickname || userStore.user?.username || '管理员')

  async function handleLogout() {
    try {
      await ElMessageBox.confirm('确定要退出登录吗？', '提示', {
        confirmButtonText: '退出',
        cancelButtonText: '取消',
        type: 'warning',
      })
    } catch {
      // 点击取消 / 关闭弹窗：什么都不做
      return
    }

    try {
      await logout()
    } catch {
      // 即使后端登出失败（例如 token 已过期），也要清掉本地登录状态
    }
    userStore.logout()
    ElMessage.success('已退出登录')
    await router.push({ name: 'admin-login' })
  }
</script>

<template>
  <!-- 管理后台整体布局：左侧菜单 + 右侧（顶栏 + 内容区） -->
  <el-container class="admin-layout">
    <el-aside width="208px" class="admin-aside">
      <div class="brand">
        <span class="brand-mark">K</span>
        <span>Kairos 管理后台</span>
      </div>

      <!-- router 开启后，点击菜单项会跳转到 index 对应的路由 -->
      <el-menu :default-active="activeMenu" router class="admin-menu">
        <el-menu-item index="/admin/products">
          <span>商品管理</span>
        </el-menu-item>
        <el-menu-item index="/admin/activities">
          <span>活动管理</span>
        </el-menu-item>
        <el-menu-item index="/admin/orders">
          <span>订单管理</span>
        </el-menu-item>
      </el-menu>
    </el-aside>

    <el-container>
      <el-header class="admin-header">
        <span class="page-title">{{ route.meta.title || '' }}</span>
        <div class="header-right">
          <span class="username">{{ displayName }}</span>
          <el-button link type="primary" @click="handleLogout">退出登录</el-button>
        </div>
      </el-header>

      <el-main class="admin-main">
        <!-- 子路由页面渲染在这里 -->
        <RouterView />
      </el-main>
    </el-container>
  </el-container>
</template>

<style scoped>
.admin-layout {
  min-height: 100vh;
}

.admin-aside {
  background: #ffffff;
  border-right: 1px solid #e4e7ed;
}

.brand {
  height: 60px;
  padding: 0 18px;
  display: flex;
  align-items: center;
  gap: 9px;
  font-size: 16px;
  font-weight: 650;
  color: #1d1d1f;
  border-bottom: 1px solid #e4e7ed;
}

.brand-mark {
  width: 26px;
  height: 26px;
  display: grid;
  place-items: center;
  border-radius: 8px;
  background: #0071e3;
  color: #fff;
  font-size: 14px;
  font-weight: 700;
}

.admin-menu {
  border-right: none;
}

.admin-header {
  height: 60px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  background: #ffffff;
  border-bottom: 1px solid #e4e7ed;
}

.page-title {
  font-size: 16px;
  font-weight: 600;
}

.header-right {
  display: flex;
  align-items: center;
  gap: 14px;
}

.username {
  color: #606266;
  font-size: 14px;
}

.admin-main {
  padding: 20px;
  background: #f5f7fa;
}
</style>
