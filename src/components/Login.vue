<template>
  <LanguageSelect inputId="login-language" class="login-language" :modelValue="language" @update:modelValue="chooseLanguage" />
  <div class="login-center p-mt-6">
    <img alt="Weight Control" style="width: 120px" src="../assets/logo.png">
    <GoogleSignInButton :key="language" :locale="language" @success="login" @error="loginError"></GoogleSignInButton>
    <Message v-if="loginFailed" severity="error" :closable="false">{{ $t('Unable to sign in. Please try again.') }}</Message>
  </div>
</template>

<script>
import { post } from '../services/api';
import { userState } from '../state';
import {applySession, clearSession, saveLanguage, announceAccountChange} from '../services/AccountService';
import {displayLanguage} from '../i18n/language';
import LanguageSelect from './LanguageSelect.vue';
import {afterLogin} from '../services/MealNavigation';

export default {
  components: {LanguageSelect},
  computed: {language() {return displayLanguage.value;}},
  data() {
    return {
      state: userState(),
      loginFailed: false,
      languageChosen: false
    }
  },
  methods: {
    chooseLanguage(value) {
      displayLanguage.value = value;
      this.languageChosen = true;
    },
    async login(response) {
      this.loginFailed = false;
      try {
        const { credential } = response;
        const language = this.language;
        const includeLanguage = this.languageChosen || language !== 'en';
        const authUser = await post('/auth/google', {credential, ...(includeLanguage ? {language} : {})});
        announceAccountChange('sign-in');
        await applySession(this.state, authUser);
        if (this.languageChosen && authUser.language !== language) {
          try {await saveLanguage(language);}
          catch (error) {this.$toast.add({severity:'error', summary:this.$t('Language'), detail:error.message});}
        }
        await this.$router.push(this.state.user.role === 'TESTER' ? '/' : afterLogin(this.$route.query));
      } catch (error) {
        this.failLogin(error);
      }
    },
    loginError() {
      this.failLogin(new Error('Google login failed'));
    },
    failLogin(error) {
      const language = this.language;
      clearSession(this.state);
      displayLanguage.value = language;
      this.loginFailed = true;
      this.$log.error(error);
    }
  }
}
</script>

<style>
.login-language { justify-content:flex-end; padding:.5rem; }
.login-center {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 1rem;
  margin-left: auto;
  margin-right: auto;
  width: min(20rem, calc(100% - 2rem));
}
</style>
