const words = {
    track: ['Track', 'Seguimiento'], plan: ['Plan', 'Plan'], review: ['Review', 'Revisión'], dailyReflections: ['Daily reflections', 'Reflexiones diarias'],
    openCoach: ['Open Coach', 'Abrir Coach'],
    monthly: ['Monthly', 'Mensual'], year: ['Year', 'Año'], all: ['All', 'Todo'], measures: ['Measures', 'Mediciones'], lost: ['Lost', 'Variación'],
    change: ['Change', 'Cambio'], percentagePoints: ['percentage points', 'puntos porcentuales'], chartPeriod: ['Chart period', 'Periodo del gráfico'], allRoutines: ['All routines', 'Todas las rutinas'],
    weekAgo: ['Week ago', 'Semana anterior'], total: ['Total', 'Total'], meanWeight: ['Mean recorded weight', 'Peso medio registrado'],
    home: ['Home', 'Inicio'], account: ['Account', 'Cuenta'], language: ['Language', 'Idioma'],
    dashboard: ['Dashboard', 'Panel'], dashboardDate: ['Dashboard date', 'Fecha del panel'], today: ['Today', 'Hoy'],
    previousDay: ['Previous Day', 'Día anterior'], nextDay: ['New Day', 'Nuevo día'], chooseDate: ['Choose date', 'Elegir fecha'],
    routines: ['Routines', 'Rutinas'], status: ['Status', 'Estado'], body: ['Body', 'Cuerpo'],
    journal: ['Reflection journal', 'Diario de reflexión'], privacy: ['My data', 'Mis datos'], logout: ['Sign out', 'Cerrar sesión'],
    weekScore: ['Week Score', 'Puntuación semanal'], day: ['Day', 'Día'], checkIns: ['Routine check-ins', 'Rutinas registradas'],
    weekEvidence: ['Recorded routine check-ins and weight. Weight totals show the average of the recorded readings. A dash means there is no entry.', 'Registros de rutinas y peso. El total de peso muestra la media de las mediciones registradas. Un guion indica que no hay registros.'],
    manageRoutines: ['Choose routines', 'Elegir rutinas'],
    dailyTab: ['Daily', 'Diarias'], weeklyTab: ['Weekly', 'Semanales'], daily: ['Daily', 'Diaria'], weekly: ['Weekly', 'Semanal'], cadence: ['Frequency', 'Frecuencia'],
    completed: ['Completed', 'Completadas'],
    selectRoutines: ['Choose your routines', 'Elige tus rutinas'], selectHelp: ['Select an example or add a routine of your own.', 'Selecciona un ejemplo o añade una rutina propia.'],
    frequencyTitle: ['Set the frequency', 'Elige la frecuencia'], frequencyHelp: ['How often would you like to do each routine?', '¿Con qué frecuencia quieres hacer cada rutina?'],
    firstStep: ['Step 1 of 2', 'Paso 1 de 2'], secondStep: ['Step 2 of 2', 'Paso 2 de 2'],
    walk: ['Go for a walk', 'Salir a caminar'], stretch: ['Do some stretches', 'Hacer estiramientos'], read: ['Read before bed', 'Leer antes de dormir'],
    custom: ['Custom routine', 'Rutina personalizada'], add: ['Add', 'Añadir'], next: ['Next', 'Siguiente'], back: ['Back', 'Atrás'],
    skip: ['Skip for now', 'Omitir por ahora'], cancel: ['Cancel', 'Cancelar'], save: ['Save', 'Guardar'], saving: ['Saving…', 'Guardando…'],
    emptySelection: ['You can choose routines later from the dashboard.', 'Puedes elegir rutinas más adelante desde el panel.'],
    loadFailed: ['Could not load the dashboard.', 'No se ha podido cargar el panel.'], retry: ['Retry', 'Reintentar'],
    loading: ['Loading…', 'Cargando…'], saveFailed: ['Could not save. Please try again.', 'No se ha podido guardar. Vuelve a intentarlo.'],
    deleteFailed: ['Could not delete. Please try again.', 'No se ha podido eliminar. Vuelve a intentarlo.'],
    weightRequired: ['Enter a weight greater than zero.', 'Introduce un peso mayor que cero.'],
    weight: ['Weight', 'Peso'], bodyFat: ['Body fat', 'Grasa corporal'], muscleMass: ['Muscle mass', 'Masa muscular'],
    optional: ['optional', 'opcional'], recordWeight: ['Record weight', 'Registrar peso'], editWeight: ['Edit weight', 'Editar peso'],
    deleteWeight: ['Delete weight', 'Eliminar peso'], deleteWeightQuestion: ['Delete the measurement for this date?', '¿Quieres eliminar la medición de esta fecha?'],
    delete: ['Delete', 'Eliminar'], deleting: ['Deleting…', 'Eliminando…'], latest: ['Latest measurement', 'Última medición'],
    previousChange: ['Change since previous reading', 'Cambio desde la medición anterior'], firstChange: ['Change since first reading', 'Cambio desde la primera medición'],
    avg: ['7-day average', 'Media de 7 días'], readings: ['Readings in the last 7 days', 'Mediciones en los últimos 7 días'],
    noWeight: ['No weight recorded through this date.', 'No hay mediciones de peso hasta esta fecha.'], on: ['on', 'del'],
    insufficient: ['Not enough data', 'Datos insuficientes'], charts: ['Charts', 'Gráficos'], recordedData: ['Recorded data', 'Datos registrados'],
    chartHelp: ['Points show recorded values. Gaps indicate missing days.', 'Los puntos muestran valores registrados. Los huecos indican días sin datos.'],
    date: ['Date', 'Fecha'], noChart: ['No records to chart yet.', 'Todavía no hay datos para el gráfico.'],
    reflection: ['Reflection', 'Reflexión'], prompt: ['What went well today? What would you like to try tomorrow?', '¿Qué ha ido bien hoy? ¿Qué te gustaría probar mañana?'],
    editReflection: ['Edit reflection', 'Editar reflexión'], deleteReflection: ['Delete reflection', 'Eliminar reflexión'],
    deleteReflectionQuestion: ['Delete the reflection for this date?', '¿Quieres eliminar la reflexión de esta fecha?'],
    savedReflections: ['Saved reflections', 'Reflexiones guardadas'], noReflections: ['No saved reflections through this date.', 'No hay reflexiones guardadas hasta esta fecha.'],
    preview: ['Preview for ChatGPT', 'Vista previa para ChatGPT'], handoff: ['Share with ChatGPT', 'Compartir con ChatGPT'],
    previewHelp: ['Review the text before copying it. To share it, paste it into a chat yourself.', 'Revisa el texto antes de copiarlo. Para compartirlo, pégalo tú en un chat.'],
    handoffPrompt: ['Help me reflect on my day and suggest one small next step.', 'Ayúdame a reflexionar sobre mi día y sugiere un pequeño paso para mañana.'],
    copy: ['Copy text', 'Copiar texto'], copied: ['Text copied', 'Texto copiado'], copyFailed: ['Select and copy the preview manually.', 'Selecciona y copia el texto de la vista previa.'],
    close: ['Close', 'Cerrar'], openChat: ['Open ChatGPT', 'Abrir ChatGPT'], export: ['Export my data', 'Exportar mis datos'],
    exporting: ['Exporting…', 'Exportando…'], exportHelp: ['Download your account and tracking records as a JSON file.', 'Descarga tu cuenta y tus registros en un archivo JSON.'],
    closeAccount: ['Close my account', 'Cerrar mi cuenta'], closing: ['Closing…', 'Cerrando…'], closeQuestion: ['Close your account?', '¿Quieres cerrar tu cuenta?'],
    closeHelp: ['Closing your account deletes your Harmonovo beta records and ends your access. Copies you downloaded or shared with ChatGPT are separate.', 'Al cerrar tu cuenta se eliminan tus registros de la beta de Harmonovo y se cancela tu acceso. Las copias que hayas descargado o compartido con ChatGPT se conservan por separado.'],
    exportFailed: ['Could not export your data. Please try again.', 'No se han podido exportar tus datos. Vuelve a intentarlo.'],
    closeFailed: ['Could not close the account. Please try again.', 'No se ha podido cerrar la cuenta. Vuelve a intentarlo.']
};

export function betaLabels(language) {
    const index = language === 'es' ? 1 : 0;
    return Object.fromEntries(Object.entries(words).map(([key, translations]) => [key, translations[index]]));
}

export function routineName(routine, labels) {
    return ['walk', 'stretch', 'read'].includes(routine.key) ? labels[routine.key] : routine.name;
}

export function displayDate(date, language, options = {day: 'numeric', month: 'short', year: 'numeric'}) {
    return new Intl.DateTimeFormat(language === 'es' ? 'es-ES' : 'en-GB', options).format(new Date(date + 'T12:00:00'));
}
