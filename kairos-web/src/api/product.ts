// 商品管理相关接口封装：所有请求都通过统一的 request 实例发出（自动带 token、统一错误提示）
import request from '@/utils/request'
import type { ApiResponse } from '@/utils/request'

// 分页结果结构，与后端 PageResult<T> 对应
export interface PageResult<T> {
  list: T[]
  total: number
  page: number
  size: number
}

// 商品列表项，与后端 ProductVO 对应
export interface ProductVO {
  id: number
  name: string
  subtitle: string | null
  imageUrl: string | null
  description: string | null
  originalPrice: number
  status: number
  createTime: string
  updateTime: string
}

// 新增 / 编辑商品的请求体，与后端 ProductSaveRequest 对应
export interface ProductSaveRequest {
  name: string
  subtitle?: string
  imageUrl?: string
  description?: string
  originalPrice: number
  status: number
}

// 商品分页查询参数
export interface ProductPageParams {
  page: number
  size: number
  keyword?: string
}

/** 分页查询商品（GET /api/admin/products） */
export async function fetchProducts(params: ProductPageParams): Promise<PageResult<ProductVO>> {
  const response = await request.get<ApiResponse<PageResult<ProductVO>>>('/admin/products', {
    params,
  })
  return response.data.data
}

/** 新增商品（POST /api/admin/products），返回新商品 id */
export async function createProduct(data: ProductSaveRequest): Promise<number> {
  const response = await request.post<ApiResponse<number>>('/admin/products', data)
  return response.data.data
}

/** 修改商品（PUT /api/admin/products/{id}） */
export async function updateProduct(id: number, data: ProductSaveRequest): Promise<void> {
  await request.put<ApiResponse<void>>(`/admin/products/${id}`, data)
}

/** 删除商品（DELETE /api/admin/products/{id}） */
export async function deleteProduct(id: number): Promise<void> {
  await request.delete<ApiResponse<void>>(`/admin/products/${id}`)
}
