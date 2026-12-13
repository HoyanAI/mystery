import { createI18n } from 'vue-i18n';
import { describe, expect, it } from 'vitest';
import zh from '../zh_CN';
import en from '../en_US';

describe('role permission tooltip', () => {
  for (const [locale, messages] of Object.entries({ zh_CN: zh, en_US: en })) {
    it(`renders the annotation literally in ${locale}`, () => {
      const i18n = createI18n({ legacy: false, locale, messages: { [locale]: messages } });
      expect(() => i18n.global.t('role.roleKeyTip')).not.toThrow();
      expect(i18n.global.t('role.roleKeyTip')).toContain("@SaCheckRole('admin')");
    });
  }
});
