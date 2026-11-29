<template>
  <div>
    <p v-if="refresh_error" role="alert">{{ refresh_error }} <Button :label="$t('Retry')" class="p-button-text" @click="load_lipid_panels" /></p>
    <DataTable :value="lipid_panels" :paginator="true" :rows="10" :loading="state.loading" responsiveLayout="scroll"
               paginatorTemplate="CurrentPageReport FirstPageLink PrevPageLink PageLinks NextPageLink LastPageLink RowsPerPageDropdown"
               :currentPageReportTemplate="$t('{first} to {last} of {totalRecords}')">
      <template #header>
        <div class="table-header">
          {{ $t('Cholesterol') }}
          <CreateLipidPanel @onSave="load_lipid_panels" />
        </div>
      </template>
      <Column :header="$t('Date')" headerStyle="width: 111px">
        <template #body="panel">{{ panel.data.dateFormat }}</template>
      </Column>
      <Column v-for="column in columns" :key="column.key" :header="column.label" headerStyle="min-width: 155px">
        <template #body="panel">
          {{ panel.data[column.key] }} mg/dL
          <span :class="panel.data.metricStatus(column.key, state.user.profile.sex).className">{{ panel.data.metricStatus(column.key, state.user.profile.sex).label }}</span>
          <span class="extra_info" :class="panel.data.changeClass(column.key, panel.data[column.changeKey])">{{ panel.data.formatChange(panel.data[column.changeKey]) }}</span>
        </template>
      </Column>
      <Column headerStyle="width: 100px">
        <template #body="panel">
          <div class="action-group action-group--compact">
            <CompactAction icon="pi pi-pencil" @click="edit(panel.data)" :aria-label="$t('Edit')" />
            <CompactAction icon="pi pi-trash" :action="() => remove(panel.data)" :busyLabel="$t('Deleting…')" :aria-label="$t('Delete')" destructive />
          </div>
        </template>
      </Column>
    </DataTable>
    <LipidPanelForm @onSave="load_lipid_panels" @onClose="close_edit" v-model:show="display_edit_modal" v-model:lipid_panel="lipid_panel" />
  </div>
</template>

<script>
import {t as i18nText} from '../i18n/language.js';

import service from '../services/LipidPanelService';
import CreateLipidPanel from '@/components/CreateLipidPanel.vue';
import LipidPanelForm from '@/components/LipidPanelForm.vue';
import {userState} from '../state';

export default {
  components: {CreateLipidPanel, LipidPanelForm},
  data() {
    return {
      columns: [
        {key: 'totalCholesterol', changeKey: 'totalChange', get label() { return i18nText('Total'); }},
        {key: 'hdlCholesterol', changeKey: 'hdlChange', label: 'HDL'},
        {key: 'ldlCholesterol', changeKey: 'ldlChange', label: 'LDL'},
        {key: 'triglycerides', changeKey: 'triglyceridesChange', get label() { return i18nText('Triglycerides'); }}
      ],
      lipid_panel: null,
      lipid_panels: [],
      display_edit_modal: false,
      refresh_error: '',
      state: userState()
    };
  },
  async created() {
    await this.load_lipid_panels();
  },
  methods: {
    async load_lipid_panels() {
      this.state.loading = true;
      this.refresh_error = '';
      try {
        this.lipid_panels = await service.get_all();
      } catch (error) {
        this.refresh_error = i18nText('Unable to refresh entries. ') + error.message;
      } finally {
        this.state.loading = false;
      }
    },
    async remove(panel) {
      if (!confirm(i18nText('Are you sure you want to delete this lipid panel?'))) {
        return;
      }
      try {
        await service.delete(panel);
        await this.load_lipid_panels();
      } catch (e) {
        this.handle_error(e);
      }
    },
    edit(panel) {
      this.lipid_panel = Object.assign({}, panel);
      this.display_edit_modal = true;
    },
    close_edit() {
      this.display_edit_modal = false;
    },
    handle_error(e) {
      this.$log.error(e);
      this.$toast.add({severity: 'error', summary: i18nText('Failed'), detail: e, life: 3000});
    }
  }
};
</script>
