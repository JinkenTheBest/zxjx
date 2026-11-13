import type { RouteMeta } from 'vue-router'
import { Icon } from '@/components/Icon'
import { useI18n } from '@/hooks/web/useI18n'
import ApprovalTodoBadge from './ApprovalTodoBadge.vue'
import AcceptancePendingBadge from './AcceptancePendingBadge.vue'

export const useRenderMenuTitle = () => {
  const renderMenuTitle = (meta: RouteMeta, routeName: string) => {
    const { t } = useI18n()
    const { title = 'Please set title', icon } = meta
    const showApprovalBadge = title === '审批' || meta.approvalBadge === true || routeName === 'ProjectApproval'

    return icon ? (
      <>
        <Icon icon={meta.icon}></Icon>
        <span class="v-menu__title overflow-hidden overflow-ellipsis whitespace-nowrap">
          {t(title as string)}
          {showApprovalBadge && <ApprovalTodoBadge />}
          {title === '验收申请' && <AcceptancePendingBadge />}
        </span>
      </>
    ) : (
      <span class="v-menu__title overflow-hidden overflow-ellipsis whitespace-nowrap">
        {t(title as string)}
        {showApprovalBadge && <ApprovalTodoBadge />}
          {title === '验收申请' && <AcceptancePendingBadge />}
      </span>
    )
  }

  return {
    renderMenuTitle
  }
}
