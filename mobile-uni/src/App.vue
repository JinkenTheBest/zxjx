<script setup lang="ts">
import { onLaunch } from '@dcloudio/uni-app'

onLaunch(() => {
  console.info('移动端应用初始化完成')
})
</script>

<style lang="scss">
@use './styles/theme.scss';
@use './styles/business-pages.scss';
@use './styles/secondary-pages.scss';
@use './styles/primary-pages.scss';
</style>
