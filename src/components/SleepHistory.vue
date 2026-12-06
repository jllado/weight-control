<template>
  <div>
    <p v-if="refresh_error" role="alert">{{ refresh_error }} <Button :label="$t('Retry')" class="p-button-text" @click="load_sleeps" /></p>
    <Panel>
      <template #header>
        <div class="table-header">
          {{ $t('Sleep Trend') }}
        </div>
      </template>
      <div class="sleep-trend-summary">
        <div v-for="metric in trend_metrics" :key="metric.label" class="sleep-trend-summary-item">
          <div class="sleep-trend-summary-label">{{ metric.label }}</div>
          <div class="sleep-trend-summary-value">{{ metric.format(metric.value) }}</div>
          <div class="sleep-trend-summary-change" :class="trend_change_class(metric.change, metric.improves_when_increased)">
            {{ metric.formatChange(metric.change) }}
          </div>
        </div>
      </div>
    </Panel>
    <DataTable :value="this.sleeps" :paginator="true" :rows="10" :loading="this.state.loading" responsiveLayout="scroll"
               paginatorTemplate="CurrentPageReport FirstPageLink PrevPageLink PageLinks NextPageLink LastPageLink RowsPerPageDropdown"
               :currentPageReportTemplate="$t('{first} to {last} of {totalRecords}')">
      <template #header>
        <div class="table-header">
          {{ $t('Sleep') }}
          <CreateSleep @onSave="load_sleeps" />
        </div>
      </template>
      <Column :header="$t('Date')" headerStyle="width: 110px">
        <template #body="sleep">
          {{ sleep.data.dateFormat }}
        </template>
      </Column>
      <Column :header="$t('Asleep')">
        <template #body="sleep">
          <SleepGoalValue :sleep="sleep.data" />
        </template>
      </Column>
      <Column :header="$t('In bed')">
        <template #body="sleep">
          <SleepGoalValue :sleep="sleep.data" inBed />
        </template>
      </Column>
      <Column :header="$t('Both goals')">
        <template #body="sleep">
          <span class="sleep-goal-result" :class="sleepGoalClass(sleep.data.meetsNightlySleepGoals())">{{ sleep.data.meetsNightlySleepGoals() === null ? $t('Not recorded') : sleep.data.meetsNightlySleepGoals() ? $t('Yes') : $t('No') }}</span>
        </template>
      </Column>
      <Column :header="$t('Deep / REM / Light')" headerClass="mobile-none" bodyClass="mobile-none">
        <template #body="sleep">
          {{ sleep.data.deepSleepDurationFormat() }} / {{ sleep.data.remSleepDurationFormat() }} / {{ sleep.data.lightSleepDurationFormat() }}
        </template>
      </Column>
      <Column :header="$t('Awake')" headerClass="mobile-none" bodyClass="mobile-none">
        <template #body="sleep">
          {{ sleep.data.awakeTimeFormat() }}
        </template>
      </Column>
      <Column :header="$t('HR / HRV')" headerClass="mobile-none" bodyClass="mobile-none">
        <template #body="sleep">
          {{ sleep.data.heartRateFormat() }} / {{ sleep.data.hrvFormat() }}
        </template>
      </Column>
      <Column :header="$t('Bedtime')" headerClass="mobile-none" bodyClass="mobile-none">
        <template #body="sleep">
          {{ sleep.data.bedtimeWindowFormat() }}
        </template>
      </Column>
      <Column headerStyle="width: 100px">
        <template #body="sleep">
          <div class="action-group action-group--compact">
            <CompactAction icon="pi pi-pencil" @click="edit(sleep.data)" :aria-label="$t('Edit')" />
            <CompactAction icon="pi pi-trash" :action="() => remove(sleep.data)" :busyLabel="$t('Deleting…')" :aria-label="$t('Delete')" destructive />
          </div>
        </template>
      </Column>
    </DataTable>
    <SleepForm @onSave="load_sleeps" @onClose="close_edit" v-model:show="display_edit_modal" v-model:sleep="sleep" />
  </div>
</template>

<script>
import {t as i18nText} from '../i18n/language.js';

import service from '../services/SleepService';
import CreateSleep from "@/components/CreateSleep.vue";
import SleepForm from "@/components/SleepForm.vue";
import SleepGoalValue from "@/components/SleepGoalValue.vue";
import summaryService from "@/services/MeasuresSummaryService";
import { formatDuration, formatTimeInBedAverage, formatTimeInBedChange } from "@/model/Sleep";
import { userState } from '../state';

export default {
  components: {CreateSleep, SleepForm, SleepGoalValue},
  data() {
    return {
      sleep: null,
      sleeps: [],
      trend_summary: null,
      display_edit_modal: false,
      refresh_error: '',
      state: userState()
    }
  },
  computed: {
    trend_metrics() {
      if (!this.trend_summary) {
        return [i18nText('Total sleep'), i18nText('Time in bed'), i18nText('Deep sleep'), 'REM sleep', i18nText('Light sleep'), i18nText('Awake time'), i18nText('Average heart rate'), i18nText('Average HRV')].map(label => ({label, format: () => i18nText('Not enough data'), formatChange: () => '', improves_when_increased: null}));
      }
      return [
        this.duration_trend_metric(i18nText('Total sleep'), 'totalSleepDuration', 'lostTotalSleepDuration'),
        {label: i18nText('Time in bed'), value: this.trend_summary.timeInBedSeconds, change: this.trend_summary.timeInBedChangeSeconds, improves_when_increased: null, format: formatTimeInBedAverage, formatChange: formatTimeInBedChange},
        this.duration_trend_metric(i18nText('Deep sleep'), 'deepSleepDuration', 'lostDeepSleepDuration'),
        this.duration_trend_metric('REM sleep', 'remSleepDuration', 'lostRemSleepDuration'),
        this.duration_trend_metric(i18nText('Light sleep'), 'lightSleepDuration', 'lostLightSleepDuration'),
        this.duration_trend_metric(i18nText('Awake time'), 'awakeTime', 'lostAwakeTime', false),
        this.numeric_trend_metric(i18nText('Average heart rate'), 'averageHeartRate', 'lostAverageHeartRate', 'bpm', false),
        this.numeric_trend_metric(i18nText('Average HRV'), 'averageHrv', 'lostAverageHrv', 'ms')
      ];
    }
  },
  async created() {
    await this.load_sleeps();
  },
  methods: {
    sleepGoalClass(met) {
      return met === true ? 'sleep-goal-met' : met === false ? 'sleep-goal-missed' : '';
    },
    async load_sleeps() {
      this.state.loading = true;
      this.refresh_error = '';
      try {
        this.sleeps = await service.get_all();
        this.trend_summary = this.sleeps.length > 0 ? summaryService.get_sleep_trend(this.sleeps) : null;
      } catch (error) {
        this.refresh_error = i18nText('Unable to refresh entries. ') + error.message;
      } finally {
        this.state.loading = false;
      }
    },
    formatDuration,
    duration_trend_metric(label, value_key, change_key, improves_when_increased = true) {
      return {
        label,
        value: this.trend_summary[value_key],
        change: this.trend_summary[change_key],
        improves_when_increased,
        format: formatDuration,
        formatChange: this.formatTrendDuration
      };
    },
    numeric_trend_metric(label, value_key, change_key, unit, improves_when_increased = true) {
      return {
        label,
        value: this.trend_summary[value_key],
        change: this.trend_summary[change_key],
        improves_when_increased,
        format: value => value == null ? i18nText('Not enough data') : `${value} ${unit}`,
        formatChange: value => this.formatTrendMetric(value, unit)
      };
    },
    formatTrendDuration(seconds) {
      if (seconds === null || seconds === undefined) {
        return '-';
      }
      const sign = seconds > 0 ? '+' : seconds < 0 ? '-' : '';
      if (Math.abs(seconds) < 3600) {
        return `${sign}${Math.round(Math.abs(seconds) / 60)} min`;
      }
      return `${sign}${formatDuration(Math.abs(seconds))}`;
    },
    formatTrendMetric(value, unit) {
      if (value === null || value === undefined) {
        return '-';
      }
      const sign = value > 0 ? '+' : value < 0 ? '-' : '';
      return `${sign}${Math.abs(value)} ${unit}`;
    },
    trend_change_class(change, improves_when_increased) {
      if (improves_when_increased === null || change == null || change === 0) {
        return '';
      }
      return (change > 0) === improves_when_increased ? 'positive' : 'negative';
    },
    async remove(sleep) {
      if (!confirm(i18nText('Are you sure you want to delete this?'))) {
        return;
      }
      await service.delete(sleep)
          .then(async () => {
            await this.load_sleeps();
          })
          .catch(e => {
            this.handle_error(e)
          });
    },
    async edit(sleep) {
      this.sleep = Object.assign({}, sleep);
      this.display_edit_modal = true;
    },
    close_edit() {
      this.display_edit_modal = false;
    },
    handle_error(e) {
      this.$log.error(e);
      this.$toast.add({severity:'error', summary: i18nText('Failed'), detail: e, life: 3000});
    }
  }
}
</script>

<style scoped>
.sleep-trend-summary {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(150px, 1fr));
  gap: 1rem;
  margin-bottom: 1rem;
}

.sleep-trend-summary-item {
  min-width: 0;
}

.sleep-trend-summary-label {
  color: #6b7280;
  font-size: 0.9rem;
}

.sleep-trend-summary-value {
  font-size: 1.2rem;
  font-weight: 600;
}

.sleep-trend-summary-change {
  font-size: 0.9rem;
}

.positive {
  color: #2d6a4f;
}

.negative {
  color: #bc4749;
}

.sleep-goal-result {
  font-size: 0.9rem;
  font-weight: 600;
}

.sleep-goal-met {
  color: #2d6a4f;
}

.sleep-goal-missed {
  color: #bc4749;
}
</style>
