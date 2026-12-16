import { shallowReactive } from 'vue';
import type { SettlementOptionQuery } from '@/api/gs/settlement/types';

const PAGE_SIZE = 30;

export function useOptionSearch<T>(
  fetch: (query: SettlementOptionQuery) => Promise<{ rows: T[]; total: number }>,
  keyOf: (row: T) => string | number,
  selected: () => (string | number | undefined)[] = () => []
) {
  const state = shallowReactive({ rows: [] as T[], loading: false, hasMore: false });
  let keyword = '';
  let page = 0;
  let requestId = 0;

  const addRows = (rows: T[], additional: T[]) => {
    const result = new Map(rows.map((row) => [String(keyOf(row)), row]));
    for (const row of additional) result.set(String(keyOf(row)), row);
    return Array.from(result.values());
  };

  const fetchPage = async (pageNum: number, term: string) => {
    const currentRequest = ++requestId;
    state.loading = true;
    try {
      const { rows, total } = await fetch({ pageNum, pageSize: PAGE_SIZE, keyword: term });
      if (currentRequest !== requestId) return;
      const kept = pageNum === 1 ? state.rows.filter((row) => selected().some((id) => String(id) === String(keyOf(row)))) : state.rows;
      state.rows = addRows(kept, rows);
      state.hasMore = pageNum * PAGE_SIZE < Number(total);
      page = pageNum;
    } finally {
      if (currentRequest === requestId) state.loading = false;
    }
  };

  const search = (term = '') => {
    keyword = term;
    state.hasMore = false;
    return fetchPage(1, keyword);
  };
  const more = () => {
    if (!state.loading && state.hasMore) return fetchPage(page + 1, keyword);
  };
  const reset = () => {
    requestId++;
    page = 0;
    keyword = '';
    state.rows = [];
    state.loading = false;
    state.hasMore = false;
  };
  const seed = (row: T) => {
    state.rows = addRows(state.rows, [row]);
  };
  return { state, search, more, reset, seed };
}
