<template>
  <Dialog id="sickness-form" appendTo="body" :header="$t('Sickness')" v-model:visible="display_modal" :closeOnEscape="false" :closable="false" :modal="true" data-toggle="validator" ref="form">
    <SaveFields :saving="saving">
    <br>
    <div class="p-flex-row p-pb-5">
      <span class="p-float-label">
        <Calendar v-model="vv.date.$model" dateFormat="dd/mm/yy" appendTo="body" :maxDate="max_date" />
        <label>{{ $t('Date') }}</label>
      </span>
      <span class="error">{{ vv.date?.$errors[0]?.$message }}</span>
    </div>
    <div class="p-flex-row p-pb-5">
      <label for="type" class="p-d-block p-mb-2">{{ $t('Type') }}</label>
      <Dropdown id="type" v-model="vv.type.$model" :options="type_options" optionLabel="label" optionValue="value" :placeholder="$t('Select type')" class="entry-dropdown" />
      <span class="error">{{ vv.type?.$errors[0]?.$message }}</span>
    </div>
    <div class="p-flex-row p-pb-5">
      <label for="severity" class="p-d-block p-mb-2">{{ $t('Severity') }}</label>
      <Dropdown id="severity" v-model="vv.severity.$model" :options="severity_options" optionLabel="label" optionValue="value" :placeholder="$t('Select severity')" class="entry-dropdown" />
      <span class="error">{{ vv.severity?.$errors[0]?.$message }}</span>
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

import service from '../services/SicknessService';
import { reactive, toRef } from "vue";
import { useVuelidate } from "@vuelidate/core";
import { maxLength, required } from "@vuelidate/validators";
import Sickness, {getSicknessSeverityOptions, getSicknessTypeOptions} from "@/model/Sickness";

export default {
  name: "SicknessForm",
  emits: ["onSave", "onClose"],
  props: {
    show: Boolean,
    sickness: Object
  },
  data() {
    const fform = reactive({
      date: new Date(),
      type: null,
      severity: null,
      note: ''
    });
    const rules = {
      date: { required },
      type: { required },
      severity: { required },
      note: { maxLength: maxLength(500) }
    };
    const vv = useVuelidate(rules, {
      date: toRef(fform, "date"),
      type: toRef(fform, "type"),
      severity: toRef(fform, "severity"),
      note: toRef(fform, "note")
    });
    return {
      vv,
      saving: false,
      fform,
      type_options: getSicknessTypeOptions(),
      severity_options: getSicknessSeverityOptions(),
      display_modal: this.show,
      max_date: new Date()
    }
  },
  watch: {
    show(value) {
      this.display_modal = value;
      if (value) {
        this.load_form();
      }
    },
    sickness() {
      if (this.display_modal) {
        this.load_form();
      }
    }
  },
  methods: {
    load_form() {
      if (this.sickness) {
        this.vv.date.$model = this.sickness.date;
        this.vv.type.$model = this.sickness.type;
        this.vv.severity.$model = this.sickness.severity;
        this.vv.note.$model = this.sickness.note;
        this.vv.$reset();
        return;
      }
      this.clear();
    },
    clear() {
      this.vv.date.$model = new Date();
      this.vv.type.$model = null;
      this.vv.severity.$model = null;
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
        let sickness = new Sickness();
        sickness.id = this.sickness ? this.sickness.id : null;
        sickness.date = this.vv.date.$model;
        sickness.type = this.vv.type.$model;
        sickness.severity = this.vv.severity.$model;
        sickness.note = this.vv.note.$model || null;
        await service.save(sickness.toObject())
            .then(() => {
              this.$emit('onSave');
              this.$toast.add({severity:'success', summary: i18nText('Sickness saved'), life: 3000});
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
