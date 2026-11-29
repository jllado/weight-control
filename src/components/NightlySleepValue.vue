<template>
  <span v-if="seconds == null">{{ $t('Not recorded') }}</span>
  <template v-else>
    <span class="nightly-sleep-line">
      <strong :class="shortfallMinutes ? 'sleep-goal-missed' : 'sleep-goal-met'">{{ formatSleepDuration(seconds) }}</strong>
      <span v-if="weekChange" role="note" :aria-label="weekChangeLabel" :title="weekChangeLabel" :class="weekChange > 0 ? 'perfect' : 'bad'">{{ formatSleepDuration(weekChange, true) }}</span>
    </span>
    <span v-if="shortfallMinutes" class="nightly-sleep-line" role="note" :aria-label="shortfallLabel">
      <strong class="sleep-goal-missed">{{ formatSleepDuration(-shortfallMinutes * 60) }}</strong> <span>{{ $t('goal') }}</span>
    </span>
  </template>
</template>

<script>
import {t as i18nText} from '../i18n/language.js';

import Sleep, {formatSleepDuration, MIN_TIME_IN_BED_SECONDS, MIN_TOTAL_SLEEP_SECONDS, roundedSleepMinutes, sleepGoalDeficitMinutes} from '@/model/Sleep';

export default {
  props: {
    sleep: {type: Sleep, default: null},
    previousSleep: {type: Sleep, default: null},
    inBed: Boolean
  },
  computed: {
    seconds() { return this.duration(this.sleep); },
    weekChange() {
      const previous = this.duration(this.previousSleep);
      if (this.seconds == null || previous == null) return null;
      const difference = this.seconds - previous;
      return roundedSleepMinutes(difference) ? difference : null;
    },
    weekChangeLabel() {
      return i18nText('{0} compared with the same weekday last week', formatSleepDuration(this.weekChange, true));
    },
    shortfallMinutes() {
      return sleepGoalDeficitMinutes(this.seconds, this.inBed ? MIN_TIME_IN_BED_SECONDS : MIN_TOTAL_SLEEP_SECONDS);
    },
    shortfallLabel() {
      return this.inBed ? this.sleep.timeInBedGoalDeficitAccessibleLabel() : this.sleep.totalSleepGoalDeficitAccessibleLabel();
    }
  },
  methods: {
    formatSleepDuration,
    duration(sleep) { return this.inBed ? sleep?.timeInBedSeconds() : sleep?.totalSleepDuration; }
  }
};
</script>

<style scoped>
.nightly-sleep-line { display: block; white-space: nowrap; }
.nightly-sleep-line strong { font-weight: 600; }
.nightly-sleep-line .perfect, .nightly-sleep-line .bad { margin-left: .25rem; }
.sleep-goal-met { color: #2d6a4f; }
.sleep-goal-missed, .nightly-sleep-line .bad { color: #bc4749; }
</style>
