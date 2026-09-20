<template>
  <ContentWrap>
    <main class="qwen-page" aria-labelledby="qwen-page-title">
      <header class="qwen-hero">
        <div class="qwen-hero__identity">
          <span class="qwen-hero__icon"><Icon icon="ep:connection" /></span>
          <div>
            <p class="qwen-hero__eyebrow">AI 服务中心 · 连接设置</p>
            <h1 id="qwen-page-title">Qwen 配置</h1>
            <p class="qwen-hero__description">
              填写阿里云百炼提供的连接地址和 API Key，保存后直接连接。
            </p>
          </div>
        </div>
        <span class="qwen-status" :data-connected="credential?.configured">
          <i aria-hidden="true"></i>{{ credential?.configured ? '已连接' : '等待配置' }}
        </span>
        <span class="qwen-hero__trail" aria-hidden="true"><i></i><i></i><i></i></span>
      </header>

      <section class="qwen-overview" aria-label="连接概览">
        <article>
          <span class="qwen-overview__icon"><Icon icon="ep:link" /></span>
          <div>
            <small>连接状态</small>
            <strong>{{ credential?.configured ? '已连接' : '等待配置' }}</strong>
            <p>{{ credential?.configured ? '当前配置可以直接使用' : '填写信息后即可连接' }}</p>
          </div>
        </article>
        <article>
          <span class="qwen-overview__icon qwen-overview__icon--gold"><Icon icon="ep:cloudy" /></span>
          <div>
            <small>服务提供方</small>
            <strong>阿里云百炼</strong>
            <p>保存时立即验证连接</p>
          </div>
        </article>
        <article>
          <span class="qwen-overview__icon"><Icon icon="ep:clock" /></span>
          <div>
            <small>最近保存</small>
            <strong>
              {{ credential?.updateTime ? formatDisplayDateTime(credential.updateTime, '日期异常') : '尚未保存' }}
            </strong>
            <p>当前租户的 Qwen 配置</p>
          </div>
        </article>
      </section>

      <section v-loading="loading" class="qwen-card" data-test="qwen-credential-card">
        <header class="qwen-card__heading">
          <div>
            <p>QWEN CONNECTION</p>
            <h2>连接信息</h2>
            <span>按阿里云百炼提供的内容直接填写，不需要额外转换。</span>
          </div>
          <el-tag :type="credential?.configured ? 'success' : 'info'">
            {{ credential?.configured ? '已连接' : '未配置' }}
          </el-tag>
        </header>

        <div v-if="errorMessage" class="qwen-error" role="alert">
          <span class="qwen-error__icon"><Icon icon="ep:warning-filled" /></span>
          <div>
            <strong>连接失败</strong>
            <pre>{{ errorMessage }}</pre>
          </div>
        </div>

        <div class="qwen-card__body">
          <el-form class="qwen-form" label-position="top">
            <el-form-item :error="apiHostErrorMessage" label="API Host" required>
              <el-input
                v-model="apiHost"
                data-test="qwen-credential-api-host"
                :disabled="!canUpdatePermission"
                placeholder="粘贴阿里云百炼提供的 API Host"
              >
                <template #prefix><Icon icon="ep:monitor" /></template>
              </el-input>
            </el-form-item>

            <el-form-item :error="apiKeyErrorMessage" label="API Key" required>
              <el-input
                v-model="apiKey"
                data-test="qwen-credential-api-key"
                :disabled="!canUpdatePermission"
                placeholder="粘贴阿里云百炼提供的 API Key"
                show-password
                type="password"
              >
                <template #prefix><Icon icon="ep:key" /></template>
              </el-input>
            </el-form-item>

            <el-form-item :error="chatModelErrorMessage" label="对话模型" required>
              <el-input v-model="chatModel" :disabled="!canUpdatePermission || actionLoading"
                maxlength="128" placeholder="填写百炼模型名称，如 qwen-plus" />
            </el-form-item>
            <el-form-item :error="embeddingModelErrorMessage" label="向量模型" required>
              <el-input v-model="embeddingModel" :disabled="!canUpdatePermission || actionLoading"
                maxlength="128" placeholder="填写支持 1024 维的模型，如 text-embedding-v4" />
            </el-form-item>
            <p class="qwen-model-hint">保存时会调用以上两个模型验证；请确认模型已开通且有可用额度。向量模型须支持 1024 维；更换后历史知识库需使用同一模型重新入库。</p>

            <div class="qwen-actions">
              <span>
                {{ credential?.updateTime ? `上次保存：${formatDisplayDateTime(credential.updateTime, '日期异常')}` : '尚未保存配置' }}
              </span>
              <el-button
                v-if="canUpdatePermission"
                data-test="qwen-credential-submit"
                :disabled="actionLoading"
                :loading="actionLoading"
                type="primary"
                @click="saveAndConnect"
              >
                <Icon class="mr-6px" icon="ep:connection" />保存并连接
              </el-button>
            </div>
          </el-form>

          <aside class="qwen-route" aria-label="连接方式">
            <p>DIRECT CONNECTION</p>
            <h3>直连阿里云百炼</h3>
            <div class="qwen-route__diagram" aria-hidden="true">
              <span><Icon icon="ep:monitor" /></span>
              <i><b></b></i>
              <span><Icon icon="ep:cloudy" /></span>
            </div>
            <dl>
              <div><dt>连接地址</dt><dd>使用填写的 API Host</dd></div>
              <div><dt>访问凭据</dt><dd>使用填写的 API Key</dd></div>
              <div><dt>失败提示</dt><dd>返回阿里云接口信息</dd></div>
            </dl>
          </aside>
        </div>
      </section>

      <aside class="qwen-features" aria-label="配置特点">
        <div><Icon icon="ep:edit-pen" /><span><strong>直接填写</strong> 无需额外生成或转换</span></div>
        <div><Icon icon="ep:connection" /><span><strong>即时验证</strong> 保存时直接发起连接</span></div>
        <div><Icon icon="ep:warning" /><span><strong>原样返回</strong> 连接失败显示接口信息</span></div>
      </aside>
    </main>
  </ContentWrap>
</template>

<script lang="ts" setup>
import type { ProjectAiQwenCredentialVO } from '@/api/project/ai'
import { ProjectAiQwenCredentialApi } from '@/api/project/ai'
import { formatDisplayDateTime } from '@/utils/dateDisplay'
import { checkPermi } from '@/utils/permission'

defineOptions({ name: 'ProjectAiQwenCredential' })

const message = useMessage()
const canUpdatePermission = computed(() => checkPermi(['project:ai-credential:update']))
const loading = ref(false)
const actionLoading = ref(false)
const credential = ref<ProjectAiQwenCredentialVO>()
const apiHost = ref('')
const apiKey = ref('')
const chatModel = ref('')
const embeddingModel = ref('')
const chatModelErrorMessage = ref('')
const embeddingModelErrorMessage = ref('')
const errorMessage = ref('')
const apiHostErrorMessage = ref('')
const apiKeyErrorMessage = ref('')

const readErrorMessage = (error: any) => {
  const responseMessage = error?.response?.data?.msg
  if (typeof responseMessage === 'string' && responseMessage.trim()) return responseMessage
  if (typeof error?.message === 'string' && error.message.trim()) return error.message
  return String(error || '连接失败')
}

const loadConfiguration = async () => {
  if (loading.value) return
  loading.value = true
  errorMessage.value = ''
  try {
    const result = await ProjectAiQwenCredentialApi.getCredential()
    credential.value = result
    apiHost.value = result?.apiHost || ''
    apiKey.value = result?.apiKey || ''
    chatModel.value = result?.chatModel || ''
    embeddingModel.value = result?.embeddingModel || ''
  } catch (error) {
    errorMessage.value = readErrorMessage(error)
  } finally {
    loading.value = false
  }
}

const saveAndConnect = async () => {
  if (!canUpdatePermission.value || actionLoading.value) return
  apiHostErrorMessage.value = ''
  apiKeyErrorMessage.value = ''
  chatModelErrorMessage.value = ''
  embeddingModelErrorMessage.value = ''
  errorMessage.value = ''

  if (!apiHost.value.trim()) {
    apiHostErrorMessage.value = '请输入 API Host'
    return
  }
  if (!apiKey.value.trim()) {
    apiKeyErrorMessage.value = '请输入 API Key'
    return
  }

  if (!chatModel.value.trim()) {
    chatModelErrorMessage.value = '请输入对话模型'
    return
  }
  if (!embeddingModel.value.trim()) {
    embeddingModelErrorMessage.value = '请输入向量模型'
    return
  }
  actionLoading.value = true
  try {
    const result = await ProjectAiQwenCredentialApi.saveCredential({
      apiHost: apiHost.value.trim(),
      apiKey: apiKey.value.trim(),
      chatModel: chatModel.value.trim(),
      embeddingModel: embeddingModel.value.trim()
    })
    credential.value = result
    apiHost.value = result.apiHost || apiHost.value.trim()
    apiKey.value = result.apiKey || apiKey.value.trim()
    chatModel.value = result.chatModel || chatModel.value.trim()
    embeddingModel.value = result.embeddingModel || embeddingModel.value.trim()
    message.success('连接成功')
  } catch (error) {
    errorMessage.value = readErrorMessage(error)
  } finally {
    actionLoading.value = false
  }
}

onMounted(() => {
  void loadConfiguration()
})
</script>

<style lang="scss" scoped>
.qwen-page {
  display: grid;
  min-height: 620px;
  gap: 16px;
  color: var(--ui-text);
}

.qwen-hero {
  position: relative;
  display: flex;
  min-height: 156px;
  align-items: center;
  justify-content: space-between;
  gap: 30px;
  padding: 26px 30px 34px;
  overflow: hidden;
  border: 1px solid rgb(230 185 92 / 24%);
  border-radius: var(--ui-radius-lg);
  color: #fff;
  background:
    radial-gradient(circle at 94% -60%, rgb(230 185 92 / 36%), transparent 43%),
    linear-gradient(118deg, var(--ui-navy-950), var(--ui-navy-900) 68%, var(--ui-navy-800));
  box-shadow: var(--ui-shadow-float);
}

.qwen-hero__identity {
  position: relative;
  z-index: 2;
  display: flex;
  max-width: 760px;
  align-items: flex-start;
  gap: 16px;
}

.qwen-hero__icon {
  display: inline-flex;
  width: 50px;
  height: 50px;
  flex: 0 0 50px;
  align-items: center;
  justify-content: center;
  border: 1px solid rgb(255 255 255 / 17%);
  border-radius: 14px;
  color: var(--ui-gold-400);
  background: rgb(255 255 255 / 8%);
  font-size: 25px;
}

.qwen-hero__eyebrow {
  margin: 0 0 6px;
  color: var(--ui-gold-400);
  font-size: 11px;
  font-weight: 700;
  letter-spacing: .12em;
}

.qwen-hero h1 {
  margin: 0;
  color: #fff;
  font-size: clamp(27px, 3vw, 36px);
  line-height: 1.2;
}

.qwen-hero__description {
  margin-top: 9px;
  color: rgb(255 255 255 / 72%);
  font-size: 13px;
  line-height: 1.65;
}

.qwen-status {
  position: relative;
  z-index: 2;
  display: inline-flex;
  min-height: 34px;
  flex: 0 0 auto;
  align-items: center;
  gap: 8px;
  padding: 6px 12px;
  border: 1px solid rgb(255 255 255 / 18%);
  border-radius: 999px;
  color: rgb(255 255 255 / 84%);
  background: rgb(255 255 255 / 8%);
  font-size: 12px;
  font-weight: 700;
}

.qwen-status i {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  background: var(--ui-gold-400);
}

.qwen-status[data-connected='true'] i {
  background: #62d5a2;
}

.qwen-hero__trail {
  position: absolute;
  right: 28px;
  bottom: 8px;
  left: 28px;
  height: 1px;
  background: linear-gradient(90deg, var(--ui-gold-400), rgb(230 185 92 / 0%));
}

.qwen-hero__trail i {
  position: absolute;
  bottom: -4px;
  width: 9px;
  height: 9px;
  border: 2px solid var(--ui-gold-400);
  border-radius: 50%;
  background: var(--ui-navy-900);
}

.qwen-hero__trail i:nth-child(1) { left: 18%; }
.qwen-hero__trail i:nth-child(2) { left: 52%; }
.qwen-hero__trail i:nth-child(3) { left: 82%; }

.qwen-overview {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 12px;
}

.qwen-overview article {
  display: grid;
  min-width: 0;
  grid-template-columns: 42px minmax(0, 1fr);
  align-items: center;
  gap: 13px;
  padding: 16px 18px;
  border: 1px solid var(--ui-border);
  border-radius: var(--ui-radius-md);
  background: var(--ui-surface);
  box-shadow: var(--ui-shadow-card);
}

.qwen-overview__icon {
  display: inline-flex;
  width: 42px;
  height: 42px;
  align-items: center;
  justify-content: center;
  border-radius: 12px;
  color: var(--ui-blue-600);
  background: rgb(40 120 232 / 9%);
  font-size: 21px;
}

.qwen-overview__icon--gold {
  color: var(--ui-gold-700);
  background: var(--ui-gold-050);
}

.qwen-overview small,
.qwen-overview p {
  color: var(--ui-text-secondary);
  font-size: 11px;
}

.qwen-overview strong {
  display: block;
  margin-top: 4px;
  overflow: hidden;
  color: var(--ui-navy-950);
  font-size: 15px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.qwen-overview p {
  margin: 5px 0 0;
  line-height: 1.45;
}

.qwen-card {
  display: grid;
  gap: 20px;
  padding: 22px;
  border: 1px solid var(--ui-border);
  border-radius: var(--ui-radius-lg);
  background: var(--ui-surface);
  box-shadow: var(--ui-shadow-card);
}

.qwen-card__heading {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 20px;
  padding-bottom: 18px;
  border-bottom: 1px solid var(--ui-border);
}

.qwen-card__heading p,
.qwen-route > p {
  margin: 0;
  color: var(--ui-gold-700);
  font-size: 11px;
  font-weight: 700;
  letter-spacing: .13em;
}

.qwen-card__heading h2 {
  margin: 5px 0 0;
  color: var(--ui-navy-950);
  font-size: 20px;
}

.qwen-card__heading span {
  display: block;
  margin-top: 6px;
  color: var(--ui-text-secondary);
  font-size: 12px;
}

.qwen-error {
  display: flex;
  align-items: flex-start;
  gap: 12px;
  padding: 14px 16px;
  border: 1px solid #f5c2c7;
  border-radius: var(--ui-radius-sm);
  color: #8c1d18;
  background: #fff5f5;
}

.qwen-error__icon {
  flex: 0 0 auto;
  margin-top: 2px;
  font-size: 18px;
}

.qwen-error > div {
  min-width: 0;
}

.qwen-error strong {
  display: block;
  margin-bottom: 5px;
}

.qwen-error pre {
  margin: 0;
  overflow-wrap: anywhere;
  font: inherit;
  line-height: 1.6;
  white-space: pre-wrap;
}

.qwen-card__body {
  display: grid;
  grid-template-columns: minmax(0, 1.65fr) minmax(260px, .7fr);
  gap: 24px;
}

.qwen-form {
  display: grid;
  align-content: start;
  gap: 6px;
  padding: 2px 2px 0;
}

.qwen-form :deep(.el-form-item__label) {
  color: var(--ui-navy-900);
  font-size: 13px;
  font-weight: 700;
}

.qwen-form :deep(.el-input__wrapper) {
  min-height: 42px;
}

.qwen-form :deep(.el-input__prefix) {
  color: var(--ui-text-secondary);
}

.qwen-actions {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  padding-top: 8px;
}

.qwen-model-hint {
  margin: 0 0 8px;
  color: var(--ui-text-secondary);
  font-size: 12px;
  line-height: 1.6;
}

.qwen-actions span {
  color: var(--ui-text-secondary);
  font-size: 12px;
}

.qwen-route {
  padding: 20px;
  border: 1px solid var(--ui-border);
  border-left: 4px solid var(--ui-gold-600);
  border-radius: var(--ui-radius-md);
  background: var(--ui-canvas);
}

.qwen-route h3 {
  margin: 6px 0 0;
  color: var(--ui-navy-950);
  font-size: 17px;
}

.qwen-route__diagram {
  display: grid;
  grid-template-columns: 42px 1fr 42px;
  align-items: center;
  gap: 10px;
  margin: 24px 0;
}

.qwen-route__diagram span {
  display: inline-flex;
  width: 42px;
  height: 42px;
  align-items: center;
  justify-content: center;
  border: 1px solid rgb(40 120 232 / 18%);
  border-radius: 12px;
  color: var(--ui-blue-600);
  background: #fff;
  font-size: 21px;
}

.qwen-route__diagram span:last-child {
  border-color: rgb(204 145 28 / 23%);
  color: var(--ui-gold-700);
}

.qwen-route__diagram i {
  position: relative;
  height: 1px;
  background: linear-gradient(90deg, var(--ui-blue-600), var(--ui-gold-600));
}

.qwen-route__diagram i::after {
  position: absolute;
  top: -3px;
  right: 0;
  width: 7px;
  height: 7px;
  border-top: 1px solid var(--ui-gold-600);
  border-right: 1px solid var(--ui-gold-600);
  content: '';
  transform: rotate(45deg);
}

.qwen-route__diagram b {
  position: absolute;
  top: -3px;
  left: 48%;
  width: 7px;
  height: 7px;
  border: 2px solid var(--ui-gold-400);
  border-radius: 50%;
  background: var(--ui-canvas);
}

.qwen-route dl {
  display: grid;
  gap: 0;
  margin: 0;
}

.qwen-route dl div {
  display: flex;
  justify-content: space-between;
  gap: 12px;
  padding: 10px 0;
  border-top: 1px dashed var(--ui-border);
  font-size: 12px;
}

.qwen-route dt {
  color: var(--ui-text-secondary);
}

.qwen-route dd {
  margin: 0;
  color: var(--ui-text);
  font-weight: 600;
  text-align: right;
}

.qwen-features {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 10px;
}

.qwen-features > div {
  display: flex;
  align-items: flex-start;
  gap: 8px;
  padding: 13px 14px;
  border: 1px solid #e7edf4;
  border-radius: var(--ui-radius-sm);
  color: var(--ui-text-secondary);
  background: #fbfcfe;
  font-size: 12px;
  line-height: 1.5;
}

.qwen-features > div :deep(.el-icon) {
  flex: 0 0 auto;
  margin-top: 2px;
  color: var(--ui-blue-600);
}

.qwen-features strong {
  color: var(--ui-text);
}

:deep(.el-button:focus-visible),
:deep(.el-input__wrapper:focus-within) {
  outline: 2px solid var(--ui-gold-400);
  outline-offset: 2px;
}

@media (max-width: 1023px) {
  .qwen-hero {
    align-items: flex-start;
    flex-direction: column;
  }

  .qwen-overview,
  .qwen-features {
    grid-template-columns: 1fr;
  }

  .qwen-card__body {
    grid-template-columns: 1fr;
  }
}

@media (max-width: 700px) {
  .qwen-hero {
    padding: 22px 20px 30px;
  }

  .qwen-hero__identity,
  .qwen-card__heading,
  .qwen-actions {
    align-items: stretch;
    flex-direction: column;
  }

  .qwen-card {
    padding: 20px;
  }
}

@media (prefers-reduced-motion: reduce) {
  .qwen-page *,
  .qwen-page *::before,
  .qwen-page *::after {
    animation-duration: .01ms !important;
    animation-iteration-count: 1 !important;
    scroll-behavior: auto !important;
    transition-duration: .01ms !important;
  }
}
</style>
