<template>
  <Panel :header="$t('Notifications')" class="p-mt-3">
    <p>{{ timeZone }}</p>
    <div v-if="reminderSettings" class="daily-reminder-settings">
      <SaveFields :saving="savingReminderSettings">
      <h3>{{ $t('Daily check-in schedule') }}</h3>
      <p>{{ $t('A separate Mood and Back reminder is sent at each time.') }}</p>
      <div class="daily-reminder-times">
        <div v-for="period in reminderPeriods" :key="period.key" class="daily-reminder-time">
          <label :for="`${period.key}-reminder-time`">{{ period.label }}</label>
          <Calendar :disabled="savingReminderSettings" :inputId="`${period.key}-reminder-time`" v-model="reminderTimes[period.key]" :timeOnly="true" hourFormat="24" :stepMinute="5" :manualInput="false" showIcon />
        </div>
      </div>
      <h3>{{ $t('Weekly measurement schedule') }}</h3>
      <p>{{ $t('Changes apply to future reminders.') }}</p>
      <div class="weekly-reminder-times">
        <p>{{ $t('Weight and blood-pressure reminders are managed in their weekly routines under Routines.') }}</p>
      </div>
      </SaveFields>
      <Button :label="savingReminderSettings ? $t('Saving…') : $t('Save reminder schedule')" icon="pi pi-check" @click="saveReminderSettings" :loading="savingReminderSettings" :aria-busy="savingReminderSettings" :disabled="savingReminderSettings" />
    </div>
    <Message v-if="status && !status.config.enabled" severity="warn" :closable="false">{{ $t('Notifications are not configured for this environment.') }}</Message>
    <Message v-else-if="status && !status.supported" severity="warn" :closable="false">Push notifications are not available in this browser. On iPhone or iPad, add Weight Control to the Home Screen first.</Message>
    <Message v-else-if="status && status.permission === 'denied'" severity="warn" :closable="false">{{ $t('Notifications are blocked. Allow them in your browser settings to enable notifications.') }}</Message>
    <Message v-else-if="status && status.enabled" severity="success" :closable="false">{{ $t('Notifications are enabled on this device.') }}</Message>
    <Message v-else-if="status" severity="info" :closable="false">{{ $t('Notifications are disabled on this device.') }}</Message>
    <div v-if="status && status.config.enabled && status.supported" class="notification-actions action-group">
      <Button v-if="!status.enabled" :label="$t('Enable on this device')" icon="pi pi-bell" @click="enable" :loading="loading" :disabled="(loading) || (status.permission === 'denied')" />
      <template v-else>
        <Button :label="$t('Send test notification')" icon="pi pi-send" class="p-button-outlined" @click="sendTest" :loading="loading" :disabled="loading" />
        <Button :label="$t('Disable on this device')" icon="pi pi-bell-slash" class="p-button-outlined p-button-warning" @click="disable" :loading="loading" :disabled="loading" />
      </template>
    </div>
  </Panel>
</template>

<script>
import {t as i18nText} from '../i18n/language.js';

import pushNotificationService from '../services/PushNotificationService';

export default {
  data() {
    return {
      status: null,
      loading: false,
      reminderSettings: null,
      reminderTimes: {morning: null, midday: null, evening: null, weight: null, bloodPressure: null},
      reminderDays: {weight: null, bloodPressure: null},
      reminderPeriods: [
        {key: 'morning', get label() { return i18nText('Morning'); }},
        {key: 'midday', get label() { return i18nText('Midday'); }},
        {key: 'evening', get label() { return i18nText('Evening'); }}
      ],
      savingReminderSettings: false
    }
  },
  computed: {
    timeZone() {
      return this.status?.config.timeZone || 'Europe/Madrid';
    }
  },
  async created() {
    await this.loadStatus();
    await this.loadReminderSettings();
  },
  methods: {
    async loadStatus() {
      try {
        this.status = await pushNotificationService.getStatus();
      } catch (e) {
        this.handleError(e);
      }
    },
    async loadReminderSettings() {
      try {
        this.reminderSettings = await pushNotificationService.getReminderSettings();
        this.reminderTimes.morning = this.parseTime(this.reminderSettings.morningTime);
        this.reminderTimes.midday = this.parseTime(this.reminderSettings.middayTime);
        this.reminderTimes.evening = this.parseTime(this.reminderSettings.eveningTime);
        this.reminderTimes.weight = this.parseTime(this.reminderSettings.weightTime);
        this.reminderTimes.bloodPressure = this.parseTime(this.reminderSettings.bloodPressureTime);
        this.reminderDays.weight = this.reminderSettings.weightDay;
        this.reminderDays.bloodPressure = this.reminderSettings.bloodPressureDay;
      } catch (e) {
        this.handleError(e);
      }
    },
    async saveReminderSettings() {
      const settings = {
        morningTime: this.serializeTime(this.reminderTimes.morning),
        middayTime: this.serializeTime(this.reminderTimes.midday),
        eveningTime: this.serializeTime(this.reminderTimes.evening),
        weightTime: this.serializeTime(this.reminderTimes.weight),
        bloodPressureTime: this.serializeTime(this.reminderTimes.bloodPressure),
        weightDay: this.reminderDays.weight,
        bloodPressureDay: this.reminderDays.bloodPressure
      };
      if (!(settings.morningTime < settings.middayTime && settings.middayTime < settings.eveningTime)) {
        this.$toast.add({severity: 'error', summary: i18nText('Invalid reminder times'), detail: i18nText('Use chronological morning, midday, and evening times.'), life: 3000});
        return;
      }
      this.savingReminderSettings = true;
      try {
        this.reminderSettings = await pushNotificationService.saveReminderSettings(settings);
        this.$toast.add({severity: 'success', summary: i18nText('Reminder schedule saved'), life: 3000});
      } catch (e) {
        this.handleError(e);
      } finally {
        this.savingReminderSettings = false;
      }
    },
    parseTime(value) {
      const [hours, minutes] = value.split(':').map(Number);
      const time = new Date();
      time.setHours(hours, minutes, 0, 0);
      return time;
    },
    serializeTime(value) {
      return `${String(value.getHours()).padStart(2, '0')}:${String(value.getMinutes()).padStart(2, '0')}`;
    },
    async enable() {
      this.loading = true;
      try {
        this.status = await pushNotificationService.enable();
        if (this.status.enabled) {
          this.$toast.add({severity: 'success', summary: i18nText('Notifications enabled'), life: 3000});
        }
      } catch (e) {
        this.handleError(e);
      } finally {
        this.loading = false;
      }
    },
    async disable() {
      this.loading = true;
      try {
        this.status = await pushNotificationService.disable();
        this.$toast.add({severity: 'success', summary: i18nText('Notifications disabled'), life: 3000});
      } catch (e) {
        this.handleError(e);
      } finally {
        this.loading = false;
      }
    },
    async sendTest() {
      this.loading = true;
      try {
        await pushNotificationService.sendTest();
        this.$toast.add({severity: 'success', summary: i18nText('Test notification sent'), life: 3000});
      } catch (e) {
        this.handleError(e);
      } finally {
        this.loading = false;
      }
    },
    handleError(e) {
      this.$log.error(e);
      this.$toast.add({severity: 'error', summary: i18nText('Notification failed'), detail: e, life: 3000});
    }
  }
}
</script>

<style scoped>
.notification-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 0.5rem;
  margin-top: 1rem;
}
.daily-reminder-settings {
  margin-bottom: 1.5rem;
}
.weekly-reminder-times {display: grid; gap: 1rem; margin-bottom: 1rem;}
.daily-reminder-times {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 1rem;
  margin-bottom: 1rem;
}
.daily-reminder-time {
  display: flex;
  flex-direction: column;
  gap: 0.35rem;
}
@media (max-width: 640px) {
  .daily-reminder-times {
    grid-template-columns: 1fr;
  }
}
</style>
