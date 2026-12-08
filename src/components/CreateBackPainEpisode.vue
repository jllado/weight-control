<template>
  <CompactAction v-if="episode" :icon="button_icon" :aria-label="button_label" @click="create" />
  <Button v-else :icon="button_icon" :label="button_label" @click="create" />
  <BackPainEpisodeForm :initial_date="initial_date" :period="period" :episode="episode" :fixed_date="fixed_date" @onSave="save" @onClose="close_modal" v-model:show="display_modal" />
</template>

<script>
import {t as i18nText} from '../i18n/language.js';

import BackPainEpisodeForm from '@/components/BackPainEpisodeForm.vue';

export default {
  name: 'CreateBackPainEpisode',
  components: {BackPainEpisodeForm},
  emits: ['onSave'],
  props: {
    initial_date: Date,
    period: String,
    episode: Object,
    fixed_date: Boolean
  },
  computed: {
    button_icon() {
      return this.episode ? 'pi pi-pencil' : 'pi pi-plus';
    },
    button_label() {
      return this.episode ? i18nText('Edit') : i18nText('Add check-in');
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
    save(episode) {
      this.$emit('onSave', episode);
      this.close_modal();
    },
    close_modal() {
      this.display_modal = false;
    }
  }
};
</script>
