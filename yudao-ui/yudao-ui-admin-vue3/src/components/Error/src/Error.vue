<script lang="ts" setup>
import { propTypes } from '@/utils/propTypes'

defineOptions({ name: 'Error' })

interface ErrorMap {
  icon: string
  eyebrow: string
  title: string
  message: string
  buttonText: string
}

const errorMap: {
  [key: string]: ErrorMap
} = {
  '404': {
    icon: 'ep:compass',
    eyebrow: '页面未找到',
    title: '这里暂时没有您要找的内容',
    message: '当前数据没有变化。您可以返回经营驾驶舱，或从左侧菜单重新选择要办理的工作。',
    buttonText: '返回经营驾驶舱'
  },
  '500': {
    icon: 'ep:warning',
    eyebrow: '页面暂时无法打开',
    title: '这项内容暂时没有准备好',
    message: '当前数据是否变化暂时无法确认。请稍后刷新核对，或返回经营驾驶舱继续其他工作。',
    buttonText: '返回经营驾驶舱'
  },
  '403': {
    icon: 'ep:lock',
    eyebrow: '暂时无法查看',
    title: '您还没有这项工作的查看权限',
    message: '当前数据没有变化。如确需办理，请联系管理员开通权限后再试。',
    buttonText: '返回经营驾驶舱'
  }
}

const props = defineProps({
  type: propTypes.string.validate((v: string) => ['404', '500', '403'].includes(v)).def('404')
})

const emit = defineEmits(['errorClick'])

const btnClick = () => {
  emit('errorClick', props.type)
}
</script>

<template>
  <div class="business-error">
    <div class="business-error__glow"></div>
    <div class="business-error__content">
      <div class="business-error__icon"><Icon :icon="errorMap[type].icon" :size="32" /></div>
      <p class="business-error__eyebrow">{{ errorMap[type].eyebrow }}</p>
      <h1>{{ errorMap[type].title }}</h1>
      <p class="business-error__message">{{ errorMap[type].message }}</p>
      <ElButton type="primary" @click="btnClick">{{ errorMap[type].buttonText }}</ElButton>
    </div>
  </div>
</template>

<style lang="scss" scoped>
.business-error {
  position: relative;
  display: flex;
  min-height: calc(100vh - 120px);
  align-items: center;
  justify-content: center;
  padding: 40px 20px;
  overflow: hidden;
  border-radius: 20px;
  background:
    radial-gradient(circle at 50% 20%, rgba(215, 170, 91, 0.16), transparent 34%),
    #10201b;

  &__glow {
    position: absolute;
    width: 360px;
    height: 360px;
    border: 1px solid rgba(215, 170, 91, 0.15);
    border-radius: 50%;
    box-shadow: 0 0 0 56px rgba(215, 170, 91, 0.025);
    animation: error-orbit 8s ease-in-out infinite alternate;
  }

  &__content {
    position: relative;
    z-index: 1;
    width: min(100%, 560px);
    color: #f8f1e5;
    text-align: center;
  }

  &__icon {
    display: inline-flex;
    width: 70px;
    height: 70px;
    align-items: center;
    justify-content: center;
    margin-bottom: 24px;
    border: 1px solid rgba(215, 170, 91, 0.35);
    border-radius: 20px;
    color: #d7aa5b;
    background: rgba(215, 170, 91, 0.08);
  }

  &__eyebrow {
    margin-bottom: 10px;
    color: #d7aa5b;
    font-size: 13px;
    font-weight: 700;
    letter-spacing: 0.16em;
  }

  h1 {
    margin: 0;
    font-family: "Songti SC", "STSong", serif;
    font-size: clamp(28px, 4vw, 42px);
    line-height: 1.3;
  }

  &__message {
    margin: 18px auto 28px;
    color: rgba(248, 241, 229, 0.68);
    font-size: 14px;
    line-height: 1.9;
  }
}

@keyframes error-orbit {
  to { transform: translate3d(12px, -14px, 0) scale(1.04); }
}
</style>
