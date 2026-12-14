import vantCss from 'vant/lib/index.css?inline';

/**
 * Vant 的完整样式表带有全局重置（body、a、ol/ul、input 等），直接引入会影响整个后台。
 * 这里去掉这几条全局规则，只在设计器页面挂载期间插入，离开页面就移除。
 */
const GLOBAL_RULES: Array<string | RegExp> = [
  'html{-webkit-tap-highlight-color:transparent}',
  'body{margin:0;font-family:var(--van-base-font)}',
  'a{text-decoration:none}',
  'input,button,textarea{color:inherit;font:inherit}',
  'ol,ul{margin:0;padding:0;list-style:none}'
];

export const sanitizeVantCss = (css: string): string => {
  let out = css;
  GLOBAL_RULES.forEach((r) => {
    out = typeof r === 'string' ? out.split(r).join('') : out.replace(r, '');
  });
  // 带 a、input、button、textarea 的焦点规则只保留 vant 自己的选择器
  out = out.split('a:focus,input:focus,button:focus,textarea:focus,[class*=van-]:focus{outline:none}').join('[class*=van-]:focus{outline:none}');
  return out;
};

let el: HTMLStyleElement | null = null;
let count = 0;

export const mountVantStyle = () => {
  count++;
  if (el) return;
  el = document.createElement('style');
  el.setAttribute('data-gs-vant', '1');
  el.textContent = sanitizeVantCss(vantCss);
  document.head.appendChild(el);
};

export const unmountVantStyle = () => {
  count = Math.max(0, count - 1);
  if (count === 0 && el) {
    el.remove();
    el = null;
  }
};
