<template>
  <RatingDetails v-if="meal.ratingExplanation" :title="$t('Meal rating')" :label="$t('{0} rating details: {1}', meal.label(), scoreLabel)">
    <template #score>{{ scoreLabel }}</template>
    <p><strong>{{ meal.label() }} · {{ meal.dateFormat }} · {{ scoreLabel }}</strong></p>
    <p v-for="(line, index) in meal.ratingExplanation.split('\n')" :key="index">{{ line }}</p>
  </RatingDetails>
  <span v-else>{{ meal.rating === null ? (emptyLabel ?? $t('Not rated')) : scoreLabel }}</span>
</template>

<script>
import {t as i18nText} from '../i18n/language.js';

import RatingDetails from './RatingDetails.vue';

export default {
  components: {RatingDetails},
  props: {meal: {type: Object, required: true}, emptyLabel: String},
  computed: {
    scoreLabel() { return this.meal.rating === null ? i18nText('Not rated') : `${this.meal.rating}/10`; }
  }
};
</script>
