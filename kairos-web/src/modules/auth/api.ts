import request, { type ApiResponse } from '@/utils/request'
import type { LoginRequest, LoginResponse } from './types'

export async function login(data: LoginRequest): Promise<LoginResponse> {
  const response = await request.post<ApiResponse<LoginResponse>>(
    '/auth/login',
    data,
  )

  return response.data.data
}

/** 登出（POST /api/auth/logout）：后端会删除 Redis 白名单，使当前 token 失效 */
export async function logout(): Promise<void> {
  await request.post<ApiResponse<void>>('/auth/logout')
}