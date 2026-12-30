import { computed, ref } from 'vue';
import { defineStore } from 'pinia';
import type { LoginResponse } from '@/modules/auth/types';

const TOKEN_KEY = 'kairos-token';
const USER_KEY = 'kairos-user';

/**
 * defineStore 定义一个用户状态：是否登陆、当前用户是谁、退出
 * useUserStore 取得这个用户的状态
 */
export const useUserStore = defineStore('user', () => {
    /**
     * 初始化 token user
     * localStorage：页面刷新会清空数据，所以用这个从浏览器获取
     */
    const token = ref(localStorage.getItem(TOKEN_KEY) || '');
    const user = ref<LoginResponse | null>(readUser());

    const isLoggedIn = computed(() => Boolean(token.value));
    const isAdmin = computed(() => user.value?.role === 1);

    // 从 localStorage 解析用户数据
    function readUser(): LoginResponse | null {
        const value = localStorage.getItem(USER_KEY);

        if (!value) return null;

        try {
            return JSON.parse(value) as LoginResponse;
        } catch {
            localStorage.removeItem(USER_KEY);
            return null;
        }
    };

    function setUser(value: LoginResponse){
        token.value = value.token;
        user.value = value;
        localStorage.setItem(TOKEN_KEY, value.token);
        localStorage.setItem(USER_KEY, JSON.stringify(value));
    };

    function logout() {
        token.value = '';
        user.value = null;
        localStorage.removeItem(TOKEN_KEY);
        localStorage.removeItem(USER_KEY);
    };

    return { token, user, isLoggedIn, isAdmin, setUser, logout };
});
