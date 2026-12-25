import { expect, it, vi } from 'vitest';
import { buildMenu, registerGsDragRules } from '../kit/designerConfig';
import { QUESTION_NAMES } from '../kit/gsComponents';
import { MODULE_TYPE } from '../schema/convert';

vi.mock('@form-create/vant-designer', () => ({ default: {} }));
vi.mock('@form-create/element-ui', () => ({ default: {} }));

it('组件栏第一行独占模块入口，其余题型只能放进模块', () => {
  const [module, ...questions] = buildMenu()[0].list;
  expect(module).toMatchObject({ name: MODULE_TYPE, label: '模块' });
  expect(questions.map(item => item.name)).toEqual(QUESTION_NAMES);
  for (const question of questions) expect(question).toMatchObject({ allowDragTo: [MODULE_TYPE] });
});

it('点击模块仍向画布添加容器，点击题型则放进已有模块', () => {
  const [module, question] = buildMenu()[0].list;
  const addModule = vi.fn();
  const addQuestion = vi.fn();
  const children: unknown[] = [];
  const designer = {
    addComponent: vi.fn(), clickMenu: addModule, dragMenu: addQuestion,
    children: [{ type: MODULE_TYPE, children: [{ children }] }]
  };
  registerGsDragRules(designer, vi.fn());
  designer.clickMenu(module);
  designer.clickMenu(question);
  expect(addModule).toHaveBeenCalledExactlyOnceWith(module);
  expect(addQuestion).toHaveBeenCalledExactlyOnceWith({ menu: question, children, index: 0 });
});
