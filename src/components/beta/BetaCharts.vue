<template>
  <section class="dashboard-charts p-mt-3" :aria-label="labels.charts">
    <h2>{{ labels.charts }}</h2>
    <div class="chart-period" role="radiogroup" :aria-label="labels.chartPeriod">
      <div v-for="item in periods" :key="item.value">
        <RadioButton v-model="period" name="beta-chart-period" :inputId="'beta-chart-' + item.value" :value="item.value" />
        <label :for="'beta-chart-' + item.value" class="p-ml-1">{{ item.label }}</label>
      </div>
    </div>
    <div class="center">
      <ScrollableTabView v-model:activeIndex="activeTab" scrollable>
        <TabPanel v-for="(tab, index) in tabs" :key="tab" :header="labels[tab]">
          <template v-if="index === activeTab">
            <Dropdown v-if="tab === 'routines' && routineOptions.length > 1" v-model="routineKey" :options="routineOptions" optionLabel="label" optionValue="key" :aria-label="labels.routines" class="p-mb-2" />
            <p v-if="!series.length">{{ labels.noChart }}</p>
            <template v-else>
              <p>{{ labels.chartHelp }}</p>
              <section v-for="metric in series" :key="metric.key">
                <h3>{{ metric.label }}</h3>
                <div class="chart-canvas">
                  <Chart type="line" :data="metric.chart" :options="metric.options" :canvasProps="{role: 'img', 'aria-label': metric.label}" />
                </div>
              </section>
              <details class="p-mt-2">
                <summary>{{ labels.recordedData }}</summary>
                <div class="chart-table">
                  <table>
                    <thead><tr><th scope="col">{{ labels.date }}</th><th v-for="metric in series" :key="metric.key" scope="col">{{ metric.label }}</th></tr></thead>
                    <tbody><tr v-for="row in rows" :key="row.date"><th scope="row">{{ formatDate(row.date) }}</th><td v-for="metric in series" :key="metric.key">{{ row[metric.key]?.toLocaleString(language) ?? '—' }}</td></tr></tbody>
                  </table>
                </div>
              </details>
            </template>
          </template>
        </TabPanel>
      </ScrollableTabView>
    </div>
  </section>
</template>
<script>
import {displayDate, routineName} from './labels';
import ScrollableTabView from '../ScrollableTabView.vue';
import dayjs from 'dayjs';

const dayMs = 86400000;
const measurements = [{key: 'weight', unit: 'kg'}, {key: 'bodyFat', unit: '%'}, {key: 'muscleMass', unit: 'kg'}];

export default {
  components: {ScrollableTabView},
  props: {snapshot: {type: Object, required: true}, labels: {type: Object, required: true}, language: {type: String, required: true}},
  data() { return {activeTab: 0, period: 'monthly', routineKey: '', tabs: ['measures', 'lost', 'routines']}; },
  computed: {
    periods() { return ['monthly', 'year', 'all'].map(value => ({value, label: this.labels[value]})); },
    routineOptions() { return [{key: '', label: this.labels.allRoutines}, ...this.snapshot.routines.filter(row => row.selected || row.periods.length).map(row => ({key: row.key, label: routineName(row, this.labels)}))]; },
    rows() {
      let rows;
      if (this.activeTab === 2) {
        const records = new Map();
        for (const check of this.snapshot.checkIns) {
          if (!this.routineKey || this.routineKey === check.key) records.set(check.date, (records.get(check.date) || 0) + 1);
        }
        rows = Array.from(records, ([date, checkIns]) => ({date, checkIns}));
      } else if (this.activeTab === 1) {
        const previous = {};
        rows = this.snapshot.weightHistory.map(reading => {
          const row = {date: reading.date};
          for (const {key} of measurements) {
            if (reading[key] != null) {
              if (previous[key] != null) row[key] = Math.round((reading[key] - previous[key]) * 100) / 100;
              previous[key] = reading[key];
            }
          }
          return row;
        }).filter(row => measurements.some(({key}) => row[key] != null));
      } else rows = this.snapshot.weightHistory;
      if (this.period === 'all') return rows;
      const start = dayjs(this.snapshot.date).subtract(this.period === 'monthly' ? 3 : 12, 'month').format('YYYY-MM-DD');
      return rows.filter(row => row.date >= start);
    },
    series() {
      const metrics = this.activeTab === 2 ? [{key: 'checkIns', unit: ''}] : measurements;
      return metrics.filter(metric => this.rows.some(row => row[metric.key] != null)).map(({key, unit}) => {
        const description = this.activeTab === 1 ? this.labels.change + ' · ' : '';
        const displayUnit = this.activeTab === 1 && key === 'bodyFat' ? this.labels.percentagePoints : unit;
        const label = description + this.labels[key] + (displayUnit ? ' (' + displayUnit + ')' : '');
        const data = [];
        for (const row of this.rows) {
          if (row[key] == null) continue;
          const x = Date.parse(row.date) / dayMs;
          const previous = data.at(-1);
          if (previous && x > previous.x + 1) data.push({x: previous.x + 1, y: null});
          data.push({x, y: row[key]});
        }
        return {key, label, options: this.chartOptions(data), chart: {datasets: [{label, data, borderColor: '#43759b', backgroundColor: '#43759b', pointRadius: 4, spanGaps: false}]}};
      });
    }
  },
  methods: {
    chartOptions(data) {
      const format = day => this.formatDate(new Date(day * dayMs).toISOString().slice(0, 10));
      return {responsive: true, maintainAspectRatio: false, animation: false,
        scales: {x: {type: 'linear', min: data.length === 1 ? data[0].x - 1 : data[0].x, max: data.length === 1 ? data[0].x + 1 : data.at(-1).x, ticks: {precision: 0, maxTicksLimit: 5, callback: day => Number.isInteger(day) ? format(day) : ''}}},
        plugins: {legend: {display: false}, tooltip: {callbacks: {title: items => format(items[0].parsed.x)}}}};
    },
    formatDate(value) { return displayDate(value, this.language); }
  }
};
</script>
<style scoped>
.chart-period { display: flex; gap: 1rem; justify-content: center; flex-wrap: wrap; margin-bottom: .65rem; }
.chart-canvas, .chart-canvas .p-chart { height: 13rem; }
.chart-table { max-height: 22rem; overflow: auto; }
.chart-table table { text-align: left; border-collapse: collapse; width: 100%; }
.chart-table th, .chart-table td { padding: .5rem; border-bottom: 1px solid #ddd; }
summary { cursor: pointer; }

</style>
