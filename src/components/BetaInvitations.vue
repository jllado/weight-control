<template>
  <Dialog :visible="visible" modal :header="$t('Beta invitations')" :style="{width:'min(32rem, 95vw)'}" @update:visible="$emit('update:visible', $event)">
    <form class="invitation-form" @submit.prevent="invite">
      <label for="invite-google-email">{{ $t('Google email') }}</label>
      <InputText id="invite-google-email" v-model="email" type="email" required autocomplete="off" />
      <Button type="submit" :label="$t('Invite')" icon="pi pi-plus" :loading="busy" :disabled="busy || !email.trim()" />
    </form>
    <Message v-if="error" severity="error" :closable="false">{{error}}</Message>
    <p v-if="!loading && !error && !invitations.length">{{ $t('No invitations yet.') }}</p>
    <div v-for="row in invitations" :key="row.id" class="invitation-row">
      <span>{{row.email}} · {{ $t(statuses[row.status]) }}</span>
      <Button v-if="row.status !== 'REVOKED'" class="p-button-outlined p-button-danger" :label="$t('Revoke access')" :disabled="busy" @click="confirming=row" />
    </div>
    <Dialog :visible="!!confirming" :header="$t('Revoke access')" modal @update:visible="confirming=null">
      <p>{{confirming?.email}}</p>
      <template #footer>
        <Button :label="$t('Cancel')" class="p-button-secondary" @click="confirming=null"/>
        <Button :label="$t('Revoke')" class="p-button-danger" :disabled="busy" @click="revoke"/>
      </template>
    </Dialog>
  </Dialog>
</template>
<script>
import {get, post, del} from '../services/api';
const endpoint = '/admin/beta/invitations';
export default {
  props: {visible: Boolean}, emits: ['update:visible'],
  data() {return {invitations: [], email: '', confirming: null, busy: false, loading: false, error: '', statuses:{INVITED:'Invited', ACTIVE:'Active', REVOKED:'Revoked'}};},
  watch: {visible(open) {if(open) this.load();}},
  methods: {
    async load() {
      this.loading = true; this.error = '';
      try {this.invitations = await get(endpoint);} catch (error) {this.error = error.message;} finally {this.loading=false;}
    },
    async invite() {
      this.busy=true; this.error='';
      try {await post(endpoint,{email:this.email.trim()}); this.email=''; await this.load();}
      catch (error) {this.error=error.message;} finally {this.busy=false;}
    },
    async revoke() {
      this.busy=true; this.error='';
      try {await del(endpoint+'/'+this.confirming.id); this.confirming=null; await this.load();}
      catch (error) {this.error=error.message;} finally {this.busy=false;}
    }
  }
};
</script>
<style scoped>
.invitation-form {display:grid;gap:.5rem}
.invitation-row {display:flex;flex-wrap:wrap;align-items:center;justify-content:space-between;gap:.5rem;margin-top:1rem;overflow-wrap:anywhere}
</style>
