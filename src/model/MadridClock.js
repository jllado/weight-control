import dayjs from 'dayjs';
import utc from 'dayjs/plugin/utc.js';

dayjs.extend(utc);

const madridClock = new Intl.DateTimeFormat('en-GB', {timeZone: 'Europe/Madrid',
    year: 'numeric', month: '2-digit', day: '2-digit', hour: '2-digit', minute: '2-digit', second: '2-digit', hourCycle: 'h23'});

export function madridClockTimestamp(date) {
    const parts = Object.fromEntries(madridClock.formatToParts(date).map(part => [part.type, part.value]));
    return Date.UTC(Number(parts.year), Number(parts.month) - 1, Number(parts.day), Number(parts.hour), Number(parts.minute), Number(parts.second), date.getUTCMilliseconds());
}

function madridOffsetAt(time) {
    return madridClockTimestamp(new Date(time)) - time;
}

function madridInstant(wall) {
    const before = wall.valueOf() - madridOffsetAt(wall.subtract(1, 'day').valueOf());
    const after = wall.valueOf() - madridOffsetAt(wall.add(1, 'day').valueOf());
    if (before === after) return new Date(before);
    // As in Madrid's local Date constructor and Java atZone, choose the earlier repeated hour and advance a skipped hour.
    const earlier = new Date(Math.min(before, after));
    return madridClockTimestamp(earlier) === wall.valueOf() ? earlier : new Date(Math.max(before, after));
}

export function previousMadridMonth(date) {
    return madridInstant(dayjs.utc(madridClockTimestamp(date)).subtract(1, 'month'));
}

export function nextMadridMidnight(date) {
    return madridInstant(dayjs.utc(madridClockTimestamp(date)).add(1, 'day').startOf('day'));
}
