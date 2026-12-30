// @vitest-environment node
import { compile } from 'sass';
import { describe, expect, it } from 'vitest';

const css = compile('src/assets/styles/tokens.scss').css;
const palette = {
  success: ['#2E7D32', '#F0F9EB', '#E1F3D8'],
  progress: ['#1A56DB', '#ECF5FF', '#D9ECFF'],
  warning: ['#AD3B00', '#FDF6EC', '#FAECD8'],
  danger: ['#B3261E', '#FEF0F0', '#FDE2E2'],
  info: ['#72787E', '#F4F4F5', '#E9E9EB']
};

function luminance(hex: string) {
  const [r, g, b] = hex.match(/[\da-f]{2}/gi)!.map((pair) => {
    const value = parseInt(pair, 16) / 255;
    return value <= 0.04045 ? value / 12.92 : ((value + 0.055) / 1.055) ** 2.4;
  });
  return 0.2126 * r + 0.7152 * g + 0.0722 * b;
}

describe('B 端状态色', () => {
  it.each(Object.entries(palette))('%s 使用确认的浅色值，浅色和深色标签文字对比度均不低于 4.5', (name, expected) => {
    for (const selector of ['html:root', 'html.dark:root']) {
      const block = css.split(selector + ' {')[1].split('}')[0];
      const colors = ['', '-bg', '-border'].map((suffix) =>
        block
          .split('--status-' + name + suffix + ': ')[1]
          .split(';')[0]
          .toUpperCase()
      );
      if (selector === 'html:root') expect(colors).toEqual(expected);
      const tagText = name === 'info' ? block.split('--status-info-tag-text: ')[1].split(';')[0] : colors[0];
      const a = luminance(tagText === 'var(--status-info)' ? colors[0] : tagText);
      const b = luminance(colors[1]);
      expect((Math.max(a, b) + 0.05) / (Math.min(a, b) + 0.05)).toBeGreaterThanOrEqual(4.5);
    }
  });

  it.each(['success', 'info', 'warning', 'danger', 'error'])('%s 的文字、浅底、描边与 RGB 通道同步', (type) => {
    const name = type === 'error' ? 'danger' : type;
    expect(css).toContain(`--vxe-ui-status-${type}-color: var(--status-${name});`);
    for (const [suffix, token] of [
      ['', ''],
      ['-light-9', '-bg'],
      ['-light-8', '-border'],
      ['-rgb', '-rgb']
    ]) {
      expect(css).toContain(`--el-color-${type}${suffix}: var(--status-${name}${token});`);
    }
  });
});
