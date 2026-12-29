import { describe, expect, it } from 'vitest';
import {
  ALLOWED_TYPES,
  ConvertError,
  END,
  addOption,
  contractToDesigner,
  defaultGs,
  designerToContract,
  findScriptMarkers,
  flattenQuestions,
  jumpCandidates,
  newField,
  refreshCopiedRule,
  removeOption,
  renameOption,
  allowedKinds,
  kindOfType
} from '../convert';

/** 一份覆盖各题型的契约（与导出结果形状一致，用于往返比较） */
const sample = () => [
  {
    type: 'gsModule',
    field: 'm_a1',
    title: '迎宾',
    children: [
      {
        type: 'radio',
        field: 'q_s1',
        title: '是否主动问候',
        options: [
          { label: '是', value: 'o1', score: 10 },
          { label: '否', value: 'o2', score: 0 }
        ],
        optionsTo: 'props.options',
        gs: {
          kind: 'single', score: 10, weight: 1, required: true, scoreSource: 'visitor',
          hiddenFromVisitor: false, hiddenFromClient: false, transcribe: false, jumps: { o2: 'q_t1' }
        }
      },
      {
        type: 'checkbox',
        field: 'q_m1',
        title: '提供了哪些服务',
        options: [
          { label: '茶水', value: 'p1', score: 2.5 },
          { label: '纸巾', value: 'p2', score: 2.5 }
        ],
        optionsTo: 'props.options',
        gs: {
          kind: 'multi', score: 5, weight: 2, required: false, scoreSource: 'ck',
          hiddenFromVisitor: true, hiddenFromClient: false, transcribe: false
        }
      },
      {
        type: 'stepper',
        field: 'q_n1',
        title: '等待分钟数',
        props: { min: 0, max: 60, decimalLength: 1 },
        gs: {
          kind: 'number', score: 0, weight: 1, required: false, scoreSource: 'visitor',
          hiddenFromVisitor: false, hiddenFromClient: false, transcribe: false, min: 0, max: 60, precision: 1
        }
      },
      {
        type: 'rate',
        field: 'q_r1',
        title: '整体印象',
        props: { count: 10 },
        gs: {
          kind: 'rating', score: 10, weight: 1, required: true, scoreSource: 'visitor',
          hiddenFromVisitor: false, hiddenFromClient: false, transcribe: false, maxRating: 10
        }
      }
    ]
  },
  {
    type: 'gsModule',
    field: 'm_b2',
    title: '服务',
    children: [
      {
        type: 'input', field: 'q_t1', title: '备注', props: { placeholder: '请输入' },
        gs: { kind: 'text', score: 0, weight: 1, required: false, scoreSource: 'visitor', hiddenFromVisitor: false, hiddenFromClient: true, transcribe: false }
      },
      {
        type: 'gsAttachment', field: 'q_a1', title: '现场录音', info: '不少于 30 秒',
        gs: {
          kind: 'audio', score: 5, weight: 1, required: true, scoreSource: 'ai', hiddenFromVisitor: false,
          hiddenFromClient: false, transcribe: true, attachmentFormats: ['mp3', 'm4a']
        }
      },
      {
        type: 'datePicker', field: 'q_d1', title: '到店日期',
        gs: { kind: 'date', score: 0, weight: 1, required: false, scoreSource: 'visitor', hiddenFromVisitor: false, hiddenFromClient: false, transcribe: false }
      }
    ]
  }
];

describe('契约与设计器规则往返', () => {
  it('导入的滑块保存重开仍是滑块，调整量表上限不改变题目分值', () => {
    const imported = [{
      type: 'gsModule', field: 'm_visit', title: '接待服务',
      children: [{
        type: 'slider', field: 'q_speed', title: '回应速度', props: { min: 0, max: 5, step: 1 },
        gs: { kind: 'rating', maxRating: 5, score: 10, weight: 1, required: true, scoreSource: 'visitor' }
      }]
    }];
    const designer = contractToDesigner(imported);
    designer[0].children[0].gs.maxRating = 20;
    const saved = designerToContract(designer);
    expect(contractToDesigner(saved)[0].children[0]).toMatchObject({
      type: 'slider', props: { min: 0, max: 20, step: 1 }, gs: { kind: 'rating', maxRating: 20, score: 10 }
    });
  });

  it('识别 Vant 多行控件的 input + props.type 标识，并在改题名后保存重开', () => {
    const raw = [{
      type: 'gsModule', field: 'm_types', title: '题型',
      children: [
        { type: 'input', field: 'q_single', title: '单行输入' },
        { type: 'input', field: 'q_multiline', title: '已更改名称', props: { type: 'textarea', placeholder: '可换行' } }
      ]
    }];
    const contract = designerToContract(raw);
    expect(contract[0].children.map(({ type, gs }) => [type, gs.kind])).toEqual([
      ['input', 'text'], ['textarea', 'textarea']
    ]);
    const reopened = contractToDesigner(contract)[0].children[1];
    expect(reopened).toMatchObject({ type: 'textarea', title: '已更改名称', props: { type: 'textarea', placeholder: '可换行' } });
  });

  it('保留既有多行题的历史 text 计分类型，同时按明确组件属性恢复多行编辑', () => {
    const raw = [{
      type: 'gsModule', field: 'm_legacy', title: '题型',
      children: [{
        type: 'input', field: 'q_multiline', title: '备注', props: { type: 'textarea' },
        gs: defaultGs('input')
      }]
    }];
    const reopened = contractToDesigner(raw);
    expect(reopened[0].children[0]._fc_drag_tag).toBe('textarea');
    expect(designerToContract(reopened)).toEqual(raw);
  });

  it('契约 -> 设计器 -> 契约，不丢字段', () => {
    const c = sample();
    const d = contractToDesigner(c);
    expect(designerToContract(d)).toEqual(c);
  });

  it('设计器规则带上设计器自己的内部键时，导出不带出这些键', () => {
    const d = contractToDesigner(sample());
    d.forEach((m) => {
      m._fc_id = 'id_x';
      m.name = 'ref_x';
      m._menu = { name: 'gsModule' };
      m.wrap = { show: false };
      (m.children as Array<Record<string, unknown>>).forEach((q) => {
        q._fc_id = 'id_q';
        q._fc_drag_tag = q.type;
        q.name = 'ref_q';
        q.effect = { fetch: '' };
        q.$required = true;
        q.validate = [];
      });
    });
    const out = designerToContract(d);
    expect(out).toEqual(sample());
    expect(JSON.stringify(out)).not.toMatch(/_fc_|_menu|effect|ref_/);
  });

  it('设计器默认选项（text/value）转成契约的 label，缺值的选项生成新值', () => {
    const rules = [
      {
        type: 'gsModule', field: 'm_1', props: { title: '模块' }, children: [
          { type: 'radio', field: 'q_1', title: '题', options: [{ text: '甲', value: '1' }, { text: '乙' }], gs: defaultGs('radio') }
        ]
      }
    ];
    const q = designerToContract(rules)[0].children[0];
    expect(q.options![0]).toEqual({ label: '甲', value: '1', score: 0 });
    expect(q.options![1].label).toBe('乙');
    expect(q.options![1].value).toMatch(/^o[0-9a-z]{6}$/);
    expect(q.options![1].value).not.toBe('1');
  });

  it('选项值重复时后者换新值；已删除选项的跳转被清掉', () => {
    const rules = [
      {
        type: 'gsModule', field: 'm_1', title: 'm', children: [
          {
            type: 'radio', field: 'q_1', title: '题',
            options: [{ label: 'a', value: 'x' }, { label: 'b', value: 'x' }],
            gs: { ...defaultGs('radio'), jumps: { x: '$end', gone: '$end' } }
          }
        ]
      }
    ];
    const q = designerToContract(rules)[0].children[0];
    expect(new Set(q.options!.map((o) => o.value)).size).toBe(2);
    expect(q.gs.jumps).toEqual({ x: END });
  });
});

describe('选项值', () => {
  it('不允许删到少于两个选项', () => {
    const options = [{ label: '甲', value: 'o1', score: 1 }, { label: '乙', value: 'o2', score: 0 }];
    expect(removeOption(options, 0)).toEqual(options);
    expect(removeOption(options.slice(0, 1), 0)).toEqual(options.slice(0, 1));
  });

  it.each(['radio', 'checkbox'])('%s 草稿至少需要两个选项', (type) => {
    const rules = [{
      type: 'gsModule', field: 'm_a1', title: '迎宾',
      children: [{ type, field: 'q_1', title: '服务态度', options: [] as Array<{ label: string; value: string; score: number }> }]
    }];
    expect(() => designerToContract(rules)).toThrow(/服务态度.*至少需要两个选项/);
    rules[0].children[0].options.push({ label: '满意', value: 'o1', score: 0 });
    expect(() => designerToContract(rules)).toThrow(/服务态度.*至少需要两个选项/);
    rules[0].children[0].options.push({ label: '不满意', value: 'o2', score: 0 });
    expect(designerToContract(rules)[0].children[0].options).toHaveLength(2);
  });

  it('改选项文字不改值', () => {
    let opts = [{ label: 'a', value: 'o1', score: 1 }, { label: 'b', value: 'o2', score: 2 }];
    opts = renameOption(opts, 1, '新文字');
    expect(opts[1]).toEqual({ label: '新文字', value: 'o2', score: 2 });
    expect(opts[0].value).toBe('o1');
  });

  it('新增选项生成新值，且不与已有值重复；删除不影响其他选项的值', () => {
    let opts = [{ label: 'a', value: 'o1', score: 0 }];
    for (let i = 0; i < 50; i++) opts = addOption(opts);
    expect(new Set(opts.map((o) => o.value)).size).toBe(51);
    expect(opts[0].value).toBe('o1');
    const after = removeOption(opts, 1);
    expect(after).toHaveLength(50);
    expect(after[0].value).toBe('o1');
    expect(after[1].value).toBe(opts[2].value);
  });

  it('newField 带前缀、避开已有标识', () => {
    const used = new Set<string>();
    for (let i = 0; i < 200; i++) used.add(newField('q', used));
    expect(used.size).toBe(200);
    [...used].forEach((f) => expect(f).toMatch(/^q_[0-9a-z]{8}$/));
    expect(newField('m')).toMatch(/^m_/);
  });
});

describe('复制题目', () => {
  it('复制出来的题拿到新 field，并去掉跳转', () => {
    const d = contractToDesigner(sample());
    const original = d[0].children[0];
    const copy = JSON.parse(JSON.stringify(original));
    refreshCopiedRule(copy, ['m_a1', 'm_b2', 'q_s1', 'q_m1', 'q_n1', 'q_r1', 'q_t1', 'q_a1', 'q_d1']);
    expect(copy.field).not.toBe('q_s1');
    expect(copy.field).toMatch(/^q_/);
    expect(copy.gs.jumps).toBeUndefined();
    expect(original.field).toBe('q_s1');
    expect(original.gs.jumps).toEqual({ o2: 'q_t1' });
  });

  it('复制模块时模块和所有子题都换新标识', () => {
    const d = contractToDesigner(sample());
    const copy = JSON.parse(JSON.stringify(d[0]));
    refreshCopiedRule(copy);
    const fields = [copy.field, ...copy.children.map((q: { field: string }) => q.field)];
    expect(new Set(fields).size).toBe(fields.length);
    expect(fields.every((f: string) => !['m_a1', 'q_s1', 'q_m1', 'q_n1', 'q_r1'].includes(f))).toBe(true);
  });

  it('导出时不合规或重复的 field 换新标识，指向旧标识的跳转同步改写', () => {
    const rules = [
      {
        type: 'gsModule', field: 'm_1', title: 'm', children: [
          {
            type: 'radio', field: 'q_1', title: '源', options: [{ label: 'a', value: 'o1' }, { label: 'b', value: 'o2' }],
            gs: { ...defaultGs('radio'), jumps: { o1: 'Fabc123' } }
          },
          { type: 'input', field: 'Fabc123', title: '复制出来的', gs: defaultGs('input') },
          { type: 'input', field: 'q_1', title: '重复的', gs: defaultGs('input') }
        ]
      },
      { type: 'gsModule', field: 'F9', title: 'n', children: [] }
    ];
    const out = designerToContract(rules);
    const [src, copy, dup] = out[0].children;
    expect(src.field).toBe('q_1');
    expect(copy.field).toMatch(/^q_/);
    expect(copy.field).not.toBe('Fabc123');
    expect(dup.field).not.toBe('q_1');
    expect(src.gs.jumps).toEqual({ o1: copy.field });
    expect(out[1].field).toMatch(/^m_/);
    expect(new Set([out[0].field, out[1].field, src.field, copy.field, dup.field]).size).toBe(5);
  });
});

describe('跳转候选', () => {
  it('只含当前题之后的题和 $end，跨模块也算', () => {
    const c = sample();
    const list = jumpCandidates(c, 'q_m1');
    expect(list.map((x) => x.value)).toEqual(['q_n1', 'q_r1', 'q_t1', 'q_a1', 'q_d1', END]);
    expect(list.find((x) => x.value === 'q_t1')!.label).toContain('服务');
    expect(list.some((x) => x.value === 'q_s1' || x.value === 'q_m1')).toBe(false);
  });

  it('最后一题只有 $end；找不到的题也只有 $end', () => {
    const c = sample();
    expect(jumpCandidates(c, 'q_d1').map((x) => x.value)).toEqual([END]);
    expect(jumpCandidates(c, 'q_nope').map((x) => x.value)).toEqual([END]);
  });

  it('设计器规则（模块标题在 props 里）同样适用，题目序列按模块顺序', () => {
    const d = contractToDesigner(sample());
    expect(flattenQuestions(d).map((q) => q.field)).toEqual(['q_s1', 'q_m1', 'q_n1', 'q_r1', 'q_t1', 'q_a1', 'q_d1']);
    expect(jumpCandidates(d, 'q_r1')[0].label).toBe('服务 / 备注');
  });
});

describe('组件类型白名单', () => {
  it('导出时未知组件类型被拒', () => {
    const rules = [{ type: 'gsModule', field: 'm_1', title: 'm', children: [{ type: 'select', field: 'q_1', title: 'x' }] }];
    expect(() => designerToContract(rules)).toThrow(ConvertError);
    try {
      designerToContract(rules);
    } catch (e) {
      expect((e as ConvertError).issues[0]).toContain('未知组件类型 select');
    }
  });

  it('载入时未知组件类型被拒', () => {
    const c = [{ type: 'gsModule', field: 'm_1', title: 'm', children: [{ type: 'uploader', field: 'q_1', title: 'x', gs: {} }] }];
    expect(() => contractToDesigner(c)).toThrow(/未知组件类型 uploader/);
  });

  it('顶层不是模块、模块嵌套都被拒，并一次报出全部问题', () => {
    const rules = [
      { type: 'radio', field: 'q_1', title: '顶层的题' },
      { type: 'gsModule', field: 'm_1', title: 'm', children: [{ type: 'gsModule', field: 'm_2', title: '嵌套' }] }
    ];
    try {
      designerToContract(rules);
      expect.unreachable();
    } catch (e) {
      const issues = (e as ConvertError).issues;
      expect(issues.length).toBe(2);
      expect(issues[0]).toContain('不是模块');
      expect(issues[1]).toContain('不能嵌套');
    }
  });

  it('白名单与后端一致，每个题型组件都有题型映射', () => {
    expect([...ALLOWED_TYPES].sort()).toEqual(
      ['checkbox', 'datePicker', 'gsAttachment', 'gsModule', 'input', 'inputNumber', 'radio', 'rate', 'slider', 'stepper', 'textarea', 'timePicker'].sort()
    );
    ALLOWED_TYPES.filter((t) => t !== 'gsModule').forEach((t) => expect(allowedKinds(t).length).toBeGreaterThan(0));
    expect(allowedKinds('gsAttachment')).toEqual(['image', 'audio', 'video', 'document']);
    expect(kindOfType('radio')).toBe('single');
    expect(kindOfType('slider')).toBe('rating');
  });
});

describe('脚本标记与数值校验', () => {
  it('脚本标记被识别（与后端同规则）', () => {
    expect(findScriptMarkers([{ on: {} }])).toEqual(['$[0].on']);
    expect(findScriptMarkers({ a: '$FN:function(){}' })).toEqual(['$.a']);
    expect(findScriptMarkers({ a: 'x => { y }' })).toEqual(['$.a']);
    expect(findScriptMarkers({ a: 'onclick = 1' })).toEqual(['$.a']);
    expect(findScriptMarkers({ a: 'java script:' })).toEqual(['$.a']);
    expect(findScriptMarkers({ a: 'javascript :alert' })).toEqual(['$.a']);
    expect(findScriptMarkers(sample())).toEqual([]);
  });

  it('标题里带脚本内容时导出被拒', () => {
    const rules = [{ type: 'gsModule', field: 'm_1', title: '<script>', children: [] }];
    expect(() => designerToContract(rules)).toThrow(/脚本/);
  });

  it('分值越界、数值范围颠倒被拒', () => {
    const rules = [
      {
        type: 'gsModule', field: 'm_1', title: 'm', children: [
          { type: 'stepper', field: 'q_1', title: 'x', gs: { ...defaultGs('stepper'), score: 20000, min: 5, max: 1 } }
        ]
      }
    ];
    try {
      designerToContract(rules);
      expect.unreachable();
    } catch (e) {
      const issues = (e as ConvertError).issues.join('\n');
      expect(issues).toContain('分值');
      expect(issues).toContain('最小值不能大于最大值');
    }
  });
});

describe('跳转与权重校验', () => {
  const mk = (gsPatch: Record<string, unknown>, extra: unknown[] = []) => [
    {
      type: 'gsModule', field: 'm_1', title: 'm', children: [
        { type: 'radio', field: 'q_1', title: '源', options: [{ label: '甲', value: 'o1' }, { label: '乙', value: 'o2' }], gs: { ...defaultGs('radio'), ...gsPatch } },
        ...extra
      ]
    }
  ];
  const next = { type: 'input', field: 'q_2', title: '后', gs: defaultGs('input') };

  it('对访问员隐藏的题导出时丢弃跳转', () => {
    const q = designerToContract(mk({ hiddenFromVisitor: true, jumps: { o1: 'q_2' } }, [next]))[0].children[0];
    expect(q.gs.jumps).toBeUndefined();
  });

  it('跳转目标不存在或不在本题之后时抛错并指明题目和选项', () => {
    expect(() => designerToContract(mk({ jumps: { o1: 'q_nope' } }, [next]))).toThrow(/「源」选项「甲」的跳转目标/);
    const before = [{ type: 'input', field: 'q_0', title: '前', gs: defaultGs('input') }];
    const rules = [{ type: 'gsModule', field: 'm_1', title: 'm', children: [...before, mk({ jumps: { o1: 'q_0' } })[0].children[0]] }];
    expect(() => designerToContract(rules)).toThrow(/不在本题之后/);
    expect(() => designerToContract(mk({ jumps: { o1: 'q_1' } }))).toThrow(/不在本题之后/);
  });

  it('目标在后面或为 $end 通过', () => {
    expect(designerToContract(mk({ jumps: { o1: 'q_2' } }, [next]))[0].children[0].gs.jumps).toEqual({ o1: 'q_2' });
    expect(designerToContract(mk({ jumps: { o1: END } }))[0].children[0].gs.jumps).toEqual({ o1: END });
  });

  it('权重必须大于 0', () => {
    expect(() => designerToContract(mk({ weight: 0 }))).toThrow(/权重必须大于 0/);
    expect(designerToContract(mk({ weight: 0.01 }))[0].children[0].gs.weight).toBe(0.01);
  });
});
