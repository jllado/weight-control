<template>
  <div ref="list" class="action-attempt-list" role="group" tabindex="-1" :aria-label="$t(view === 'ACTIVE' ? 'Active' : 'History')">
    <p v-if="loading" role="status">{{ $t('Loading actions…') }}</p>
    <Message v-if="error" severity="error" :closable="false">{{ error }} <Button :label="$t('Retry')" class="p-button-text" @click="load()" /></Message>
    <template v-if="!loading">
      <slot v-if="!attempts.length && !error" name="empty" />
      <ActionCard v-for="attempt in visibleAttempts" :key="attempt.id" :attempt="attempt" :date="date" :compact="compact" :readOnly="readOnly"
        :refresh="(completed, moveFocus) => refresh(attempt.id, completed, moveFocus)" @busy="setBusy(attempt.id, $event)" @edit="$emit('edit', $event)" @restart="$emit('restart', $event)" />
    </template>
  </div>
</template>

<script>
import ActionCard from './ActionCard.vue';
import actionService from '../services/ActionService';

export default {
  components: {ActionCard},
  props: {date: {type: String, required: true}, view: {type: String, default: 'ACTIVE'}, compact: Boolean, readOnly: Boolean, limit: Number, dayCompleted: Boolean},
  emits: ['loaded', 'edit', 'restart'],
  data() { return {attempts: [], loading: true, error: null, generation: 0, busyIds: new Set()}; },
  computed: {visibleAttempts() { return this.attempts.slice(0, this.limit); }},
  watch: {dayCompleted() { this.load(); }},
  mounted() { this.$emit('loaded', []); this.load(); },
  beforeUnmount() { this.generation++; },
  methods: {
    setBusy(id, busy) { if (busy) this.busyIds.add(id); else this.busyIds.delete(id); },
    setAttempts(attempts) { this.attempts = attempts; this.$emit('loaded', attempts); },
    async load() {
      const generation = ++this.generation;
      this.error = null;
      try {
        const rows = await actionService.list(this.date, this.view);
        if (generation !== this.generation) return;
        // A sibling refresh can arrive while a different card is saving or celebrating.
        this.attempts.forEach((row, index) => {
          if (!this.busyIds.has(row.id)) return;
          const returned = rows.findIndex(item => item.id === row.id);
          if (returned >= 0) rows.splice(returned, 1);
          rows.splice(index, 0, row);
        });
        this.setAttempts(rows);
      } catch (error) { if (generation === this.generation) this.error = error.message; }
      finally { if (generation === this.generation) this.loading = false; }
    },
    async refresh(id, completed, moveFocus) {
      this.busyIds.delete(id);
      if (completed) {
        const index = this.visibleAttempts.findIndex(row => row.id === id);
        this.setAttempts(this.attempts.filter(row => row.id !== id));
        if (moveFocus) {
          await this.$nextTick();
          if (!this.$refs.list) return;
          const headings = this.$refs.list.querySelectorAll('h3');
          (headings[Math.min(index, headings.length - 1)] || this.$refs.list).focus();
        }
      }
      await this.load();
    }
  }
};
</script>
