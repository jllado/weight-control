<template>
  <Dialog id="mood-form" appendTo="body" :header="$t('Mood')" v-model:visible="display_modal" :closeOnEscape="false" :closable="false" :modal="true" data-toggle="validator" ref="form">
    <SaveFields :saving="saving">
    <br>
    <div v-if="!fixed_date" class="p-flex-row p-pb-5">
      <span class="p-float-label">
        <Calendar v-model="vv.date.$model" dateFormat="dd/mm/yy" appendTo="body" :maxDate="max_date" />
        <label>{{ $t('Date') }}</label>
      </span>
      <span class="error">{{ vv.date?.$errors[0]?.$message }}</span>
    </div>
    <div class="p-flex-row p-pb-5">
      <label for="period" class="p-d-block p-mb-2">{{ $t('Period') }}</label>
      <Dropdown id="period" v-model="vv.period.$model" :options="mood_period_options" optionLabel="label" optionValue="value" :placeholder="$t('Select period')" :disabled="!!period" class="entry-dropdown" />
      <span class="error">{{ vv.period?.$errors[0]?.$message }}</span>
    </div>
    <div class="p-flex-row p-pb-5">
      <label for="value" class="p-d-block p-mb-2">{{ $t('Mood') }}</label>
      <Dropdown id="value" v-model="vv.value.$model" :options="mood_options" optionLabel="label" optionValue="value" :placeholder="$t('Select mood')" class="entry-dropdown" />
      <span class="error">{{ vv.value?.$errors[0]?.$message }}</span>
    </div>
    <div class="p-flex-row p-pb-5">
      <span class="p-float-label">
        <InputText id="note" v-model="vv.note.$model" maxlength="500" />
        <label for="note">{{ $t('Note') }}</label>
      </span>
      <span class="error">{{ vv.note?.$errors[0]?.$message }}</span>
    </div>
    </SaveFields>
    <template #footer>
      <div class="action-group"><Button :label="saving ? $t('Saving…') : $t('Save')" :loading="saving" :aria-busy="saving" icon="pi pi-check" @click="save" :disabled="saving" />
      <Button :label="$t('Cancel')" :disabled="saving" icon="pi pi-times" @click="close_modal" class="p-button-secondary" />
    </div></template>
  </Dialog>
</template>

<script>
import {t as i18nText} from '../i18n/language.js';

import service from '../services/MoodService';
import { reactive, toRef } from "vue";
import { useVuelidate } from "@vuelidate/core";
import { maxLength, required } from "@vuelidate/validators";
import Mood, {getMoodOptions, getMoodPeriodOptions} from "@/model/Mood";

function getCurrentMoodPeriod() {
  const hour = new Date().getHours();
  if (hour < 12) {
    return 'MORNING';
  }
  if (hour < 18) {
    return 'MIDDAY';
  }
  return 'EVENING';
}

export default {
  name: "MoodForm",
  emits: ["onSave", "onClose"],
  props: {
    show: Boolean,
    mood: Object,
    initial_date: Date,
    period: String,
    fixed_date: Boolean
  },
  data() {
    const fform = reactive({
      date: this.initial_date || new Date(),
      period: this.period || getCurrentMoodPeriod(),
      value: null,
      note: ''
    });
    const rules = {
      date: { required },
      period: { required },
      value: { required },
      note: { maxLength: maxLength(500) }
    };
    const vv = useVuelidate(rules, {
      date: toRef(fform, "date"),
      period: toRef(fform, "period"),
      value: toRef(fform, "value"),
      note: toRef(fform, "note")
    });
    return {
      vv,
      saving: false,
      fform,
      mood_period_options: getMoodPeriodOptions(),
      display_modal: this.show,
      max_date: new Date()
    }
  },
  computed: {
    mood_options() { return getMoodOptions(); }
  },
  watch: {
    show(value) {
      this.display_modal = value;
      if (value) {
        this.load_form();
      }
    },
    mood() {
      if (this.display_modal) {
        this.load_form();
      }
    },
    initial_date() {
      if (this.display_modal && !this.mood) {
        this.load_form();
      }
    },
    period() {
      if (this.display_modal) {
        this.load_form();
      }
    }
  },
  methods: {
    load_form() {
      if (this.mood) {
        this.vv.date.$model = this.mood.date;
        this.vv.period.$model = this.period || this.mood.period;
        this.vv.value.$model = this.mood.value;
        this.vv.note.$model = this.mood.note;
        return;
      }
      this.vv.date.$model = this.initial_date || new Date();
      this.vv.period.$model = this.period || getCurrentMoodPeriod();
      this.vv.value.$model = null;
      this.vv.note.$model = '';
    },
    clear() {
      this.vv.date.$model = this.initial_date || new Date();
      this.vv.period.$model = this.period || getCurrentMoodPeriod();
      this.vv.value.$model = null;
      this.vv.note.$model = '';
      this.vv.$reset();
    },
    async save() {
      if (this.saving) return;
      this.saving = true;
      try {
        this.vv.$touch();
        if (this.vv.$invalid) {
          return;
        }
        let mood = new Mood();
        mood.id = this.mood ? this.mood.id : null;
        mood.date = this.vv.date.$model;
        mood.period = this.vv.period.$model;
        mood.value = this.vv.value.$model;
        mood.note = this.vv.note.$model || null;
        await service.save(mood.toObject())
            .then(() => {
              this.$emit('onSave');
              this.$toast.add({severity:'success', summary: i18nText('Mood saved'), life: 3000});
              this.close_modal();
            })
            .catch(e => {
              this.handle_error(e)
            });
      } finally {
        this.saving = false;
      }
    },
    close_modal() {
      this.clear();
      this.$emit('onClose');
    },
    handle_error(e) {
      this.$log.error(e);
      this.$toast.add({severity:'error', summary: i18nText('Failed'), detail: e, life: 3000});
    }
  }
}
</script>

<style scoped>
.entry-dropdown {
  width: 100%;
}
</style>
