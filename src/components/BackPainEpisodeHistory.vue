<template>
  <div>
    <p v-if="refresh_error" role="alert">{{ refresh_error }} <Button :label="$t('Retry')" class="p-button-text" @click="load_episodes()" /></p>
    <DataTable :value="episodes" :paginator="true" :rows="10" v-model:first="first" :loading="state.loading" responsiveLayout="scroll"
               paginatorTemplate="CurrentPageReport FirstPageLink PrevPageLink PageLinks NextPageLink LastPageLink RowsPerPageDropdown"
               :currentPageReportTemplate="$t('{first} to {last} of {totalRecords}')">
      <template #header>
        <div class="table-header">
          {{ $t('Back check-ins') }}
          <CreateBackPainEpisode @onSave="back_pain_saved" />
        </div>
      </template>
      <Column :header="$t('Date')" headerStyle="width: 110px">
        <template #body="episode">{{ episode.data.dateFormat }}</template>
      </Column>
      <Column :header="$t('Time')" headerStyle="width: 140px">
        <template #body="episode">{{ format_time(episode.data) }}</template>
      </Column>
      <Column :header="$t('Period')" headerStyle="width: 140px">
        <template #body="episode">{{ format_period(episode.data.period) }}</template>
      </Column>
      <Column :header="$t('Location')" headerStyle="min-width: 180px">
        <template #body="episode">{{ format_location(episode.data) }}</template>
      </Column>
      <Column :header="$t('Severity')" headerStyle="min-width: 140px">
        <template #body="episode">
          <span :class="severity_option(episode.data.severity).className">{{ format_severity(episode.data.severity) }}</span>
        </template>
      </Column>
      <Column :header="$t('Note')" headerStyle="min-width: 180px">
        <template #body="episode">{{ episode.data.note || $t('No note') }}</template>
      </Column>
      <Column headerStyle="width: 100px">
        <template #body="episode">
          <div class="action-group action-group--compact">
            <CompactAction :aria-label="$t('Edit')" icon="pi pi-pencil" @click="edit(episode.data)" />
            <CompactAction :aria-label="$t('Delete')" icon="pi pi-trash" :action="() => remove(episode.data)" :busyLabel="$t('Deleting…')" destructive />
          </div>
        </template>
      </Column>
    </DataTable>
    <BackPainEpisodeForm @onSave="back_pain_saved" @onClose="close_edit" v-model:show="display_edit_modal" :episode="episode" />
  </div>
</template>

<script>
import {t as i18nText} from '../i18n/language.js';

import dashboardService from '../services/DashboardService';
import service from '../services/BackPainEpisodeService';
import CreateBackPainEpisode from '@/components/CreateBackPainEpisode.vue';
import BackPainEpisodeForm from '@/components/BackPainEpisodeForm.vue';
import {backPainSaveDestination, formatBackPainLocation, formatBackPainPeriod, formatBackPainSeverity, formatBackPainTime, getBackPainSeverityOption} from '@/model/BackPainEpisode';
import {userState} from '../state';

export default {
  name: 'BackPainEpisodeHistory',
  components: {CreateBackPainEpisode, BackPainEpisodeForm},
  data() {
    return {
      first: 0,
      episode: null,
      episodes: [],
      display_edit_modal: false,
      refresh_error: '',
      state: userState()
    };
  },
  async created() {
    await this.load_episodes(window.history.state?.savedBackPainId);
  },
  methods: {
    async back_pain_saved(episode) {
      try {
        const date = this.state.user.dashboardDate ?? (await dashboardService.get()).anchorDate;
        const destination = backPainSaveDestination(episode, date);
        if (destination.path === '/back') await this.load_episodes(episode.id);
        else await this.$router.push(destination);
      } catch (error) {
        this.handle_error(error);
        await this.load_episodes(episode.id);
      }
    },
    async load_episodes(savedId) {
      this.state.loading = true;
      this.refresh_error = '';
      try {
        this.episodes = await service.get_all();
        const index = this.episodes.findIndex(episode => episode.id === savedId);
        if (index >= 0) this.first = Math.floor(index / 10) * 10;
      } catch (error) {
        this.refresh_error = i18nText('Unable to refresh entries. ') + error.message;
      } finally {
        this.state.loading = false;
      }
    },
    async remove(episode) {
      if (!confirm(i18nText('Are you sure you want to delete this back check-in?'))) {
        return;
      }
      await service.delete(episode)
          .then(() => this.load_episodes())
          .catch(e => this.handle_error(e));
    },
    edit(episode) {
      this.episode = Object.assign({}, episode);
      this.display_edit_modal = true;
    },
    close_edit() {
      this.display_edit_modal = false;
      this.episode = null;
    },
    severity_option(value) {
      return getBackPainSeverityOption(value);
    },
    format_severity(value) {
      return formatBackPainSeverity(value);
    },
    format_location(episode) {
      return formatBackPainLocation(episode);
    },
    format_time(episode) {
      return formatBackPainTime(episode);
    },
    format_period(value) {
      return formatBackPainPeriod(value);
    },
    handle_error(e) {
      this.$log.error(e);
      this.$toast.add({severity: 'error', summary: i18nText('Failed'), detail: e, life: 3000});
    }
  }
};
</script>
