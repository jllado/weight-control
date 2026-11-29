<template>
  <Panel :header="labels.journal">
    <form @submit.prevent="save">
      <SaveFields :saving="saving">
        <label for="beta-reflection">{{ labels.prompt }}</label>
        <textarea id="beta-reflection" v-model="draft" class="p-inputtext p-component p-mt-2" rows="5" maxlength="4000" />
      </SaveFields>
      <p v-if="error" role="alert" class="p-error">{{ labels.saveFailed }}</p>
      <div class="action-group p-mt-2">
        <Button type="submit" icon="pi pi-check" :label="saving ? labels.saving : labels.save" :disabled="saving || !draft.trim() || draft.trim() === stored" :loading="saving" :aria-busy="saving" />
        <Button type="button" icon="chatgpt-icon" :pt="{icon: {'aria-hidden': true}}" :label="labels.preview" class="p-button-outlined" :disabled="saving" @click="preview" />
        <div v-if="stored" class="action-group action-group--compact">
          <CompactAction type="button" icon="pi pi-trash" :aria-label="labels.deleteReflection" destructive :disabled="saving" @click="dialog = 'delete'" />
        </div>
      </div>
    </form>
  </Panel>
  <Panel :header="labels.savedReflections" class="p-mt-3">
    <p v-if="!snapshot.reflections.length">{{ labels.noReflections }}</p>
    <ul v-else class="journal-history">
      <li v-for="entry in newestFirst" :key="entry.date">
        <Button :label="formatDate(entry.date)" class="p-button-text" @click="$emit('select-date', entry.date)" />
        <p>{{ entry.text }}</p>
      </li>
    </ul>
  </Panel>
  <Dialog appendTo="body" :visible="!!dialog" :modal="true" :header="dialog === 'delete' ? labels.deleteReflection : labels.handoff"
          :closable="false" :closeOnEscape="!saving" :style="{width: '35rem', maxWidth: 'calc(100% - 2rem)'}" @update:visible="closeDialog">
    <template v-if="dialog === 'preview'">
      <p>{{ labels.previewHelp }}</p>
      <textarea readonly rows="8" :aria-label="labels.preview" class="p-inputtext p-component" :value="previewText" />
      <p v-if="copyStatus" role="status">{{ labels[copyStatus] }}</p>
    </template>
    <p v-else>{{ labels.deleteReflectionQuestion }} {{ formatDate(snapshot.date) }}</p>
    <p v-if="deleteError" role="alert" class="p-error">{{ labels.deleteFailed }}</p>
    <template #footer>
      <div class="action-group">
        <template v-if="dialog === 'preview'">
          <Button icon="pi pi-copy" :label="labels.copy" @click="copy" />
          <a href="https://chatgpt.com/" target="_blank" rel="noopener noreferrer" class="p-button p-component p-button-outlined chat-link">{{ labels.openChat }}</a>
          <Button :label="labels.close" class="p-button-secondary" @click="closeDialog" />
        </template>
        <template v-else>
          <Button :label="saving ? labels.deleting : labels.delete" class="p-button-danger" :loading="saving" :disabled="saving" :aria-busy="saving" @click="remove" />
          <Button :label="labels.cancel" class="p-button-secondary" :disabled="saving" @click="closeDialog" />
        </template>
      </div>
    </template>
  </Dialog>
</template>
<script>
import {saveBetaReflection, deleteBetaReflection} from '@/services/BetaService';
import {displayDate, routineName} from './labels';

export default {
  props: {snapshot: {type: Object, required: true}, labels: {type: Object, required: true}, language: {type: String, required: true}, reload: {type: Function, required: true}},
  emits: ['select-date'],
  data() { return {draft: '', dialog: '', saving: false, error: false, deleteError: false, copyStatus: '', previewText: ''}; },
  computed: {
    stored() { return this.snapshot.reflections.find(entry => entry.date === this.snapshot.date)?.text || ''; },
    newestFirst() { return [...this.snapshot.reflections].reverse(); }
  },
  created() { this.draft = this.stored; },
  methods: {
    formatDate(date) { return displayDate(date, this.language); },
    async save() {
      this.saving = true;
      this.error = false;
      try { await saveBetaReflection(this.snapshot.date, this.draft.trim()); await this.reload(); }
      catch { this.error = true; }
      finally { this.saving = false; }
    },
    async remove() {
      this.saving = true;
      this.deleteError = false;
      try {
        await deleteBetaReflection(this.snapshot.date);
        this.draft = '';
        this.closeDialog();
        await this.reload();
      } catch { this.deleteError = true; }
      finally { this.saving = false; }
    },
    preview() {
      const day = this.snapshot.date;
      const lines = [this.labels.handoffPrompt, this.formatDate(day)];
      const checked = this.snapshot.checkIns.filter(entry => entry.date === day).map(entry => this.snapshot.routines.find(routine => routine.key === entry.key)).filter(Boolean);
      if (checked.length) lines.push(this.labels.checkIns + ' · ' + checked.map(routine => routineName(routine, this.labels)).join(', '));
      const weight = this.snapshot.weightHistory.find(entry => entry.date === day);
      if (weight) lines.push(this.labels.weight + ' · ' + weight.weight.toLocaleString(this.language) + ' kg');
      if (this.draft.trim()) lines.push(this.labels.reflection + '\n' + this.draft.trim());
      this.previewText = lines.join('\n\n');
      this.copyStatus = '';
      this.dialog = 'preview';
    },
    async copy() {
      try { await navigator.clipboard.writeText(this.previewText); this.copyStatus = 'copied'; }
      catch { this.copyStatus = 'copyFailed'; }
    },
    closeDialog() { this.dialog = ''; this.deleteError = false; this.previewText = ''; this.copyStatus = ''; }
  }
};
</script>
<style scoped>
textarea { width: 100%; resize: vertical; }
.journal-history { padding: 0; margin: 0; list-style: none; }
.journal-history li + li { border-top: 1px solid #ddd; }
.journal-history p { white-space: pre-wrap; overflow-wrap: anywhere; }
.chat-link { justify-content: center; text-decoration: none; }
</style>
