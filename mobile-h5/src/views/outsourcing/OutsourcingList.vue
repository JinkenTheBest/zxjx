<template>
  <section class="outsourcing-card outsourcing-filter-card">
    <header class="outsourcing-filter-heading">
      <div>
        <span>业务筛选</span>
        <h2>筛选条件</h2>
      </div>
      <strong>{{ statusNames[status] || '全部状态' }}</strong>
    </header>
    <van-search
      :model-value="keyword"
      placeholder="搜索名称或单号"
      @update:model-value="$emit('update:keyword', $event)"
      @search="$emit('search')"
    />
    <slot name="filters" />
    <label class="outsourcing-select">
      <span>状态</span>
      <select
        :value="status"
        @change="
          $emit('update:status', ($event.target as HTMLSelectElement).value)
        "
      >
        <option value="">全部状态</option>
        <option v-for="value in statuses" :key="value" :value="value">
          {{ statusNames[value] || value }}
        </option>
      </select>
    </label>
    <div class="outsourcing-filter-actions">
      <van-button type="primary" @click="$emit('search')">查询记录</van-button>
      <slot name="filter-actions" />
    </div>
  </section>
  <div class="outsourcing-results-heading">
    <h2>业务记录</h2>
    <span>共 {{ total }} 条</span>
  </div>
  <van-loading v-if="loading" vertical>加载中</van-loading>
  <div v-else-if="error" class="outsourcing-error" role="alert">
    {{ error }}
    <van-button size="small" @click="$emit('reload')">重试</van-button>
  </div>
  <template v-else>
    <slot />
    <van-empty v-if="!total" description="暂无记录" />
  </template>
  <div class="outsourcing-pagination">
    <van-button
      size="small"
      :disabled="loading || pageNo <= 1"
      @click="$emit('page', pageNo - 1)"
    >
      上一页
    </van-button>
    <span>{{ pageNo }} 页 · 共 {{ total }} 条</span>
    <van-button
      size="small"
      :disabled="loading || pageNo * 20 >= total"
      @click="$emit('page', pageNo + 1)"
    >
      下一页
    </van-button>
  </div>
</template>
<script setup lang="ts">
import { statusNames } from './useOutsourcingRegister'
defineProps<{
  keyword: string
  status: string
  statuses: string[]
  loading: boolean
  error: string
  pageNo: number
  total: number
}>()
defineEmits<{
  'update:keyword': [value: string]
  'update:status': [value: string]
  search: []
  reload: []
  page: [value: number]
}>()
</script>
