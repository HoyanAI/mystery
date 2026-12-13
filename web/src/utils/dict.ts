import { getDicts } from '@/api/system/dict/data';
import type { DictDataVO } from '@/api/system/dict/data/types';
import { useDictStore } from '@/store/modules/dict';

const uniqueDictOptions = (options: DictDataOption[]): DictDataOption[] => {
  const uniqueOptions = new Map<string, DictDataOption>();

  options.forEach((item) => {
    if (!uniqueOptions.has(item.value)) {
      uniqueOptions.set(item.value, item);
    }
  });

  return Array.from(uniqueOptions.values());
};

const buildUniqueDictOptions = (data: DictDataVO[]): DictDataOption[] =>
  uniqueDictOptions(
    data.map(
      (item): DictDataOption => ({
        label: item.dictLabel,
        value: item.dictValue,
        elTagType: item.listClass,
        elTagClass: item.cssClass
      })
    )
  );

/**
 * 获取字典数据
 */
export const useDict = (...args: string[]): { [key: string]: DictDataOption[] } => {
  const res = ref<{
    [key: string]: DictDataOption[];
  }>({});

  args.forEach(async (dictType) => {
    res.value[dictType] = [];
    const dicts = useDictStore().getDict(dictType);
    if (dicts) {
      res.value[dictType] = uniqueDictOptions(dicts);
    } else {
      await getDicts(dictType).then((resp) => {
        res.value[dictType] = buildUniqueDictOptions(resp.data);
        useDictStore().setDict(dictType, res.value[dictType]);
      });
    }
  });
  return res.value;
};
