<template>
  <span v-if="delta?.standalone" class="weekly-change standalone">{{ delta.text }}</span>
  <span v-else class="weekly-change">
    <span :style="{color: comparable ? delta.color : undefined}">({{ comparable ? delta.text : $t('No weekly comparison') }})</span><span v-if="comparable" class="comparison-period">{{ ' ' + $t('vs last week') }}</span><span v-if="comparable && delta.goalMovement" class="goal-movement">{{ ' · ' + $t(delta.goalMovement) }}</span>
  </span>
</template>
<script>
export default {
  props: {delta: Object},
  computed: {comparable() { return this.delta?.text && !['Not available', 'Not recorded', 'Unavailable', 'No weekly comparison', 'No disponible', 'Sin registrar', 'Sin comparación semanal'].includes(this.delta.text); }}
};
</script>
<style scoped>
.weekly-change { color: #486277; font-size: .85rem; font-weight: 500; font-variant-numeric: tabular-nums; }
.standalone { flex-basis: 100%; }
.comparison-period { position: absolute; width: 1px; height: 1px; padding: 0; overflow: hidden; clip-path: inset(50%); white-space: nowrap; }
.goal-movement { color: #486277; font-size: .8rem; font-weight: 400; }
</style>
