<template>
  <Panel :header="labels.weekScore" class="week-status">
    <p class="week-explanation">{{ labels.weekEvidence }}</p>
    <div class="week-scroll">
      <table class="week-table">
        <thead><tr><th scope="col">{{ labels.day }}</th><th v-for="day in week" :key="day.date" scope="col"><time :datetime="day.date" :title="formatDate(day.date)">{{ day.label }}</time></th><th scope="col">{{ labels.total }}</th></tr></thead>
        <tbody v-for="metric in weekMetrics" :key="metric.key">
          <tr v-for="prior in [false, true]" :key="String(prior)" :class="{'week-ago-cell': prior}">
            <th scope="row">{{ prior ? labels.weekAgo : metric.label }}</th>
            <td v-for="day in week" :key="day.date" :title="formatDate(prior ? day.previousDate : day.date)">{{ weekValue(metric.key, prior ? day.previousDate : day.date) }}</td>
            <td :title="metric.key === 'weight' ? labels.meanWeight : labels.checkIns">{{ weekTotal(metric.key, prior) }}</td>
          </tr>
        </tbody>
      </table>
    </div>
  </Panel>
  <TabView :activeIndex="activeTab" @update:activeIndex="$emit('tab-change', $event)" class="p-mt-3 home-panels-tabs">
    <TabPanel :header="labels.status">
      <Panel :header="labels.status">
        <p>{{ labels.completed }} · <strong>{{ selected.filter(routine => routine.completed).length }} / {{ selected.length }}</strong></p>
        <p v-if="snapshot.weightStats.latest">{{ labels.latest }} · <strong>{{ snapshot.weightStats.latest.weight.toLocaleString(language) }} kg</strong> · {{ formatDate(snapshot.weightStats.latest.date) }}</p>
        <p v-else>{{ labels.noWeight }}</p>
        <div class="action-group">
          <Button v-if="!selected.length" :label="labels.manageRoutines" icon="pi pi-list" class="p-button-outlined" @click="$emit('choose-routines')" />
          <Button :label="labels.journal" icon="pi pi-book" class="p-button-outlined" @click="$emit('journal')" />
        </div>
      </Panel>
    </TabPanel>
    <TabPanel :header="labels.routines">
      <TabView v-model:activeIndex="cadenceTab">
        <TabPanel v-for="(cadence, index) in ['daily', 'weekly']" :key="cadence" :header="labels[cadence + 'Tab']">
          <p v-if="index === 1">{{ $t('Once per planning week. Streaks and fails count weeks. The percentage uses weeks that ended in the last 31 days.') }}</p>
          <DashboardRoutineTable :routines="selected.filter(routine => routine.isWeekly() === (index === 1))" :date="referenceDate"
                                 :pendingIds="pending" @complete="check($event, true)" @undo="check($event, false)" />
        </TabPanel>
      </TabView>
      <p v-if="checkError" role="alert" class="p-error">{{ labels.saveFailed }}</p>
      <Button :label="labels.manageRoutines" icon="pi pi-list" class="p-button-outlined p-mt-2" @click="$emit('choose-routines')" />
    </TabPanel>
    <TabPanel :header="labels.body">
      <BetaBody :stats="snapshot.weightStats" :date="snapshot.date" :labels="labels" :language="language" :reload="reload" />
    </TabPanel>
  </TabView>
  <BetaCharts class="p-mt-3" :snapshot="snapshot" :labels="labels" :language="language" />
</template>
<script>
import dayjs from 'dayjs';
import DashboardRoutineTable from '../DashboardRoutineTable.vue';
import BetaBody from './BetaBody.vue';
import BetaRoutine, {routineDate} from './BetaRoutine';
import BetaCharts from './BetaCharts.vue';
import {recordBetaCheckIn} from '@/services/BetaService';
import {routineName, displayDate} from './labels';

export default {
  components: {DashboardRoutineTable, BetaBody, BetaCharts},
  props: {snapshot: {type: Object, required: true}, labels: {type: Object, required: true}, language: {type: String, required: true}, activeTab: {type: Number, required: true}, reload: {type: Function, required: true}},
  emits: ['journal', 'choose-routines', 'tab-change'],
  data() { return {pending: [], checkError: false, cadenceTab: 0}; },
  computed: {
    selected() {
      return this.snapshot.routines.filter(item => item.selected).map(item => new BetaRoutine(item, this.snapshot.checkIns, routineName(item, this.labels)));
    },
    referenceDate() { return routineDate(this.snapshot.date); },
    weekMetrics() { return [{key: 'routines', label: this.labels.routines}, {key: 'weight', label: this.labels.weight + ' (kg)'}]; },
    week() {
      return Array.from({length: 7}, (_, index) => {
        const day = dayjs(this.snapshot.weekStart).add(index, 'day');
        const date = day.format('YYYY-MM-DD');
        return {date, previousDate: day.subtract(7, 'day').format('YYYY-MM-DD'), label: displayDate(date, this.language, {weekday: 'short'})};
      });
    },
    weekReadings() {
      const values = {routines: new Map(), weight: new Map(this.snapshot.weightHistory.map(row => [row.date, row.weight]))};
      for (const entry of this.snapshot.checkIns) values.routines.set(entry.date, (values.routines.get(entry.date) || 0) + 1);
      return values;
    }
  },
  methods: {
    weekValue(key, date) { return this.weekReadings[key].get(date)?.toLocaleString(this.language) ?? '—'; },
    weekTotal(key, prior) {
      const values = this.week.map(day => this.weekReadings[key].get(prior ? day.previousDate : day.date)).filter(value => value != null);
      if (!values.length) return '—';
      const sum = values.reduce((total, value) => total + value, 0);
      return (key === 'weight' ? sum / values.length : sum).toLocaleString(this.language, {maximumFractionDigits: 2});
    },
    formatDate(value) { return displayDate(value, this.language); },
    async check(routine, completed) {
      this.pending.push(routine.id);
      this.checkError = false;
      try { await recordBetaCheckIn(routine.id, this.snapshot.date, completed); await this.reload(); }
      catch { this.checkError = true; }
      finally { this.pending = this.pending.filter(key => key !== routine.id); }
    }
  }
};
</script>
<style scoped>
.week-explanation { margin: 0 0 .75rem; }
.week-scroll { overflow-x: auto; }
.week-table { border-collapse: collapse; width: 100%; font-variant-numeric: tabular-nums; text-align: center; }
.week-table th, .week-table td { border: 1px solid #c8c8c8; padding: .4rem; }
.week-table th:first-child { text-align: left; }

@media (max-width: 640px) { .week-table { font-size: .8rem; } .week-table td, .week-table th { padding: .25rem; } }
</style>
