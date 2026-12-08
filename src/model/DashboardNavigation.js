export function dashboardStatusRoute(date) {
    return {path: '/', query: {tab: 'status', date}};
}
