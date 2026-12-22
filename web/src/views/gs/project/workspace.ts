import type { QuestionnaireVO } from '@/api/gs/questionnaire/types';
import type { RoundVO } from '@/api/gs/round/types';

export type TaskCounts = Record<string, number | string>;

type TaskGroup = { name: string; label: string; statuses?: string[] };

export const TASK_GROUPS: TaskGroup[] = [
  { name: 'all', label: '全部' },
  { name: 'unassigned', label: '待分配', statuses: ['unassigned'] },
  { name: 'executing', label: '执行中', statuses: ['gated', 'ready', 'doing', 'returned'] },
  { name: 'reviewing', label: '审核中', statuses: ['scoring', 'qc'] },
  { name: 'released', label: '已放行', statuses: ['released'] }
];

export function countStatus(counts: TaskCounts | undefined, status: string) {
  return Number(counts?.[status] ?? 0);
}

export function totalTasks(counts: TaskCounts | undefined) {
  return Object.values(counts ?? {}).reduce<number>((sum, count) => sum + Number(count), 0);
}

export function groupCount(counts: TaskCounts, group: TaskGroup) {
  return group.statuses?.reduce((sum, status) => sum + countStatus(counts, status), 0) ?? totalTasks(counts);
}

export async function allPages<T>(
  fetchPage: (pageNum: number, pageSize: number) => Promise<{ rows: T[]; total: number }>,
  isCurrent: () => boolean
) {
  const rows: T[] = [];
  const pageSize = 100;
  for (let pageNum = 1; isCurrent(); pageNum++) {
    const page = await fetchPage(pageNum, pageSize);
    rows.push(...page.rows);
    if (!page.rows.length || pageNum * pageSize >= page.total) break;
  }
  return rows;
}

export function groupQuestionnaires(questionnaires: QuestionnaireVO[], rounds: RoundVO[]) {
  const groups = new Map<string, { id: string; name: string; rounds: RoundVO[] }>();
  for (const paper of questionnaires) {
    const id = String(paper.questionnaireId);
    groups.set(id, { id, name: paper.questionnaireName, rounds: [] });
  }
  for (const round of rounds) {
    const id = String(round.questionnaireId);
    if (!groups.has(id)) {
      // 仅有轮次权限时，使用轮次列表已授权返回的问卷名称。
      groups.set(id, { id, name: round.questionnaireName || '问卷信息不可用', rounds: [] });
    }
    groups.get(id)!.rounds.push(round);
  }
  for (const group of groups.values()) {
    // 同日起始的轮次保留列表的顺序。
    group.rounds.sort((a, b) => (b.startDate || '').localeCompare(a.startDate || ''));
  }
  return [...groups.values()];
}
