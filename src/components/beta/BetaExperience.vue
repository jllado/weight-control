<template>
  <Menubar ref="navigation" :model="navigationItems" class="app-menubar" :class="{'navigation-filtered': searchingMenu}">
    <template #start>
      <Button icon="pi pi-home" class="p-button-sm p-button-outlined home-button" :aria-label="labels.home" :title="labels.home" @click="navigate('dashboard')" />
    </template>
    <template #end>
      <NavigationSearch :groups="navigationItems" @filter="searchingMenu = $event"
                        @focus-search="closeDesktopGroups" @selected="$refs.navigation.hide()" />
      <div class="app-header-actions">
      <Button v-if="onboardingComplete" icon="chatgpt-icon" :pt="{icon: {'aria-hidden': true}}" :label="labels.openCoach" :aria-label="labels.openCoach"
              class="p-button-sm p-button-outlined coach-button" @click="openCoach" />
      <Button icon="pi pi-user" :label="labels.account" :aria-label="labels.account" class="p-button-rounded p-button-text account-menu-button"
              aria-haspopup="true" aria-controls="beta-account-menu" :aria-expanded="accountMenuVisible" @click="$refs.accountMenu.toggle($event)" />
      <Menu id="beta-account-menu" ref="accountMenu" :model="accountItems" :popup="true" @show="accountMenuVisible = true" @hide="accountMenuVisible = false" />
      </div>
    </template>
  </Menubar>
  <Dialog appendTo="body" v-model:visible="languageDialog" :header="labels.language" modal :style="{width: '25rem', maxWidth: 'calc(100% - 2rem)'}">
    <LanguageSelect inputId="beta-language" :modelValue="language" :disabled="languageSaving" @update:modelValue="$emit('language-change', $event)" />
    <template #footer><Button :label="labels.close" @click="languageDialog = false" /></template>
  </Dialog>
  <main class="beta-content">
    <LanguageSelect v-if="view === 'wizard'" inputId="wizard-language" class="wizard-language" :modelValue="language" :disabled="languageSaving" @update:modelValue="$emit('language-change', $event)" />
    <BetaAccountData v-if="view === 'privacy'" :labels="labels" @account-closed="$emit('account-closed')" />
    <template v-else>
      <div v-if="view !== 'wizard'" class="dashboard-date-header">
        <div class="dashboard-date-summary">
          <Button icon="pi pi-calendar" class="dashboard-date-icon p-button-rounded p-button-text" :aria-label="labels.chooseDate" :title="labels.chooseDate" @click="dateDialog = true" />
          <div>
            <div class="dashboard-date-label">{{ view === 'journal' ? labels.journal : labels.dashboardDate }}</div>
            <div class="dashboard-date-value-row">
              <time class="dashboard-date-value" :datetime="date">{{ formatDate(date) }}</time>
              <span v-if="date === today" class="dashboard-date-offset dashboard-date-offset-today">{{ labels.today }}</span>
            </div>
          </div>
        </div>
        <div class="dashboard-date-actions">
          <Button icon="pi pi-arrow-left" :label="labels.previousDay" class="p-button-outlined p-button-secondary" @click="moveDay(-1)" />
          <Button icon="pi pi-plus" :label="labels.nextDay" class="p-button-outlined" :disabled="date >= today" @click="moveDay(1)" />
          <Button v-if="view === 'dashboard'" icon="chatgpt-icon" :pt="{icon: {'aria-hidden': true}}" :label="labels.reflection"
                  class="p-button-outlined dashboard-reflection-button" @click="navigate('journal')" />
        </div>
      </div>
      <p v-if="loadError" role="alert" class="p-error">{{ labels.loadFailed }}
        <Button :label="labels.retry" class="p-button-outlined" @click="reload" />
      </p>
      <p v-else-if="!snapshot || snapshot.date !== date" role="status">{{ labels.loading }}</p>
      <BetaRoutineWizard v-else-if="view === 'wizard'" :routines="snapshot.routines" :labels="labels" :firstVisit="!onboardingComplete"
                         @saved="wizardSaved" @cancel="navigate('dashboard', 1)" />
      <BetaJournal v-else-if="view === 'journal'" ref="journal" :key="date" :snapshot="snapshot" :language="language" :labels="labels" :reload="reload" @select-date="selectDate" />
      <BetaDashboard v-else :key="date" :snapshot="snapshot" :language="language" :labels="labels" :activeTab="activeTab" :reload="reload"
                     @journal="navigate('journal')" @choose-routines="navigate('wizard')" @tab-change="navigate('dashboard', $event)" />
    </template>
  </main>
  <Dialog v-model:visible="dateDialog" appendTo="body" :header="labels.chooseDate" modal :style="{maxWidth: 'calc(100% - 1rem)'}">
    <Calendar :modelValue="calendarDate" :maxDate="new Date(today + 'T23:59:59')" inline @update:modelValue="selectCalendarDate" />
  </Dialog>
</template>
<script>
import dayjs from 'dayjs';
import LanguageSelect from '../LanguageSelect.vue';
import NavigationSearch from '../NavigationSearch.vue';
import BetaAccountData from './BetaAccountData.vue';
import BetaDashboard from './BetaDashboard.vue';
import BetaJournal from './BetaJournal.vue';
import BetaRoutineWizard from './BetaRoutineWizard.vue';
import {betaDashboard} from '@/services/BetaService';
import {madridDate} from '@/model/PlanningWeek';
import {betaLabels, displayDate} from './labels';

const tabs = ['status', 'routines', 'body'];

export default {
  components: {NavigationSearch, LanguageSelect, BetaAccountData, BetaDashboard, BetaJournal, BetaRoutineWizard},
  props: {language: {type: String, required: true}, onboardingComplete: Boolean, languageSaving: Boolean},
  emits: ['language-change', 'logout', 'account-closed', 'onboarding-complete'],
  data() { return {snapshot: null, loadError: false, searchingMenu: false, previewRequested: false, requestId: 0, languageDialog: false, dateDialog: false, accountMenuVisible: false, today: madridDate()}; },
  computed: {
    labels() { return betaLabels(this.language); },
    view() {
      const view = this.$route.query.beta;
      if (view === 'privacy') return view;
      if (!this.onboardingComplete) return 'wizard';
      return ['wizard', 'journal'].includes(view) ? view : 'dashboard';
    },
    date() {
      const date = this.$route.query.date;
      return typeof date === 'string' && /^\d{4}-\d{2}-\d{2}$/.test(date) && dayjs(date).format('YYYY-MM-DD') === date && date <= this.today ? date : this.today;
    },
    calendarDate() { return new Date(this.date + 'T12:00:00'); },
    activeTab() { return Math.max(0, tabs.indexOf(this.$route.query.tab)); },
    navigationItems() {
      const item = (label, icon, view, tab = 0) => {
        const to = this.$router.resolve(this.destination(view, tab)).fullPath;
        return {label, icon, to};
      };
      return [
        {label: this.labels.track, icon: 'pi pi-chart-bar', items: [item(this.labels.weight, 'pi pi-chart-bar', 'dashboard', 2)]},
        {label: this.labels.plan, icon: 'pi pi-calendar-plus', items: [item(this.labels.routines, 'pi pi-clock', 'dashboard', 1), item(this.labels.manageRoutines, 'pi pi-list', 'wizard')]},
        {label: this.labels.review, icon: 'pi pi-chart-line', items: [item(this.labels.dailyReflections, 'pi pi-book', 'journal')]}
      ];
    },
    accountItems() {
      return [
        {label: this.labels.language, icon: 'pi pi-globe', command: () => { this.languageDialog = true; }},
        {label: this.labels.privacy, icon: 'pi pi-download', command: () => this.navigate('privacy')},
        {label: this.labels.logout, icon: 'pi pi-sign-out', command: () => this.$emit('logout')}
      ];
    }
  },
  watch: {date: {immediate: true, handler() { this.reload(); }}},
  mounted() { window.addEventListener('focus', this.refreshToday); },
  beforeUnmount() { window.removeEventListener('focus', this.refreshToday); },
  methods: {
    refreshToday() { this.today = madridDate(); },
    formatDate(value) { return displayDate(value, this.language); },
    destination(view, tab = 0, date = this.date) {
      const query = {};
      if (view !== 'dashboard') query.beta = view;
      if (view === 'dashboard' && tab > 0) query.tab = tabs[tab];
      if (view !== 'wizard' && date !== this.today) query.date = date;
      return {path: '/', query};
    },
    navigate(view, tab = 0, date = this.date) { return this.$router.push(this.destination(view, tab, date)); },
    closeDesktopGroups() { if (!this.$refs.navigation.mobileActive) this.$refs.navigation.hide(); },
    async openCoach() {
      this.previewRequested = true;
      await this.navigate('journal');
      this.showRequestedPreview();
    },
    showRequestedPreview() {
      this.$nextTick(() => {
        if (this.previewRequested && this.$refs.journal) {
          this.previewRequested = false;
          this.$refs.journal.preview();
        }
      });
    },
    selectDate(date) { return this.navigate(this.view, this.activeTab, date); },
    selectCalendarDate(date) { this.dateDialog = false; this.selectDate(dayjs(date).format('YYYY-MM-DD')); },
    moveDay(days) { this.refreshToday(); this.selectDate(dayjs(this.date).add(days, 'day').format('YYYY-MM-DD')); },
    async reload() {
      const id = ++this.requestId;
      this.loadError = false;
      try {
        const result = await betaDashboard(this.date);
        if (id === this.requestId) {
          this.snapshot = result;
          this.showRequestedPreview();
        }
      } catch { if (id === this.requestId) this.loadError = true; }
    },
    async wizardSaved() {
      const wasFirst = !this.onboardingComplete;
      if (wasFirst) this.$emit('onboarding-complete');
      await this.navigate('dashboard', wasFirst ? 0 : 1);
      await this.reload();
    }
  }
};
</script>
<style scoped>
.beta-content { margin: 1.5rem 0 2rem; min-width: 0; }
.wizard-language { justify-content: flex-end; margin: 0 auto 1rem; max-width: 42rem; }
</style>
