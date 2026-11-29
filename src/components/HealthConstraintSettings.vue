<template>
  <Panel :header="$t('Health constraints')" class="p-mt-3">
    <DataTable :value="constraints" :loading="loading" responsiveLayout="scroll" :emptyMessage="$t('No health constraints recorded')">
      <template #header>
        <div class="table-header">
          <span>{{ $t('Constraints') }}</span>
          <Button :label="$t('New')" icon="pi pi-plus" @click="create" />
        </div>
      </template>
      <Column :header="$t('Status')" headerStyle="width: 100px">
        <template #body="row">{{ row.data.status() }}</template>
      </Column>
      <Column :header="$t('Title')" field="title" headerStyle="min-width: 180px" />
      <Column :header="$t('Type')" headerStyle="min-width: 150px">
        <template #body="row">{{ row.data.typeLabel() }}</template>
      </Column>
      <Column :header="$t('Source')" headerStyle="min-width: 140px">
        <template #body="row">{{ row.data.sourceLabel() }}</template>
      </Column>
      <Column :header="$t('Dates')" headerStyle="min-width: 190px">
        <template #body="row">{{ row.data.dateRange() }}</template>
      </Column>
      <Column :header="$t('Details')" field="details" headerStyle="min-width: 240px" />
      <Column headerStyle="min-width: 260px">
        <template #body="row">
          <div class="constraint-actions action-group action-group--compact">
            <CompactAction icon="pi pi-pencil" @click="edit(row.data)" :aria-label="$t('Edit')" />
            <CompactAction :aria-label="row.data.active ? $t('Deactivate') : $t('Reactivate')" :icon="row.data.active ? 'pi pi-times' : 'pi pi-check'" @click="toggle(row.data)" />
            <CompactAction icon="pi pi-trash" :action="() => remove(row.data)" :busyLabel="$t('Deleting…')" :aria-label="$t('Delete')" destructive />
          </div>
        </template>
      </Column>
    </DataTable>
    <HealthConstraintForm :show="formVisible" :constraint="selected" @onSave="saved" @onClose="closeForm" />
  </Panel>
</template>

<script>
import {t as i18nText} from '../i18n/language.js';

import HealthConstraint from '../model/HealthConstraint';
import healthConstraintService from '../services/HealthConstraintService';
import HealthConstraintForm from './HealthConstraintForm.vue';

export default {
  name: 'HealthConstraintSettings',
  components: {HealthConstraintForm},
  data() {
    return {constraints: [], selected: null, formVisible: false, loading: false};
  },
  async created() {
    await this.load();
  },
  methods: {
    async load() {
      this.loading = true;
      try {
        this.constraints = await healthConstraintService.getAll();
      } catch (e) {
        this.handleError(e);
      } finally {
        this.loading = false;
      }
    },
    create() {
      this.selected = null;
      this.formVisible = true;
    },
    edit(constraint) {
      this.selected = new HealthConstraint(constraint.toObject());
      this.formVisible = true;
    },
    async toggle(constraint) {
      const updated = new HealthConstraint(constraint.toObject());
      updated.active = !updated.active;
      try {
        await healthConstraintService.save(updated);
        await this.load();
      } catch (e) {
        this.handleError(e);
      }
    },
    async remove(constraint) {
      if (!confirm(i18nText('Are you sure you want to delete “{0}”?', constraint.title))) {
        return;
      }
      try {
        await healthConstraintService.delete(constraint);
        await this.load();
      } catch (e) {
        this.handleError(e);
      }
    },
    async saved() {
      await this.load();
    },
    closeForm() {
      this.formVisible = false;
      this.selected = null;
    },
    handleError(e) {
      this.$log.error(e);
      this.$toast.add({severity: 'error', summary: i18nText('Health constraints failed'), detail: e, life: 3000});
    }
  }
};
</script>

<style scoped>
.constraint-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 0.5rem;
}
</style>
