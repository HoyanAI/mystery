import { describe, expect, it } from 'vitest';
import { ContractModule, defaultGs } from '../convert';
import { buildTrialAnswers, needsJudged, ratingControl } from '../trial';

const q = (field: string, type: string, patch: Record<string, unknown> = {}) => ({
  type,
  field,
  title: field,
  gs: { ...defaultGs(type), ...patch }
});

const modules = [
  {
    type: 'gsModule',
    field: 'm_1',
    title: 'm',
    children: [q('q_s', 'radio'), q('q_m', 'checkbox'), q('q_t', 'input', { score: 5, required: true }), q('q_n', 'stepper'), q('q_r', 'rate'), q('q_a', 'gsAttachment', { kind: 'audio', score: 3, required: true })]
  }
] as unknown as ContractModule[];

describe('试填作答', () => {
  it('滑块不使用星级，大量星级改为受同一上限约束的数值输入', () => {
    const slider = q('q_slide', 'slider', { maxRating: 25 });
    const stars = q('q_stars', 'rate');
    const large = q('q_large', 'rate', { maxRating: 25 });
    expect([ratingControl(slider), ratingControl(stars), ratingControl(large)]).toEqual(['slider', 'stars', 'number']);
    const group = [{ ...modules[0], children: [slider, stars, large] }];
    expect(buildTrialAnswers(group, { q_slide: { value: 25 }, q_stars: { value: 5 }, q_large: { value: 0 } })).toEqual({ q_slide: 25, q_stars: 5 });
  });
  it('只带有作答的题，按题型整理', () => {
    const a = buildTrialAnswers(modules, {
      q_s: { value: 'o1' },
      q_m: { value: ['a', 'b'] },
      q_t: { value: '  ' },
      q_n: { value: 3 },
      q_r: { value: 4 },
      q_a: { uploaded: true }
    });
    expect(a).toEqual({ q_s: 'o1', q_m: ['a', 'b'], q_n: 3, q_r: 4, q_a: 'uploaded' });
  });

  it('有判定得分时作答以判定得分为准', () => {
    const a = buildTrialAnswers(modules, { q_t: { value: '文字', judged: 2.5 }, q_a: { judged: 0 } });
    expect(a).toEqual({ q_t: { judged: 2.5 }, q_a: { judged: 0 } });
  });

  it('有分值的选答题保留实际答案，忽略旧判定分', () => {
    const optional = q('q_note', 'input', { required: false, score: 5, scoreSource: 'ck' });
    expect(needsJudged(optional)).toBe(false);
    const group = [{ ...modules[0], children: [optional] }];
    expect(buildTrialAnswers(group, { q_note: { value: '备注', judged: 4 } })).toEqual({ q_note: '备注' });
  });

  it('空多选、未作答的题不出现', () => {
    expect(buildTrialAnswers(modules, { q_m: { value: [] }, q_s: {} })).toEqual({});
  });

  it('评分为 0 视为未作答，数值题的 0 照常作答', () => {
    expect(buildTrialAnswers(modules, { q_r: { value: 0 }, q_n: { value: 0 } })).toEqual({ q_n: 0 });
  });

  it('判定得分只对不是选择与评分、且计分的题需要', () => {
    const [m] = modules;
    expect(needsJudged(m.children[0])).toBe(false);
    expect(needsJudged(m.children[2])).toBe(true);
    expect(needsJudged(m.children[3])).toBe(false);
    expect(needsJudged(m.children[5])).toBe(true);
  });
});
