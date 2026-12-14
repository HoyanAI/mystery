export interface AuditStep {
  key: string;
  name: string;
  /** 后续步骤 key 或 release（放行） */
  passTo: string;
  /** 可退回去向：visitor（访问员）或其他步骤 key */
  returnTo: string[];
}

export interface TenantConfig {
  auditSteps: AuditStep[];
  reminderHoursEnabled: boolean;
  reminderHours: number;
  reminderDaysEnabled: boolean;
  reminderDays: number;
  qcSampleRate: number;
  priceApprovalRatio: number;
  repeatLimitMonths: number;
  appealWindowDays: number;
}
