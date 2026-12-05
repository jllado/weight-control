<template>
  <div class="overall-recent-trend">
    <strong :class="{'good': result.direction > 0, 'bad': result.direction < 0}">
      <i :class="icon" aria-hidden="true"></i> {{ $t(result.label) }}
    </strong>
    <span v-if="result.score !== null" class="overall-recent-score">{{ $t('{0} pts', formattedScore) }}</span>
    <small :title="$t('Recent change uses the original metric weights. At least half the total weight must be assessable.')">
      {{ $t('{0}% coverage', result.coverage) }}
    </small>
  </div>
</template>

<script>
import {overallRecentTrend} from '../model/OverallProgressTrend.js';
import {displayNumber} from '../i18n/format.js';

export default {
  props: {progress: {type: Object, required: true}},
  computed: {
    result() { return overallRecentTrend(this.progress.recentMetrics, this.progress.currentEnd); },
    formattedScore() {
      return displayNumber(this.result.score, {minimumFractionDigits: 2, maximumFractionDigits: 2, signDisplay: 'exceptZero'});
    },
    icon() {
      return this.result.direction > 0 ? 'pi pi-arrow-up' : this.result.direction < 0 ? 'pi pi-arrow-down' : 'pi pi-minus';
    }
  }
};
</script>

<style scoped>
.overall-recent-trend { display: flex; flex-wrap: wrap; align-items: baseline; justify-content: flex-end; gap: .25rem .5rem; min-width: 0; text-align: right; }
.overall-recent-trend small { flex-basis: 100%; color: #526471; }
.overall-recent-trend .good { color: #237a3b; }
.overall-recent-trend .bad { color: #b42318; }
.overall-recent-score { font-variant-numeric: tabular-nums; }
</style>
