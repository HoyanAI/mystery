import type { VisitorStatus } from '@/api/task'

export const visitorStatusText: Record<VisitorStatus, string> = {
  ready: '待执行',
  doing: '执行中',
  returned: '待补正',
  submitted: '已提交'
}

export function visitorStatusTag(s: VisitorStatus): 'primary' | 'warning' | 'danger' | 'success' {
  switch (s) {
    case 'doing': return 'primary'
    case 'returned': return 'danger'
    case 'submitted': return 'success'
    default: return 'warning'
  }
}

export function fillButtonText(s: VisitorStatus): string {
  switch (s) {
    case 'doing': return '继续填写'
    case 'returned': return '补正'
    case 'submitted': return '查看答卷'
    default: return '开始填写'
  }
}
