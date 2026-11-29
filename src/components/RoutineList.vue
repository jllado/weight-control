<template>
  <div>
    <TabView :lazy="true">
      <TabPanel :header="$t('Manage')">
        <DataTable :value="this.routines" :paginator="true" :rows="10" :loading="this.state.loading" responsiveLayout="scroll"
                   v-model:filters="filters" filterDisplay="row"
                   paginatorTemplate="CurrentPageReport FirstPageLink PrevPageLink PageLinks NextPageLink LastPageLink RowsPerPageDropdown"
                   :currentPageReportTemplate="$t('{first} to {last} of {totalRecords}')" >
          <template #header>
            <div class="table-header">
              {{ $t('Routines') }}
              <Button icon="pi pi-plus" :label="$t('New')" @click="create" />
            </div>
          </template>
          <Column :header="$t('Start Date')" headerStyle="width: 111px" >
            <template #body="routine" >
              {{ routine.data.start_date_format }}
            </template>
          </Column>
          <Column :header="$t('Routine')" field="name" headerStyle="min-width: 250px" >
            <template #body="routine" >
              {{ routine.data.name }}
            </template>
            <template #filter="{ filterModel, filterCallback }">
              <InputText v-model="filterModel.value" type="text" @input="filterCallback()" class="p-column-filter" :placeholder="$t('Search')" />
            </template>
          </Column>
          <Column :header="$t('Cadence')" field="cadence" :showFilterMenu="false" :pt="{headerFilterClearButton: {'aria-label': 'Clear cadence filter'}}">
            <template #body="routine">{{ routine.data.isWeekly() ? $t('Weekly') : $t('Daily') }}</template>
            <template #filter="{ filterModel, filterCallback }">
              <Dropdown v-model="filterModel.value" @change="filterCallback()" :options="[{label: $t('All'), value: null}, {label: $t('Daily'), value: 'DAILY'}, {label: $t('Weekly'), value: 'WEEKLY'}]" optionLabel="label" optionValue="value" :placeholder="$t('All')" :aria-label="$t('Filter by cadence')" class="p-column-filter routine-cadence-filter" />
            </template>
          </Column>
          <Column :header="$t('Type')" headerStyle="width: 250px" >
            <template #body="routine" >
              {{ routine.data.typeValues() }}
            </template>
          </Column>
          <Column :header="$t('Reminder')" headerStyle="width: 111px" >
            <template #body="routine" >
              {{ format_reminder_times(routine.data.reminders) }}
            </template>
          </Column>
          <Column :header="$t('Times')" headerStyle="width: 111px" >
            <template #body="routine" >
              {{ routine.data.completionCount() }}
            </template>
          </Column>
          <Column :header="$t('Streak')" headerStyle="width: 111px" >
            <template #body="routine" >
              {{ routine.data.strike() }} {{ routine.data.isWeekly() ? $t('weeks') : $t('days') }}
            </template>
          </Column>
          <Column :header="$t('Best Streak')" headerStyle="width: 111px" >
            <template #body="routine" >
              {{ routine.data.bestStreak() }} {{ routine.data.isWeekly() ? $t('weeks') : $t('days') }}
            </template>
          </Column>
          <Column :header="$t('Last Date')" headerStyle="width: 111px" >
            <template #body="routine" >
              {{ routine.data.last_time_date_format }}
            </template>
          </Column>
          <Column headerStyle="width: 100px" >
            <template #body="routine">
              <div class="action-group action-group--compact">
                <CompactAction icon="pi pi-pencil" class="p-button-success" @click="edit(routine.data)" :aria-label="$t('Edit')" />
                <CompactAction icon="pi pi-trash" class="p-button-warning" :action="() => remove(routine.data)" :busyLabel="$t('Deleting…')" :aria-label="$t('Delete')" />
              </div>
            </template>
          </Column>
        </DataTable>
      </TabPanel>
      <TabPanel :header="$t('Analytics')">
        <div v-if="this.state.loading" class="routine-tab-message"><i class="pi pi-spin pi-spinner"></i> {{ $t('Loading routines...') }}</div>
        <div v-else-if="this.routines.length === 0" class="routine-tab-message">{{ $t('No routines yet. Create one in the Manage tab to start tracking progress.') }}</div>
        <div v-else class="routine-analytics-content">
          <Dropdown
              v-model="selected_routine_id"
              :options="get_routine_options()"
              optionLabel="label"
              optionValue="id"
              :placeholder="$t('Select routine')"
              filter
              class="routine-selector"
          />
          <RoutineAnalyticsCard :key="selected_routine.id" :routine="selected_routine" />
        </div>
      </TabPanel>
    </TabView>
    <Dialog id="routine-form" appendTo="body" :header="$t('Routine')" v-model:visible="display_edit_modal" :closeOnEscape="false" :closable="false" :modal="true" data-toggle="validator" ref="form">
    <SaveFields :saving="saving">
      <br>
      <div class="p-flex-row p-pb-5">
        <span class="p-float-label">
            <InputText id="routine" v-model="vv.name.$model" />
            <label for="routine">{{ $t('Routine') }}</label>
        </span>
        <span class="error">{{ vv.name?.$errors[0]?.$message }}</span>
      </div>
      <div class="p-pb-5 routine-reminder-field">
        <label id="routine-cadence-label" for="routine-cadence">{{ $t('Cadence') }}</label>
        <Dropdown inputId="routine-cadence" aria-labelledby="routine-cadence-label" v-model="fform.cadence" :options="[{label: $t('Daily'), value: 'DAILY'}, {label: $t('Weekly'), value: 'WEEKLY'}]" optionLabel="label" optionValue="value" :disabled="!!routine?.id" />
        <small v-if="fform.cadence === 'WEEKLY'">{{ $t('Once per planning week, starting this week.') }}</small>
        <small v-if="routine?.id">{{ $t('Cadence is fixed when the routine is created.') }}</small>
      </div>
      <div class="p-flex-row p-pb-5">
        <MultiSelect v-model="vv.types.$model" :options="types()" :optionLabel="type => $t(type.name)" :placeholder="$t('Select types')" class="w-full" />
        <span class="error">{{ vv.types?.$errors[0]?.$message }}</span>
      </div>
      <div v-if="automatic_completion_description" class="p-pb-5 routine-checkbox-setting">
        <Checkbox inputId="routine-automatic-completion" :aria-label="$t('Complete automatically')" :pt="{hiddenInput: {'aria-describedby': 'routine-automatic-description routine-automatic-preservation'}}" v-model="fform.automatic_completion_enabled" :binary="true" />
        <div>
          <label for="routine-automatic-completion">{{ $t('Complete automatically') }}</label>
          <small id="routine-automatic-description">{{ $t('Completes once per') }} {{ fform.cadence === 'WEEKLY' ? $t('week') : $t('day') }} {{ $t('when you log') }} {{ automatic_completion_description }}.</small>
          <small id="routine-automatic-preservation">{{ $t('Turning this off keeps existing check-ins.') }}</small>
        </div>
      </div>
      <div class="p-pb-5 routine-reminder-field">
        <label>{{ $t('Reminders') }}</label>
        <template v-if="fform.cadence === 'DAILY'">
        <div v-for="(reminderTime, index) in fform.reminder_times" :key="index" class="routine-reminder-row">
          <Calendar :id="`routine-reminder-time-${index}`" v-model="fform.reminder_times[index]" :timeOnly="true" hourFormat="24" :stepMinute="5" :manualInput="false" showIcon class="routine-reminder-input" />
          <CompactAction icon="pi pi-trash" :aria-label="$t('Remove reminder {0}', index + 1)" @click="remove_reminder_time(index)" destructive />
        </div>
        </template>
        <template v-else>
          <div v-for="(reminder, index) in fform.weekly_reminders" :key="index" class="routine-reminder-row">
            <WeeklyReminderFields :idPrefix="`routine-weekly-${index}`" :label="$t('Reminder {0}', index + 1)" v-model:day="reminder.day" v-model:time="reminder.time" />
            <CompactAction icon="pi pi-trash" :aria-label="$t('Remove reminder {0}', index + 1)" @click="fform.weekly_reminders.splice(index, 1)" destructive />
          </div>
        </template>
        <Button :label="$t('Add reminder')" icon="pi pi-plus" class="p-button-outlined" @click="add_reminder_time" />
        <span v-if="has_duplicate_reminder_times()" class="error">{{ $t('Each reminder must have a unique day and time.') }}</span>
        <small>{{ $t('Europe/Madrid time. Leave the list empty to disable this routine\'s reminders.') }}</small>
      </div>
      <div v-if="fform.cadence === 'DAILY'" class="p-pb-5 routine-checkbox-setting">
        <Checkbox inputId="routine-personal-records" :aria-label="$t('Track streak milestones as personal records')" v-model="fform.personal_records_enabled" :binary="true" />
        <div>
          <label for="routine-personal-records">{{ $t('Track streak milestones as personal records') }}</label>
          <small>{{ $t('Shows 21-day and later streak milestones in Records and Coach context.') }}</small>
        </div>
      </div>
      </SaveFields>
    <template #footer>
        <div class="action-group"><Button :label="saving ? $t('Saving…') : $t('Save')" :loading="saving" :aria-busy="saving" icon="pi pi-check" @click="save" :disabled="saving" />
        <Button :label="$t('Cancel')" :disabled="saving" icon="pi pi-times" @click="close_edit" class="p-button-secondary" />
      </div></template>
    </Dialog>
  </div>
</template>

<script>
import {t as i18nText} from '../i18n/language.js';

import service from '../services/RoutineService';
import { userState } from '../state';
import Routine from "@/model/Routine";
import { RoutineType, RoutineAutomaticTrigger, RoutineAutomaticTriggerDescriptions } from "@/model/Routine";
import { reactive, toRef, ref } from "vue";
import { required } from "@vuelidate/validators";
import { useVuelidate } from "@vuelidate/core";
import { FilterMatchMode } from 'primevue/api';
import WeeklyReminderFields from './WeeklyReminderFields.vue';
import RoutineAnalyticsCard from '@/components/RoutineAnalyticsCard.vue';


export default {
  components: {RoutineAnalyticsCard, WeeklyReminderFields},
  computed: {
    automatic_completion_description() {
      return i18nText(RoutineAutomaticTriggerDescriptions[this.fform.automatic_trigger]);
    },
    selected_routine() {
      return this.routines.find(routine => routine.id === this.selected_routine_id);
    }
  },
  data() {
    const filters = ref({
      name: { value: null, matchMode: FilterMatchMode.CONTAINS },
      cadence: { value: null, matchMode: FilterMatchMode.EQUALS }
    });
    const fform = reactive({
      name: null,
      types: null,
      reminder_times: [],
      weekly_reminders: [],
      cadence: 'DAILY',
      personal_records_enabled: true,
      automatic_trigger: RoutineAutomaticTrigger.NONE,
      automatic_completion_enabled: false
    });
    const rules = {
      name: { required },
      types: { required }
    };
    const vv = useVuelidate(rules, {
      name: toRef(fform, "name"),
      types: toRef(fform, "types")
    });

    return {
      filters,
      vv,
      saving: false,
      fform,
      routine: null,
      routines: [],
      selected_routine_id: undefined,
      display_edit_modal: false,
      state: userState()
    }
  },
  async created () {
    await this.load_routines();
  },
  methods: {
    async load_routines() {
      this.state.loading = true;
      try {
        this.routines = await service.get_all_by(this.state.user.mail);
        this.sync_selected_routine();
      } catch (e) {
        this.handle_error(e);
      } finally {
        this.state.loading = false;
      }
    },
    get_routine_options() {
      return this.routines.map(routine => ({
        id: routine.id,
        label: `${routine.name} (${routine.typeValues()})`
      }));
    },
    sync_selected_routine() {
      if (this.routines.length === 0) {
        this.selected_routine_id = undefined;
        return;
      }
      if (!this.selected_routine) {
        this.selected_routine_id = this.routines[0].id;
      }
    },
    async remove(routine) {
      if (!confirm(i18nText('Are you sure you want to delete this?'))) {
        return;
      }
      await service.delete(routine)
          .then(async () => {
            await this.load_routines();
          })
          .catch(e => {
            this.handle_error(e)
          });
    },
    async edit(routine) {
      this.routine = Object.assign({}, routine);
      this.vv.name.$model = this.routine.name;
      this.vv.types.$model = this.routine.types;
      this.fform.cadence = this.routine.cadence;
      this.fform.weekly_reminders = this.routine.reminders.filter(reminder => reminder.day).map(reminder => ({day: reminder.day, time: this.parse_reminder_time(reminder.time)}));
      this.fform.reminder_times = this.routine.reminders.map(reminder => this.parse_reminder_time(reminder.time));
      this.fform.personal_records_enabled = this.routine.personal_records_enabled;
      this.fform.automatic_trigger = this.routine.automatic_trigger;
      this.fform.automatic_completion_enabled = this.routine.automatic_completion_enabled;
      this.display_edit_modal = true;
    },
    create() {
      this.clear();
      this.fform.reminder_times = [];
      this.fform.weekly_reminders = [];
      this.fform.cadence = 'DAILY';
      this.fform.automatic_trigger = RoutineAutomaticTrigger.NONE;
      this.fform.automatic_completion_enabled = false;
      this.routine = {
        id: null,
        start_date: new Date(),
        last_time_date: null,
        current_strike: 0,
        best_strike: 0,
        personal_records_enabled: true,
        automatic_trigger: RoutineAutomaticTrigger.NONE,
        automatic_completion_enabled: false,
        reminders: [],
        times: []
      }
      this.display_edit_modal = true;
    },
    clear() {
      this.vv.name.$model = null;
      this.vv.types.$model = null;
      this.fform.reminder_times = [];
      this.fform.weekly_reminders = [];
      this.fform.cadence = 'DAILY';
      this.fform.personal_records_enabled = true;
      this.fform.automatic_trigger = RoutineAutomaticTrigger.NONE;
      this.fform.automatic_completion_enabled = false;
      this.vv.$reset();
    },
    types() {
      return [RoutineType.WEIGHT, RoutineType.BLOOD_PRESSURE, RoutineType.FLEXIBILITY, RoutineType.MIND];
    },
    format_reminder_time(reminder_time) {
      return reminder_time?.slice(0, 5) || '—';
    },
    format_reminder_times(reminders) {
      return reminders.length ? reminders.map(reminder => `${reminder.day ? reminder.day.charAt(0) + reminder.day.slice(1).toLowerCase() + ' ' : ''}${this.format_reminder_time(reminder.time)}`).join(', ') : '—';
    },
    parse_reminder_time(reminder_time) {
      if (!reminder_time) {
        return null;
      }
      const [hours, minutes] = reminder_time.split(':').map(Number);
      const value = new Date();
      value.setHours(hours, minutes, 0, 0);
      return value;
    },
    serialize_reminder_time(reminder_time) {
      return `${String(reminder_time.getHours()).padStart(2, '0')}:${String(reminder_time.getMinutes()).padStart(2, '0')}`;
    },
    add_reminder_time() {
      const reminderTime = new Date();
      reminderTime.setHours(8, 0, 0, 0);
      if (this.fform.cadence === 'WEEKLY') this.fform.weekly_reminders.push({day: 'SATURDAY', time: reminderTime});
      else this.fform.reminder_times.push(reminderTime);
    },
    remove_reminder_time(index) {
      this.fform.reminder_times.splice(index, 1);
    },
    has_duplicate_reminder_times() {
      const reminderTimes = this.fform.cadence === 'WEEKLY'
          ? this.fform.weekly_reminders.map(reminder => `${reminder.day} ${this.serialize_reminder_time(reminder.time)}`)
          : this.fform.reminder_times.map(this.serialize_reminder_time);
      return new Set(reminderTimes).size !== reminderTimes.length;
    },
    async save() {
      if (this.saving) return;
      this.saving = true;
      try {
        this.vv.$touch();
        if (this.vv.$invalid || this.has_duplicate_reminder_times()) {
          return;
        }
        let routine_state = this.routine;
        let user = this.state.user.mail;
        const reminders = this.fform.cadence === 'WEEKLY'
            ? this.fform.weekly_reminders.map(reminder => ({day: reminder.day, time: this.serialize_reminder_time(reminder.time)}))
            : this.fform.reminder_times.map(time => ({time: this.serialize_reminder_time(time)}));
        await service.save(build_routine(this.vv, reminders, this.fform.cadence, this.fform.cadence === 'DAILY' && this.fform.personal_records_enabled, this.fform.automatic_trigger, this.fform.automatic_completion_enabled, user, routine_state))
            .then(async () => {
              this.$toast.add({severity:'success', summary: i18nText('Routine saved'), life: 3000});
              this.close_edit();
              this.clear();
              await this.load_routines();
            })
            .catch(e => {
              this.handle_error(e)
            });

      } finally {
        this.saving = false;
      }
      function build_routine(vv, reminders, cadence, personal_records_enabled, automatic_trigger, automatic_completion_enabled, user, routine_state) {
        let routine = new Routine()
        routine.id = routine_state.id;
        routine.user = user;
        routine.start_date = routine_state.start_date;
        routine.name = vv.name.$model;
        routine.reminders = reminders;
        routine.cadence = cadence;
        routine.types = vv.types.$model;
        routine.times = routine_state.times;
        routine.current_strike = routine_state.current_strike;
        routine.best_strike = routine_state.best_strike;
        routine.personal_records_enabled = personal_records_enabled;
        routine.automatic_trigger = automatic_trigger;
        routine.automatic_completion_enabled = automatic_completion_enabled;
        routine.last_time_date = routine_state.last_time_date;
        return routine;
      }
    },
    close_edit() {
      this.display_edit_modal = false;
    },
    handle_error(e) {
      this.$log.error(e);
      this.$toast.add({severity:'error', summary: i18nText('Failed'), detail: e, life: 3000});
    }
  }
}
</script>

<style scoped>
.routine-cadence-filter {
  min-width: 8rem;
}
.routine-analytics-content {
  width: min(100%, 64rem);
  margin: 0 auto;
}
.routine-selector {
  width: 100%;
  margin-bottom: 1rem;
}
.routine-reminder-field {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 0.5rem;
}
.routine-reminder-input {
  width: min(100%, 14rem);
}
.routine-reminder-row {
  display: flex;
  align-items: center;
  gap: 0.5rem;
}
.routine-checkbox-setting {
  display: flex;
  align-items: flex-start;
  gap: 0.75rem;
}
.routine-checkbox-setting label,
.routine-checkbox-setting small {
  display: block;
}
.routine-checkbox-setting small {
  margin-top: 0.25rem;
}
.routine-tab-message {
  display: flex;
  justify-content: center;
  align-items: center;
  gap: 0.5rem;
  min-height: 10rem;
  padding: 1.5rem;
  border: 1px solid #dce4ea;
  border-radius: 0.625rem;
  color: #666;
  background: #f8fafc;
  text-align: center;
}
</style>
