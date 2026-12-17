import axios from 'axios';
import { ElMessage } from 'element-plus';

// 定义响应体
export interface ApiResponse<T> {
    code: number
    message: string
    data: T
};

// 登录过期时统一清理本地登录信息并回到登录页
function handleUnauthorized() {
    localStorage.removeItem('kairos-token')
    localStorage.removeItem('kairos-user')
    if (window.location.pathname !== '/admin/login') {
        window.location.href = '/admin/login'
    }
}

// 专门给 Kairos 后端使用的 Axios 请求实例
const request = axios.create({
    baseURL: '/api', // 公共请求前缀
    timeout: 10000, // 最多等待 10s，超时显示连接超时
});


request.interceptors.response.use(
    (response) => {
        const result = response.data as ApiResponse<unknown>

        if (result.code !== 0) {
            ElMessage.error(result.message || '请求失败')
            // 1002 = 未登录或登录已过期
            if (result.code === 1002) {
                handleUnauthorized()
            }
            return Promise.reject(new Error(result.message || '请求失败'))
        }
        
        // 拦截器检查 code 后返回 response，不改 response.data
        return response
    },
    (error: unknown) => {
        const message = axios.isAxiosError(error)
            ? error.response?.data?.message || error.message || '网络请求失败'
            : '请求失败'

        ElMessage.error(message) 
        return Promise.reject(error)
    },
)
request.interceptors.request.use((config) => {
    const token = localStorage.getItem('kairos-token')
        if (token) {
            config.headers.Authorization = `Bearer ${token}`
        }
    return config
})

export default request;
