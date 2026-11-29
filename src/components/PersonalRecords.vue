<template>
  <div class="personal-records-page">
    <div class="personal-record-filters p-mb-3">
      <Dropdown v-model="filters.domain" :options="domain_options" optionLabel="label" optionValue="value" :placeholder="$t('All domains')" showClear @change="filtersChanged" />
      <Dropdown v-model="filters.metric" :options="metric_options" optionLabel="label" optionValue="value" :placeholder="$t('All metrics')" showClear @change="filtersChanged" />
      <Dropdown v-model="filters.exerciseId" :options="exercises" optionLabel="name" optionValue="id" :placeholder="$t('All exercises')" showClear @change="filtersChanged" />
    </div>
    <div v-if="filters.eventKey" class="record-link-context p-mb-3">
      <span>{{ $t('Showing the record linked from your notification.') }}</span>
      <Button :label="$t('Show all history')" class="p-button-text p-button-sm" @click="clearRecordLink" />
    </div>
    <TabView v-model:activeIndex="active_tab_index">
      <TabPanel :header="$t('Current')">
        <DataTable :value="current_records" :loading="loading_current" responsiveLayout="scroll" rowGroupMode="subheader" groupRowsBy="groupLabel" sortField="groupLabel" :sortOrder="1">
          <template #groupheader="record"><strong>{{ record.data.groupLabel }}</strong></template>
          <template #empty>{{ $t('No current records match these filters.') }}</template>
          <Column :header="$t('Record')" field="metricLabel" />
          <Column :header="$t('Load')"><template #body="record">{{ record.data.qualifier?.label || '—' }}</template></Column>
          <Column :header="$t('Value')"><template #body="record"><strong>{{ formatRecordValue(record.data) }}</strong></template></Column>
          <Column :header="$t('Date')"><template #body="record">{{ recordDateLabel(record.data) }}</template></Column>
        </DataTable>
      </TabPanel>
      <TabPanel :header="$t('History')">
        <DataTable :value="history.items" :loading="loading_history" :lazy="true" :paginator="true" :rows="history.size" :first="history.page * history.size" :totalRecords="history.totalElements" @page="historyPageChanged" responsiveLayout="scroll">
          <template #empty>{{ $t('No record history matches these filters.') }}</template>
          <Column :header="$t('Date')"><template #body="event">{{ recordDateLabel(event.data) }}</template></Column>
          <Column :header="$t('Subject')"><template #body="event">{{ event.data.subject.label }}</template></Column>
          <Column :header="$t('Record')" field="metricLabel" />
          <Column :header="$t('Load')"><template #body="event">{{ event.data.qualifier?.label || '—' }}</template></Column>
          <Column :header="$t('Result')"><template #body="event"><span class="history-kind" :class="`history-kind--${event.data.kind.toLowerCase()}`">{{ eventKindLabel(event.data.kind) }}</span></template></Column>
          <Column :header="$t('Value')"><template #body="event"><strong>{{ formatRecordValue(event.data) }}</strong></template></Column>
        </DataTable>
      </TabPanel>
      <TabPanel :header="$t('Settings')">
        <p>{{ $t('Minimum and maximum are observations, not health judgments.') }}</p>
        <div v-for="group in catalog_groups" :key="group.domain" class="record-settings-group">
          <h3>{{ domainLabel(group.domain) }}</h3>
          <div v-for="metric in group.metrics" :key="metric.key" class="record-setting-row">
            <div>
              <label :for="`record-setting-${metric.key}`"><strong>{{ metric.label }}</strong></label>
              <small>{{ unitLabel(metric.unit) }} {{ $t('· default:') }} {{ modeLabel(metric.defaultMode) }}</small>
            </div>
            <Dropdown :disabled="saving_settings" :id="`record-setting-${metric.key}`" v-model="settings[metric.key]" :options="mode_options" optionLabel="label" optionValue="value" />
          </div>
        </div>
        <div class="record-settings-actions action-group">
          <Button :label="saving_settings ? $t('Saving…') : $t('Save')" icon="pi pi-check" @click="saveSettings" :loading="saving_settings" :disabled="(saving_settings) || (!settings_changed)" :aria-busy="saving_settings" />
          <Button :label="$t('Reset to defaults')" icon="pi pi-refresh" class="p-button-outlined" @click="resetSettings" :disabled="saving_settings || defaults_selected" />
        </div>
      </TabPanel>
    </TabView>
  </div>
</template>

<script>
import {t as i18nText} from '../i18n/language.js';

import personalRecordService, {formatRecordValue} from '../services/PersonalRecordService';
import exerciseService from '../services/WorkoutExerciseService';

export default {
  name: 'PersonalRecords',
  data() {
    return {
      filters: {domain: null, metric: null, exerciseId: null, eventKey: null},
      active_tab_index: 0,
      domain_options: [{get label() { return i18nText('Body'); }, value: 'BODY'}, {get label() { return i18nText('Workout'); }, value: 'WORKOUT'}, {get label() { return i18nText('Vitals'); }, value: 'VITALS'}, {get label() { return i18nText('Recovery'); }, value: 'RECOVERY'}, {get label() { return i18nText('Nutrition'); }, value: 'NUTRITION'}, {get label() { return i18nText('Behavior'); }, value: 'BEHAVIOR'}],
      exercises: [],
      catalog: [],
      settings: {},
      saved_settings: {},
      saving_settings: false,
      mode_options: ['DISABLED', 'MINIMUM', 'MAXIMUM', 'BOTH'].map(value => ({value, label: value.charAt(0) + value.slice(1).toLowerCase()})),
      current_records: [],
      history: {items: [], page: 0, size: 25, totalElements: 0, totalPages: 0},
      loading_current: false,
      loading_history: false
    };
  },
  computed: {
    metric_options() {
      return this.catalog.filter(metric => !this.filters.domain || metric.domain === this.filters.domain)
        .flatMap(metric => metric.directions.map(direction => ({value: direction.metric, label: direction.label})));
    },
    catalog_groups() {
      return this.domain_options.map(domain => ({domain: domain.value, metrics: this.catalog.filter(metric => metric.domain === domain.value)}));
    },
    settings_changed() {
      return JSON.stringify(this.settings) !== JSON.stringify(this.saved_settings);
    },
    defaults_selected() {
      return this.catalog.every(metric => this.settings[metric.key] === metric.defaultMode);
    }
  },
  async created() {
    this.applyRoute();
    const [exercises, catalog] = await Promise.all([exerciseService.get_all(), personalRecordService.getCatalog()]);
    this.exercises = exercises;
    this.setCatalog(catalog);
    await this.loadRecords();
  },
  watch: {
    async '$route.fullPath'() {
      this.applyRoute();
      this.history.page = 0;
      await this.loadHistory();
    }
  },
  methods: {
    formatRecordValue,
    recordDateLabel(record) {
      return record.recordDate || i18nText('Legacy baseline');
    },
    eventKindLabel(kind) {
      return kind === 'TIED' ? i18nText('Tied PR') : i18nText('PR');
    },
    domainLabel(domain) {
      return this.domain_options.find(option => option.value === domain).label;
    },
    modeLabel(mode) {
      return this.mode_options.find(option => option.value === mode).label;
    },
    unitLabel(unit) {
      return {KG: 'kg', PERCENT: '%', REPETITIONS: 'repetitions', SECONDS: 'seconds', KM_PER_HOUR: 'km/h', RPM: 'RPM', KM: 'km', LEVEL: 'level', MM_HG: 'mm Hg', MG_PER_DL: 'mg/dL', KCAL: 'kcal', GRAMS: 'g', BPM: 'bpm', MILLISECONDS: 'ms', SCORE_OUT_OF_FIVE: i18nText('score out of 5'), COMPLETIONS: 'completions', DAYS: 'days', DECISIONS: 'decisions', COUNT: 'count', SCORE: 'score', KG_PER_SQUARE_METER: 'kg/m²', KG_REPETITIONS: 'kg·reps'}[unit];
    },
    setCatalog(catalog) {
      this.catalog = catalog;
      this.settings = Object.fromEntries(catalog.map(metric => [metric.key, metric.mode]));
      this.saved_settings = {...this.settings};
    },
    resetSettings() {
      this.settings = Object.fromEntries(this.catalog.map(metric => [metric.key, metric.defaultMode]));
    },
    async saveSettings() {
      this.saving_settings = true;
      try {
        const overrides = this.catalog.filter(metric => this.settings[metric.key] !== metric.defaultMode)
          .map(metric => ({metric: metric.key, mode: this.settings[metric.key]}));
        this.setCatalog(await personalRecordService.replaceSettings(overrides));
        this.filters.metric = null;
        this.history.page = 0;
        await this.loadRecords();
        this.$toast.add({severity: 'success', summary: i18nText('Saved'), detail: i18nText('Personal record settings updated'), life: 3000});
      } catch (e) {
        this.$log.error(e);
        this.$toast.add({severity: 'error', summary: i18nText('Failed'), detail: e, life: 3000});
      } finally {
        this.saving_settings = false;
      }
    },
    requestFilters() {
      return {...this.filters};
    },
    currentRequestFilters() {
      const filters = {...this.filters};
      delete filters.eventKey;
      return filters;
    },
    applyRoute() {
      this.filters.eventKey = this.$route.query.eventKey || null;
      if (this.$route.query.tab === 'history') {
        this.active_tab_index = 1;
      }
    },
    async clearRecordLink() {
      await this.$router.replace({path: '/records', query: {tab: 'history'}});
    },
    async filtersChanged() {
      if (this.filters.eventKey) {
        await this.$router.replace({path: '/records', query: {tab: 'history'}});
      }
      if (this.filters.metric && !this.metric_options.some(option => option.value === this.filters.metric)) {
        this.filters.metric = null;
      }
      this.history.page = 0;
      await this.loadRecords();
    },
    async loadRecords() {
      await Promise.all([this.loadCurrent(), this.loadHistory()]);
    },
    async loadCurrent() {
      this.loading_current = true;
      const records = await personalRecordService.getCurrent(this.currentRequestFilters());
      this.current_records = records.map(record => ({...record, groupLabel: record.subject.label}));
      this.loading_current = false;
    },
    async loadHistory() {
      this.loading_history = true;
      this.history = await personalRecordService.getHistory({...this.requestFilters(), page: this.history.page, size: this.history.size});
      this.loading_history = false;
    },
    async historyPageChanged(event) {
      this.history.page = event.page;
      this.history.size = event.rows;
      await this.loadHistory();
    }
  }
}
</script>

<style scoped>
.personal-records-page {
  padding: 0 1rem 1rem;
}
.personal-record-filters {
  display: flex;
  flex-wrap: wrap;
  gap: 0.75rem;
}
.personal-record-filters > * {
  min-width: 12rem;
}
.history-kind {
  border-radius: 999px;
  padding: 0.15rem 0.5rem;
  font-weight: 700;
}
.record-link-context {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 0.5rem;
  border: 1px solid #cbd5e1;
  border-radius: 0.375rem;
  padding: 0.5rem 0.75rem;
  background: #f8fafc;
}
.record-settings-group {
  margin: 1.5rem 0;
}
.record-setting-row {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 12rem;
  align-items: center;
  gap: 1rem;
  border-bottom: 1px solid #dee2e6;
  padding: 0.65rem 0;
}
.record-setting-row small {
  display: block;
  margin-top: 0.2rem;
  color: #6c757d;
}
.history-kind--first, .history-kind--improved {
  color: #075f46;
  background: #d1fae5;
}
.history-kind--tied {
  color: #7c4a03;
  background: #fef3c7;
}
@media (max-width: 575px) {
  .personal-record-filters > * {
    width: 100%;
  }
  .record-setting-row {
    grid-template-columns: 1fr;
  }
}
</style>
