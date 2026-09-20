import type { InjectionKey } from 'vue'

export interface OutsourcingActionRequest {
  domain: string
  action: string
  permission?: string
  label: string
  subject: string
  run: (reason: string, requestId: string) => Promise<unknown>
  success: () => void
}

export const openOutsourcingActionKey: InjectionKey<
  (request: OutsourcingActionRequest) => void
> = Symbol('openOutsourcingAction')
