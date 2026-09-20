<template>
  <van-form class="outsourcing-form mobile-business-form-page" @submit="submit">
    <header>
      <h2>{{ request.label }}</h2>
    </header>
    <section class="outsourcing-card">
      <h3>操作说明</h3>
      <p>
        <strong>{{ request.subject }}</strong>
      </p>
      <p>请核对当前单据，填写本次操作原因后确认。</p>
      <van-field
        v-model="reason"
        type="textarea"
        label="操作原因"
        maxlength="500"
        show-word-limit
        placeholder="必填"
        required
      />
      <p v-if="error" role="alert" class="outsourcing-error">{{ error }}</p>
    </section>
    <footer class="outsourcing-form-footer">
      <van-button
        native-type="button"
        :disabled="busy"
        @click="$emit('cancel')"
      >
        返回列表
      </van-button>
      <van-button native-type="submit" type="primary" :loading="busy">
        确认{{ request.label }}
      </van-button>
    </footer>
  </van-form>
</template>
<script setup lang="ts">
import { ref } from 'vue'
import { showConfirmDialog, showSuccessToast } from 'vant'
import type { OutsourcingActionRequest } from './actionPage'
import { failure, permitted } from './useOutsourcingRegister'
const props = defineProps<{ request: OutsourcingActionRequest }>()
const emit = defineEmits<{ cancel: []; success: []; busy: [value: boolean] }>()
const reason = ref(''),
  error = ref(''),
  busy = ref(false)
const requestId = crypto.randomUUID()
async function submit() {
  if (busy.value) return
  error.value = ''
  if (!reason.value.trim()) {
    error.value = '请填写操作原因'
    return
  }
  if (
    !permitted(
      props.request.domain,
      props.request.permission || props.request.action,
    )
  ) {
    error.value = '没有此操作权限'
    return
  }
  busy.value = true
  emit('busy', true)
  try {
    if (props.request.action === 'delete' || props.request.action === 'reverse') {
      try {
        await showConfirmDialog({
          title: `确认${props.request.label}`,
          message: `即将${props.request.label}「${props.request.subject}」。\n操作原因：${reason.value.trim()}`,
          confirmButtonText: `确认${props.request.label}`,
          cancelButtonText: '返回检查',
        })
      } catch (cause) {
        if (cause === 'cancel' || cause === 'close') return
        throw cause
      }
    }
    await props.request.run(reason.value.trim(), requestId)
    showSuccessToast('操作成功')
    props.request.success()
    emit('success')
  } catch (e) {
    error.value = failure(e)
  } finally {
    busy.value = false
    emit('busy', false)
  }
}
</script>
