import type { AuditStep } from '@/api/gs/config/types';

/** 放行（审核链终点）与访问员（退回去向）的保留值 */
export const RELEASE = 'release';
export const VISITOR = 'visitor';

export const MAX_STEPS = 10;
export const KEY_PATTERN = /^[A-Za-z0-9_-]{1,32}$/;
export const MAX_NAME_LENGTH = 50;

/** 提交前对 key、名称与去向去掉首尾空白 */
export const normalizeSteps = (steps: AuditStep[]): AuditStep[] =>
  steps.map((s) => ({
    ...s,
    key: (s.key ?? '').trim(),
    name: (s.name ?? '').trim(),
    passTo: (s.passTo ?? '').trim(),
    returnTo: (s.returnTo ?? []).map((t) => t.trim())
  }));

/**
 * 审核步骤结构校验，与后端规则一致：至少一步；key 非空、唯一且不能用保留字；名称非空；
 * 通过去向必须是放行或存在的其他步骤；退回去向必须是访问员或存在的其他步骤；通过去向不能成环，且每步都能走到放行。
 * 返回错误列表，空表示通过。
 */
export const validateAuditSteps = (steps: AuditStep[]): string[] => {
  const errors: string[] = [];
  if (!steps.length) return ['至少需要一个审核步骤'];
  if (steps.length > MAX_STEPS) return ['审核步骤最多 ' + MAX_STEPS + ' 步'];
  const keys = new Set<string>();
  steps.forEach((s, i) => {
    const label = '第 ' + (i + 1) + ' 步';
    const key = (s.key ?? '').trim();
    if (!key) errors.push(label + '：key 不能为空');
    else if (!KEY_PATTERN.test(key)) errors.push(label + '：key 只能是字母、数字、下划线、连字符，最长 32 位');
    else if (key === RELEASE || key === VISITOR) errors.push(label + '：key 不能使用保留字 ' + key);
    else if (keys.has(key)) errors.push(label + '：key 重复（' + key + '）');
    keys.add(key);
    const name = (s.name ?? '').trim();
    if (!name) errors.push(label + '：名称不能为空');
    else if (name.length > MAX_NAME_LENGTH) errors.push(label + '：名称不能超过 ' + MAX_NAME_LENGTH + ' 字');
  });
  steps.forEach((s, i) => {
    const label = '第 ' + (i + 1) + ' 步';
    if (!s.passTo) errors.push(label + '：未选择通过后去向');
    else if (s.passTo === s.key) errors.push(label + '：通过后去向不能是自己');
    else if (s.passTo !== RELEASE && !keys.has(s.passTo)) errors.push(label + '：通过后去向不存在（' + s.passTo + '）');
    const seen = new Set<string>();
    (s.returnTo ?? []).forEach((t) => {
      if (t === s.key) errors.push(label + '：退回去向不能是自己');
      else if (t !== VISITOR && !keys.has(t)) errors.push(label + '：退回去向不存在（' + t + '）');
      if (seen.has(t)) errors.push(label + '：退回去向重复（' + t + '）');
      seen.add(t);
    });
  });
  if (errors.length) return errors;
  // 成环与可达放行：沿 passTo 走，访问过的步骤再次出现即成环
  const next = new Map(steps.map((s) => [s.key, s.passTo]));
  steps.forEach((s, i) => {
    const visited = new Set<string>();
    let cur: string = s.key;
    while (cur !== RELEASE) {
      if (visited.has(cur)) {
        errors.push('第 ' + (i + 1) + ' 步：通过去向成环，无法走到放行');
        return;
      }
      visited.add(cur);
      cur = next.get(cur) as string;
    }
  });
  return errors;
};

/** 删除一步后修复引用：通过去向改指被删步骤的下一去向，退回去向移除 */
export const removeStep = (steps: AuditStep[], index: number): AuditStep[] => {
  const removed = steps[index];
  return steps
    .filter((_, i) => i !== index)
    .map((s) => ({
      ...s,
      passTo: s.passTo === removed.key ? removed.passTo : s.passTo,
      returnTo: s.returnTo.filter((t) => t !== removed.key)
    }));
};

/** 交换相邻两步；通过去向不再指向后续步骤的，改指新的下一步（末步指向放行） */
export const moveStep = (steps: AuditStep[], index: number, delta: -1 | 1): AuditStep[] => {
  const target = index + delta;
  if (target < 0 || target >= steps.length) return steps;
  const list = steps.map((s) => ({ ...s, returnTo: [...s.returnTo] }));
  [list[index], list[target]] = [list[target], list[index]];
  return list.map((s, i) => {
    const later = list.slice(i + 1).map((x) => x.key);
    if (s.passTo === RELEASE || later.includes(s.passTo)) return s;
    return { ...s, passTo: later[0] ?? RELEASE };
  });
};

/** 生成不重复的新步骤 key */
export const nextStepKey = (steps: AuditStep[]): string => {
  let n = steps.length + 1;
  while (steps.some((s) => s.key === 'step' + n)) n++;
  return 'step' + n;
};
