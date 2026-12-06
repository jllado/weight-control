<template>
  <Panel class="dashboard-actions">
    <template #header><div class="actions-panel-heading"><strong>{{ readOnly ? $t('Current actions') : $t('Actions') }} ({{ attempts.length }})</strong><Button :label="readOnly ? $t('Manage actions') : $t('Manage')" icon="pi pi-list" class="p-button-outlined" @click="$router.push({path: '/actions', query: {date}})" /></div></template>
    <p class="actions-date">{{ readOnly ? $t('Today · ') : '' }}{{ displayDate }}{{ readOnly ? $t(' (Europe/Madrid)') : '' }} · {{ attempts.filter(row => row.checked).length }}/{{ attempts.length }} {{ $t('checked') }}</p>
    <ActionAttemptList :key="date" :date="date" :day-completed="dayCompleted" :readOnly="readOnly" :limit="showAll ? undefined : 3" compact @loaded="attempts = $event">
      <template #empty><p>{{ $t('No active actions.') }} <router-link to="/actions?tab=suggestions">{{ $t('Browse suggestions') }}</router-link></p></template>
    </ActionAttemptList>
    <router-link v-if="!showAll && attempts.length > 3" :to="{path: '/actions', query: {date}}">+{{ attempts.length - 3 }} {{ $t('more actions') }}</router-link>
  </Panel>
</template>
<script>
import ActionAttemptList from './ActionAttemptList.vue';
import dayjs from 'dayjs';
export default {
  components: {ActionAttemptList},
  props: {date: {type: String, required: true}, readOnly: Boolean, showAll: Boolean, dayCompleted: Boolean},
  data() { return {attempts: []}; },
  computed: {displayDate() { return dayjs(this.date).format('DD/MM/YYYY'); }}
};
</script>
<style scoped>
.dashboard-actions { margin-bottom: 1rem; }
.actions-panel-heading { display: flex; flex-wrap: wrap; align-items: center; justify-content: space-between; gap: .75rem; width: 100%; }
.actions-date { margin: 0; color: #63717b; font-size: .85rem; }
</style>
