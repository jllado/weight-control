<template>
  <RatingDetails :title="$t('Training day assessment')" :label="$t('Training day assessment, {0}: goal {1}, demand {2}', date, assessment.goalAlignmentScore, assessment.estimatedTrainingDemandScore)">
    <template #score>
      <template v-if="compact">{{ $t('Goal') }} {{ assessment.goalAlignmentScore }} {{ $t('· Demand') }} {{ assessment.estimatedTrainingDemandScore }}</template>
      <template v-else>{{ $t('Goal alignment:') }} <strong>{{ assessment.goalAlignmentScore }}/10</strong> {{ $t('· Training demand:') }} <strong>{{ assessment.estimatedTrainingDemandScore }}/10</strong></template>
    </template>
    <p><strong>{{ $t('Training day:') }}</strong> {{ date }}</p>
    <p><strong>{{ $t('Goal:') }}</strong> {{ assessment.goalSnapshot }}</p>
    <p><strong>{{ $t('Goal alignment:') }}</strong> {{ assessment.goalAlignmentScore }}/10</p>
    <p><strong>{{ $t('Estimated training demand:') }}</strong> {{ assessment.estimatedTrainingDemandScore }}/10</p>
    <p><strong>{{ assessment.automatic ? $t('Plan alignment') : $t('Rationale') }}:</strong> {{ assessment.rationale }}</p>
    <p><strong>{{ assessment.automatic ? $t('Recorded training') : $t('Strength') }}:</strong> {{ assessment.strength }}</p>
    <p><strong>{{ assessment.automatic ? $t('Prior comparison') : $t('Improvement') }}:</strong> {{ assessment.improvement }}</p>
    <p><strong>{{ $t('Next workout:') }}</strong> {{ assessment.nextWorkoutAction }}</p>
  </RatingDetails>
</template>

<script>
import RatingDetails from './RatingDetails.vue';

export default {
  components: {RatingDetails},
  props: {assessment: {type: Object, required: true}, date: {type: String, required: true}, compact: Boolean}
};
</script>
