<template>
  <article class="heart-rate-warning" :aria-label="$t('Overnight heart rate warning')">
    <h3><i class="pi pi-exclamation-triangle" aria-hidden="true"></i> {{ $t('Overnight heart rate') }}</h3>
    <section v-for="reason in reasons" :key="reason.code" class="heart-rate-reason">
      <h4>{{ $t(reason.label) }}</h4>
      <p class="warning-date">{{ $t('Active since') }} {{ date(reason.since) }}</p>
      <ul>
        <li v-for="row in reason.evidence" :key="row.label + row.from">
          <strong>{{ range(row.from, row.through) }} · {{ bpm(row.bpm) }} {{ $t('bpm') }}</strong>
          <div v-if="reason.code === 'PERSONAL_LIMIT'">
            {{ $t('Personal alert threshold') }} {{ bpm(row.thresholdBpm) }} {{ $t('bpm, effective') }} {{ date(row.referenceFrom) }}.
          </div>
          <div v-else-if="reason.code === 'RECENT_ELEVATION'">
            {{ $t('Prior median') }} {{ bpm(row.referenceBpm) }} {{ $t('bpm (') }}{{ range(row.referenceFrom, row.referenceThrough) }}{{ $t('). Alert above') }} {{ bpm(row.thresholdBpm) }} {{ $t('bpm.') }}
          </div>
          <template v-else>
            <div>{{ $t(row.label) }} · {{ row.readings.length }} {{ $t('recorded nights') }}<span v-if="row.thresholdBpm != null">{{ ' ' + $t('· alert at') }} {{ bpm(row.thresholdBpm) }} {{ $t('bpm or higher') }}</span></div>
            <details>
              <summary>{{ $t('Nightly readings') }}</summary>
              <ul><li v-for="night in row.readings" :key="night.date">{{ date(night.date) }} · {{ bpm(night.bpm) }} {{ $t('bpm') }}</li></ul>
            </details>
          </template>
        </li>
      </ul>
    </section>
  </article>
</template>

<script>
import {displayNumber} from '../i18n/format.js';
import dayjs from 'dayjs';


export default {
  props: {reasons: {type: Array, required: true}},
  methods: {
    date(value) { return dayjs(value).format('DD/MM/YYYY'); },
    range(from, through) { return from === through ? this.date(from) : this.date(from) + ' – ' + this.date(through); },
    bpm(value) { return displayNumber(value, {maximumFractionDigits: 3}); }
  }
};
</script>

<style scoped>
.heart-rate-warning { min-width: 0; overflow-wrap: anywhere; }
.heart-rate-warning h3 { margin: 0; font-size: 1rem; font-weight: 600; }
.heart-rate-warning h3 i { margin-right: 0.3rem; }
.heart-rate-reason { margin-top: 1rem; }
.heart-rate-reason h4 { margin: 0; font-size: 0.95rem; }
.warning-date { margin: 0.25rem 0; color: inherit; }
.heart-rate-reason ul { display: grid; gap: 0.5rem; margin: 0.5rem 0; padding-left: 1.25rem; }
.heart-rate-reason details { margin-top: 0.25rem; }
.heart-rate-reason summary { cursor: pointer; }
</style>
