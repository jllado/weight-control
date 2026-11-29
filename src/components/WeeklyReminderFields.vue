<template>
  <div class="weekly-reminder-fields">
    <div class="weekly-reminder-field">
      <label :id="`${idPrefix}-day-label`" :for="`${idPrefix}-day`">{{ $t('{0} day', label) }}</label>
      <Dropdown :inputId="`${idPrefix}-day`" :aria-labelledby="`${idPrefix}-day-label`" :modelValue="day" @update:modelValue="$emit('update:day', $event)" :options="weekdays" optionLabel="label" optionValue="value" :disabled="disabled" />
    </div>
    <div class="weekly-reminder-field">
      <label :for="`${idPrefix}-time`">{{ $t('{0} time', label) }}</label>
      <Calendar :inputId="`${idPrefix}-time`" :modelValue="time" @update:modelValue="$emit('update:time', $event)" :timeOnly="true" hourFormat="24" :stepMinute="5" :manualInput="false" showIcon :disabled="disabled" />
    </div>
  </div>
</template>

<script>
import {t as i18nText} from '../i18n/language.js';
export default {
  props: {
    idPrefix: {type: String, required: true},
    label: {type: String, required: true},
    day: {type: String, required: true},
    time: {type: Date, required: true},
    disabled: Boolean
  },
  emits: ['update:day', 'update:time'],
  computed: {
    weekdays() { return ['Monday', 'Tuesday', 'Wednesday', 'Thursday', 'Friday', 'Saturday', 'Sunday'].map(label => ({label: i18nText(label), value: label.toUpperCase()})); }
  }
};
</script>

<style scoped>
.weekly-reminder-fields {display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 1rem;}
.weekly-reminder-field {display: flex; flex-direction: column; gap: .35rem; min-width: 0;}
.weekly-reminder-field :deep(.p-inputtext) {min-width: 0; width: 100%;}
@media (max-width: 640px) {.weekly-reminder-fields {grid-template-columns: 1fr;}}
</style>
