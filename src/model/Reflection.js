import dayjs from 'dayjs';
import {weekdayRange} from './PlanningWeek';

function reviewAndSave(period) {
    return [
        "Use today's evidence to review every active warning and check for new warnings even if none are active. Show each warning's rolling window, current metric and goal.",
        'Before showing me the proposal, have the app check that the complete draft and warning review can be saved together, even if a reflection already exists. Fix any issues and wait for a successful check. Show me the reflection in plain language and explain which warnings would stay active, close or open. Say when there are no changes.',
        `Ask me to confirm once. With my approval, save both together once. In the same turn, read back the saved reflection for that ${period} and the current warnings. Check that both match what I approved before reporting success.`,
        'Check both records before retrying any save. Ask again only if the reflection or warning changes would materially differ from what I approved.'
    ].join(' ');
}

export function buildReflectionPrompt(date) {
    return `Draft the daily reflection for ${date} from evidence through that date. Compare my recorded workouts with the plan that applied, then give my plan progress rating and explain why. ${reviewAndSave('date')}`;
}

export function buildWeeklyReflectionPrompt({periodStart, fridayDate, transition, snapshot}) {
    const periodEnd = snapshot.periodEnd || fridayDate;
    const outcomeStart = snapshot.followUpStart || periodEnd;
    const outcomeEnd = snapshot.followUpEnd || dayjs(periodEnd).add(2, 'day').format('YYYY-MM-DD');
    const range = weekdayRange(periodStart, periodEnd, 'en');
    const trainingEvidence = snapshot.workoutTargets?.schedule
        ? 'In Training and recovery, compare recorded workouts with the plan that applied, including scheduled and recorded dates. Identify moved sessions and those still unrecorded at week end. Describe partial completion separately and acknowledge dates with unavailable plan evidence.'
        : 'Compare recorded workouts with the plan targets available in the saved report. It has no session-by-session schedule evidence. Leave moved or missed sessions unknown.';
    const routineCheckIn = [
        'Before drafting or summarizing the report, ask “How did your usual routine feel this week: manageable, a stretch, or too much?” Use the exact wording even for an earlier week.',
        'If I tell you I chose and took a lighter week, ask instead “What did you miss about your usual routine, and what felt good to return to?”',
        'For a partly answered lighter-week question, ask only about the unanswered part. If an answer is needed, reply only with the question in plain text and wait.',
        'Accept one of the choices or my own words in chat. Use my answer in the Routines section, or continue if I choose to skip. I decide when to take a lighter week.'
    ].join(' ');
    return `Review the saved ${range} ${transition ? 'short transition ' : ''}summary ending ${periodEnd} (${periodStart} to ${periodEnd}) using the immutable snapshot. ${routineCheckIn} Then draft the weekly reflection. For progress weight and blood-pressure averages, use the label “${range} average” with the snapshot's full period dates and reading count. Describe selected outcomes as readings with their measured dates in the ${weekdayRange(outcomeStart, outcomeEnd, 'en')} window ${outcomeStart} to ${outcomeEnd}. Do not call an average a single weekly measurement or copy ambiguous wording from the saved reflection. ${trainingEvidence} Keep the overall summary and all six required sections concise: one finding and one action per section, no repeated snapshot data, and one to three next-week actions. Explain any recorded workout rating you use. ${reviewAndSave('week')}`;
}
