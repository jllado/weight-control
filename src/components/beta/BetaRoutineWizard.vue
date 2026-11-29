<template>
  <Panel :header="step === 1 ? labels.selectRoutines : labels.frequencyTitle" class="beta-wizard">
    <SaveFields :saving="saving">
      <p class="step">{{ step === 1 ? labels.firstStep : labels.secondStep }}</p>
      <p>{{ step === 1 ? labels.selectHelp : labels.frequencyHelp }}</p>
      <template v-if="step === 1">
        <div v-for="routine in draft" :key="routine.key" class="routine-option">
          <Checkbox :inputId="'pick-' + routine.key" v-model="routine.selected" :binary="true" />
          <label :for="'pick-' + routine.key">{{ nameOf(routine) }}</label>
        </div>
        <form class="custom-routine p-mt-3" @submit.prevent="addCustom">
          <label for="custom-routine">{{ labels.custom }}</label>
          <div class="custom-fields">
            <InputText id="custom-routine" v-model="customName" maxlength="100" />
            <Button type="submit" icon="pi pi-plus" :label="labels.add" class="p-button-outlined" :disabled="!customName.trim()" />
          </div>
        </form>
      </template>
      <template v-else>
        <p v-if="!selected.length">{{ labels.emptySelection }}</p>
        <div v-for="routine in selected" :key="routine.key" class="frequency-row">
          <label :for="'frequency-' + routine.key">{{ nameOf(routine) }}</label>
          <Dropdown :inputId="'frequency-' + routine.key" v-model="routine.frequency" :options="frequencies" optionLabel="name" optionValue="value" />
        </div>
      </template>
    </SaveFields>
    <p v-if="error" role="alert" class="p-error">{{ labels.saveFailed }}</p>
    <div class="action-group p-mt-3">
      <Button v-if="step === 1" :label="labels.next" icon="pi pi-arrow-right" iconPos="right" :disabled="saving" @click="advance" />
      <Button v-else :label="saving ? labels.saving : labels.save" icon="pi pi-check" :loading="saving" :disabled="saving" :aria-busy="saving" @click="save(false)" />
      <Button v-if="step === 2" :label="labels.back" class="p-button-outlined" :disabled="saving" @click="step = 1" />
      <Button v-if="firstVisit" :label="labels.skip" class="p-button-text p-button-secondary" :disabled="saving" :aria-busy="saving" @click="save(true)" />
      <Button v-else :label="labels.cancel" class="p-button-secondary" :disabled="saving" @click="$emit('cancel')" />
    </div>
  </Panel>
</template>

<script>
import {saveBetaRoutines} from '@/services/BetaService';
import {routineName} from './labels';

export default {
  props: {routines: {type: Array, required: true}, labels: {type: Object, required: true}, firstVisit: Boolean},
  emits: ['saved', 'cancel'],
  data() {
    return {step: 1, customName: '', draft: this.routines.map(({key, name, frequency, selected}) => ({key, name, frequency, selected})), saving: false, error: false};
  },
  computed: {
    selected() { return this.draft.filter(routine => routine.selected); },
    frequencies() { return [{name: this.labels.daily, value: 'DAILY'}, {name: this.labels.weekly, value: 'WEEKLY'}]; }
  },
  methods: {
    nameOf(routine) { return routineName(routine, this.labels); },
    addCustom() {
      const name = this.customName.trim();
      if (!name) return;
      const normalized = name.toLocaleLowerCase();
      const matching = this.draft.find(routine => [this.nameOf(routine), routine.name].some(existing => existing.toLocaleLowerCase() === normalized));
      if (matching) matching.selected = true;
      else this.draft.push({key: crypto.randomUUID(), name, frequency: 'DAILY', selected: true});
      this.customName = '';
    },
    advance() {
      this.addCustom();
      this.step = 2;
    },
    async save(skip) {
      this.saving = true;
      this.error = false;
      try {
        await saveBetaRoutines(skip ? [] : this.draft, this.firstVisit);
        this.$emit('saved');
      } catch { this.error = true; }
      finally { this.saving = false; }
    }
  }
};
</script>
<style scoped>
.beta-wizard { max-width: 42rem; margin: 0 auto; }
.step { color: #535f6b; font-size: .875rem; }
.routine-option, .custom-fields, .frequency-row { display: flex; align-items: center; gap: .5rem; }
.routine-option, .frequency-row { padding: .6rem 0; }
.routine-option label, .frequency-row label { overflow-wrap: anywhere; }
.custom-routine { display: grid; gap: .35rem; }
.custom-fields > input { min-width: 0; flex: 1; }
.frequency-row { justify-content: space-between; border-bottom: 1px solid #ddd; }
.frequency-row .p-dropdown { flex-shrink: 0; }
</style>
