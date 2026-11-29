<template>
  <section class="workout-forecast" :class="{'workout-forecast--start': before}" :aria-label="$t('Workout forecast')">
    <p v-if="before" class="forecast-caption">{{ $t('If you start now') }}</p>
    <div class="forecast-body">
      <dl class="forecast-values">
        <div><dt>{{ before ? $t('Estimated total duration') : $t('Time remaining') }}</dt><dd>{{ duration }}</dd></div>
        <div><dt>{{ before ? $t('Estimated finish time') : finished ? $t('Finished at') : $t('Estimated finish') }}</dt><dd>{{ clock }}</dd></div>
      </dl>
      <slot />
    </div>
  </section>
</template>

<script>
import {formatForecastDuration, formatMadridWorkoutEnd, madridWallDate} from '@/model/WorkoutTiming';

export default {
  name: 'WorkoutForecast',
  props: {
    seconds: Number,
    finish: String,
    before: Boolean,
    finished: Boolean
  },
  data() { return {now: Date.now(), tick: null}; },
  computed: {
    duration() { return this.seconds == null ? '—' : formatForecastDuration(this.seconds); },
    clock() {
      if (this.seconds == null) return '—';
      return this.before ? formatMadridWorkoutEnd(this.now + this.seconds * 1000, madridWallDate(this.now)) : this.finish;
    }
  },
  mounted() {
    if (this.before) this.tick = setInterval(() => { this.now = Date.now(); }, 1000);
  },
  beforeUnmount() { clearInterval(this.tick); }
};
</script>

<style scoped>
.workout-forecast { margin: 0 0 1rem; padding: .65rem 0; background: #f1f7fb; border: 1px solid #c7ddeb; border-radius: .5rem; }
.workout-forecast--start { margin-top: .6rem; }
.forecast-caption { color: #485f70; font-size: .875rem; font-weight: 600; margin: 0 1rem .55rem; }
.forecast-body { display: flex; flex-wrap: wrap; align-items: center; gap: .7rem; }
.forecast-values { flex: 1 1 16rem; display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); min-width: 0; margin: 0; }
.forecast-values > div { display: flex; flex-direction: column; min-width: 0; padding: 0 clamp(.7rem, 3vw, 1.35rem); }
.forecast-values > div + div { border-left: 1px solid #bfd4e2; }
.forecast-values dt { color: #485f70; font-size: .875rem; }
.forecast-values dd { margin: auto 0 0; padding-top: .2rem; color: #183c56; font-size: clamp(1.2rem, 4.5vw, 1.55rem); font-weight: 650; font-variant-numeric: tabular-nums; overflow-wrap: anywhere; }
.forecast-body :slotted(.p-button) { width: auto; margin: 0 .8rem; white-space: nowrap; }
@media (max-width: 575px) {
  .workout-forecast--start .forecast-values { flex-basis: 100%; }
}
</style>
