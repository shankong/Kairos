// 把登录接口封装成函数
import request from '@/utils/request'

// 响应的 json 数据
interface ApiResponse<T> {
    code: number
    message: string
    data: T
}

// 前端传入的 json 数据
export interface LoginRequest {
  username: string
  password: string
}

// 后端返回的登陆 data 数据
export interface LoginResponse {
  userId: number
  username: string
  nickname: string
  role: number
  token: string
}

export async function login(data: LoginRequest): Promise<LoginResponse> {
    const response = await request.post<ApiResponse<LoginResponse>>(
        '/auth/login',
        data,
    )

    return response.data.data
}