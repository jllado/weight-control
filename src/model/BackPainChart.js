
import {t as i18nText} from '../i18n/language.js';
import dayjs from 'dayjs';
import {displayLocale, displayNumber} from '../i18n/format.js';
import {BACK_PAIN_SEVERITIES} from './BackPainEpisode.js';
import {datedBackPainRecords, backPainDailyAverages} from './BackPainDaily.js';

function observationLabel(point) {
    return i18nText('{0}: {1}/4, {2} check-in{3}', dayjs(point.date).format('DD/MM/YYYY'), displayNumber(point.average, {minimumFractionDigits: 2, maximumFractionDigits: 2}), point.count, point.count === 1 ? '' : 's');
}

export function buildBackPainChart(episodes, {chartType, today, area, period}) {
    const records = datedBackPainRecords(episodes).filter(episode => episode.date <= today);
    const firstDate = records.reduce((first, episode) => episode.date < first ? episode.date : first, today);
    const start = chartType === 'all' ? firstDate : dayjs(today).subtract(chartType === 'monthly' ? 3 : 1, chartType === 'monthly' ? 'month' : 'year').format('YYYY-MM-DD');
    const daily = backPainDailyAverages(records, area, period);
    const point = date => daily.get(date) ?? null;
    const rows = [];
    for (let day = dayjs(start); !day.isAfter(today, 'day'); day = day.add(1, 'day')) {
        const date = day.format('YYYY-MM-DD');
        const previousDate = day.subtract(1, 'year').format('YYYY-MM-DD');
        const previous = chartType !== 'all' && date.slice(5) === previousDate.slice(5) ? point(previousDate) : null;
        rows.push({date, current: point(date), previous});
    }
    const hasPrevious = rows.some(row => row.previous !== null);
    const series = [{key: 'current', label: i18nText('Current'), color: '#1a36c1', dash: []}];
    if (hasPrevious) series.push({key: 'previous', label: i18nText('Year ago'), color: 'gray', dash: [6, 4]});
    const datasets = series.map(({key, label, color, dash}) => ({
        label, borderColor: color, backgroundColor: color, borderDash: dash, fill: false, spanGaps: false, tension: 0,
        pointRadius: 3, pointHoverRadius: 5,
        data: rows.map(row => row[key]?.average ?? null),
        pointLabels: rows.map(row => row[key] ? observationLabel(row[key]) : null)
    }));
    const description = [i18nText('Daily average severity, 0 No pain, 1 Mild, 2 Moderate, 3 Severe, 4 Extreme. {0} to {1}. Missing days are gaps.', dayjs(start).format('DD/MM/YYYY'), dayjs(today).format('DD/MM/YYYY')),
        ...datasets.map(dataset => `${dataset.label}: ${dataset.pointLabels.filter(Boolean).join('; ') || i18nText('No matching check-ins.')}`)].join(' ');
    return {
        rows, hasPrevious, hasData: rows.some(row => row.current !== null || row.previous !== null), description,
        data: {labels: rows.map(row => dayjs(row.date).format('DD/MM/YYYY')), datasets},
        options: {
            locale: displayLocale(), responsive: true, maintainAspectRatio: false, animation: false,
            plugins: {
                title: {display: true, text: i18nText('Daily average back pain /4')},
                tooltip: {callbacks: {title: () => '', label: context => `${context.dataset.label}: ${context.dataset.pointLabels[context.dataIndex]}`}}
            },
            scales: {
                x: {ticks: {autoSkip: true, maxTicksLimit: 8}},
                y: {min: 0, max: 4, ticks: {stepSize: 1, callback: value => BACK_PAIN_SEVERITIES[value].label}}
            }
        }
    };
}
