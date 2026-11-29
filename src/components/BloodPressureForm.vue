<template>
  <Dialog id="blood-pressure-form" appendTo="body" :header="$t('Blood Pressure')" v-model:visible="display_modal" :closeOnEscape="false" :closable="false" :modal="true" data-toggle="validator" ref="form">
    <SaveFields :saving="saving">
    <br>
    <div v-if="!fixed_date" class="p-flex-row p-pb-5">
        <span class="p-float-label">
            <Calendar v-model="vv.date.$model" dateFormat="dd/mm/yy" appendTo="body" :showTime="true" />
            <label>{{ $t('Date') }}</label>
        </span>
      <span class="error">{{ vv.date?.$errors[0]?.$message }}</span>
    </div>
    <div class="p-flex-row p-pb-5">
        <span class="p-float-label">
            <InputNumber :locale="$displayLocale()" id="upper" v-model="vv.upper.$model" mode="decimal" :minFractionDigits="0" :maxFractionDigits="0" />
            <label for="upper">{{ $t('Upper') }}</label>
            mm Hg
        </span>
      <span class="error">{{ vv.upper?.$errors[0]?.$message }}</span>
    </div>
    <div class="p-flex-row p-pb-5">
        <span class="p-float-label">
            <InputNumber :locale="$displayLocale()" id="lower" v-model="vv.lower.$model" mode="decimal" :minFractionDigits="0" :maxFractionDigits="0" />
            <label for="lower">{{ $t('Lower') }}</label>
            mm Hg
        </span>
      <span class="error">{{ vv.lower?.$errors[0]?.$message }}</span>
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

import service from '../services/BloodPressureService';
import { reactive, toRef } from "vue";
import { useVuelidate } from "@vuelidate/core";
import { required } from "@vuelidate/validators";
import { userState } from '../state';
import BloodPressure from "@/model/BloodPressure";

export default {
  name: "BloodPressureForm",
  emits: ["onSave", "onClose"],
  props: {
    show: Boolean,
    blood_pressure: Object,
    initial_date: Date,
    fixed_date: Boolean
  },
  data() {
    const fform = reactive({
      date: this.initial_date || new Date(),
      upper: null,
      lower: null,
    });
    const rules = {
      date: {},
      upper: { required },
      lower: { required }
    };
    const vv = useVuelidate(rules, {
      date: toRef(fform, "date"),
      upper: toRef(fform, "upper"),
      lower: toRef(fform, "lower")
    });
    return {
      vv,
      saving: false,
      fform,
      state: userState(),
      display_modal: this.show
    }
  },
  watch: {
    show(value) {
      this.display_modal = value;
      if (value) {
        this.load_form();
      }
    },
    blood_pressure() {
      if (this.display_modal) {
        this.load_form();
      }
    },
    initial_date() {
      if (this.display_modal && !this.blood_pressure) {
        this.load_form();
      }
    }
  },
  methods: {
    load_form() {
      if (this.blood_pressure) {
        this.vv.date.$model = this.blood_pressure.date;
        this.vv.upper.$model = this.blood_pressure.upper;
        this.vv.lower.$model = this.blood_pressure.lower;
        return;
      }
      this.clear();
    },
    clear() {
      this.vv.date.$model = this.initial_date || new Date();
      this.vv.upper.$model = null;
      this.vv.lower.$model = null;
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
        let blood_pressure_id = this.blood_pressure ? this.blood_pressure.id : null;
        let user = this.state.user.mail;
        await service.save(build_blood_pressure(this.vv, blood_pressure_id, user))
            .then(() => {
              this.$emit('onSave');
              this.$toast.add({severity:'success', summary: i18nText('Blood Pressure saved'), life: 3000});
              this.close_modal();
            })
            .catch(e => {
              this.handle_error(e)
            });

      } finally {
        this.saving = false;
      }
      function build_blood_pressure(vv, id, user) {
        let blood_pressure = new BloodPressure()
        blood_pressure.id = id;
        blood_pressure.user = user;
        blood_pressure.date = vv.date.$model;
        blood_pressure.upper = vv.upper.$model;
        blood_pressure.lower = vv.lower.$model;
        return blood_pressure.toObject();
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
