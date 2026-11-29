<template>
  <Panel :header="labels.weight">
    <dl v-if="stats.latest" class="body-metrics">
      <dt>{{ labels.latest }}</dt><dd><strong>{{ number(stats.latest.weight) }} kg</strong> · <time :datetime="stats.latest.date">{{ formatDate(stats.latest.date) }}</time></dd>
      <template v-if="stats.latest.bodyFat != null"><dt>{{ labels.bodyFat }}</dt><dd>{{ number(stats.latest.bodyFat) }} %</dd></template>
      <template v-if="stats.latest.muscleMass != null"><dt>{{ labels.muscleMass }}</dt><dd>{{ number(stats.latest.muscleMass) }} kg</dd></template>
      <dt>{{ labels.previousChange }}</dt><dd>{{ delta(stats.changeFromPrevious) }}<template v-if="stats.previous"> · {{ formatDate(stats.previous.date) }}</template></dd>
      <dt>{{ labels.firstChange }}</dt><dd>{{ delta(stats.changeFromFirst) }}</dd>
      <dt>{{ labels.avg }}</dt><dd>{{ stats.average7Days == null ? labels.insufficient : number(stats.average7Days) + ' kg' }}</dd>
      <dt>{{ labels.readings }}</dt><dd>{{ stats.count7Days }}</dd>
    </dl>
    <p v-else>{{ labels.noWeight }}</p>
    <div v-if="reading" class="action-group action-group--compact">
      <CompactAction icon="pi pi-pencil" :aria-label="labels.editWeight" @click="openEditor" />
      <CompactAction icon="pi pi-trash" :aria-label="labels.deleteWeight" destructive @click="dialog = 'delete'" />
    </div>
    <div v-else class="action-group">
      <Button icon="pi pi-plus" :label="labels.recordWeight" @click="openEditor" />
    </div>
  </Panel>
  <Dialog appendTo="body" :visible="!!dialog" :modal="true" :header="dialog === 'delete' ? labels.deleteWeight : labels.weight"
          :closable="!saving" :closeOnEscape="!saving" :style="{width: '29rem', maxWidth: 'calc(100% - 2rem)'}" @update:visible="closeDialog">
    <p><time :datetime="date">{{ formatDate(date) }}</time></p>
    <p v-if="dialog === 'delete'">{{ labels.deleteWeightQuestion }}</p>
    <SaveFields v-else :saving="saving" class="p-fluid">
      <div class="p-field">
        <label for="beta-weight">{{ labels.weight }} (kg)</label>
        <InputNumber inputId="beta-weight" v-model="draft.weight" :locale="locale" :min="0.01" :max="9999.99" :maxFractionDigits="2" :useGrouping="false" @input="draft.weight = $event.value" />
        <small v-if="attempted && !validWeight" role="alert" class="p-error">{{ labels.weightRequired }}</small>
      </div>
      <div class="p-field">
        <label for="beta-fat">{{ labels.bodyFat }} (%, {{ labels.optional }})</label>
        <InputNumber inputId="beta-fat" v-model="draft.bodyFat" :locale="locale" :min="0" :max="100" :maxFractionDigits="2" :useGrouping="false" @input="draft.bodyFat = $event.value" />
      </div>
      <div class="p-field">
        <label for="beta-muscle">{{ labels.muscleMass }} (kg, {{ labels.optional }})</label>
        <InputNumber inputId="beta-muscle" v-model="draft.muscleMass" :locale="locale" :min="0.01" :max="9999.99" :maxFractionDigits="2" :useGrouping="false" @input="draft.muscleMass = $event.value" />
      </div>
    </SaveFields>
    <p v-if="error" role="alert" class="p-error">{{ dialog === 'delete' ? labels.deleteFailed : labels.saveFailed }}</p>
    <template #footer>
      <div class="action-group">
        <Button :label="actionLabel" :class="{'p-button-danger': dialog === 'delete'}" :disabled="saving" :loading="saving" :aria-busy="saving" @click="submit" />
        <Button :label="labels.cancel" class="p-button-secondary" :disabled="saving" @click="closeDialog" />
      </div>
    </template>
  </Dialog>
</template>
<script>
import {saveBetaWeight, deleteBetaWeight} from '@/services/BetaService';
import {displayDate} from './labels';

export default {
  props: {stats: {type: Object, required: true}, date: {type: String, required: true}, language: {type: String, required: true}, labels: {type: Object, required: true}, reload: {type: Function, required: true}},
  data() { return {dialog: '', draft: {}, saving: false, error: false, attempted: false}; },
  computed: {
    reading() { return this.stats.latest?.date === this.date ? this.stats.latest : null; },
    locale() { return this.language === 'es' ? 'es-ES' : 'en-GB'; },
    actionLabel() { return this.dialog === 'delete' ? (this.saving ? this.labels.deleting : this.labels.delete) : (this.saving ? this.labels.saving : this.labels.save); },
    validWeight() { return this.draft.weight > 0 && this.draft.weight <= 9999.99; },
    valid() {
      const {bodyFat, muscleMass} = this.draft;
      return this.validWeight && (bodyFat == null || (bodyFat >= 0 && bodyFat <= 100)) && (muscleMass == null || (muscleMass > 0 && muscleMass <= 9999.99));
    }
  },
  methods: {
    number(value) { return new Intl.NumberFormat(this.locale, {maximumFractionDigits: 2}).format(value); },
    delta(value) { return value == null ? this.labels.insufficient : (value > 0 ? '+' : '') + this.number(value) + ' kg'; },
    formatDate(value) { return displayDate(value, this.language); },
    openEditor() {
      this.draft = {weight: this.reading?.weight ?? null, bodyFat: this.reading?.bodyFat ?? null, muscleMass: this.reading?.muscleMass ?? null};
      this.attempted = false;
      this.dialog = 'edit';
    },
    closeDialog() { this.dialog = ''; this.error = false; },
    async submit() {
      this.attempted = true;
      if (this.dialog === 'edit' && !this.valid) return;
      this.saving = true;
      this.error = false;
      try {
        if (this.dialog === 'delete') await deleteBetaWeight(this.date);
        else await saveBetaWeight(this.date, this.draft);
        this.closeDialog();
        await this.reload();
      } catch { this.error = true; }
      finally { this.saving = false; }
    }
  }
};
</script>
<style scoped>
.body-metrics { display: grid; grid-template-columns: minmax(0, max-content) minmax(0, 1fr); gap: .55rem 1rem; margin-top: 0; }
.body-metrics dd { margin: 0; font-variant-numeric: tabular-nums; }
.body-metrics dt, .body-metrics dd { overflow-wrap: anywhere; }
@media (max-width: 575px) { .body-metrics { grid-template-columns: minmax(0, 1.2fr) minmax(0, 1fr); } }
</style>
