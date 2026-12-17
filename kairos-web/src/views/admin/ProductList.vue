<script setup lang="ts">
  // 管理端 · 商品管理页
  // 功能：分页列表、关键字搜索、新增商品、编辑商品、删除商品
  import { onMounted, reactive, ref } from 'vue'
  import { ElMessage, ElMessageBox } from 'element-plus'
  import type { FormInstance, FormRules } from 'element-plus'
  import {
    createProduct,
    deleteProduct,
    fetchProducts,
    updateProduct,
  } from '@/api/product'
  import type { ProductSaveRequest, ProductVO } from '@/api/product'

  // ---------- 列表与搜索 ----------
  const loading = ref(false)
  const keyword = ref('')
  const list = ref<ProductVO[]>([])
  const total = ref(0)
  const page = ref(1)
  const size = ref(10)

  // 加载当前页数据
  async function loadList() {
    loading.value = true
    try {
      const result = await fetchProducts({
        page: page.value,
        size: size.value,
        keyword: keyword.value.trim() || undefined,
      })
      list.value = result.list
      total.value = result.total
    } catch {
      // 错误提示已由 request.ts 拦截器统一弹出
    } finally {
      loading.value = false
    }
  }

  // 点击“搜索”：从第 1 页开始查
  function handleSearch() {
    page.value = 1
    loadList()
  }

  // 点击“重置”：清空关键字并重新查询
  function handleReset() {
    keyword.value = ''
    page.value = 1
    loadList()
  }

  // 页码或每页条数变化
  function handlePageChange(newPage: number) {
    page.value = newPage
    loadList()
  }

  function handleSizeChange(newSize: number) {
    size.value = newSize
    page.value = 1
    loadList()
  }

  // ---------- 新增 / 编辑弹窗 ----------
  const dialogVisible = ref(false)
  const submitting = ref(false)
  const editingId = ref<number | null>(null) // null 表示新增，有值表示编辑
  const formRef = ref<FormInstance>()

  // 表单数据：与后端 ProductSaveRequest 字段一致
  const form = reactive<ProductSaveRequest>({
    name: '',
    subtitle: '',
    imageUrl: '',
    description: '',
    originalPrice: 0,
    status: 1,
  })

  const rules: FormRules<ProductSaveRequest> = {
    name: [
      { required: true, message: '请输入商品名称', trigger: 'blur' },
      { max: 100, message: '商品名称最长 100 位', trigger: 'blur' },
    ],
    originalPrice: [
      { required: true, message: '请输入原价', trigger: 'blur' },
    ],
  }

  // 把表单恢复成默认值
  function resetForm() {
    form.name = ''
    form.subtitle = ''
    form.imageUrl = ''
    form.description = ''
    form.originalPrice = 0
    form.status = 1
    formRef.value?.clearValidate()
  }

  // 打开“新增”弹窗
  function openCreate() {
    editingId.value = null
    resetForm()
    dialogVisible.value = true
  }

  // 打开“编辑”弹窗：把当前行数据填进表单
  function openEdit(row: ProductVO) {
    editingId.value = row.id
    form.name = row.name
    form.subtitle = row.subtitle ?? ''
    form.imageUrl = row.imageUrl ?? ''
    form.description = row.description ?? ''
    form.originalPrice = row.originalPrice
    form.status = row.status
    formRef.value?.clearValidate()
    dialogVisible.value = true
  }

  // 提交表单：校验通过后调用新增或修改接口
  async function submitForm() {
    if (!formRef.value || submitting.value) return
    const valid = await formRef.value.validate().catch(() => false)
    if (!valid) return

    submitting.value = true
    try {
      if (editingId.value === null) {
        await createProduct({ ...form })
        ElMessage.success('新增成功')
      } else {
        await updateProduct(editingId.value, { ...form })
        ElMessage.success('修改成功')
      }
      dialogVisible.value = false
      await loadList()
    } catch {
      // 错误提示已由 request.ts 拦截器统一弹出
    } finally {
      submitting.value = false
    }
  }

  // ---------- 删除 ----------
  async function handleDelete(row: ProductVO) {
    try {
      await ElMessageBox.confirm(`确定要删除商品「${row.name}」吗？`, '删除确认', {
        confirmButtonText: '删除',
        cancelButtonText: '取消',
        type: 'warning',
      })
    } catch {
      return // 点击取消
    }

    try {
      await deleteProduct(row.id)
      ElMessage.success('删除成功')
      // 如果当前页只剩这一条，删完后回到上一页
      if (list.value.length === 1 && page.value > 1) {
        page.value -= 1
      }
      await loadList()
    } catch {
      // 错误提示已由拦截器弹出
    }
  }

  // 把后端返回的时间（如 2026-12-09T12:00:00）显示成 2026-12-09 12:00:00
  function formatTime(value: string | null | undefined) {
    if (!value) return '-'
    return value.replace('T', ' ').slice(0, 19)
  }

  onMounted(loadList)
</script>

<template>
  <div class="product-page">
    <el-card shadow="never">
      <!-- 顶部操作栏：搜索 + 新增 -->
      <div class="toolbar">
        <div class="search-area">
          <el-input
            v-model="keyword"
            placeholder="按商品名称或副标题搜索"
            clearable
            style="width: 260px"
            @keyup.enter="handleSearch"
          />
          <el-button type="primary" @click="handleSearch">搜索</el-button>
          <el-button @click="handleReset">重置</el-button>
        </div>
        <el-button type="success" @click="openCreate">新增商品</el-button>
      </div>

      <!-- 商品表格 -->
      <el-table v-loading="loading" :data="list" border stripe style="width: 100%">
        <el-table-column prop="id" label="ID" width="70" />
        <el-table-column label="图片" width="90">
          <template #default="{ row }">
            <el-image
              v-if="row.imageUrl"
              :src="row.imageUrl"
              :preview-src-list="[row.imageUrl]"
              preview-teleported
              fit="cover"
              style="width: 56px; height: 56px; border-radius: 6px"
            />
            <span v-else class="muted">无图</span>
          </template>
        </el-table-column>
        <el-table-column prop="name" label="名称" min-width="140" show-overflow-tooltip />
        <el-table-column prop="subtitle" label="副标题" min-width="160" show-overflow-tooltip>
          <template #default="{ row }">{{ row.subtitle || '-' }}</template>
        </el-table-column>
        <el-table-column label="原价" width="110">
          <template #default="{ row }">￥{{ Number(row.originalPrice).toFixed(2) }}</template>
        </el-table-column>
        <el-table-column label="状态" width="90">
          <template #default="{ row }">
            <el-tag :type="row.status === 1 ? 'success' : 'info'">
              {{ row.status === 1 ? '上架' : '下架' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="创建时间" width="180">
          <template #default="{ row }">{{ formatTime(row.createTime) }}</template>
        </el-table-column>
        <el-table-column label="操作" width="150" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
            <el-button link type="danger" @click="handleDelete(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>

      <!-- 分页 -->
      <div class="pagination">
        <el-pagination
          :current-page="page"
          :page-size="size"
          :page-sizes="[10, 20, 50, 100]"
          :total="total"
          layout="total, sizes, prev, pager, next, jumper"
          background
          @current-change="handlePageChange"
          @size-change="handleSizeChange"
        />
      </div>
    </el-card>

    <!-- 新增 / 编辑弹窗 -->
    <el-dialog
      v-model="dialogVisible"
      :title="editingId === null ? '新增商品' : '编辑商品'"
      width="560px"
      :close-on-click-modal="false"
    >
      <el-form ref="formRef" :model="form" :rules="rules" label-width="90px">
        <el-form-item label="商品名称" prop="name">
          <el-input v-model="form.name" maxlength="100" placeholder="请输入商品名称" />
        </el-form-item>
        <el-form-item label="副标题" prop="subtitle">
          <el-input v-model="form.subtitle" maxlength="200" placeholder="选填" />
        </el-form-item>
        <el-form-item label="图片地址" prop="imageUrl">
          <el-input v-model="form.imageUrl" maxlength="500" placeholder="填写图片外链 URL，选填" />
        </el-form-item>
        <el-form-item label="原价" prop="originalPrice">
          <el-input-number v-model="form.originalPrice" :min="0" :precision="2" :step="1" />
          <span class="unit">元</span>
        </el-form-item>
        <el-form-item label="状态" prop="status">
          <el-radio-group v-model="form.status">
            <el-radio :value="1">上架</el-radio>
            <el-radio :value="0">下架</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="商品描述" prop="description">
          <el-input
            v-model="form.description"
            type="textarea"
            :rows="3"
            placeholder="选填"
          />
        </el-form-item>
      </el-form>

      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submitForm">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 16px;
}

.search-area {
  display: flex;
  align-items: center;
  gap: 8px;
}

.pagination {
  display: flex;
  justify-content: flex-end;
  margin-top: 16px;
}

.muted {
  color: #a8abb2;
  font-size: 13px;
}

.unit {
  margin-left: 8px;
  color: #606266;
}
</style>
