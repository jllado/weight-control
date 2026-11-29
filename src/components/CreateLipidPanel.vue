<template>
  <CompactAction v-if="lipid_panel" :icon="button_icon" :aria-label="button_label" @click="create" />
  <Button v-else :icon="button_icon" :label="button_label" @click="create" />
  <LipidPanelForm :lipid_panel="lipid_panel" @onSave="save" @onClose="close_modal" v-model:show="display_modal" />
</template>

<script>
import {t as i18nText} from '../i18n/language.js';

import LipidPanelForm from '@/components/LipidPanelForm.vue';

export default {
  name: 'CreateLipidPanel',
  components: {LipidPanelForm},
  emits: ['onSave'],
  props: {
    lipid_panel: Object
  },
  computed: {
    button_icon() {
      return this.lipid_panel ? 'pi pi-pencil' : 'pi pi-plus';
    },
    button_label() {
      return this.lipid_panel ? i18nText('Edit') : i18nText('New');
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
};
</script>
