<template>
  <Panel :header="labels.privacy">
    <p>{{ labels.exportHelp }}</p>
    <ActionButton :label="labels.export" icon="pi pi-download" :action="download" :busyLabel="labels.exporting" />
    <p v-if="exportError" role="alert" class="p-error">{{ labels.exportFailed }}</p>
    <p>{{ labels.closeHelp }}</p>
    <Button :label="labels.closeAccount" icon="pi pi-trash" class="p-button-outlined p-button-danger" @click="confirm = true" />
    <Dialog appendTo="body" v-model:visible="confirm" :modal="true" :header="labels.closeQuestion" :closable="!saving"
            :closeOnEscape="!saving" :style="{width: '29rem', maxWidth: 'calc(100% - 2rem)'}" @hide="closeError = false">
      <p>{{ labels.closeHelp }}</p>
      <p v-if="closeError" role="alert" class="p-error">{{ labels.closeFailed }}</p>
      <template #footer>
        <div class="action-group">
          <Button :label="saving ? labels.closing : labels.closeAccount" class="p-button-danger" :loading="saving" :disabled="saving" :aria-busy="saving" @click="closeAccount" />
          <Button :label="labels.cancel" class="p-button-secondary" :disabled="saving" @click="confirm = false" />
        </div>
      </template>
    </Dialog>
  </Panel>
</template>
<script>
import {closeBetaAccount, exportBetaAccount} from '@/services/BetaService';

export default {
  props: {labels: {type: Object, required: true}},
  emits: ['account-closed'],
  data() { return {confirm: false, saving: false, exportError: false, closeError: false}; },
  methods: {
    async download() {
      this.exportError = false;
      try {
        const records = await exportBetaAccount();
        const url = URL.createObjectURL(new Blob([JSON.stringify(records, null, 2)], {type: 'application/json'}));
        const link = document.createElement('a');
        link.href = url;
        link.download = 'harmonovo.json';
        link.click();
        setTimeout(() => URL.revokeObjectURL(url), 1000);
      } catch { this.exportError = true; }
    },
    async closeAccount() {
      this.saving = true;
      this.closeError = false;
      try {
        await closeBetaAccount();
        this.confirm = false;
        this.$emit('account-closed');
      } catch { this.closeError = true; }
      finally { this.saving = false; }
    }
  }
};
</script>
