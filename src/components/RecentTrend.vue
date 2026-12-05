<template>
  <span class="recent-trend" :class="movementClass"><span class="sr-only">{{ $t('Recent trend: {0}', '') }}</span>{{ label }}<template v-if="trend.direction"> · {{ changeLabel }}</template></span>
</template>
<script>
import {analyzeRecentTrend} from '../model/RecentTrend';
import {displayNumber} from '../i18n/format.js';

const labels = {
  insufficient: 'No clear change', unclear: 'No clear change', steady: 'Steady',
  rising: 'Rising', falling: 'Falling', turnUp: 'Upturn', turnDown: 'Downturn', stepUp: 'Higher level', stepDown: 'Lower level'
};
const earlyLabels = {rising: 'Early rise', falling: 'Early fall', turnUp: 'Possible upturn', turnDown: 'Possible downturn',
  stepUp: 'Possibly higher level', stepDown: 'Possibly lower level'};

export default {
  props: {
    observations: {type: Array, required: true},
    date: {type: String, required: true},
    unit: {type: String, default: ''},
    polarity: {type: Number, default: 0}
  },
  computed: {
    trend() { return analyzeRecentTrend(this.observations, this.date); },
    label() { return this.$t((this.trend.provisional ? earlyLabels : labels)[this.trend.status]); },
    changeLabel() {
      const weekly = this.trend.changePerWeek !== null;
      const value = weekly ? this.trend.changePerWeek : this.trend.change;
      const amount = displayNumber(value, {signDisplay: 'always', maximumSignificantDigits: 3});
      const unit = this.unit === 'points' && Math.abs(value) === 1 ? 'point' : this.unit;
      const quantity = unit ? `${amount} ${this.$t(unit)}` : amount;
      return weekly ? this.$t('{0}/week', quantity) : quantity;
    },
    movementClass() {
      const movement = this.polarity * this.trend.direction;
      return {favorable: movement > 0, unfavorable: movement < 0};
    }
  }
};
</script>
<style scoped>
.recent-trend { display: block; color: #486277; font-size: .85rem; font-weight: 500; font-variant-numeric: tabular-nums; }
.favorable { color: #276749; }
.unfavorable { color: #9c4221; }
.sr-only { position: absolute; width: 1px; height: 1px; overflow: hidden; clip-path: inset(50%); white-space: nowrap; }
</style>
