<template>
  <DataTable :tableStyle="{tableLayout: 'fixed'}" :value="exercises" :paginator="true" :rows="10" :loading="loading" responsiveLayout="scroll"
             paginatorTemplate="CurrentPageReport FirstPageLink PrevPageLink PageLinks NextPageLink LastPageLink RowsPerPageDropdown"
             :currentPageReportTemplate="$t('{first} to {last} of {totalRecords}')">
    <template #header><div class="table-header">{{ title }}<Button icon="pi pi-plus" :label="$t('New')" @click="$emit('create')" /></div></template>
    <template #empty>{{ emptyMessage }}</template>
    <Column :header="$t('Name')"><template #body="exercise"><div class="exercise-name-picture"><ExercisePicture :src="exercise.data.imageUrl" :name="exercise.data.name" :description="exercise.data.description" /><div class="exercise-name-details"><strong>{{ exercise.data.name }}</strong><small v-if="exercise.data.muscleGroups.length" class="exercise-muscle-group">{{ muscleGroupAssignmentsLabel(exercise.data.muscleGroups) }}</small><small class="exercise-mobile-details">{{ exercise.data.description }}</small><small class="exercise-mobile-details">{{ trackingModeLabel(exercise.data.trackingMode) }}</small></div></div></template></Column>
    <Column :header="$t('Mode')" headerClass="exercise-desktop-column" bodyClass="exercise-desktop-column" headerStyle="width: 110px"><template #body="exercise">{{ trackingModeLabel(exercise.data.trackingMode) }}</template></Column>
    <Column :header="$t('Description')" field="description" headerClass="exercise-desktop-column" bodyClass="exercise-desktop-column" />
    <Column headerStyle="width: 120px"><template #body="exercise"><div class="diary-row-actions action-group action-group--compact"><CompactAction icon="pi pi-pencil" :aria-label="$t('Edit exercise')" @click="$emit('edit', exercise.data)" /><CompactAction icon="pi pi-trash" :aria-label="$t('Delete exercise')" :action="() => removeAction(exercise.data)" :busyLabel="$t('Deleting…')" destructive /></div></template></Column>
  </DataTable>
</template>

<script>
import ExercisePicture from './ExercisePicture.vue';
import {trackingModeLabel, muscleGroupAssignmentsLabel} from '@/model/WorkoutExercise';

export default {
  components: {ExercisePicture},
  props: {title: {type: String, required: true}, exercises: {type: Array, required: true}, loading: {type: Boolean, required: true}, emptyMessage: {type: String, required: true}, removeAction: {type: Function, required: true}},
  emits: ['create', 'edit'],
  methods: {trackingModeLabel, muscleGroupAssignmentsLabel}
};
</script>

<style scoped>
.exercise-name-picture { display: flex; align-items: center; gap: .5rem; flex-wrap: wrap; }
.exercise-muscle-group { display: block; margin-top: .35rem; }
.exercise-name-details { min-width: 0; overflow-wrap: anywhere; }
.exercise-mobile-details { display: none; }
@media (max-width: 640px) {
  :deep(.exercise-desktop-column) { display: none; }
  .exercise-mobile-details { display: block; margin-top: .4rem; }
}
</style>
