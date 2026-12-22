<template>
  <div class="rating-field">
    <template v-if="slider">
      <van-slider
        class="rating-slider"
        :model-value="modelValue ?? 0"
        :min="0"
        :max="maxRating"
        :disabled="disabled"
        :aria-label="label"
        @update:model-value="setRating"
      />
      <span class="rating-range">0–{{ maxRating }} · {{ modelValue || '未作答' }}</span>
    </template>
    <van-rate
      v-else-if="maxRating <= 10"
      :model-value="modelValue ?? 0"
      :count="maxRating"
      :allow-half="allowHalf"
      :disabled="disabled"
      @update:model-value="setRating"
    />
    <van-stepper
      v-else
      :model-value="modelValue ?? ''"
      :min="0"
      :max="maxRating"
      :disabled="disabled"
      :allow-empty="true"
      :decimal-length="2"
      @update:model-value="setRating"
    />
    <van-button v-if="!disabled" size="small" plain :disabled="!modelValue" @click="setRating(null)">清空</van-button>
  </div>
</template>

<script setup lang="ts">
import { Button as VanButton, Rate as VanRate, Slider as VanSlider, Stepper as VanStepper } from 'vant'

defineProps<{ modelValue?: number | null; slider: boolean; maxRating: number; disabled?: boolean; label: string; allowHalf?: boolean }>()
const emit = defineEmits<{ 'update:modelValue': [value: number | null] }>()

function setRating(value: number | string | null) {
  // 评分的服务端合法值从 1 开始，滑块回到 0 与清空作答都提交空值。
  const rating = Number(value)
  emit('update:modelValue', Number.isFinite(rating) && rating > 0 ? rating : null)
}
</script>

<style scoped>
.rating-field { display: flex; align-items: center; flex-wrap: wrap; gap: 12px; width: 100%; }
.rating-slider { flex: 1 1 90px; margin: 0 6px; }
.rating-range { white-space: nowrap; }
</style>
