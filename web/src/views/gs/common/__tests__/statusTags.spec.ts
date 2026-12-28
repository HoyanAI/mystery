import { describe, expect, it } from 'vitest';
import { APPEAL_STATUS } from '../../appeal/appeal';
import { CUSTOMER_STATUS } from '../../customer/status';
import { admissionMeta, examMeta } from '../../dispatch/status';
import { PROJECT_STATUS } from '../../project/status';
import { VERSION_STATUS } from '../../questionnaire/status';
import { fileStatusMeta, passMeta } from '../../report/report';
import { dictationStatus } from '../../review/review';
import { ROUND_STATUS } from '../../round/status';
import { SETTLEMENT_KIND, SETTLEMENT_STATUS } from '../../settlement/settlement';
import { STORE_STATUS } from '../../store/status';
import { PRICE_ADJUST_STATUS, TASK_STATUS } from '../../task/status';
import { ACCOUNT_STATUS, AUTH_STATUS } from '../../visitor/status';

describe('跨模块状态标签', () => {
  it('账号、门店和问卷版本使用相同的启停语义', () => {
    for (const statuses of [ACCOUNT_STATUS, CUSTOMER_STATUS, STORE_STATUS, VERSION_STATUS]) {
      expect(statuses['0'].type).toBe('success');
      expect(statuses['1'].type).toBe('info');
    }
    expect(AUTH_STATUS.verified.type).toBe('success');
  });

  it('区分进行中、待处理和已完成', () => {
    for (const status of [
      PROJECT_STATUS['0'],
      ROUND_STATUS.running,
      ROUND_STATUS.closing,
      TASK_STATUS.doing,
      TASK_STATUS.scoring,
      APPEAL_STATUS.ops_checking,
      dictationStatus('transcribing')
    ]) {
      expect(status.type, status.label).toBe('primary');
    }
    for (const status of [
      AUTH_STATUS.pending,
      PRICE_ADJUST_STATUS.pending,
      TASK_STATUS.gated,
      TASK_STATUS.returned,
      TASK_STATUS.rescoring,
      SETTLEMENT_STATUS.pending
    ]) {
      expect(status.type, status.label).toBe('warning');
    }
    for (const status of [ROUND_STATUS.finished, TASK_STATUS.released, SETTLEMENT_STATUS.exported, fileStatusMeta('published')]) {
      expect(status.type, status.label).toBe('success');
    }
  });

  it('分类、取消和撤下使用中性标签，失败和驳回使用危险标签', () => {
    for (const status of [SETTLEMENT_KIND.task, SETTLEMENT_KIND.compensation, TASK_STATUS.cancelled, fileStatusMeta('withdrawn')]) {
      expect(status.type, status.label).toBe('info');
    }
    for (const status of [ACCOUNT_STATUS['2'], AUTH_STATUS.rejected, APPEAL_STATUS.rejected, passMeta(false)]) {
      expect(status.type, status.label).toBe('danger');
    }
  });

  it('区分待准入、免考、考试中、通过及明确失败', () => {
    expect(admissionMeta(false).type).toBe('warning');
    expect(examMeta('reusable')?.type).toBe('info');
    expect(examMeta('doing')?.type).toBe('primary');
    expect(examMeta('passed')?.type).toBe('success');
    expect(examMeta('failed', 1)?.type).toBe('danger');
  });
});
