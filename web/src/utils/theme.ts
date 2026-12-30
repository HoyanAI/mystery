import defaultSettings from '@/settings';

// 处理主题样式
export const handleThemeStyle = (theme: string) => {
  const style = document.documentElement.style;
  if (theme.toUpperCase() === defaultSettings.theme.toUpperCase()) {
    style.removeProperty('--theme-custom-color');
    style.removeProperty('--theme-custom-soft');
    style.removeProperty('--theme-custom-dark');
    return;
  }
  style.setProperty('--theme-custom-color', theme);
  style.setProperty('--theme-custom-soft', 'color-mix(in srgb, ' + theme + ' 9%, white)');
  style.setProperty('--theme-custom-dark', 'color-mix(in srgb, ' + theme + ' 55%, white)');
};

// hex颜色转rgb颜色
export const hexToRgb = (str: string): string[] => {
  str = str.replace('#', '');
  const hexs = str.match(/../g);
  for (let i = 0; i < 3; i++) {
    if (hexs) {
      hexs[i] = String(parseInt(hexs[i], 16));
    }
  }
  return hexs ? hexs : [];
};

// rgb颜色转Hex颜色
export const rgbToHex = (r: string, g: string, b: string) => {
  const hexs = [Number(r).toString(16), Number(g).toString(16), Number(b).toString(16)];
  for (let i = 0; i < 3; i++) {
    if (hexs[i].length == 1) {
      hexs[i] = `0${hexs[i]}`;
    }
  }
  return `#${hexs.join('')}`;
};

// 变浅颜色值
export const getLightColor = (color: string, level: number) => {
  const rgb = hexToRgb(color);
  for (let i = 0; i < 3; i++) {
    const s = (255 - Number(rgb[i])) * level + Number(rgb[i]);
    rgb[i] = String(Math.floor(s));
  }
  return rgbToHex(rgb[0], rgb[1], rgb[2]);
};

// 变深颜色值
export const getDarkColor = (color: string, level: number) => {
  const rgb = hexToRgb(color);
  for (let i = 0; i < 3; i++) {
    rgb[i] = String(Math.floor(Number(rgb[i]) * (1 - level)));
  }
  return rgbToHex(rgb[0], rgb[1], rgb[2]);
};
