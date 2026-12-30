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
