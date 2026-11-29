<template>
  <Panel :header="$t('Weekly email summary')" class="p-mt-3">
    <p>{{ $t('Progress summary:') }} {{ progressRange }}.</p>
    <p v-if="config">{{ $t('Emailed every') }} {{ deliverySchedule }}<span v-if="config.recipientEmail">{{ ' ' + $t('to') }} {{ config.recipientEmail }}</span>.</p>
    <div v-if="config && config.canSend" class="weekly-summary-schedule">
      <SaveFields :saving="saving">
        <WeeklyReminderFields idPrefix="weekly-summary-delivery" :label="$t('Delivery')" v-model:day="deliveryDay" v-model:time="deliveryTime" :disabled="saving" />
        <p>{{ $t('Times use') }} {{ config.timeZone }}{{ $t('. Changes apply to future emails; saved summaries stay unchanged.') }}</p>
        <h3 class="weekly-summary-reminder-heading">{{ $t('Weekly summary reminder') }}</h3>
        <div class="weekly-summary-reminder-toggle">
          <Checkbox inputId="weekly-summary-reminder-enabled" v-model="reminderEnabled" :binary="true" :disabled="saving" />
          <label for="weekly-summary-reminder-enabled">{{ $t('Remind me to create the weekly summary') }}</label>
        </div>
        <WeeklyReminderFields idPrefix="weekly-summary-reminder" :label="$t('Reminder')" v-model:day="reminderDay" v-model:time="reminderTime" :disabled="saving" />
        <p v-if="config.reminderEnabled">{{ $t('Reminder every') }} {{ reminderSchedule }} {{ $t('for the latest eligible week without a saved summary.') }}</p>
        <p v-else>{{ $t('No weekly summary reminder is scheduled.') }}</p>
      </SaveFields>
      <ActionButton :label="$t('Save schedules')" icon="pi pi-check" :action="saveSchedule" :loading="saving" :disabled="sending" />
    </div>
    <Message v-if="config && !config.enabled" severity="warn" :closable="false">{{ $t('Weekly email summaries are not configured for this environment.') }}</Message>
    <Message v-else-if="sent" severity="success" :closable="false">{{ $t('The weekly summary was sent.') }}</Message>
    <div class="weekly-summary-actions action-group">
      <Button v-if="config && config.enabled && config.canSend" :label="$t('Send weekly summary now')" icon="pi pi-send" class="p-button-outlined" @click="send" :loading="sending" :disabled="sending || saving" />
      <RouterLink to="/weekly-summaries" class="p-button p-component p-button-outlined"><span class="p-button-label">{{ $t('View weekly summaries') }}</span></RouterLink>
    </div>
  </Panel>
</template>

<script>
import {t as i18nText} from '../i18n/language.js';

import {planningWeek, weekdayRange} from '../model/PlanningWeek';
import weeklySummaryService from '../services/WeeklySummaryService';
import WeeklyReminderFields from './WeeklyReminderFields.vue';

export default {
  components: {WeeklyReminderFields},
  props: {today: {type: String, required: true}},
  data() {
    return {
      config: null,
      deliveryDay: null,
      deliveryTime: null,
      reminderEnabled: true,
      reminderDay: null,
      reminderTime: null,
      saving: false,
      sending: false,
      sent: false
    }
  },
  computed: {
    progressRange() {
      const week = planningWeek(this.today);
      return weekdayRange(week.start, week.end) + (week.transition ? i18nText(' (short transition)') : '');
    },
    deliverySchedule() {
      const day = this.config.deliveryDay.charAt(0) + this.config.deliveryDay.slice(1).toLowerCase();
      return i18nText('{0} at {1}', i18nText(day), this.config.deliveryTime.slice(0, 5) + ' ' + this.config.timeZone);
    },
    reminderSchedule() {
      const day = this.config.reminderDay.charAt(0) + this.config.reminderDay.slice(1).toLowerCase();
      return i18nText('{0} at {1}', i18nText(day), this.config.reminderTime.slice(0, 5) + ' ' + this.config.timeZone);
    }
  },
  async created() {
    try {
      this.config = await weeklySummaryService.getConfig();
      this.deliveryDay = this.config.deliveryDay;
      const [hours, minutes] = this.config.deliveryTime.split(':').map(Number);
      this.deliveryTime = new Date();
      this.deliveryTime.setHours(hours, minutes, 0, 0);
      this.reminderEnabled = this.config.reminderEnabled;
      this.reminderDay = this.config.reminderDay;
      const [reminderHours, reminderMinutes] = this.config.reminderTime.split(':').map(Number);
      this.reminderTime = new Date();
      this.reminderTime.setHours(reminderHours, reminderMinutes, 0, 0);
    } catch (e) {
      this.handleError(e);
    }
  },
  methods: {
    async saveSchedule() {
      this.saving = true;
      try {
        const deliveryTime = `${String(this.deliveryTime.getHours()).padStart(2, '0')}:${String(this.deliveryTime.getMinutes()).padStart(2, '0')}`;
        const reminderTime = `${String(this.reminderTime.getHours()).padStart(2, '0')}:${String(this.reminderTime.getMinutes()).padStart(2, '0')}`;
        this.config = await weeklySummaryService.saveConfig({
          deliveryDay: this.deliveryDay,
          deliveryTime,
          reminderEnabled: this.reminderEnabled,
          reminderDay: this.reminderDay,
          reminderTime
        });
        this.$toast.add({severity: 'success', summary: i18nText('Weekly schedules saved'), life: 3000});
      } catch (e) {
        this.handleError(e);
      } finally {
        this.saving = false;
      }
    },
    async send() {
      this.sending = true;
      this.sent = false;
      try {
        await weeklySummaryService.send();
        this.sent = true;
        this.$toast.add({severity: 'success', summary: i18nText('Weekly summary sent'), life: 3000});
      } catch (e) {
        this.handleError(e);
      } finally {
        this.sending = false;
      }
    },
    handleError(e) {
      this.$log.error(e);
      this.$toast.add({severity: 'error', summary: i18nText('Weekly summary failed'), detail: e.message, life: 3000});
    }
  }
}
</script>

<style scoped>
.weekly-summary-actions { margin-top: 0.5rem; }
.weekly-summary-schedule {margin-bottom: 1rem;}
.weekly-summary-reminder-heading {margin: 1.25rem 0 0.5rem; font-size: 1rem;}
.weekly-summary-reminder-toggle {display: flex; align-items: flex-start; gap: 0.5rem; margin-bottom: 1rem;}
</style>
