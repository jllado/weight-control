/* eslint-env serviceworker */

function reminderActions(language) {
    const spanish = language === 'es';
    return [
        {action: 'snooze', title: spanish ? 'Posponer 15 min' : 'Snooze 15 min'},
        {action: 'dismiss', title: spanish ? 'Descartar' : 'Dismiss'}
    ];
}

self.addEventListener('push', event => {
    const payload = event.data.json();
    event.waitUntil(self.registration.showNotification(payload.title, {
        body: payload.body,
        icon: '/android-chrome-192x192.png',
        tag: payload.tag,
        actions: payload.snoozeUrl ? reminderActions(payload.language) : [],
        data: {
            url: payload.url,
            snoozeUrl: payload.snoozeUrl,
            dismissUrl: payload.dismissUrl,
            ...(payload.notificationId ? {notificationId: payload.notificationId} : {})
        }
    }));
});

self.addEventListener('message', event => {
    if (event.data?.type !== 'reconcile-in-app-notifications') return;
    const pendingNotificationIds = new Set(event.data.pendingNotificationIds);
    event.waitUntil(self.registration.getNotifications().then(notifications => {
        notifications
            .filter(notification => notification.data.notificationId && !pendingNotificationIds.has(notification.data.notificationId))
            .forEach(notification => notification.close());
    }));
});

function openNotificationTarget(targetUrl) {
    return self.clients.matchAll({type: 'window', includeUncontrolled: true}).then(windowClients => {
        const existingClient = windowClients.find(client => new URL(client.url).origin === self.location.origin);
        if (existingClient) {
            return existingClient.navigate(targetUrl).then(client => client.focus());
        }
        return self.clients.openWindow(targetUrl);
    });
}

self.addEventListener('notificationclick', event => {
    event.notification.close();
    if (event.action === 'dismiss') {
        event.waitUntil(dismissNotification(event.notification.data.dismissUrl));
        return;
    }

    const target = new URL(event.notification.data.url, self.location.origin);
    const reminder = ['routineReminderId', 'medicationDoseId', 'checkInReminder', 'measurementReminder'].some(key => target.searchParams.has(key));
    if (reminder && event.notification.data.notificationId) target.searchParams.set('notificationId', event.notification.data.notificationId);
    const targetUrl = target.href;
    if (event.action === 'snooze') {
        const snoozeRequest = fetch(event.notification.data.snoozeUrl, {
            method: 'POST',
            credentials: 'include',
            headers: {'Content-Type': 'application/json'},
            body: JSON.stringify({minutes: 15})
        });
        event.waitUntil(snoozeRequest.then(
            response => response.ok ? undefined : openNotificationTarget(targetUrl),
            () => openNotificationTarget(targetUrl)
        ));
        return;
    }

    event.waitUntil(reminder ? openNotificationTarget(targetUrl) : dismissNotification(event.notification.data.dismissUrl).then(() => openNotificationTarget(targetUrl)));
});

function dismissNotification(dismissUrl) {
    if (!dismissUrl) return Promise.resolve();
    return fetch(dismissUrl, {method: 'POST', credentials: 'include'}).then(() => undefined, () => undefined);
}
