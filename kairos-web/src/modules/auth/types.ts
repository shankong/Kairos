// 登录请求
export interface LoginRequest {
  username: string
  password: string
}

// 登录成功后的用户信息和令牌
export interface LoginResponse {
  userId: number
  username: string
  nickname: string
  role: number
  token: string
}
