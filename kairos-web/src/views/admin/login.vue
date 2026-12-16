<script setup lang="ts">
    import { reactive, ref } from 'vue'
    import { useRouter } from 'vue-router'
    import { ElMessage } from 'element-plus'
    import type { FormInstance, FormRules } from 'element-plus'
    import { login } from '@/api/auth'
    import type { LoginRequest } from '@/api/auth'
    import { useUserStore } from '@/stores/user'

    const router = useRouter()
    const formRef = ref<FormInstance>()
    const loading = ref(false)
    const form = reactive<LoginRequest>({ username: '', password: '' })
    const userStore = useUserStore()
    const redirect = router.currentRoute.value.query.redirect

    const rules: FormRules<LoginRequest> = {
        username: [{ required: true, message: '请输入用户名', trigger: 'blur' }],
        password: [{ required: true, message: '请输入密码', trigger: 'blur' }],
    }

    async function submit() {
        if (!formRef.value || loading.value) return
        const valid = await formRef.value.validate().catch(() => false)
        if (!valid) return

        loading.value = true
        try {
            const user = await login(form)
            if (user.role !== 1) {
              ElMessage.error('此账号没有管理员权限')
              return
            }
            // localStorage.setItem('kairos-token', user.token)
            // localStorage.setItem('kairos-user', JSON.stringify(user))
            ElMessage.success('登录成功')
            userStore.setUser(user)
            await router.push(typeof redirect === 'string' ? redirect : '/admin/products')
        } catch (error) {
            // 请求拦截器负责展示后端和网络错误，这里仅处理本地权限错误。
            if (error instanceof Error && error.message === '此账号没有管理员权限') {
            ElMessage.error(error.message)
            }
        } finally {
            loading.value = false
        }
    }
</script>

<template>
  <main class="login-page">
    <header class="topbar">
      <a class="brand" href="/admin/login" aria-label="Kairos 管理后台首页">
        <span class="brand-mark">K</span>
        <span>Kairos</span>
      </a>
      <span class="topbar-note">管理后台</span>
    </header>

    <section class="login-panel" aria-labelledby="login-title">
      <p class="eyebrow">欢迎回来</p>
      <h1 id="login-title">登录 Kairos</h1>
      <p class="intro">使用管理员账号继续管理你的限时活动。</p>

      <el-form ref="formRef" :model="form" :rules="rules" class="login-form" @keyup.enter="submit">
        <el-form-item prop="username">
          <el-input v-model="form.username" size="large" placeholder="用户名" autocomplete="username" />
        </el-form-item>
        <el-form-item prop="password">
          <el-input v-model="form.password" size="large" type="password" placeholder="密码" autocomplete="current-password" show-password />
        </el-form-item>
        <el-button class="submit-button" type="primary" size="large" :loading="loading" @click="submit">
          登录
        </el-button>
      </el-form>

      <p class="secure-note">仅限授权管理员使用</p>
    </section>

    <footer class="footer">© 2026 Kairos · 恰逢其时</footer>
  </main>
</template>

<style scoped>
.login-page {
  min-height: 100vh;
  display: flex;
  flex-direction: column;
  background: linear-gradient(180deg, #fbfbfd 0%, #f5f5f7 100%);
  color: #1d1d1f;
}

.topbar {
  height: 58px;
  padding: 0 clamp(22px, 6vw, 88px);
  display: flex;
  align-items: center;
  justify-content: space-between;
  border-bottom: 1px solid rgba(0, 0, 0, 0.06);
  background: rgba(255, 255, 255, 0.72);
}

.brand {
  display: inline-flex;
  align-items: center;
  gap: 9px;
  color: inherit;
  font-size: 18px;
  font-weight: 650;
  text-decoration: none;
}

.brand-mark {
  width: 27px;
  height: 27px;
  display: grid;
  place-items: center;
  border-radius: 9px;
  background: #0071e3;
  color: white;
  font-size: 15px;
  font-weight: 700;
}

.topbar-note,
.secure-note,
.footer {
  color: #86868b;
  font-size: 13px;
}

.login-panel {
  width: min(100% - 40px, 410px);
  margin: auto;
  padding: 52px 46px 42px;
  border: 1px solid rgba(0, 0, 0, 0.06);
  border-radius: 24px;
  background: rgba(255, 255, 255, 0.9);
  box-shadow: 0 18px 60px rgba(30, 40, 60, 0.08);
}

.eyebrow {
  margin-bottom: 10px;
  color: #0071e3;
  font-size: 14px;
  font-weight: 600;
}

h1 {
  margin: 0;
  font-size: clamp(30px, 7vw, 38px);
  letter-spacing: -1.2px;
  line-height: 1.15;
}

.intro {
  margin: 13px 0 30px;
  color: #6e6e73;
  font-size: 15px;
  line-height: 1.6;
}

.login-form :deep(.el-form-item) {
  margin-bottom: 16px;
}

.login-form :deep(.el-input__wrapper) {
  min-height: 48px;
  border-radius: 12px;
  box-shadow: 0 0 0 1px #d2d2d7 inset;
}

.login-form :deep(.el-input__wrapper.is-focus) {
  box-shadow: 0 0 0 2px #0071e3 inset;
}

.submit-button {
  width: 100%;
  min-height: 48px;
  margin-top: 7px;
  border-radius: 12px;
  font-size: 16px;
  font-weight: 600;
}

.secure-note {
  margin: 23px 0 0;
  text-align: center;
}

.footer {
  padding: 20px;
  text-align: center;
}

@media (max-width: 480px) {
  .login-panel {
    padding: 40px 26px 34px;
  }
}
</style>
