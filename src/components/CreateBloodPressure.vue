<template>
  <CompactAction v-if="blood_pressure" :icon="button_icon" :aria-label="button_label" @click="create" />
  <Button v-else :icon="button_icon" :label="button_label" @click="create" />
  <BloodPressureForm :initial_date="initial_date" :blood_pressure="blood_pressure" :fixed_date="fixed_date" @onSave="save" @onClose="close_modal" v-model:show="display_modal" />
</template>

<script>
import {t as i18nText} from '../i18n/language.js';

import BloodPressureForm from "@/components/BloodPressureForm.vue";

export default {
  name: "CreateWeight",
  components: {BloodPressureForm},
  emits: ["onSave"],
  props: {
    initial_date: Date,
    blood_pressure: Object,
    fixed_date: Boolean
  },
  computed: {
    button_icon() {
      return this.blood_pressure ? 'pi pi-pencil' : 'pi pi-plus';
    },
    button_label() {
      return this.blood_pressure ? i18nText('Edit') : i18nText('New');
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
