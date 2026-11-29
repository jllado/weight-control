<template>
  <div class="language-choice">
    <label :for="inputId">{{ $t('Language') }}</label>
    <Dropdown :inputId="inputId" :modelValue="modelValue" :options="languages" optionValue="value" optionLabel="label"
              :disabled="disabled" @update:modelValue="$emit('update:modelValue', $event)" />
  </div>
</template>
<script>
export default {
  props: {inputId: {type: String, required: true}, modelValue: {type: String, required: true}, disabled: Boolean},
  emits: ['update:modelValue'],
  data() {return {languages: [{label: 'English', value: 'en'}, {label: 'Español', value: 'es'}]};}
};
</script>
<style scoped>
.language-choice { display: flex; align-items: center; flex-wrap: wrap; gap: .6rem; }
</style>
