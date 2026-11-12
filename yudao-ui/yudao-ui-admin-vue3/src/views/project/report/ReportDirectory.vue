<template>
  <aside v-loading="loading" class="report-directory" aria-label="报表目录">
    <header><h2>报表目录</h2></header>
    <section v-if="errorMessage" class="report-directory__state" role="alert">
      <Icon icon="ep:warning" :size="24" />
      <strong>目录加载失败</strong><p>{{ errorMessage }}</p>
      <el-button :loading="loading" link type="primary" @click="$emit('reload')">重新加载</el-button>
    </section>
    <nav v-else class="report-directory__list">
      <section v-for="group in groups" :key="group.category">
        <h3>{{ group.category }}</h3>
        <button v-for="report in group.reports" :key="report.code" :class="{ 'is-active': report.reportCode === modelValue }" :title="report.description" :aria-current="report.reportCode === modelValue ? 'page' : undefined" type="button" @click="$emit('update:modelValue', report.reportCode)">
          <span><Icon icon="ep:document" :size="17" /></span>
          <div><strong>{{ report.name }}</strong><small v-if="report.reportCode === modelValue">{{ report.description }}</small></div>
          <Icon icon="ep:arrow-right" :size="13" />
        </button>
      </section>
      <div v-if="!loading && groups.length === 0" class="report-directory__empty">
        <Icon icon="ep:document-delete" :size="28" /><strong>暂无可用报表</strong><p>当前账号下没有可访问的报表定义。</p>
      </div>
    </nav>
    <footer><Icon icon="ep:lock" :size="14" /><span>仅显示当前账号可访问的报表</span></footer>
  </aside>
</template>

<script setup>
defineProps({ modelValue: { type: String, default: '' }, groups: { type: Array, default: () => [] }, loading: Boolean, errorMessage: { type: String, default: '' } })
defineEmits(['update:modelValue', 'reload'])
</script>

<style scoped lang="scss">
.report-directory { position: sticky; top: 0; overflow: hidden; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); background: var(--ui-surface); box-shadow: var(--ui-shadow-card); }
header { padding: 14px; border-bottom: 1px solid var(--ui-border); } header > span { color: var(--ui-gold-700); font-size: 11px; font-weight: 700; letter-spacing: .14em; } h2 { margin: 0; color: var(--ui-navy-900); font-size: 14px; } header p { margin: 5px 0 0; color: var(--ui-text-secondary); font-size: 12px; line-height: 1.6; }
.report-directory__list { display: grid; max-height: calc(100vh - 190px); gap: 12px; overflow-y: auto; padding: 10px 6px; } .report-directory__list section { display: grid; gap: 2px; } h3 { margin: 4px 8px; color: var(--ui-text-secondary); font-size: 11px; letter-spacing: .08em; }
button { display: grid; grid-template-columns: auto minmax(0, 1fr) auto; align-items: center; gap: 6px; width: 100%; min-height: 36px; padding: 6px; border: 1px solid transparent; border-radius: var(--ui-radius-sm); color: var(--ui-text); background: transparent; text-align: left; cursor: pointer; } button:hover { border-color: var(--ui-border); background: var(--ui-canvas); } button.is-active { border-color: var(--ui-gold-400); color: var(--ui-navy-900); background: var(--ui-gold-050); box-shadow: inset 3px 0 0 var(--ui-gold-600); } button > span { display: inline-flex; width: 22px; height: 22px; align-items: center; justify-content: center; border-radius: 50%; color: var(--ui-blue-600); background: var(--ui-canvas); } button div { min-width: 0; } button strong, button small { display: block; } button strong { overflow: hidden; font-size: 12px; font-weight: 500; text-overflow: ellipsis; white-space: nowrap; } button small { margin-top: 4px; overflow: hidden; color: var(--ui-text-secondary); font-size: 11px; line-height: 1.45; text-overflow: ellipsis; }
.report-directory__state, .report-directory__empty { display: flex; min-height: 220px; align-items: center; justify-content: center; flex-direction: column; gap: 7px; padding: 24px 18px; color: var(--ui-danger); text-align: center; } .report-directory__state p, .report-directory__empty p { margin: 0; color: var(--ui-text-secondary); font-size: 12px; } .report-directory__empty { color: var(--ui-blue-600); }
footer { display: flex; align-items: center; gap: 7px; padding: 12px; border-top: 1px solid var(--ui-border); color: var(--ui-text-secondary); background: var(--ui-canvas); font-size: 11px; }
@media (max-width: 860px) { .report-directory { position: static; } .report-directory__list { max-height: none; } }
</style>
