<template>
  <CompactAction v-if="mood" :icon="button_icon" :aria-label="button_label" @click="create" />
  <Button v-else :icon="button_icon" :label="button_label" @click="create" />
  <MoodForm :initial_date="initial_date" :period="period" :mood="mood" :fixed_date="fixed_date" @onSave="save" @onClose="close_modal" v-model:show="display_modal" />
</template>

<script>
import {t as i18nText} from '../i18n/language.js';

import MoodForm from "@/components/MoodForm.vue";

export default {
  name: "CreateMood",
  components: {MoodForm},
  emits: ["onSave"],
  props: {
    initial_date: Date,
    period: String,
    mood: Object,
    fixed_date: Boolean
  },
  computed: {
    button_icon() {
      return this.mood ? 'pi pi-pencil' : 'pi pi-plus';
    },
    button_label() {
      return this.mood ? i18nText('Edit') : i18nText('New');
    }
  },
  data() {
    return {
      display_modal: false
    }
  },
  methods: {
    create() {
      this.display_modal = true;
    },
    save() {
      this.$emit('onSave');
      this.close_modal();
    },
    close_modal() {
      this.display_modal = false;
    }
  }
}
</script>
