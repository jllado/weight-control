import dayjs from 'dayjs';
import {weekdayRange} from './PlanningWeek';

export function buildReflectionPrompt(date) {
    return `Draft the daily reflection for ${date} from evidence through that date. Separately review every current Coach warning using today's evidence, show each rolling window, current metric and goal, then ask me to confirm the exact reflection and warningReview before saving them together.`;
}

export function buildWeeklyReflectionPrompt({periodStart, fridayDate, transition, snapshot}) {
    const periodEnd = snapshot.periodEnd || fridayDate;
    const outcomeStart = snapshot.followUpStart || periodEnd;
    const outcomeEnd = snapshot.followUpEnd || dayjs(periodEnd).add(2, 'day').format('YYYY-MM-DD');
    const range = weekdayRange(periodStart, periodEnd);
    const trainingEvidence = snapshot.workoutTargets?.schedule
        ? 'In Training and recovery, compare scheduled and recorded dates. Identify moved sessions and those still unrecorded at week end. Describe partial completion separately and acknowledge dates with unavailable plan evidence.'
        : 'The saved report has no session-by-session schedule evidence. Leave moved or missed sessions unknown.';
    const routineCheckIn = [
        'Before drafting or summarizing the report, ask “How did your usual routine feel this week: manageable, a stretch, or too much?” Use the exact wording even for an earlier week.',
        'If I tell you I chose and took a lighter week, ask instead “What did you miss about your usual routine, and what felt good to return to?”',
        'For a partly answered lighter-week question, ask only about the unanswered part. If an answer is needed, reply only with the question in plain text and wait.',
        'Accept one of the choices or my own words in chat. Use my answer in the Routines section, or continue if I choose to skip. I decide when to take a lighter week.'
    ].join(' ');
    return `Review the saved ${range} ${transition ? 'short transition ' : ''}summary ending ${periodEnd} (${periodStart} to ${periodEnd}) using the immutable snapshot. ${routineCheckIn} Then draft the weekly reflection. For progress weight and blood-pressure averages, use the label “${range} average” with the snapshot's full period dates and reading count. Describe selected outcomes as readings with their measured dates in the ${weekdayRange(outcomeStart, outcomeEnd)} window ${outcomeStart} to ${outcomeEnd}. Do not call an average a single weekly measurement or copy ambiguous wording from the saved reflection. ${trainingEvidence} Keep the overall summary and all six required sections concise: one finding and one action per section, no repeated snapshot data, and one to three next-week actions. Separately review every current Coach warning using today's evidence and show each rolling window, current metric and goal. Then ask me to confirm the exact reflection and warningReview before saving them together. Make no writes before my confirmation.`;
}
