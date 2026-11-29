<template>
  <div>
    <p v-if="refresh_error" role="alert">{{ refresh_error }} <Button :label="$t('Retry')" class="p-button-text" @click="load_sicknesses" /></p>
    <DataTable :value="this.sicknesses" :paginator="true" :rows="10" :loading="this.state.loading" responsiveLayout="scroll"
               paginatorTemplate="CurrentPageReport FirstPageLink PrevPageLink PageLinks NextPageLink LastPageLink RowsPerPageDropdown"
               :currentPageReportTemplate="$t('{first} to {last} of {totalRecords}')">
      <template #header>
        <div class="table-header">
          {{ $t('Sickness') }}
          <CreateSickness @onSave="load_sicknesses" />
        </div>
      </template>
      <Column :header="$t('Date')" headerStyle="width: 110px">
        <template #body="sickness">
          {{ sickness.data.dateFormat }}
        </template>
      </Column>
      <Column :header="$t('Type')" headerStyle="width: 180px">
        <template #body="sickness">
          {{ sickness.data.typeLabel() }}
        </template>
      </Column>
      <Column :header="$t('Severity')" headerStyle="width: 120px">
        <template #body="sickness">
          {{ sickness.data.severityLabel() }}
        </template>
      </Column>
      <Column :header="$t('Note')">
        <template #body="sickness">
          {{ sickness.data.note }}
        </template>
      </Column>
      <Column headerStyle="width: 100px">
        <template #body="sickness">
          <div class="action-group action-group--compact">
            <CompactAction icon="pi pi-pencil" @click="edit(sickness.data)" :aria-label="$t('Edit')" />
            <CompactAction icon="pi pi-trash" :action="() => remove(sickness.data)" :busyLabel="$t('Deleting…')" :aria-label="$t('Delete')" destructive />
          </div>
        </template>
      </Column>
    </DataTable>
    <SicknessForm @onSave="load_sicknesses" @onClose="close_edit" v-model:show="display_edit_modal" v-model:sickness="sickness" />
  </div>
</template>

<script>
import {t as i18nText} from '../i18n/language.js';

import service from '../services/SicknessService';
import CreateSickness from "@/components/CreateSickness.vue";
import SicknessForm from "@/components/SicknessForm.vue";
import { userState } from '../state';

export default {
  components: {CreateSickness, SicknessForm},
  data() {
    return {
      sickness: null,
      sicknesses: [],
      display_edit_modal: false,
      refresh_error: '',
      state: userState()
    }
  },
  async created() {
    await this.load_sicknesses();
  },
  methods: {
    async load_sicknesses() {
      this.state.loading = true;
      this.refresh_error = '';
      try {
        this.sicknesses = await service.get_all();
      } catch (error) {
        this.refresh_error = i18nText('Unable to refresh entries. ') + error.message;
      } finally {
        this.state.loading = false;
      }
    },
    async remove(sickness) {
      if (!confirm(i18nText('Are you sure you want to delete this?'))) {
        return;
      }
      await service.delete(sickness)
          .then(async () => {
            await this.load_sicknesses();
          })
          .catch(e => {
            this.handle_error(e)
          });
    },
    async edit(sickness) {
      this.sickness = Object.assign({}, sickness);
      this.display_edit_modal = true;
    },
    close_edit() {
      this.display_edit_modal = false;
    },
    handle_error(e) {
      this.$log.error(e);
      this.$toast.add({severity:'error', summary: i18nText('Failed'), detail: e, life: 3000});
    }
  }
}
</script>
