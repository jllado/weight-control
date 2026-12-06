<template>
  <div class="action-streak-bar" :class="'action-streak-bar--' + progressBand" role="progressbar"
    :aria-label="label" aria-valuemin="0" aria-valuemax="100" :aria-valuenow="value" :aria-valuetext="valueText">
    <span class="action-streak-fill" :style="{width: value + '%'}" />
    <strong class="action-streak-label">{{ value }}%</strong>
  </div>
</template>

<script>
export default {
  props: {value: {type: Number, required: true}, label: {type: String, required: true}, valueText: String},
  computed: {
    progressBand() {
      const percent = this.value;
      if (percent === 0) return 'empty';
      if (percent === 100) return 'emerald';
      return ['red', 'orange', 'amber', 'lime', 'green'][Math.floor(percent / 20)];
    }
  }
};
</script>

<style scoped>
.action-streak-bar { position: relative; display: grid; place-items: center; width: 100%; height: 30px; border-radius: 15px; background: #e8edef; color: #142b32; }
.action-streak-fill { position: absolute; inset: 0 auto 0 0; border-radius: inherit; background: var(--streak-color); }
.action-streak-label { position: relative; font-size: 1rem; font-variant-numeric: tabular-nums; }
.action-streak-bar--empty { --streak-color: transparent; }
.action-streak-bar--red { --streak-color: #cf4146; }
.action-streak-bar--orange { --streak-color: #ed792f; }
.action-streak-bar--amber { --streak-color: #efb332; }
.action-streak-bar--lime { --streak-color: #accc43; }
.action-streak-bar--green { --streak-color: #57a968; }
.action-streak-bar--emerald { --streak-color: #087451; color: white; }
</style>
