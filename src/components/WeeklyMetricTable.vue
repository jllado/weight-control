<template>
  <div class="weekly-metrics">
    <div class="metrics-table" :class="{'metrics-table--compact': compactCurrent}" role="table" :aria-label="label">
      <div class="metrics-row metrics-row--heading" role="row">
        <span role="columnheader">{{ compactCurrent ? $t('Nutrient') : $t('Metric') }}</span>
        <span role="columnheader">{{ compactCurrent ? $t('Daily average') : $t('This week') }}<small>{{ periods[0].dates }}</small></span>
        <span v-if="compactCurrent" role="columnheader">{{ $t('Saved target') }}</span>
      </div>
      <div role="rowgroup" :aria-label="group || undefined">
        <div v-for="row in rows" :key="row.key || row.label" class="metrics-row" role="row">
          <strong role="rowheader">{{ $t(row.label) }}</strong>
          <div role="cell" :data-period="compactCurrent ? $t('Daily average') : $t('This week')">
            <div class="metric-reading">
              <strong class="metric-value" :style="{color: row.cells[0].status?.color}">{{ row.cells[0].value }}<span v-if="row.cells[0].unit" class="metric-unit">{{ ' ' + row.cells[0].unit }}</span></strong>
              <WeeklyChange v-if="!row.categorical" class="metric-delta" :delta="row.currentDelta || row.cells[1]?.delta" />
            </div>
            <div class="metric-evidence">
              <small v-if="row.cells[0].status && row.cells[0].status.label !== row.cells[0].value" class="metric-status" :style="{color: row.cells[0].status.color}">{{ $t(row.cells[0].status.label) }}</small>
              <small v-if="!compactCurrent && row.cells[0].target">{{ targetLabel(row.cells[0].target) }}</small>
              <small v-if="row.cells[0].detail">{{ row.cells[0].detail }}</small>
              <small v-if="row.note">{{ row.note }}</small>
            </div>
          </div>
          <div v-if="compactCurrent" role="cell" class="saved-target-cell" :data-period="$t('Saved target')"><slot name="target" :row="row">{{ row.cells[0].target || $t('Not available') }}</slot></div>
        </div>
      </div>
    </div>
    <details v-if="rows.length" class="metric-history">
      <summary>{{ $t('Historical comparisons for') }} {{ label }}</summary>
      <dl>
        <div v-for="row in rows" :key="row.key || row.label">
          <dt>{{ $t(row.label) }}</dt>
          <dd v-for="(cell, index) in row.cells.slice(1)" :key="index">
            <strong>{{ periods[index + 1].description }}</strong> · {{ cell.value }}<template v-if="cell.unit">{{ ' ' + cell.unit }}</template>
            <span v-if="index === 1 && cell.delta" :style="{color: cell.delta.color}"> · {{ cell.delta.text }} {{ $t('vs 52 weeks ago') }}</span>
            <small v-if="cell.status" :style="{color: cell.status.color}">{{ $t(cell.status.label) }}</small>
            <small v-if="cell.target">{{ targetLabel(cell.target) }}</small>
            <small v-if="cell.detail">{{ cell.detail }}</small>
          </dd>
        </div>
      </dl>
    </details>
  </div>
</template>
<script>
import {t as i18nText} from '../i18n/language.js';

import WeeklyChange from './WeeklyChange.vue';
export default {
  components: {WeeklyChange},
  methods: {targetLabel(value) { return /^(?:target|plan|objetivo)\b/i.test(value) ? i18nText(value) : i18nText('Target: {0}', value); }},
  props: {label: {type: String, required: true}, periods: {type: Array, required: true}, rows: {type: Array, required: true}, group: {type: String, default: ''}, compactCurrent: {type: Boolean, default: false}}};
</script>
<style scoped>
.weekly-metrics { margin: .6rem 0 1rem; min-width: 0; }
.metrics-table { width: 100%; border: 1px solid #dce6ee; border-radius: 4px; overflow: hidden; }
.metrics-row { display: grid; grid-template-columns: minmax(100px, 1fr) minmax(0, 2fr); border-bottom: 1px solid #e3e8ec; }
.metrics-table--compact .metrics-row { grid-template-columns: minmax(100px, 1fr) minmax(0, 1.6fr) minmax(0, 1fr); }
.metrics-row > * { min-width: 0; padding: .65rem .6rem; line-height: 1.4; overflow-wrap: anywhere; }
.metrics-row--heading { background: #eef5fb; color: #486277; font-size: .8rem; }
.metrics-row small, .metric-history small { display: block; color: #486277; font-size: .8rem; font-weight: 400; margin-top: .15rem; }
.metric-reading, .metric-evidence { display: flex; flex-wrap: wrap; align-items: baseline; gap: .1rem .65rem; }
.metric-value, .metric-delta { font-variant-numeric: tabular-nums; }
.metric-delta, .metric-unit { font-size: .85rem; }
.metrics-row .metric-status { font-weight: 600; }
.metrics-row [role="cell"]:nth-child(2) { background: #fff; }
[role="rowgroup"] .metrics-row:last-child { border-bottom: 0; }
.metric-history { margin-top: .35rem; }
.metric-history summary { color: #315f78; cursor: pointer; padding: .4rem 0; font-size: .85rem; }
.metric-history summary:focus-visible { outline: 2px solid currentColor; outline-offset: 2px; }
.metric-history dl { margin: .2rem 0; }
.metric-history dl > div { padding: .5rem 0; border-top: 1px solid #dce6ee; }
.metric-history dt { font-weight: 700; }
.metric-history dd { margin: .3rem 0; font-size: .85rem; overflow-wrap: anywhere; }
@media (max-width: 600px) {
  .metrics-row--heading { position: absolute; width: 1px; height: 1px; overflow: hidden; clip-path: inset(50%); }
  .metrics-row:not(.metrics-row--heading), .metrics-table--compact .metrics-row:not(.metrics-row--heading) { grid-template-columns: minmax(0, 1fr); padding: .45rem; }
  .metrics-row > * { padding: .25rem; }
  .saved-target-cell::before { content: attr(data-period) ': '; color: #486277; }
}
</style>
