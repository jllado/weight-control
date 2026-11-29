import dayjs from 'dayjs';
import Routine from '@/model/Routine';
import {madridDate, planningWeek} from '@/model/PlanningWeek';

export const routineDate = key => new Date(key + 'T12:00:00Z');

function covers(period, date) {
    return period.startDate <= date && (period.endDate == null || date <= period.endDate);
}

// The native table consumes Routine. Its opportunity counts for testers must also respect
// days on which they had deselected the routine or assigned it a different frequency.
export default class BetaRoutine extends Routine {
    constructor(choice, checkIns, name) {
        const periods = choice.periods.filter(period => period.frequency === choice.frequency);
        const dates = checkIns.filter(row => row.key === choice.key && row.frequency === choice.frequency && periods.some(period => covers(period, row.date))).map(row => row.date);
        let current = 0;
        let best = 0;
        let previous;
        for (const date of dates) {
            current = previous && dayjs(date).diff(previous, 'day') === 1 ? current + 1 : 1;
            best = Math.max(best, current);
            previous = date;
        }
        super({id: choice.key, name, cadence: choice.frequency, start_date: routineDate(periods[0].startDate), times: dates.map(routineDate),
            last_time_date: previous ? routineDate(previous) : null, current_strike: current, best_strike: best});
        this.periods = periods;
        this.dates = dates;
        this.completed = choice.completed;
    }

    days_last_month(through) {
        const end = madridDate(through);
        const first = dayjs(end).subtract(30, 'day').format('YYYY-MM-DD');
        return this.periods.reduce((days, period) => {
            const start = first > period.startDate ? first : period.startDate;
            const last = period.endDate && period.endDate < end ? period.endDate : end;
            return days + Math.max(0, dayjs(last).diff(start, 'day') + 1);
        }, 0);
    }

    times_last_month(through) {
        const end = madridDate(through);
        const first = dayjs(end).subtract(30, 'day').format('YYYY-MM-DD');
        return this.dates.filter(date => date >= first && date <= end).length;
    }

    weeklyPeriods(from, to, through) {
        return super.weeklyPeriods(from, to, through).filter(start => {
            const end = planningWeek(start).end;
            return this.periods.some(period => period.startDate <= end && (period.endDate == null || period.endDate >= start));
        });
    }
}
