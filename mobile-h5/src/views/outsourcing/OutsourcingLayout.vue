<template>
  <main class="page page-with-nav outsourcing-page">
    <van-nav-bar
      :title="activeAction?.label || (viewing ? detailTitle : title)"
      left-arrow
      fixed
      @click-left="back"
    />
    <header v-show="!isForm" class="outsourcing-heading">
      <span>外协管理</span>
      <h1>{{ title }}</h1>
      <p class="outsourcing-description">{{ description }}</p>
      <slot name="header" />
    </header>
    <div v-show="!activeAction"><slot /></div>
    <OutsourcingActionForm
      v-if="activeAction"
      :request="activeAction"
      @cancel="closeAction"
      @success="closeAction"
      @busy="actionBusy = $event"
    />
  </main>
</template>
<script setup lang="ts">
import { goBack } from '@/router/goBack'
import { useRouter } from 'vue-router'
import { computed, nextTick, provide, ref, shallowRef, watch } from 'vue'
import OutsourcingActionForm from './OutsourcingActionForm.vue'
import {
  openOutsourcingActionKey,
  type OutsourcingActionRequest,
} from './actionPage'
const props = defineProps<{
  title: string
  description?: string
  editing?: boolean
  viewing?: boolean
  detailTitle?: string
}>()
const emit = defineEmits<{ back: [] }>()
const router = useRouter()
const activeAction = shallowRef<OutsourcingActionRequest>()
const actionBusy = ref(false)
const isForm = computed(() => Boolean(props.editing || props.viewing || activeAction.value))
let listScroll = 0
provide(openOutsourcingActionKey, (request) => {
  activeAction.value = request
})
watch(isForm, async (value) => {
  if (value) listScroll = window.scrollY
  await nextTick()
  window.scrollTo({ top: value ? 0 : listScroll, behavior: 'instant' })
})
function closeAction() {
  activeAction.value = undefined
}
function back() {
  if (activeAction.value) {
    if (!actionBusy.value) closeAction()
    return
  }
  if (props.editing || props.viewing) emit('back')
  else goBack(router)
}
</script>
<style>
.outsourcing-page {
  width: 100%;
  max-width: 520px;
  box-sizing: border-box;
  margin: auto;
  padding-right: 18px;
  padding-left: 18px;
  padding-bottom: calc(170px + env(safe-area-inset-bottom));
  background: linear-gradient(
    180deg,
    #f8fbff 0%,
    var(--ui-canvas) 48%,
    #edf3fa 100%
  );
  color: var(--ui-text);
}
.outsourcing-heading,
.outsourcing-card,
.outsourcing-form > header {
  border: 1px solid rgb(14 42 82 / 10%);
  border-radius: var(--ui-radius-lg);
  background: rgb(255 255 255 / 98%);
  box-shadow: var(--ui-shadow-card);
  padding: 18px 16px 15px;
  margin-bottom: 12px;
}
.outsourcing-heading,
.outsourcing-form > header {
  position: relative;
  overflow: hidden;
}
.outsourcing-heading::before,
.outsourcing-form > header::before {
  position: absolute;
  top: 0;
  right: 0;
  left: 0;
  height: 3px;
  background: linear-gradient(90deg, var(--ui-gold-600), rgb(230 185 92 / 0%));
  content: '';
}
.outsourcing-heading > span {
  color: var(--ui-gold-700);
  font-size: 12px;
  font-weight: 700;
}
.outsourcing-heading h1 {
  font-size: clamp(23px, 7vw, 28px);
  margin: 5px 0 0;
}
.outsourcing-description {
  margin: 10px 0 0;
  color: var(--ui-text-secondary);
  font-size: 13px;
  line-height: 1.6;
}
.outsourcing-heading > .van-button--block,
.outsourcing-form > .van-button--block,
.outsourcing-form-footer {
  position: fixed;
  z-index: 10;
  left: max(18px, calc(50% - 242px));
  width: min(calc(100% - 36px), 484px);
  box-sizing: border-box;
  margin: 0;
}
.outsourcing-heading > .van-button--block {
  bottom: calc(78px + env(safe-area-inset-bottom));
}
.outsourcing-form > .van-button--block {
  bottom: calc(12px + env(safe-area-inset-bottom));
  box-shadow:
    0 0 0 10px white,
    var(--ui-shadow-card);
}
.outsourcing-page .van-button,
.outsourcing-popup .van-button {
  min-height: 44px;
  border-radius: var(--ui-radius-sm);
}
.outsourcing-page .van-button--primary,
.outsourcing-popup .van-button--primary {
  background: var(--ui-blue-600);
  border-color: var(--ui-blue-600);
  color: white;
  font-weight: 700;
}
.outsourcing-page .van-button--block {
  min-height: 48px;
  border-radius: var(--ui-radius-md);
}
.outsourcing-actions {
  display: flex;
  gap: 8px;
  flex-wrap: wrap;
  margin-top: 14px;
}
.outsourcing-record-card > .outsourcing-actions {
  padding-top: 12px;
  border-top: 1px solid var(--ui-border);
}
.outsourcing-actions > .van-button {
  flex: 1 1 72px;
}
.outsourcing-card h2 {
  font-size: 17px;
  margin: 0;
  line-height: 1.4;
  overflow-wrap: anywhere;
}
.outsourcing-card p {
  overflow-wrap: anywhere;
  color: var(--ui-text-secondary);
  font-size: 13px;
  line-height: 1.6;
}
.outsourcing-filter-card {
  padding: 16px 12px 12px;
}
.outsourcing-filter-heading,
.outsourcing-results-heading,
.outsourcing-record-heading {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
}
.outsourcing-filter-heading {
  padding: 0 4px 12px;
  border-bottom: 1px solid var(--ui-border);
}
.outsourcing-filter-heading span {
  color: var(--ui-text-secondary);
  font-size: 11px;
}
.outsourcing-filter-heading h2 {
  margin-top: 4px;
}
.outsourcing-filter-heading > strong,
.outsourcing-status {
  flex-shrink: 0;
  padding: 5px 9px;
  border-radius: 999px;
  color: var(--ui-blue-600);
  background: rgb(40 120 232 / 9%);
  font-size: 12px;
  font-weight: 700;
}
.outsourcing-filter-card .van-search {
  padding: 12px 0;
}
.outsourcing-filter-card .van-search__content {
  border: 1px solid var(--ui-border);
  border-radius: var(--ui-radius-md);
  background: #f9fbfe;
}
.outsourcing-filter-card .van-cell {
  padding-right: 4px;
  padding-left: 4px;
}
.outsourcing-filter-actions {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 10px;
  margin-top: 14px;
}
.outsourcing-results-heading {
  align-items: center;
  margin: 18px 2px 12px;
}
.outsourcing-results-heading h2 {
  margin: 0;
  font-size: 17px;
}
.outsourcing-results-heading > span {
  color: var(--ui-text-secondary);
  font-size: 12px;
}
.outsourcing-record-card {
  position: relative;
  overflow: hidden;
  padding: 15px 14px 14px 17px;
}
.outsourcing-record-card::before {
  position: absolute;
  top: 14px;
  bottom: 14px;
  left: 0;
  width: 3px;
  border-radius: 0 3px 3px 0;
  background: var(--ui-blue-600);
  content: '';
}
.outsourcing-record-card[data-status='ACTIVE']::before,
.outsourcing-record-card[data-status='CONFIRMED']::before,
.outsourcing-record-card[data-status='RECONCILED']::before {
  background: var(--ui-success);
}
.outsourcing-record-card[data-status='REVERSED']::before,
.outsourcing-record-card[data-status='CANCELLED']::before,
.outsourcing-record-card[data-status='DISABLED']::before {
  background: var(--ui-text-secondary);
}
.outsourcing-record-heading h2 {
  min-width: 0;
}
.outsourcing-record-facts {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 9px;
  margin: 14px 0 0;
}
.outsourcing-record-facts > div {
  min-width: 0;
  padding: 10px;
  border: 1px solid var(--ui-border);
  border-radius: 10px;
  background: #f9fbfe;
}
.outsourcing-record-facts dt,
.outsourcing-record-facts dd {
  margin: 0;
}
.outsourcing-record-facts dt {
  color: var(--ui-text-secondary);
  font-size: 11px;
}
.outsourcing-record-facts dd {
  margin-top: 5px;
  font-size: 13px;
  font-weight: 700;
  line-height: 1.45;
  overflow-wrap: anywhere;
}
.outsourcing-record-wide {
  grid-column: 1 / -1;
}
.outsourcing-error {
  color: var(--ui-danger);
  padding: 12px;
  border-radius: var(--ui-radius-md);
  background: #fff5f5;
  overflow-wrap: anywhere;
}
.outsourcing-pagination {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 8px;
  padding: 15px 0;
}
.outsourcing-pagination > span {
  color: var(--ui-text-secondary);
  font-size: 12px;
}
.outsourcing-select {
  display: flex;
  gap: 12px;
  padding: 12px 4px;
  align-items: center;
  border-bottom: 1px solid var(--ui-border);
  background: white;
}
.outsourcing-select > span {
  min-width: 88px;
  color: var(--ui-text-secondary);
  font-size: 14px;
}
.outsourcing-select select {
  min-width: 0;
  flex: 1;
  padding: 10px 8px;
  color: var(--ui-text);
  background: #f9fbfe;
  border: 1px solid var(--ui-border);
  border-radius: var(--ui-radius-sm);
}
.outsourcing-popup {
  height: 92%;
  padding: 18px 18px calc(18px + env(safe-area-inset-bottom));
  box-sizing: border-box;
  overflow-y: auto;
}
.outsourcing-popup header,
.outsourcing-form > header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 12px;
  margin-bottom: 16px;
}
.outsourcing-popup h2,
.outsourcing-form > header h2 {
  font-size: 22px;
  margin: 0;
}
.outsourcing-form {
  padding-bottom: calc(90px + env(safe-area-inset-bottom));
}
.outsourcing-form .van-cell {
  padding-left: 0;
  padding-right: 0;
}
.outsourcing-form .outsourcing-card {
  margin-top: 14px;
}
.outsourcing-form .outsourcing-card h3 {
  margin: 0 0 12px;
  font-size: 17px;
}
.outsourcing-form-footer {
  bottom: calc(12px + env(safe-area-inset-bottom));
  display: flex;
  gap: 12px;
  padding: 10px;
  border: 1px solid var(--ui-border);
  border-radius: var(--ui-radius-md);
  background: white;
  box-shadow: var(--ui-shadow-card);
}
.outsourcing-form-footer > .van-button {
  flex: 1;
}
.outsourcing-facts {
  display: grid;
  grid-template-columns: minmax(90px, 1fr) minmax(0, 2fr);
  gap: 10px;
  font-size: 14px;
  margin: 12px 0;
}
.outsourcing-facts dt {
  color: var(--ui-text-secondary);
}
.outsourcing-facts dd {
  margin: 0;
  overflow-wrap: anywhere;
  white-space: pre-wrap;
}

.outsourcing-detail-heading h1 {
  overflow-wrap: anywhere;
}
.outsourcing-detail-heading p {
  margin: 14px 0 4px;
}
.outsourcing-detail-summary > h2 {
  padding-bottom: 14px;
  border-bottom: 1px solid var(--ui-border);
}
.outsourcing-detail-page .outsourcing-facts {
  gap: 0 12px;
  margin-bottom: 0;
}
.outsourcing-detail-page .outsourcing-facts > dt,
.outsourcing-detail-page .outsourcing-facts > dd {
  padding: 12px 0;
  border-bottom: 1px solid var(--ui-border);
  line-height: 1.6;
}
.outsourcing-detail-page .outsourcing-facts > dt:last-of-type,
.outsourcing-detail-page .outsourcing-facts > dd:last-of-type {
  border-bottom: 0;
}
.outsourcing-detail-page .outsourcing-facts > dd {
  font-weight: 600;
}
.outsourcing-detail-group > h3 {
  margin: 22px 2px 12px;
  padding-left: 10px;
  border-left: 3px solid var(--ui-gold-600);
  font-size: 17px;
}
.outsourcing-detail-item > strong {
  display: block;
  padding-bottom: 12px;
  color: var(--ui-blue-600);
  border-bottom: 1px solid var(--ui-border);
}
</style>
