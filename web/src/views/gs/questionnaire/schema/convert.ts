/**
 * 问卷结构转换：设计器规则 <-> 结构契约（B5）。纯 TS，不依赖 Vue 与设计器。
 *
 * 契约：顶层只有 gsModule，模块里是题目；每题带 gs 块；field 模块以 m_、题目以 q_ 开头；
 * 选项为 { label, value, score }。设计器一侧的选项也用同样的形状（canvas 渲染取 text || label || value，label 可用）。
 */

/** 题型（gs.kind） */
export const KINDS = ['single', 'multi', 'text', 'textarea', 'number', 'rating', 'date', 'time', 'image', 'audio', 'video', 'document'] as const;
export type Kind = (typeof KINDS)[number];

export const ATTACHMENT_KINDS: Kind[] = ['image', 'audio', 'video', 'document'];

export const KIND_LABELS: Record<Kind, string> = {
  single: '单选',
  multi: '多选',
  text: '单行文本',
  textarea: '多行文本',
  number: '数值',
  rating: '评分',
  date: '日期',
  time: '时间',
  image: '图片',
  audio: '音频',
  video: '视频',
  document: '文档'
};

export const MODULE_TYPE = 'gsModule';
export const ATTACHMENT_TYPE = 'gsAttachment';

/** 与后端 ScriptMarkerValidator.ALLOWED_TYPES 保持一致（含 gsModule） */
export const ALLOWED_TYPES: readonly string[] = [
  'gsModule',
  'radio',
  'checkbox',
  'input',
  'textarea',
  'stepper',
  'inputNumber',
  'rate',
  'slider',
  'datePicker',
  'timePicker',
  'gsAttachment'
];

/** 组件类型 -> 题型；附件题的题型在 gs.kind 里选 */
export const TYPE_KIND: Record<string, Kind> = {
  radio: 'single',
  checkbox: 'multi',
  input: 'text',
  textarea: 'textarea',
  stepper: 'number',
  inputNumber: 'number',
  rate: 'rating',
  slider: 'rating',
  datePicker: 'date',
  timePicker: 'time',
  gsAttachment: 'image'
};

/** 跳转目标：问卷末尾 */
export const END = '$end';

export type ScoreSource = 'visitor' | 'ai' | 'ck';
export const SCORE_SOURCES: ScoreSource[] = ['visitor', 'ai', 'ck'];
export const SCORE_SOURCE_LABELS: Record<ScoreSource, string> = { visitor: '访问员作答', ai: 'AI 判定', ck: 'CK 人工' };

export interface GsOption {
  label: string;
  value: string;
  score: number;
}

export interface GsBlock {
  kind: Kind;
  score: number;
  weight: number;
  required: boolean;
  scoreSource: ScoreSource;
  hiddenFromVisitor: boolean;
  hiddenFromClient: boolean;
  transcribe: boolean;
  maxRating?: number;
  attachmentFormats?: string[];
  min?: number;
  max?: number;
  precision?: number;
  jumps?: Record<string, string>;
}

// eslint-disable-next-line @typescript-eslint/no-explicit-any
export type AnyRule = Record<string, any>;

export interface ContractQuestion extends AnyRule {
  type: string;
  field: string;
  title: string;
  gs: GsBlock;
}

export interface ContractModule {
  type: 'gsModule';
  field: string;
  title: string;
  children: ContractQuestion[];
}

/** 转换失败，issues 是逐条的问题说明 */
export class ConvertError extends Error {
  issues: string[];
  constructor(issues: string[]) {
    super(issues.join('\n'));
    this.name = 'ConvertError';
    this.issues = issues;
  }
}

// ---------------------------------------------------------------- 标识生成

const ALPHABET = '0123456789abcdefghijklmnopqrstuvwxyz';

const randomChars = (len: number): string => {
  const bytes = new Uint8Array(len);
  const c = (globalThis as { crypto?: Crypto }).crypto;
  if (c && typeof c.getRandomValues === 'function') {
    c.getRandomValues(bytes);
  } else {
    for (let i = 0; i < len; i++) bytes[i] = Math.floor(Math.random() * 256);
  }
  let s = '';
  for (let i = 0; i < len; i++) s += ALPHABET[bytes[i] % ALPHABET.length];
  return s;
};

/** 新的模块或题目标识：m_ / q_ 加 8 位随机串；existing 里已有的会避开 */
export const newField = (prefix: 'm' | 'q', existing?: Iterable<string>): string => {
  const used = new Set(existing ?? []);
  let f: string;
  do {
    f = `${prefix}_${randomChars(8)}`;
  } while (used.has(f));
  return f;
};

/** 新的选项值：o 加 6 位随机串，避开已有的值 */
export const newOptionValue = (existing?: Iterable<string>): string => {
  const used = new Set(existing ?? []);
  let v: string;
  do {
    v = `o${randomChars(6)}`;
  } while (used.has(v));
  return v;
};

// ---------------------------------------------------------------- 选项编辑（值只在新增时生成）

export const MIN_CHOICE_OPTIONS = 2;

export const makeOption = (existing: GsOption[], label = '', score = 0): GsOption => ({
  label,
  value: newOptionValue(existing.map((o) => o.value)),
  score
});

export const addOption = (options: GsOption[], label?: string): GsOption[] => [
  ...options,
  makeOption(options, label ?? `选项${options.length + 1}`)
];

/** 改文字，值保持不变 */
export const renameOption = (options: GsOption[], index: number, label: string): GsOption[] =>
  options.map((o, i) => (i === index ? { ...o, label } : o));

export const setOptionScore = (options: GsOption[], index: number, score: number): GsOption[] =>
  options.map((o, i) => (i === index ? { ...o, score } : o));

/** 单选、多选至少保留两个选项 */
export const removeOption = (options: GsOption[], index: number): GsOption[] =>
  options.length <= MIN_CHOICE_OPTIONS ? options : options.filter((_, i) => i !== index);

/** 新建单选或多选时的默认选项 */
export const defaultOptions = (): GsOption[] => {
  const list: GsOption[] = [];
  for (let i = 1; i <= 3; i++) list.push(makeOption(list, `选项${i}`));
  return list;
};

// ---------------------------------------------------------------- 题型与默认值

export const isQuestionType = (type: unknown): boolean => typeof type === 'string' && type !== MODULE_TYPE && ALLOWED_TYPES.includes(type);

/** 组件类型能选的题型；未知类型返回空数组 */
export const allowedKinds = (type: string): Kind[] => {
  if (type === ATTACHMENT_TYPE) return [...ATTACHMENT_KINDS];
  const k = TYPE_KIND[type];
  return k ? [k] : [];
};

export const kindOfType = (type: string, gs?: AnyRule): Kind | undefined => {
  if (type === ATTACHMENT_TYPE) {
    return ATTACHMENT_KINDS.includes(gs?.kind) ? (gs!.kind as Kind) : 'image';
  }
  return TYPE_KIND[type];
};

export const hasOptions = (type: string): boolean => type === 'radio' || type === 'checkbox';

export const defaultGs = (type: string, kind?: Kind): GsBlock => {
  const k = kind && allowedKinds(type).includes(kind) ? kind : (kindOfType(type) as Kind);
  const gs: GsBlock = {
    kind: k,
    score: 0,
    weight: 1,
    required: false,
    scoreSource: 'visitor',
    hiddenFromVisitor: false,
    hiddenFromClient: false,
    transcribe: false
  };
  if (k === 'rating') gs.maxRating = 5;
  if (ATTACHMENT_KINDS.includes(k)) gs.attachmentFormats = [];
  return gs;
};

// ---------------------------------------------------------------- 脚本标记（与后端 ScriptMarkerValidator 同规则）

const FORBIDDEN_KEYS = new Set([
  'on', 'emit', 'nativeEmit', 'inject', 'hook', 'computed', 'effect', 'update', 'link', 'control', 'domProps', 'innerHTML', 'v-html'
]);
const FORBIDDEN_TEXT = ['[[form-create-prefix-', '$fn:', '$fnx:', '<script', 'javascript:'];
const FORBIDDEN_PATTERNS = [/function\s*\(/i, /=>\s*\{/i, /\bon[a-z]+\s*=/i];

const hasScript = (s: string): boolean => {
  const lower = s.toLowerCase();
  const compact = lower.replace(/[\s\u0000-\u001f]/g, '');
  if (FORBIDDEN_TEXT.some((t) => lower.includes(t) || compact.includes(t))) return true;
  return FORBIDDEN_PATTERNS.some((p) => p.test(s));
};

/** 返回命中位置，空数组表示干净 */
export const findScriptMarkers = (node: unknown, path = '$'): string[] => {
  const hits: string[] = [];
  if (Array.isArray(node)) {
    node.forEach((c, i) => hits.push(...findScriptMarkers(c, `${path}[${i}]`)));
  } else if (node && typeof node === 'object') {
    for (const [k, v] of Object.entries(node)) {
      const p = `${path}.${k}`;
      if (FORBIDDEN_KEYS.has(k)) hits.push(p);
      hits.push(...findScriptMarkers(v, p));
    }
  } else if (typeof node === 'string' && hasScript(node)) {
    hits.push(path);
  }
  return hits;
};

// ---------------------------------------------------------------- 工具

const isObj = (v: unknown): v is AnyRule => !!v && typeof v === 'object' && !Array.isArray(v);

const clone = <T>(v: T): T => (v === undefined ? v : (JSON.parse(JSON.stringify(v)) as T));

/** 深拷贝并去掉 null、undefined、空串之外的无意义值（函数等不可序列化项会被 JSON 丢掉） */
const cleanProps = (props: unknown): AnyRule => {
  if (!isObj(props)) return {};
  const out = clone(props);
  const strip = (o: AnyRule) => {
    for (const k of Object.keys(o)) {
      if (o[k] === null || o[k] === undefined) delete o[k];
      else if (isObj(o[k])) strip(o[k]);
    }
  };
  strip(out);
  return out;
};

const round2 = (n: number): number => Math.round(n * 100) / 100;

const toNum = (v: unknown): number | undefined => {
  if (v === null || v === undefined || v === '') return undefined;
  const n = Number(v);
  return Number.isFinite(n) ? n : undefined;
};

const titleOf = (r: AnyRule): string => String(r.props?.title ?? r.title ?? '');

const where = (mi: number, m: AnyRule, qi?: number, q?: AnyRule): string => {
  const mt = titleOf(m);
  const base = `第 ${mi + 1} 个模块${mt ? `「${mt}」` : ''}`;
  if (qi === undefined || !q) return base;
  const qt = String(q.title ?? '');
  return `${base}第 ${qi + 1} 题${qt ? `「${qt}」` : ''}`;
};

// ---------------------------------------------------------------- 设计器规则 -> 契约

const QUESTION_PREFIX = 'q_';
const MODULE_PREFIX = 'm_';
const MAX_VALUE = 10000;

/**
 * 把设计器的规则数组（getRule 的结果）转成契约。
 * 不合格的内容（顶层不是模块、类型不在白名单、分值越界等）汇总成 ConvertError 抛出。
 * field 不合规（没有前缀、重复，例如复制出来的题）会换成新的标识，指向它的跳转同步改写。
 */
export const designerToContract = (rules: unknown): ContractModule[] => {
  const issues: string[] = [];
  if (!Array.isArray(rules)) throw new ConvertError(['问卷结构必须是数组']);

  // 第一遍：给每个元素定标识
  const used = new Set<string>();
  const finalField = new Map<AnyRule, string>();
  const renames = new Map<string, string>();
  const assign = (r: AnyRule, prefix: string, kind: 'm' | 'q') => {
    const f = typeof r.field === 'string' ? r.field : '';
    if (f.startsWith(prefix) && f.length <= 64 && !used.has(f)) {
      used.add(f);
      finalField.set(r, f);
      return;
    }
    const nf = newField(kind, used);
    used.add(nf);
    finalField.set(r, nf);
    // 重复的标识不改写跳转（指向先出现的那一个）；只有本身不合规的旧标识才建立改写
    if (f && !seen.has(f) && !renames.has(f)) renames.set(f, nf);
  };
  // 先占住合规且唯一的标识，再给其余的分配，避免新标识撞上后面才出现的旧标识
  const all: Array<{ r: AnyRule; prefix: string; kind: 'm' | 'q' }> = [];
  rules.forEach((m) => {
    if (!isObj(m)) return;
    if (m.type === MODULE_TYPE) {
      all.push({ r: m, prefix: MODULE_PREFIX, kind: 'm' });
      (Array.isArray(m.children) ? m.children : []).forEach((q: unknown) => {
        if (isObj(q) && isQuestionType(q.type)) all.push({ r: q, prefix: QUESTION_PREFIX, kind: 'q' });
      });
    }
  });
  const seen = new Set<string>();
  const keepers = new Set<AnyRule>();
  all.forEach(({ r, prefix }) => {
    const f = typeof r.field === 'string' ? r.field : '';
    if (f.startsWith(prefix) && f.length <= 64 && !seen.has(f)) {
      seen.add(f);
      keepers.add(r);
    }
  });
  seen.forEach((f) => used.add(f));
  all.forEach(({ r, prefix, kind }) => {
    if (keepers.has(r)) finalField.set(r, r.field);
    else assign(r, prefix, kind);
  });

  const out: ContractModule[] = [];
  rules.forEach((m, mi) => {
    if (!isObj(m) || m.type !== MODULE_TYPE) {
      const t = isObj(m) ? String(m.title ?? m.type ?? '') : '';
      issues.push(`第 ${mi + 1} 个顶层元素${t ? `「${t}」` : ''}不是模块，题目必须放在模块里`);
      return;
    }
    const children: ContractQuestion[] = [];
    (Array.isArray(m.children) ? m.children : []).forEach((q: unknown, qi: number) => {
      const w = where(mi, m, qi, isObj(q) ? q : undefined);
      if (!isObj(q)) {
        issues.push(`${w}不是对象`);
        return;
      }
      if (q.type === MODULE_TYPE) {
        issues.push(`${w}是模块，模块不能嵌套`);
        return;
      }
      if (!isQuestionType(q.type)) {
        issues.push(`${w}使用了未知组件类型 ${String(q.type)}`);
        return;
      }
      const built = buildQuestion(q, w, finalField.get(q) as string, renames, issues);
      if (built) children.push(built);
    });
    out.push({ type: 'gsModule', field: finalField.get(m) as string, title: titleOf(m), children });
  });

  // 跳转目标必须存在且在本题之后（$end 除外）
  const order = new Map<string, number>();
  out.forEach((m) => m.children.forEach((q) => order.set(q.field, order.size)));
  out.forEach((m, mi) =>
    m.children.forEach((q, qi) => {
      if (!q.gs.jumps) return;
      const at = order.get(q.field) as number;
      const labels = new Map((q.options ?? []).map((o: GsOption) => [o.value, o.label]));
      for (const [ov, target] of Object.entries(q.gs.jumps)) {
        const ti = order.get(target);
        if (target !== END && (ti === undefined || ti <= at)) {
          issues.push(`${where(mi, m, qi, q)}选项「${labels.get(ov) ?? ov}」的跳转目标不存在或不在本题之后，请重新选择`);
        }
      }
    })
  );

  const hits = findScriptMarkers(out);
  hits.forEach((h) => issues.push(`结构里含有不允许的脚本内容：${h}`));
  if (issues.length) throw new ConvertError(issues);
  return out;
};

/** Vant 旧版把多行输入序列化为 input + props.type，历史计分题型可以仍是 text。 */
export const isMultiline = (q: Pick<ContractQuestion, 'type' | 'props' | 'gs'>): boolean =>
  q.type === 'textarea' || (q.type === 'input' && (q.props?.type === 'textarea' || q.gs?.kind === 'textarea'));

const buildQuestion = (q: AnyRule, w: string, field: string, renames: Map<string, string>, issues: string[]): ContractQuestion | undefined => {
  const src: AnyRule = isObj(q.gs) ? q.gs : {};
  // 新题使用明确的组件和题型。已保存的旧题保留兼容发布校验所用的题型。
  const type = isMultiline(q as ContractQuestion) && src.kind !== 'text' ? 'textarea' : (q.type as string);
  const kind = kindOfType(type, src) as Kind;
  const gs: GsBlock = defaultGs(type, kind);
  gs.kind = kind;

  const num = (name: string, def: number, lo: number, hi: number, label: string, allowDecimal = true): number => {
    const v = toNum(src[name]);
    if (v === undefined) return def;
    if (v < lo || v > hi) {
      issues.push(`${w}的${label}需在 ${lo} 到 ${hi} 之间`);
      return def;
    }
    if (!allowDecimal && !Number.isInteger(v)) {
      issues.push(`${w}的${label}必须是整数`);
      return def;
    }
    return round2(v);
  };
  gs.score = num('score', 0, 0, MAX_VALUE, '分值');
  gs.weight = num('weight', 1, 0, MAX_VALUE, '权重');
  if (gs.weight <= 0) {
    issues.push(`${w}的权重必须大于 0`);
    gs.weight = 1;
  }
  gs.required = src.required === true;
  gs.scoreSource = SCORE_SOURCES.includes(src.scoreSource) ? src.scoreSource : 'visitor';
  gs.hiddenFromVisitor = src.hiddenFromVisitor === true;
  gs.hiddenFromClient = src.hiddenFromClient === true;
  gs.transcribe = (kind === 'audio' || kind === 'video') && src.transcribe === true;

  if (kind === 'rating') {
    gs.maxRating = num('maxRating', 5, 1, 1000, '满分', false);
  } else {
    delete gs.maxRating;
  }

  if (ATTACHMENT_KINDS.includes(kind)) {
    const formats: string[] = [];
    (Array.isArray(src.attachmentFormats) ? src.attachmentFormats : []).forEach((f: unknown) => {
      const s = String(f).trim().toLowerCase().replace(/^\./, '');
      if (!s) return;
      if (!/^[a-z0-9]{1,10}$/.test(s)) {
        issues.push(`${w}的附件格式「${String(f)}」不合法，只能是字母和数字`);
        return;
      }
      if (!formats.includes(s)) formats.push(s);
    });
    gs.attachmentFormats = formats;
  } else {
    delete gs.attachmentFormats;
  }

  if (kind === 'number') {
    const min = toNum(src.min);
    const max = toNum(src.max);
    const precision = toNum(src.precision);
    if (min !== undefined) gs.min = min;
    if (max !== undefined) gs.max = max;
    if (min !== undefined && max !== undefined && min > max) issues.push(`${w}的最小值不能大于最大值`);
    if (precision !== undefined) {
      if (!Number.isInteger(precision) || precision < 0 || precision > 6) issues.push(`${w}的小数位需是 0 到 6 的整数`);
      else gs.precision = precision;
    }
  }

  // 选项
  let options: GsOption[] | undefined;
  if (hasOptions(type)) {
    options = [];
    const used = new Set<string>();
    const rawOptions = Array.isArray(q.options) ? q.options : [];
    if (rawOptions.length < MIN_CHOICE_OPTIONS) issues.push(`${w}至少需要两个选项`);
    // 先收下已有的值，再给缺值和重复值生成新值
    rawOptions.forEach((o: unknown) => {
      if (isObj(o) && o.value !== undefined && o.value !== null && o.value !== '') used.add(String(o.value));
    });
    const taken = new Set<string>();
    rawOptions.forEach((o: unknown, oi: number) => {
      if (!isObj(o)) {
        issues.push(`${w}第 ${oi + 1} 个选项不是对象`);
        return;
      }
      const label = String(o.label ?? o.text ?? '');
      let value = o.value === undefined || o.value === null ? '' : String(o.value);
      if (!value || taken.has(value)) {
        value = newOptionValue([...used, ...taken]);
      }
      taken.add(value);
      let score = 0;
      const sv = toNum(o.score);
      if (sv !== undefined) {
        if (sv < 0 || sv > MAX_VALUE) issues.push(`${w}第 ${oi + 1} 个选项的分值需在 0 到 ${MAX_VALUE} 之间`);
        else score = round2(sv);
      }
      options!.push({ label, value, score });
    });
  }

  // 跳转：只留单选题、选项存在、目标非空的项；目标按标识改写
  if (kind === 'single' && !gs.hiddenFromVisitor && isObj(src.jumps) && options) {
    const jumps: Record<string, string> = {};
    const values = new Set(options.map((o) => o.value));
    for (const [ov, target] of Object.entries(src.jumps)) {
      if (!values.has(ov) || typeof target !== 'string' || !target) continue;
      jumps[ov] = renames.get(target) ?? target;
    }
    if (Object.keys(jumps).length) gs.jumps = jumps;
  }

  // 组件属性：保留设计器里设置的普通属性，数值范围、满分同步到组件属性供渲染
  const props = cleanProps(q.props);
  if (type === ATTACHMENT_TYPE) {
    delete props.kind;
    delete props.formats;
  }
  if (type === 'stepper' || type === 'inputNumber') {
    delete props.min;
    delete props.max;
    delete props.decimalLength;
    if (gs.min !== undefined) props.min = gs.min;
    if (gs.max !== undefined) props.max = gs.max;
    if (gs.precision !== undefined) props.decimalLength = gs.precision;
  }
  if (type === 'rate') {
    props.count = gs.maxRating;
  }
  if (type === 'slider') {
    props.min = 0;
    props.max = gs.maxRating;
  }

  const out: ContractQuestion = {
    type,
    field,
    title: String(q.title ?? ''),
    gs
  };
  if (typeof q.info === 'string' && q.info) out.info = q.info;
  if (Object.keys(props).length) out.props = props;
  if (options) {
    out.options = options;
    out.optionsTo = 'props.options';
  }
  return out;
};

// ---------------------------------------------------------------- 契约 -> 设计器规则

/**
 * 把契约转成设计器能载入的规则（setRule 的参数）。类型不在白名单会抛 ConvertError。
 */
export const contractToDesigner = (contract: unknown): AnyRule[] => {
  const issues: string[] = [];
  if (contract === null || contract === undefined) return [];
  if (!Array.isArray(contract)) throw new ConvertError(['问卷结构必须是数组']);
  const out: AnyRule[] = [];
  contract.forEach((m, mi) => {
    if (!isObj(m) || m.type !== MODULE_TYPE) {
      issues.push(`第 ${mi + 1} 个顶层元素不是模块`);
      return;
    }
    const mt = String(m.title ?? '');
    const children: AnyRule[] = [];
    (Array.isArray(m.children) ? m.children : []).forEach((q: unknown, qi: number) => {
      const w = where(mi, m, qi, isObj(q) ? q : undefined);
      if (!isObj(q)) {
        issues.push(`${w}不是对象`);
        return;
      }
      if (!isQuestionType(q.type)) {
        issues.push(`${w}使用了未知组件类型 ${String(q.type)}`);
        return;
      }
      children.push(questionToDesigner(q));
    });
    out.push({ type: MODULE_TYPE, field: String(m.field ?? ''), title: mt, props: { title: mt }, children });
  });
  if (issues.length) throw new ConvertError(issues);
  return out;
};

const questionToDesigner = (q: AnyRule): AnyRule => {
  const gs = isObj(q.gs) ? clone(q.gs) : {};
  const type = q.type === 'input' && gs.kind === 'textarea' ? 'textarea' : (q.type as string);
  const kind = kindOfType(type, gs) as Kind;
  const merged = { ...defaultGs(type, kind), ...gs, kind } as GsBlock;
  const rule: AnyRule = {
    type,
    field: String(q.field ?? ''),
    title: String(q.title ?? ''),
    info: typeof q.info === 'string' ? q.info : '',
    props: cleanProps(q.props),
    gs: merged
  };
  if (type === 'input' && isMultiline(q as ContractQuestion)) rule._fc_drag_tag = 'textarea';
  if (hasOptions(type)) {
    rule.optionsTo = 'props.options';
    rule.options = (Array.isArray(q.options) ? q.options : []).map((o: AnyRule) => ({
      label: String(o.label ?? o.text ?? ''),
      value: String(o.value ?? ''),
      score: toNum(o.score) ?? 0
    }));
  }
  if (type === ATTACHMENT_TYPE) {
    rule.props.kind = merged.kind;
    rule.props.formats = (merged.attachmentFormats ?? []).join(',');
  }
  return rule;
};

// ---------------------------------------------------------------- 题目序列与跳转候选

export interface QuestionRef {
  field: string;
  title: string;
  type: string;
  moduleField: string;
  moduleTitle: string;
  /** 全局序号，从 0 开始 */
  index: number;
}

/** 按模块顺序、模块内顺序拼成题目序列（设计器规则与契约都适用） */
export const flattenQuestions = (modules: unknown): QuestionRef[] => {
  const list: QuestionRef[] = [];
  if (!Array.isArray(modules)) return list;
  modules.forEach((m) => {
    if (!isObj(m) || m.type !== MODULE_TYPE) return;
    (Array.isArray(m.children) ? m.children : []).forEach((q: unknown) => {
      if (!isObj(q) || !isQuestionType(q.type) || typeof q.field !== 'string') return;
      list.push({
        field: q.field,
        title: String(q.title ?? ''),
        type: String(q.type),
        moduleField: String(m.field ?? ''),
        moduleTitle: titleOf(m),
        index: list.length
      });
    });
  });
  return list;
};

export interface JumpCandidate {
  value: string;
  label: string;
}

/** 某题的跳转候选：只列它之后的题，最后加上“问卷末尾”。找不到该题时只有末尾。 */
export const jumpCandidates = (modules: unknown, field: string): JumpCandidate[] => {
  const flat = flattenQuestions(modules);
  const at = flat.findIndex((q) => q.field === field);
  const later = at < 0 ? [] : flat.slice(at + 1);
  return [
    ...later.map((q) => ({ value: q.field, label: `${q.moduleTitle ? q.moduleTitle + ' / ' : ''}${q.title || '(未命名题目)'}` })),
    { value: END, label: '问卷末尾' }
  ];
};

// ---------------------------------------------------------------- 复制后的处理

/**
 * 复制出来的题或模块：换成新标识，去掉跳转（复制品的跳转目标未必在它之后）。直接修改传入的规则。
 * 设计器的 copy 事件传入的是新规则，里面可能带子题（复制模块）。
 */
export const refreshCopiedRule = (rule: AnyRule, existing?: Iterable<string>): void => {
  const used = new Set(existing ?? []);
  const walk = (r: AnyRule) => {
    if (!isObj(r)) return;
    if (r.type === MODULE_TYPE) {
      r.field = newField('m', used);
      used.add(r.field);
    } else if (isQuestionType(r.type)) {
      r.field = newField('q', used);
      used.add(r.field);
      if (isObj(r.gs)) delete r.gs.jumps;
    }
    if (Array.isArray(r.children)) r.children.forEach(walk);
  };
  walk(rule);
};
