import request, { type ApiResponse } from '@/utils/request'
import type { PageResult, ProductPageParams, ProductSaveRequest, ProductVO } from './types'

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
