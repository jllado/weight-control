<template>
  <div v-if="visible" class="routine-notification-prompt">
    <div>
      <strong>{{ $t('Enable notifications') }}</strong>
      <div>{{ $t('Receive daily Mood and Back reminders, weekly Weight and Blood Pressure reminders, routine reminders, 15-minute pause reminders, and notifications when a new app update is available.') }}</div>
    </div>
    <div class="routine-notification-prompt-actions action-group">
      <Button :label="$t('Enable')" icon="pi pi-bell" class="p-button-sm" @click="enable" :loading="loading" :disabled="loading" />
      <Button :label="$t('Not now')" class="p-button-sm p-button-text p-button-secondary" @click="dismiss" :disabled="loading" />
    </div>
  </div>
</template>

<script>
import {t as i18nText} from '../i18n/language.js';

import pushNotificationService from '../services/PushNotificationService';

export default {
  data() {
    return {
      status: null,
      dismissed: pushNotificationService.isPromptDismissed(),
      loading: false
    }
  },
  computed: {
    visible() {
      return this.status?.config.enabled
          && this.status.supported
          && this.status.permission !== 'denied'
          && !this.status.enabled
          && !this.dismissed;
    }
  },
  async created() {
    try {
      this.status = await pushNotificationService.getStatus();
    } catch (e) {
      this.$log.error(e);
    }
  },
  methods: {
    async enable() {
      this.loading = true;
      try {
        this.status = await pushNotificationService.enable();
        if (this.status.enabled) {
          this.$toast.add({severity: 'success', summary: i18nText('Notifications enabled'), life: 3000});
        }
      } catch (e) {
        this.$log.error(e);
        this.$toast.add({severity: 'error', summary: i18nText('Notification failed'), detail: e, life: 3000});
      } finally {
        this.loading = false;
      }
    },
    dismiss() {
      pushNotificationService.dismissPrompt();
      this.dismissed = true;
    }
  }
}
</script>

<style scoped>
.routine-notification-prompt {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 1rem;
  margin: 1rem;
  padding: 1rem;
  border: 1px solid #b8d8ff;
  border-radius: 6px;
  background: #eef6ff;
}
.routine-notification-prompt-actions { max-width: 20rem; flex-shrink: 0; }
@media (max-width: 575px) {
  .routine-notification-prompt {
    align-items: stretch;
    flex-direction: column;
  }
}
</style>
