import './polyfills';
import {installLanguage} from './i18n/primeLocale';
import { createApp } from 'vue';
import {reactive} from 'vue';
import App from './App.vue';
import router from './router';
import PrimeVue, {defaultOptions} from "primevue/config";
import GoogleSignInPlugin from "vue3-google-signin"
import { stateSymbol, createState } from './state';
import VueLogger from 'vuejs3-logger';
import VueConfetti from 'vue-confetti';
import FileUpload from 'primevue/fileupload';
import ProgressBar from 'primevue/progressbar';
import Menubar from 'primevue/menubar';
import Menu from 'primevue/menu';
import DataTable from 'primevue/datatable';
import Column from 'primevue/column';
import Panel from 'primevue/panel';
import Dialog from 'primevue/dialog';
import InputNumber from 'primevue/inputnumber';
import InputText from 'primevue/inputtext';
import Password from 'primevue/password';
import Button from 'primevue/button';
import SaveFields from './components/SaveFields.vue';
import ActionButton from './components/ActionButton.vue';
import CompactAction from './components/CompactAction.vue';
import Dropdown from 'primevue/dropdown';
import TabView from 'primevue/tabview';
import TabPanel from 'primevue/tabpanel';
import Message from 'primevue/message';
import PickList from 'primevue/picklist';
import ToastService from 'primevue/toastservice';
import Toast from 'primevue/toast';
import Calendar from 'primevue/calendar';
import Chart from 'primevue/chart';
import RadioButton from 'primevue/radiobutton';
import Checkbox from 'primevue/checkbox';
import MultiSelect from 'primevue/multiselect';
import OverlayPanel from 'primevue/overlaypanel';

import 'primevue/resources/themes/nova/theme.css';
import 'primevue/resources/primevue.min.css';
import 'primeflex/primeflex.min.css';
import 'primeicons/primeicons.css';
import CreateWeight from "@/components/CreateWeight.vue";
import WeightForm from "@/components/WeightForm.vue";
import Loading from 'vue3-loading-overlay';
import 'vue3-loading-overlay/dist/vue3-loading-overlay.css';
import './registerServiceWorker';

const app = createApp(App);

app.config.globalProperties.$appState = reactive({inputStyle: 'outlined', darkTheme: false});

app.component('DataTable', DataTable);
app.component('Column', Column);
app.component('Panel', Panel);
app.component('Menubar', Menubar);
app.component('Menu', Menu);
app.component('FileUpload', FileUpload);
app.component('ProgressBar', ProgressBar);
app.component('Dialog', Dialog);
app.component('InputNumber', InputNumber);
app.component('InputText', InputText);
app.component('Password', Password);
app.component('Button', Button);
app.component('SaveFields', SaveFields);
app.component('ActionButton', ActionButton);
app.component('CompactAction', CompactAction);
app.component('Dropdown', Dropdown);
app.component('TabView', TabView);
app.component('TabPanel', TabPanel);
app.component('PickList', PickList);
app.component('Calendar', Calendar);
app.component('Toast', Toast);
app.component('CreateWeight', CreateWeight);
app.component('Message', Message);
app.component('WeightForm', WeightForm);
app.component('Loading', Loading);
app.component('Chart', Chart);
app.component('RadioButton', RadioButton);
app.component('Checkbox', Checkbox);
app.component('MultiSelect', MultiSelect);
app.component('OverlayPanel', OverlayPanel);

const options = {
    isEnabled: true,
    logLevel : import.meta.env.PROD ? 'info' : 'debug',
    stringifyArguments : false,
    showLogLevel : true,
    showMethodName : false,
    separator: '|',
    showConsoleColors: true
};

app.use(GoogleSignInPlugin, { clientId: import.meta.env.VITE_GOOGLE_CLIENT_ID });
app.provide(stateSymbol, createState());
app.use(PrimeVue, {locale: {...defaultOptions.locale, firstDayOfWeek: 1}});
installLanguage(app);
app.use(VueLogger, options);
app.use(VueConfetti);
app.use(router);
app.use(ToastService);
app.mount('#app');
