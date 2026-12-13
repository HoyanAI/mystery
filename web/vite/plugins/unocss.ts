import UnoCss from 'unocss/vite';
import unoConfig from '../../uno.config';

export default () => {
  return UnoCss({
    ...unoConfig,
    configFile: false,
    hmrTopLevelAwait: false // unocss默认是true，低版本浏览器是不支持的，启动后会报错
  });
};
