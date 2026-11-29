<template>
  <BetaExperience v-if="tester" :language="language" :languageSaving="languageSaving" :onboardingComplete="state.user.onboardingComplete"
                  @language-change="changeLanguage" @onboarding-complete="state.user.onboardingComplete=true"
                  @logout="logout" @account-closed="signedOut"/>
  <template v-else>
  <div class="p-mb-5" v-if="this.state.authenticated && $route.name !== 'GuidedWorkoutPage'" >
    <Menubar ref="navigation" :model="items" class="app-menubar" :class="{'navigation-filtered': searchingMenu}"
             @keydown.capture="onNavigationKeydown" @focus="onNavigationFocus">
      <template #start>
        <RouterLink :to="homeDestination.to" v-tooltip.bottom="{value: $t('Home'), id: 'home-shortcut-tooltip'}" @focus="tooltipEvent($event, 'mouseenter')" @blur="tooltipEvent($event, 'mouseleave')" aria-describedby="home-shortcut-tooltip" class="p-button p-component p-button-sm p-button-outlined p-button-icon-only home-button" :aria-label="$t('Home')" :title="$t('Home')">
          <span class="p-button-icon pi pi-home" aria-hidden="true" />
        </RouterLink>
      </template>
      <template #item="{ item, props, hasSubmenu }">
        <router-link v-if="item.to" v-slot="{ href, navigate, isActive, isExactActive }" :to="item.to" custom>
          <a :href="href" v-bind="props.action" :class="[props.action.class, { 'router-link-active': isActive, 'router-link-active-exact': isExactActive }]" @click="navigate">
            <span v-bind="props.icon" />
            <span v-bind="props.label">{{ item.label }}</span>
          </a>
        </router-link>
        <a v-else v-bind="props.action" :class="[props.action.class, { 'router-link-active': isGroupActive(item) }]">
          <span v-bind="props.icon" />
          <span v-bind="props.label">{{ item.label }}</span>
          <span v-if="hasSubmenu" class="pi pi-angle-down app-menu-chevron" aria-hidden="true" />
        </a>
      </template>
      <template #end>
        <NavigationSearch ref="navigationSearch" :groups="searchGroups" @filter="searchingMenu = $event"
                          @focus-search="closeDesktopGroups" @selected="$refs.navigation.hide()" />
        <div class="app-header-actions">
          <Button class="p-button-sm p-button-outlined coach-button" :label="$t('Open Coach')" :aria-label="$t('Open Coach')" icon="chatgpt-icon" :pt="{icon: {'aria-hidden': true}}" @click="openCoach()" />
          <UrgePause />
          <RouterLink to="/coach-notes" class="p-button p-component p-button-sm p-button-outlined coach-notes-button" :aria-label="$t('Coach Notes')" :title="$t('Coach Notes')">
            <span class="p-button-icon p-button-icon-left pi pi-book" aria-hidden="true" />
            <span class="p-button-label">{{ $t('Coach Notes') }}</span>
          </RouterLink>
          <RouterLink to="/agenda" v-tooltip.bottom="{value: $t('Agenda'), id: 'agenda-shortcut-tooltip'}" @focus="tooltipEvent($event, 'mouseenter')" @blur="tooltipEvent($event, 'mouseleave')" aria-describedby="agenda-shortcut-tooltip" class="p-button p-component p-button-sm p-button-outlined agenda-button" :aria-label="$t('Agenda')" :title="$t('Agenda')">
            <span class="p-button-icon p-button-icon-left pi pi-calendar" aria-hidden="true" />
            <span class="p-button-label">{{ $t('Agenda') }}</span>
          </RouterLink>
          <NotificationBell />
          <Button
              icon="pi pi-user"
              :label="$t('Account')"
              class="p-button-rounded p-button-text account-menu-button"
              :aria-label="$t('Account')"
              aria-haspopup="true"
              aria-controls="account-menu"
              :aria-expanded="accountMenuVisible"
              @click="toggleAccountMenu" />
          <Menu
              id="account-menu"
              ref="accountMenu"
              :model="accountItems"
              :popup="true"
              @show="accountMenuVisible = true"
              @hide="accountMenuVisible = false" />
        </div>
      </template>
    </Menubar>
  </div>
  <div class="app-action-notices action-group" v-if="showInstallPrompt || this.state.updateAvailable">
    <div v-if="showInstallPrompt" class="action-group install-prompt-actions">
      <Button class="p-button-sm p-button-outlined app-action-button" icon="pi pi-download" :label="$t('Install app')" @click="installApp()" />
      <Button class="p-button-sm p-button-text p-button-secondary" :label="$t('Dismiss')" :aria-label="$t('Dismiss install prompt')" @click="dismissInstallPrompt()" />
    </div>
    <Button v-if="this.state.updateAvailable" class="p-button-sm p-button-outlined p-button-success app-action-button" :icon="this.state.updateRefreshing ? 'pi pi-spin pi-spinner' : 'pi pi-refresh'" :label="this.state.updateRefreshing ? $t('Updating...') : $t('Update app')" :disabled="this.state.updateRefreshing" @click="updateApp()" />
  </div>
  <Dialog v-model:visible="languageDialog" :header="$t('Display language')" modal>
    <LanguageSelect inputId="account-language" :modelValue="language" :disabled="languageSaving" @update:modelValue="changeLanguage"/>
    <template #footer><Button :label="$t('Done')" @click="languageDialog=false"/></template>
  </Dialog>
  <BetaInvitations v-if="state.authenticated" v-model:visible="invitationsDialog" />
  <WinCelebration ref="winCelebration" @finished="celebrationFinished" />
  <WorkoutTimerResume v-if="state.authenticated" />
  <GuidedWorkout v-if="state.authenticated"><router-view /></GuidedWorkout>
  <router-view v-else-if="$route.name === 'Login'" />
  </template>
  <Toast position="top-right" :breakpoints="{'575px': {width: 'calc(100% - 2rem)', right: '1rem'}}" />
</template>

<script>
import Tooltip from 'primevue/tooltip';
import NavigationSearch from './components/NavigationSearch.vue';
import WorkoutTimerResume from './components/WorkoutTimerResume.vue';
import GuidedWorkout from './components/GuidedWorkout.vue';
import { userState } from './state';
import {get, post} from './services/api';
import {restoreSession, clearSession, saveLanguage, accountChangeKey, announceAccountChange} from './services/AccountService';
import {displayLanguage, t} from './i18n/language';
import LanguageSelect from './components/LanguageSelect.vue';
import BetaInvitations from './components/BetaInvitations.vue';
import {defineAsyncComponent} from 'vue';
const BetaExperience = defineAsyncComponent(() => import('./components/beta/BetaExperience.vue'));
import UrgePause from './components/UrgePause.vue';
import NotificationBell from './components/NotificationBell.vue';
import WinCelebration from './components/WinCelebration.vue';
import {onCelebrationRequested} from './services/CelebrationService';
import {openCoach} from './services/CoachService';
import {afterLogin, loginQuery} from './services/MealNavigation';

export default {
  name: "app",
  directives: {tooltip: Tooltip},
  components: {BetaExperience, LanguageSelect, BetaInvitations, NavigationSearch, UrgePause, NotificationBell, WinCelebration, WorkoutTimerResume, GuidedWorkout},
  data() {
    return {
      languageDialog: false,
      invitationsDialog: false,
      languageSaving: false,
      checkingMembership: false,
      seenAccountChange: localStorage.getItem(accountChangeKey),
      searchingMenu: false,
      keyboardOpenedMenu: false,
      accountMenuVisible: false,
      installPromptDismissed: window.localStorage.getItem('install-prompt-dismissed') === 'true',
      state: userState(),
      celebration_queue: [],
      current_celebration: null,
      stop_celebration_listener: null
    };
  },
  computed: {
    homeDestination() {return {label:t('Home'), icon:'pi pi-home', to:'/'};},
    settingsDestination() {return {label:t('Settings'), icon:'pi pi-cog', to:'/settings'};},
    items() {return [
        {
          label:t('Track'),
          icon:'pi pi-fw pi-chart-bar',
          items: [
            {label:t('Weight'), icon:'pi pi-fw pi-chart-bar', to:'/weights'},
            {label:t('Progress Photos'), icon:'pi pi-fw pi-images', to:'/photos'},
            {label:t('Blood Pressure'), icon:'pi pi-fw pi-chart-line', to:'/pressures'},
            {label:t('Cholesterol'), icon:'pi pi-fw pi-chart-line', to:'/cholesterol'},
            {label:t('Mood'), icon:'pi pi-fw pi-star', to:'/moods'},
            {label:t('Nutrition'), icon:'pi pi-fw pi-chart-pie', to:'/calories'},
            {label:t('Sleep'), icon:'pi pi-fw pi-moon', to:'/sleep'},
            {label:t('Sickness'), icon:'pi pi-fw pi-heart', to:'/sicknesses'},
            {label:t('Back Pain'), icon:'pi pi-fw pi-chart-line', to:'/back'}
          ]
        },
        {
          label:t('Plan'),
          icon:'pi pi-fw pi-calendar-plus',
          items: [
            {label:t('Goal and plan'), icon:'pi pi-fw pi-compass', to:'/plan'},
            {label:t('Routines'), icon:'pi pi-fw pi-clock', to:'/routines'},
            {label:t('Actions'), icon:'pi pi-fw pi-check-square', to:'/actions'},
            {label:t('Agenda'), icon:'pi pi-fw pi-calendar', to:'/agenda'},
            {label:t('Medications'), icon:'pi pi-fw pi-bell', to:'/medications'},
            {label:t('Workouts'), icon:'pi pi-fw pi-bolt', to:'/workouts'}
          ]
        },
        {
          label:t('Review'),
          icon:'pi pi-fw pi-comment',
          items: [
            {label:t('Wins and misses'), icon:'pi pi-fw pi-check', to:'/wins'},
            {label:t('Daily reflections'), icon:'pi pi-fw pi-comment', to:'/reflections'},
            {label:t('Weekly summaries'), icon:'pi pi-fw pi-calendar', to:'/weekly-summaries'},
            {label:t('Coach Notes'), icon:'pi pi-fw pi-book', to:'/coach-notes'},
            {label:t('Personal Records'), icon:'pi pi-fw pi-star', to:'/records'}
          ]
        }
      ];},
    tester() {return this.state.authenticated && this.state.user.role === 'TESTER';},
    language() {return displayLanguage.value;},
    canInstall() {
      return this.state.installAvailable && !this.state.installed;
    },
    showInstallPrompt() {
      return this.canInstall && !this.installPromptDismissed;
    },
    searchGroups() {
      return [{label: t('Navigation'), items: [this.homeDestination]}, ...this.items, {label: t('Account'), items: [this.settingsDestination]}];
    },
    accountItems() {
      return [
        this.settingsDestination,
        {label: t('Language'), icon:'pi pi-globe', command:()=>{this.languageDialog=true;}},
        {label: t('Beta invitations'), icon:'pi pi-users', command:()=>{this.invitationsDialog=true;}},
        ...(this.canInstall ? [{label: t('Install app'), icon: 'pi pi-download', command: this.installApp}] : []),
        {separator: true},
        {label: t('Log out'), icon: 'pi pi-sign-out', command: this.logout}
      ];
    }
  },
  mounted() {
    window.addEventListener('storage', this.syncAccountChange);
    window.addEventListener('focus', this.checkMembership);
    window.addEventListener('tester-access-denied', this.checkMembership);
    window.addEventListener('pageshow', this.restoreCachedPage);
    this.state.installed = window.matchMedia('(display-mode: standalone)').matches || window.navigator.standalone === true;
    if (this.state.installed) {
      return;
    }

    window.addEventListener('beforeinstallprompt', this.handleBeforeInstallPrompt);
    window.addEventListener('appinstalled', this.handleAppInstalled);
  },
  beforeUnmount() {
    window.removeEventListener('storage', this.syncAccountChange);
    window.removeEventListener('focus', this.checkMembership);
    window.removeEventListener('tester-access-denied', this.checkMembership);
    window.removeEventListener('pageshow', this.restoreCachedPage);
    window.removeEventListener('beforeinstallprompt', this.handleBeforeInstallPrompt);
    window.removeEventListener('appinstalled', this.handleAppInstalled);
    this.stop_celebration_listener?.();
  },
  async created() {
    this.stop_celebration_listener = onCelebrationRequested(request => {
      this.celebration_queue.push(request);
      this.playNextCelebration();
    });
    try {
      await this.$router.isReady();
      await restoreSession(this.state);
      if (this.tester && this.$route.path !== '/') {
        await this.$router.replace('/');
      } else if (this.$route.path === '/login') {
        await this.$router.push(afterLogin(this.$route.query));
      }
    } catch {
      clearSession(this.state);
      if (this.$route.path !== '/login') await this.$router.push({path: '/login', query: loginQuery(this.$route)});
    }
  },
  methods: {
    onNavigationKeydown(event) {
      if (event.target.closest('.p-menubar-button')) this.keyboardOpenedMenu = ['Enter', ' '].includes(event.key);
    },
    onNavigationFocus() {
      if (this.keyboardOpenedMenu && this.$refs.navigation.mobileActive) {
        this.keyboardOpenedMenu = false;
        this.$refs.navigationSearch.focus();
      }
    },
    closeDesktopGroups() {
      if (!this.$refs.navigation.mobileActive) this.$refs.navigation.hide();
    },
    tooltipEvent(event, type) { event.currentTarget.dispatchEvent(new MouseEvent(type)); },
    openCoach,
    isGroupActive(item) {
      return item.items.some(candidate => candidate.to === this.$route.path);
    },
    toggleAccountMenu(event) {
      this.$refs.accountMenu.toggle(event);
    },
    playNextCelebration() {
      if (this.current_celebration || !this.celebration_queue.length) {
        return;
      }
      this.current_celebration = this.celebration_queue.shift();
      this.$nextTick(() => this.$refs.winCelebration.playRandom(this.current_celebration.type));
    },
    celebrationFinished() {
      this.completeCelebration();
    },
    completeCelebration() {
      this.current_celebration = null;
      this.playNextCelebration();
    },
    dismissInstallPrompt() {
      window.localStorage.setItem('install-prompt-dismissed', 'true');
      this.installPromptDismissed = true;
    },
    handleBeforeInstallPrompt(event) {
      event.preventDefault();
      this.state.deferredInstallPrompt = event;
      this.state.installAvailable = true;
    },
    handleAppInstalled() {
      this.state.deferredInstallPrompt = undefined;
      this.state.installAvailable = false;
      this.state.installed = true;
    },
    async installApp() {
      await this.state.deferredInstallPrompt.prompt();
      await this.state.deferredInstallPrompt.userChoice;
      this.state.deferredInstallPrompt = undefined;
      this.state.installAvailable = false;
    },
    updateApp() {
      if (!this.state.updateRegistration?.waiting) {
        return;
      }
      this.state.updateRefreshing = true;
      this.state.updateRegistration.waiting.postMessage({type: 'SKIP_WAITING'});
    },
    async checkMembership() {
      if (!this.tester || this.checkingMembership) return;
      this.checkingMembership = true;
      try {
        const account = await get('/auth/me');
        if (account.email !== this.state.user.mail || account.accessRole !== 'TESTER') await this.reloadAccount();
      } catch (error) {
        if (this.tester && (error.status === 401 || error.status === 403)) await this.signedOut();
      } finally {this.checkingMembership = false;}
    },
    async reloadAccount() {
      clearSession(this.state);
      // Unmount editors and their leave prompts before reloading under the new identity.
      await this.$nextTick();
      window.location.reload();
    },
    syncAccountChange(event) {
      if (event.key === accountChangeKey) this.applySharedAccountChange();
    },
    restoreCachedPage(event) {
      if (event.persisted) this.applySharedAccountChange();
    },
    applySharedAccountChange() {
      const change = localStorage.getItem(accountChangeKey);
      if (change === this.seenAccountChange) return;
      this.seenAccountChange = change;
      // Unmount the previous account immediately. Its submitted saves can still acknowledge their own drafts.
      return change?.startsWith('sign-out:') ? this.showLogin() : this.reloadAccount();
    },
    async changeLanguage(language) {
      this.languageSaving = true;
      try {await saveLanguage(language);}
      catch (error) {this.$toast.add({severity:'error', summary:t('Language'), detail:error.message});}
      finally {this.languageSaving=false;}
    },
    signedOut() {
      this.seenAccountChange = announceAccountChange('sign-out');
      return this.showLogin();
    },
    async showLogin() {
      this.invitationsDialog = false;
      this.languageDialog = false;
      clearSession(this.state);
      await this.$nextTick();
      return this.$router.replace('/login');
    },
    async logout() {
      await post('/auth/logout', {});
      await this.signedOut();
    }
  }
};
</script>

<style>
:root {
  --app-icon-button-size: 2.357rem;
}
.p-tag.sauna-tag { background: #e5e7eb; color: #374151; }
/* Shared rectangular icon-button sizing, including buttons in body-ported dialogs. */
.p-button.p-button-outlined.p-button-icon-only:not(.p-button-rounded) {
  width: var(--app-icon-button-size);
  height: var(--app-icon-button-size);
  padding: 0;
  flex-shrink: 0;
  justify-content: center;
}
.p-button.p-button-outlined.p-button-icon-only:not(.p-button-rounded) .p-button-icon {
  font-size: 1rem;
  margin: 0;
}
.p-button-icon.chatgpt-icon {
  display: inline-block;
  width: 1rem;
  height: 1rem;
  flex: none;
  background: url('./assets/chatgpt-icon.webp') center / contain no-repeat;
}
/* Shared action groups: equal labeled columns or a wrapping grid of square actions. */
.action-group {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(min(100%, var(--action-min-width, 9rem)), 1fr));
  grid-auto-rows: 1fr;
  align-items: stretch;
  gap: 0.5rem;
  width: 100%;
  max-width: 30rem;
  min-width: 0;
}
.action-group > .p-button {
  width: 100%;
  margin: 0;
  min-width: 0;
  justify-content: center;
  white-space: normal;
}
.action-group > .p-button .p-button-label { overflow-wrap: anywhere; }
.action-group--compact {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  width: auto;
  max-width: 100%;
}
.p-datatable .action-group--compact { flex-wrap: nowrap; }
.action-group--compact > .compact-action { flex: 0 0 var(--app-icon-button-size); }
.p-fluid .p-button.compact-action { width: var(--app-icon-button-size); }
.p-button.compact-action { border-radius: 3px; }
.p-dialog-footer > .action-group { --action-min-width: 6rem; text-align: left; }
.p-dialog .p-dialog-footer .action-group > button { margin: 0; width: 100%; }
.anychart-credits {
  display: none;
}
.error {
  color: red;
  font-size: smaller;
  font-style: italic;
  font-weight: 500;
  margin-top: 4px;
}
.table-header {
  width: 100%;
  display: flex;
  align-items: center;
  justify-content: space-between;
}
.app-action-notices {
  width: min(30rem, calc(100% - 2rem));
  margin: 0.75rem 1rem 0.75rem auto;
  padding: 0.625rem;
  border: 1px solid #dce4ea;
  border-radius: 0.625rem;
  background: #f8fafc;
  box-shadow: 0 0.25rem 0.75rem rgba(35, 52, 70, 0.08);
}
.install-prompt-actions {
  grid-column: 1 / -1;
  --action-min-width: 6rem;
}
.app-action-button {
  white-space: nowrap;
}
.app-menubar {
  --mobile-search-height: 3.1rem;
  flex-wrap: wrap;
  row-gap: 0.35rem;
}
.app-header-actions {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 0.35rem;
}
.home-button, .home-button:hover, .home-button:focus,
.coach-notes-button, .coach-notes-button:hover, .coach-notes-button:focus,
.agenda-button, .agenda-button:hover, .agenda-button:focus {
  text-decoration: none;
}
.app-menubar .p-menubar-start {
  margin-right: 0.35rem;
}
.home-button.router-link-exact-active {
  background: var(--highlight-bg);
  color: var(--highlight-text-color);
}
.app-menubar .p-menubar-root-list {
  flex-wrap: nowrap;
}
.app-menubar .p-menubar-end {
  display: flex;
  align-items: center;
  gap: .55rem;
  margin-left: auto;
  max-width: 100%;
}
@media (max-width: 960px) {
  .app-menubar.p-menubar-mobile-active .p-menubar-root-list { top: calc(100% + var(--mobile-search-height)); }
  .app-menubar.navigation-filtered.p-menubar-mobile-active .p-menubar-root-list { display: none; }
}
@media (min-width: 961px) and (max-width: 1240px) {
  .app-header-actions :is(.coach-button, .coach-notes-button, .agenda-button) .p-button-label { display: none; }
  .app-header-actions :is(.coach-button, .coach-notes-button, .agenda-button) { width: var(--app-icon-button-size); height: var(--app-icon-button-size); padding: 0; justify-content: center; }
  .app-header-actions :is(.coach-button, .coach-notes-button, .agenda-button) .p-button-icon { margin: 0; }
}
.app-menu-chevron {
  margin-left: 0.5rem;
  font-size: 0.75rem;
}
.account-menu-button .p-button-label {
  flex: none;
}
@media (max-width: 575px) {
  .app-action-notices {
    width: auto;
    margin: 0.75rem;
  }
  .app-action-button {
    flex: 1;
    justify-content: center;
  }
  .mobile-none {
    display: none;
  }
  .p-datatable th, td {
    padding-left: 2px !important;
  }
  .account-menu-button .p-button-label {
    display: none;
  }
  .coach-notes-button {
    display: none;
  }
  .coach-button .p-button-label, .agenda-button .p-button-label {
    display: none;
  }
  .p-button.coach-button, .p-button.agenda-button {
    width: var(--app-icon-button-size);
    height: var(--app-icon-button-size);
    padding: 0;
    flex-shrink: 0;
    justify-content: center;
  }
  .p-button.coach-button .p-button-icon, .p-button.agenda-button .p-button-icon {
    font-size: 1rem;
    margin: 0;
  }
}
@media (min-width: 575px) {
  span.extra_info:before {
    content: '(';
  }
  span.extra_info:after {
    content: ')';
  }
}
span.perfect {
  color: green;
}
span.good {
  color: #8ce30f;
}
span.bad {
  color: red;
}
span.normal {
  color: blue;
}
span.fail {
  color: orange;
}
.p-panel-content:has(.p-datatable) {
  padding: 0 !important;
}
</style>
