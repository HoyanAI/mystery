<template>
  <el-drawer v-model="visible" size="1100px" class="round-roster-drawer" append-to-body :before-close="closeDrawer" @closed="emit('closed')">
    <template #header="{ titleId }">
      <div class="roster-heading">
        <el-button v-if="step !== 'list'" text icon="ArrowLeft" aria-label="返回当轮名单" :disabled="busy" @click="returnToList" />
        <h2 :id="titleId">{{ step === 'list' ? '当轮名单' : running ? '增补待测门店' : '添加待测门店' }}</h2>
        <div class="roster-identity"><strong>{{ round.roundName }}</strong><span class="muted">{{ round.projectName }}</span></div>
        <el-tag :type="roundStatus.type">轮次状态：{{ roundStatus.label }}</el-tag>
      </div>
    </template>

    <div class="roster-content">
      <el-steps v-if="step !== 'list'" :active="step === 'pick' ? 0 : 1" finish-status="success" simple>
        <el-step title="选择门店" />
        <el-step title="填写基准价" />
      </el-steps>
      <template v-if="step === 'pick'">
        <el-form :model="filters" label-position="left" label-width="74px" class="roster-filters" @submit.prevent="search">
          <el-form-item v-for="filter in filterFields" :key="filter.key" :label="filter.label">
            <el-input v-model="filters[filter.key]" :placeholder="'请输入' + filter.label" clearable />
          </el-form-item>
          <div class="filter-actions">
            <el-button type="primary" icon="Search" native-type="submit" :disabled="selectingAll">搜索</el-button>
            <el-button icon="Refresh" :disabled="selectingAll" @click="resetSearch">重置</el-button>
          </div>
        </el-form>
        <div class="roster-bar">
          <strong>可选门店 {{ candidateTotal }} 家</strong>
          <span class="muted">已选 {{ selected.size }} 家 · 本页 {{ pickedOnPage }} 家 · 其他页 {{ selected.size - pickedOnPage }} 家</span>
          <el-button link type="primary" :disabled="!candidateTotal || candidateLoading" :loading="selectingAll" @click="selectAllResults">全选筛选结果</el-button>
          <el-button link :disabled="!selected.size || selectingAll" @click="clearSelection">清空选择</el-button>
          <el-button v-hasPermi="['gs:store:add']" class="push" plain type="primary" icon="Plus" :disabled="selectingAll" @click="storeEditorOpen = true">新增门店</el-button>
        </div>
      </template>
      <div v-else-if="step === 'price'" class="roster-bar">
        <label for="round-bulk-price">统一基准价（元）</label>
        <el-input id="round-bulk-price" v-model="bulkPrice" class="price-field" inputmode="decimal" maxlength="10" placeholder="请输入" :disabled="busy" />
        <el-button type="primary" plain :disabled="!selected.size || busy" @click="applyBulkPrice">批量设置</el-button>
        <span class="muted">应用至本次所选的 {{ selected.size }} 家门店</span>
      </div>
      <div v-else class="roster-bar">
        <strong>待测门店</strong>
        <span class="muted">共 {{ roster.length }} 家</span>
        <div class="push roster-bar">
          <el-button v-if="editableDraft" :disabled="busy || !roster.length || !!editing" @click="openBatchEdit">批量修改基准价</el-button>
          <el-button v-if="canAdd" type="primary" icon="Plus" :disabled="busy || rosterLoading || !!editing" @click="startSelection">
            {{ running ? '增补门店' : '添加门店' }}
          </el-button>
        </div>
      </div>

      <el-alert v-if="step === 'list' && rosterLoadFailed" type="error" :closable="false" show-icon>
        <template #title>名单加载失败，请重试。<el-button link type="primary" @click="loadRoster">重新加载</el-button></template>
      </el-alert>
      <div class="roster-table">
        <el-table
          v-loading="step === 'list' ? rosterLoading : step === 'pick' && candidateLoading"
          :data="tableRows"
          row-key="storeId"
          border
          height="100%"
          :empty-text="step === 'pick' ? '没有符合条件的门店' : step === 'price' ? '请返回上一步选择门店' : '暂无待测门店'"
        >
          <el-table-column v-if="step === 'pick'" width="50" align="center">
            <template #header>
              <el-checkbox aria-label="全选当前页" :model-value="allOnPage" :indeterminate="someOnPage" :disabled="!candidates.length || selectingAll || candidateLoading" @change="togglePage(!!$event)" />
            </template>
            <template #default="{ row }">
              <el-checkbox :aria-label="'选择' + row.storeName" :model-value="selected.has(String(row.storeId))" :disabled="selectingAll" @change="toggleStore(row, !!$event)" />
            </template>
          </el-table-column>
          <el-table-column label="门店" min-width="160">
            <template #default="{ row }">
              <div class="roster-identity">
                <strong :title="row.storeName">{{ row.storeName }}</strong>
                <span class="muted" :title="row.storeCode">{{ row.storeCode }}</span>
              </div>
            </template>
          </el-table-column>
          <el-table-column label="城市" prop="city" min-width="95" show-overflow-tooltip />
          <el-table-column label="大区" prop="region" min-width="95" show-overflow-tooltip />
          <el-table-column v-if="step === 'pick'" label="小区" prop="subRegion" min-width="95" show-overflow-tooltip />
          <el-table-column v-else label="基准价（元）" :min-width="step === 'price' || editableDraft ? 145 : 130" align="right">
            <template #default="{ row }">
              <el-input
                v-if="step === 'price'"
                :model-value="prices.get(String(row.storeId)) ?? ''"
                :aria-label="row.storeName + '基准价'"
                :disabled="busy"
                inputmode="decimal"
                maxlength="10"
                placeholder="请输入"
                @update:model-value="prices.set(String(row.storeId), $event)"
              />
              <el-input
                v-else-if="editableDraft && editing?.id === row.id"
                v-model="editPrice"
                :aria-label="row.storeName + '基准价'"
                :disabled="busy"
                inputmode="decimal"
                maxlength="10"
                @keyup.enter="saveRow"
              />
              <span v-else>{{ formatPrice(row.basePrice) }}</span>
            </template>
          </el-table-column>
          <el-table-column v-if="step === 'price' || (step === 'list' && editableDraft)" label="操作" width="132" align="center">
            <template #default="{ row }">
              <el-button v-if="step === 'price'" link type="danger" :disabled="busy" @click="toggleStore(row, false)">移除</el-button>
              <template v-else-if="editing?.id === row.id">
                <el-button link type="primary" :disabled="busy" @click="saveRow">保存</el-button>
                <el-button link :disabled="busy" @click="editing = undefined">取消</el-button>
              </template>
              <template v-else>
                <el-button link type="primary" :disabled="busy || !!editing" @click="editRow(row)">修改</el-button>
                <el-button link type="danger" :disabled="busy || !!editing" @click="removeRow(row)">移出名单</el-button>
              </template>
            </template>
          </el-table-column>
        </el-table>
      </div>
      <div class="roster-pages">
        <el-pagination
          size="small"
          background
          layout="total, prev, pager, next"
          :pager-count="5"
          :page-size="PAGE_SIZE"
          :total="tableTotal"
          :current-page="page"
          :disabled="busy || selectingAll || (step === 'list' && !!editing)"
          @update:current-page="changePage"
        />
      </div>
    </div>
    <template #footer>
      <div class="roster-footer">
        <span v-if="step === 'pick'" aria-live="polite">已选择 {{ selected.size }} 家门店</span>
        <span v-else-if="step === 'price'" aria-live="polite">已填写 {{ filledCount }} / {{ selected.size }} 家 · 待填写 {{ selected.size - filledCount }} 家<template v-if="running"> · 将生成 {{ selected.size }} 条待分配任务</template></span>
        <span v-else class="muted">{{ editableDraft ? '草稿可添加、移出门店和修改基准价' : canAdd ? '执行中仅可增补门店' : '名单仅供查看' }}</span>
        <div v-if="step === 'pick'">
          <el-button :disabled="selectingAll" @click="returnToList">取消</el-button>
          <el-button type="primary" :disabled="!selected.size || selectingAll" @click="step = 'price'; pricePage = 1">下一步</el-button>
        </div>
        <div v-else-if="step === 'price'">
          <el-button :disabled="busy" @click="step = 'pick'">上一步</el-button>
          <el-button type="primary" :loading="busy" :disabled="!selected.size" @click="confirmAdd">
            {{ running ? '确认增补' : '确认加入' }}
          </el-button>
        </div>
        <el-button v-else :disabled="busy" @click="closeDrawer(() => (visible = false))">关闭</el-button>
      </div>
    </template>
  </el-drawer>

  <StoreEditor v-model="storeEditorOpen" title="新增门店" @saved="afterStoreCreated" />

  <el-dialog v-model="batchOpen" title="批量修改基准价" class="round-roster-dialog" width="480px" append-to-body :before-close="closeBatch">
    <el-form label-width="106px" @submit.prevent="saveBatch">
      <el-form-item label="改价范围">
        <el-radio-group v-model="batchScope">
          <el-radio value="page">当前页 {{ listRows.length }} 家</el-radio>
          <el-radio value="all" :disabled="roster.length > MAX_STORES">全部名单 {{ roster.length }} 家（含其他页）</el-radio>
        </el-radio-group>
      </el-form-item>
      <el-form-item label="新基准价（元）">
        <el-input v-model="batchAmount" inputmode="decimal" maxlength="10" placeholder="请输入" />
      </el-form-item>
    </el-form>
    <el-alert
      v-if="batchScope"
      :title="'确认后将覆盖所选范围内 ' + batchRows.length + ' 家门店的原基准价。'"
      type="warning"
      :closable="false"
      show-icon
    />
    <p v-if="roster.length > MAX_STORES" class="muted">单次最多改价 {{ MAX_STORES }} 家，请按页修改。</p>
    <template #footer>
      <el-button :disabled="busy" @click="batchOpen = false">取消</el-button>
      <el-button type="primary" :loading="busy" :disabled="!batchScope || !validPrice(batchAmount)" @click="saveBatch">确认修改</el-button>
    </template>
  </el-dialog>
</template>

<script setup name="GsRoundRoster" lang="ts">
import { computed, onMounted, reactive, ref } from 'vue';
import { addRoundStores, delRoundStores, getRound, listRoundStoreCandidates, listRoundStores, updateRoundStorePrices } from '@/api/gs/round';
import type { RoundStoreVO, RoundVO } from '@/api/gs/round/types';
import type { StoreQuery, StoreVO } from '@/api/gs/store/types';
import { checkPermi } from '@/utils/permission';
import modal from '@/plugins/modal';
import StoreEditor from '../store/StoreEditor.vue';
import { ask } from '../common/confirm';
import { ROUND_STATUS, statusMeta } from './status';

const props = defineProps<{ round: RoundVO }>();
const emit = defineEmits<{ changed: []; closed: [] }>();
const PAGE_SIZE = 10;
const MAX_STORES = 5000;
const priceError = '基准价须在 0 至 100 万元之间，最多两位小数';
const visible = ref(true);
const round = ref(props.round);
const roundId = props.round.roundId;
const step = ref<'list' | 'pick' | 'price'>('list');
const busy = ref(false);
const rosterLoading = ref(true);
const rosterLoadFailed = ref(false);
const roster = ref<RoundStoreVO[]>([]);
const listPage = ref(1);
const listRows = computed(() => pageRows(roster.value, listPage.value));
const editing = ref<RoundStoreVO>();
const editPrice = ref('');
const batchOpen = ref(false);
const batchAmount = ref('');
const batchScope = ref<'' | 'page' | 'all'>('');
const batchRows = computed(() => batchScope.value === 'all' ? roster.value : listRows.value);
const roundStatus = computed(() => statusMeta(ROUND_STATUS, round.value.status));
const canEdit = computed(() => checkPermi(['gs:round:edit']));
const running = computed(() => round.value.status === 'running');
const editableDraft = computed(() => !rosterLoading.value && !rosterLoadFailed.value && canEdit.value && round.value.status === 'draft');
const canAdd = computed(() => editableDraft.value || (!rosterLoading.value && !rosterLoadFailed.value && canEdit.value && running.value));

type StoreFilters = Pick<StoreQuery, 'storeCode' | 'storeName' | 'city' | 'region' | 'subRegion'>;
const emptyFilters: StoreFilters = { storeCode: '', storeName: '', city: '', region: '', subRegion: '' };
const filterFields: { label: string; key: keyof StoreFilters }[] = [
  { key: 'storeCode', label: '门店编码' },
  { key: 'storeName', label: '门店名称' },
  { key: 'city', label: '城市' },
  { key: 'region', label: '大区' },
  { key: 'subRegion', label: '小区' }
];
const filters = reactive({ ...emptyFilters });
const appliedFilters = ref({ ...emptyFilters });
const candidateLoading = ref(false);
const selectingAll = ref(false);
const candidates = ref<StoreVO[]>([]);
const candidatePage = ref(1);
const candidateTotal = ref(0);
const storeEditorOpen = ref(false);
let candidateRequest = 0;

const selected = reactive(new Map<string, StoreVO>());
const prices = reactive(new Map<string, string>());
const bulkPrice = ref('');
const pricePage = ref(1);
const selectedRows = computed(() => [...selected.values()]);
const tableRows = computed(() => {
  if (step.value === 'pick') return candidates.value;
  if (step.value === 'price') return pageRows(selectedRows.value, pricePage.value);
  return listRows.value;
});
const tableTotal = computed(() => step.value === 'list' ? roster.value.length : step.value === 'pick' ? candidateTotal.value : selected.size);
const page = computed(() => step.value === 'list' ? listPage.value : step.value === 'pick' ? candidatePage.value : pricePage.value);
const pickedOnPage = computed(() => candidates.value.filter((row) => selected.has(String(row.storeId))).length);
const allOnPage = computed(() => candidates.value.length > 0 && pickedOnPage.value === candidates.value.length);
const someOnPage = computed(() => pickedOnPage.value > 0 && !allOnPage.value);
const filledCount = computed(() => selectedRows.value.filter((row) => validPrice(prices.get(String(row.storeId)))).length);

function pageRows<T>(rows: T[], currentPage: number) {
  return rows.slice((currentPage - 1) * PAGE_SIZE, currentPage * PAGE_SIZE);
}

function lastPage(total: number) {
  return Math.max(1, Math.ceil(total / PAGE_SIZE));
}

function validPrice(value?: string): boolean {
  return value !== undefined && /^\d+(\.\d{1,2})?$/.test(value.trim()) && Number(value) <= 1000000;
}

function formatPrice(value: string) {
  return Number(value).toFixed(2);
}

async function loadRoster() {
  rosterLoading.value = true;
  rosterLoadFailed.value = false;
  try {
    const info = (await getRound(roundId)).data;
    if (!info || String(info.roundId) !== String(roundId) || String(info.projectId) !== String(props.round.projectId)) {
      modal.msgError('轮次所属项目已变化，请关闭名单后刷新');
      visible.value = false;
      return;
    }
    round.value = info;
    roster.value = (await listRoundStores(roundId)).data ?? [];
    listPage.value = Math.min(listPage.value, lastPage(roster.value.length));
  } catch {
    rosterLoadFailed.value = true;
  } finally {
    rosterLoading.value = false;
  }
}
onMounted(loadRoster);

async function loadCandidates() {
  const request = ++candidateRequest;
  candidateLoading.value = true;
  candidates.value = [];
  try {
    const result = await listRoundStoreCandidates(roundId, { ...appliedFilters.value, pageNum: candidatePage.value, pageSize: PAGE_SIZE });
    if (request !== candidateRequest) return;
    candidates.value = result.rows;
    candidateTotal.value = result.total;
  } catch (error) {
    if (request === candidateRequest) candidateTotal.value = 0;
    throw error;
  } finally {
    if (request === candidateRequest) candidateLoading.value = false;
  }
}

function search() {
  if (selectingAll.value) return;
  appliedFilters.value = { ...filters };
  candidatePage.value = 1;
  return loadCandidates();
}

function resetSearch() {
  Object.assign(filters, emptyFilters);
  return search();
}

function afterStoreCreated() {
  resetSearch();
}

function changePage(value: number) {
  if (step.value === 'list') listPage.value = value;
  else if (step.value === 'price') pricePage.value = value;
  else {
    candidatePage.value = value;
    return loadCandidates();
  }
}

function clearSelection() {
  selected.clear();
  prices.clear();
}

function resetSelection() {
  clearSelection();
  bulkPrice.value = '';
  candidateRequest++;
  candidates.value = [];
  candidateTotal.value = 0;
}

function startSelection() {
  resetSelection();
  step.value = 'pick';
  return resetSearch();
}

function addSelection(rows: StoreVO[]) {
  const freshRows = rows.filter((row) => !selected.has(String(row.storeId)));
  if (selected.size + freshRows.length > MAX_STORES) {
    modal.msgWarning('单次最多选择 ' + MAX_STORES + ' 家门店，请缩小筛选范围或分批添加');
    return;
  }
  for (const row of freshRows) selected.set(String(row.storeId), row);
}

function toggleStore(row: StoreVO, checked: boolean) {
  if (checked) addSelection([row]);
  else {
    const id = String(row.storeId);
    selected.delete(id);
    prices.delete(id);
    pricePage.value = Math.min(pricePage.value, lastPage(selected.size));
  }
}

function togglePage(checked: boolean) {
  if (checked) addSelection(candidates.value);
  else for (const row of candidates.value) toggleStore(row, false);
}

async function selectAllResults() {
  if (selectingAll.value) return;
  if (candidateTotal.value > MAX_STORES) {
    modal.msgWarning('筛选结果超过 ' + MAX_STORES + ' 家，请缩小筛选范围后再全选');
    return;
  }
  selectingAll.value = true;
  try {
    const result = await listRoundStoreCandidates(roundId, { ...appliedFilters.value, all: true });
    if (step.value === 'pick' && visible.value) addSelection(result.rows);
  } finally {
    selectingAll.value = false;
  }
}

async function confirmDiscard() {
  if (!selected.size && !editing.value) return true;
  return ask(modal.confirm('存在未保存的门店选择或基准价，确认放弃本次编辑？'));
}

async function closeDrawer(done: () => void) {
  if (!busy.value && !selectingAll.value && await confirmDiscard()) done();
}

async function returnToList() {
  if (busy.value || selectingAll.value || !(await confirmDiscard())) return;
  resetSelection();
  step.value = 'list';
  await loadRoster();
}

async function applyBulkPrice() {
  const value = bulkPrice.value.trim();
  if (!validPrice(value)) {
    modal.msgWarning(priceError);
    return;
  }
  if (prices.size && !(await ask(modal.confirm('将覆盖本次所选 ' + selected.size + ' 家门店的基准价为 ' + formatPrice(value) + ' 元，确认设置？')))) return;
  for (const id of selected.keys()) prices.set(id, value);
}

async function confirmAdd() {
  if (!selected.size || busy.value) return;
  const rows = selectedRows.value;
  const invalidIndex = rows.findIndex((row) => !validPrice(prices.get(String(row.storeId))));
  if (invalidIndex >= 0) {
    pricePage.value = Math.floor(invalidIndex / PAGE_SIZE) + 1;
    modal.msgWarning(rows[invalidIndex].storeName + '：' + priceError);
    return;
  }
  busy.value = true;
  try {
    if (running.value && !(await ask(modal.confirm(
      '确认增补 ' + rows.length + ' 家门店？提交后将生成 ' + rows.length + ' 条待分配任务。'
    )))) return;
    await addRoundStores(roundId, {
      expectedRoundStatus: round.value.status,
      items: rows.map((row) => ({ storeId: row.storeId, basePrice: prices.get(String(row.storeId))!.trim() }))
    });
    modal.msgSuccess(running.value ? '增补成功，已生成 ' + rows.length + ' 条待分配任务' : '已加入 ' + rows.length + ' 家门店');
    resetSelection();
    step.value = 'list';
    listPage.value = 1;
    emit('changed');
    await loadRoster();
  } finally {
    busy.value = false;
  }
}

function editRow(row: RoundStoreVO) {
  editing.value = row;
  editPrice.value = formatPrice(row.basePrice);
}

function openBatchEdit() {
  batchScope.value = '';
  batchAmount.value = '';
  batchOpen.value = true;
}

function closeBatch(done: () => void) {
  if (!busy.value) done();
}

async function savePrices(rows: RoundStoreVO[], value: string) {
  busy.value = true;
  try {
    await updateRoundStorePrices(roundId, { items: rows.map((row) => ({ storeId: row.storeId, basePrice: value.trim() })) });
    modal.msgSuccess('基准价已修改');
    editing.value = undefined;
    batchOpen.value = false;
    emit('changed');
    await loadRoster();
  } finally {
    busy.value = false;
  }
}

function saveRow() {
  if (!editing.value || busy.value) return;
  if (!validPrice(editPrice.value)) {
    modal.msgWarning(priceError);
    return;
  }
  return savePrices([editing.value], editPrice.value);
}

function saveBatch() {
  if (!batchScope.value || !batchRows.value.length || !validPrice(batchAmount.value) || busy.value) return;
  return savePrices(batchRows.value, batchAmount.value);
}

async function removeRow(row: RoundStoreVO) {
  busy.value = true;
  try {
    if (!(await ask(modal.confirm('确认从本轮名单中移出“' + (row.storeName || row.storeCode || row.storeId) + '”？门店库资料会保留。')))) return;
    await delRoundStores(roundId, row.id);
    modal.msgSuccess('已从本轮名单移出');
    emit('changed');
    await loadRoster();
  } finally {
    busy.value = false;
  }
}
</script>

<style scoped>
:global(.round-roster-drawer.el-drawer) {
  max-width: 100vw;
  min-width: 0;
}
:global(.round-roster-drawer .el-drawer__body) {
  min-width: 0;
  overflow: auto;
}
:global(.round-roster-drawer .el-drawer__header) {
  flex-shrink: 0;
  min-width: 0;
}
:global(.round-roster-dialog.el-dialog) {
  max-width: calc(100vw - var(--space-4));
  min-width: 0;
}
.roster-heading,
.roster-content,
.roster-table,
.roster-footer {
  min-width: 0;
  max-width: 100%;
}
.roster-heading,
.roster-bar,
.roster-footer {
  display: flex;
  align-items: center;
  gap: var(--space-2, 8px);
  flex-wrap: wrap;
}
.roster-heading h2 {
  margin: 0;
  font-size: var(--el-font-size-large);
  color: var(--el-text-color-primary);
}
.roster-content {
  display: flex;
  flex-direction: column;
  gap: var(--space-3, 12px);
  height: 100%;
  min-height: 330px;
}
.roster-filters {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  align-items: center;
  gap: var(--space-2, 8px) var(--space-3, 12px);
}
.roster-identity {
  display: flex;
  flex-direction: column;
  min-width: 0;
}
.roster-identity > * {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.roster-filters :deep(.el-form-item__label) {
  justify-content: flex-start;
}
.roster-filters .el-form-item {
  margin: 0;
}
.roster-table {
  width: 100%;
  flex: 1;
  min-height: 120px;
}
.roster-pages {
  display: flex;
  justify-content: flex-end;
}
.roster-footer {
  justify-content: space-between;
  text-align: left;
}
.roster-bar .el-button + .el-button {
  margin-left: 0;
}
.price-field {
  width: 120px;
}
.muted {
  color: var(--el-text-color-secondary);
}
.push {
  margin-left: auto;
}
@media (max-width: 1100px) {
  :global(.round-roster-drawer.el-drawer) {
    width: 100% !important;
  }
}
@media (max-width: 760px) {
  .roster-filters {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}
@media (max-height: 500px) {
  .roster-content {
    height: auto;
    min-height: 0;
  }
  .roster-table {
    flex: none;
    height: 42vh;
  }
}
@media (max-width: 480px) {
  :global(.round-roster-drawer .el-drawer__header),
  :global(.round-roster-drawer .el-drawer__body),
  :global(.round-roster-drawer .el-drawer__footer) {
    padding: var(--space-3);
  }
  :global(.round-roster-drawer .el-drawer__header) {
    margin-bottom: 0;
  }
  .roster-heading .roster-identity {
    flex-basis: 100%;
  }
  .roster-bar .push {
    margin-left: 0;
  }
  .roster-content :deep(.el-steps--simple) {
    padding: var(--space-2);
  }
  .roster-content :deep(.el-step.is-simple .el-step__title) {
    font-size: var(--el-font-size-small);
  }
  .roster-filters {
    grid-template-columns: 1fr;
  }
  .roster-content {
    height: auto;
    min-height: 0;
  }
  .roster-table {
    flex: none;
    height: 42vh;
  }
  .roster-pages {
    overflow-x: auto;
    justify-content: flex-start;
  }
  .roster-footer > div {
    margin-left: auto;
  }
}
</style>
