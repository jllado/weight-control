<template>
  <CompactAction v-if="workout" :icon="button_icon" :aria-label="button_label" @click="create" />
  <Button v-else :icon="button_icon" :label="button_label" @click="create" />
  <WorkoutForm v-if="display_modal" :initial_date="initial_date" :workout="workout" :workouts="workouts" :fixed_date="fixed_date" @onSave="save" @onClose="close_modal" v-model:show="display_modal" />
</template>

<script>
import {t as i18nText} from '../i18n/language.js';

import WorkoutForm from "@/components/WorkoutForm.vue";

export default {
  name: "CreateWorkout",
  components: {WorkoutForm},
  emits: ["onSave"],
  props: {
    initial_date: Date,
    label: String,
    workout: Object,
    fixed_date: Boolean,
    workouts: {
      type: Array,
      default: () => []
    }
  },
  computed: {
    button_icon() {
      return this.workout ? 'pi pi-pencil' : 'pi pi-plus';
    },
    button_label() {
      return this.label || (this.workout ? i18nText('Edit') : i18nText('New'));
    }
  },
  data() {
    return {
      display_modal: false
    };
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
