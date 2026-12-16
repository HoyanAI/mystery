import { ref, shallowRef, type Ref } from 'vue';
import type { OptionPage, OptionQuery } from '@/api/gs/round/types';

/** 远程搜名称，保留已选项的名称，并忽略过期的搜索响应。 */
export function useRemoteOptions<T>(
  request: (query: OptionQuery) => Promise<OptionPage<T>>,
  idOf: (option: T) => string | number,
  selected: Ref<string | number | undefined>
) {
  const options = shallowRef<T[]>([]);
  const loading = ref(false);
  let seq = 0;
  const search = async (keyword = '') => {
    const current = ++seq;
    loading.value = true;
    try {
      const { rows } = await request({ pageNum: 1, pageSize: 30, keyword });
      if (current !== seq) return;
      const selectedId = String(selected.value);
      const kept = rows.some((row) => String(idOf(row)) === selectedId)
        ? []
        : options.value.filter((option) => String(idOf(option)) === selectedId);
      options.value = [...kept, ...rows];
    } finally {
      if (current === seq) loading.value = false;
    }
  };
  return { options, loading, search };
}
