<template>
  <section class="back-pain-trend-summary" :aria-label="$t('Back pain trends')">
    <div v-for="row in trends.rows" :key="row.value" class="back-pain-trend-row p-grid">
      <div class="p-col-5">{{ $t('Trend') }} {{ row.label }}:</div>
      <div class="p-col-7 back-pain-trend-result">
        <span class="trend-average">{{ number(row.current.average) }}<template v-if="row.current.average !== null"> / 4</template></span>
        <span class="trend-change" :class="changeClass(row.delta)" aria-hidden="true">{{ delta(row.delta) }}</span>
        <span class="sr-only">{{ description(row) }}</span>
        <RecentTrend :observations="row.observations" :date="trends.end" unit="points" :polarity="-1" />
      </div>
    </div>
  </section>
</template>

<script>
import {t as i18nText} from '../i18n/language.js';

import {buildBackPainTrends, backPainTrendNumber, backPainTrendDelta} from '../model/BackPainTrends';
import RecentTrend from './RecentTrend.vue';

export default {
  components: {RecentTrend},
  props: {episodes: {type: Array, required: true}, date: {type: [String, Date], required: true}},
  computed: {
    trends() { return buildBackPainTrends(this.episodes, this.date); }
  },
  methods: {
    number: backPainTrendNumber,
    delta: backPainTrendDelta,
    changeClass(delta) { return delta === null || this.number(delta) === '0' ? '' : delta < 0 ? 'good' : 'bad'; },
    description(row) {
      const {start, end, previousStart, previousEnd} = this.trends;
      return i18nText('Current 30 days, {0} to {1}: {2} observed {3}. Previous 30 days, {4} to {5}: {6} observed {7}. Change versus previous 30 days: {8}.', start, end, row.current.days, i18nText(row.current.days === 1 ? 'day' : 'days'), previousStart, previousEnd, row.previous.days, i18nText(row.previous.days === 1 ? 'day' : 'days'), row.delta === null ? i18nText('unavailable') : this.delta(row.delta));
    }
  }
};
</script>

<style scoped>
.back-pain-trend-summary { margin-bottom: 1rem; }
.back-pain-trend-row { margin: 0 -.5rem; }
.back-pain-trend-row > * { overflow-wrap: anywhere; min-width: 0; }
.back-pain-trend-result { padding-inline-end: .75rem; }
.trend-change { margin-inline-start: .25rem; }
.sr-only { position: absolute; width: 1px; height: 1px; padding: 0; margin: -1px; overflow: hidden; clip: rect(0, 0, 0, 0); white-space: nowrap; border: 0; }
</style>
