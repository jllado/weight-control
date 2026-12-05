const dayNumber = date => Date.parse(date) / 86400000;
const minDays = 4;
const weekDays = 7;
const noiseMultiplier = 3;

export function median(values) {
    values.sort((a, b) => a - b);
    const mid = Math.floor(values.length / 2);
    return values.length % 2 ? values[mid] : (values[mid - 1] + values[mid]) / 2;
}

function fit(points, usualNoise = 0) {
    if (points.length < minDays) return {direction: null, noise: 0};

    const slopes = [];
    const steps = [];
    for (let i = 1; i < points.length; i++) {
        const end = points[i];
        for (let j = 0; j < i; j++) {
            slopes.push((end.value - points[j].value) / (end.day - points[j].day));
        }
        steps.push({change: end.value - points[i - 1].value, days: end.day - points[i - 1].day});
    }
    const slope = median(slopes);
    // Compare movement with typical unexplained day-to-day swings, removing the slope first.
    const noise = median(steps.map(step => Math.abs(step.change - slope * step.days)));
    const sign = Math.sign(slope);
    const span = points.at(-1).day - points[0].day;
    const support = slopes.filter(value => Math.sign(value) === sign).length;
    const advances = steps.filter(step => Math.sign(step.change) === sign).length;
    // Integer ratings can climb in stairs, with equal readings between two distinct advances.
    const staircase = points.length > minDays && advances >= 2 && steps.every(step => step.change * sign >= 0);
    if (sign && support >= slopes.length * 2 / 3 && (advances >= 3 || staircase) &&
        Math.abs(slope) * span > noiseMultiplier * Math.max(noise, usualNoise)) {
        return {direction: sign, slope, noise, span};
    }
    const center = median(points.map(point => point.value));
    const steady = points.filter(point => point.value === center).length >= points.length - 1;
    return {direction: steady ? 0 : null, slope: 0, noise};
}

// A repeated level change has a size but no continuing weekly rate. Once two whole
// weeks describe the same level it is the baseline rather than a recent transition.
function levelShift(points, recent, end, usualNoise) {
    for (let i = minDays; i < points.length; i++) {
        const start = points[i].day;
        if (start <= end - 2 * weekDays) continue;
        const before = points.slice(0, i).filter(point => point.day >= start - weekDays);
        if (before.length < minDays) continue;
        const after = points.slice(i);
        const previous = median(before.map(point => point.value));
        const current = median(after.map(point => point.value));
        const change = current - previous;
        if (Math.abs(change) <= noiseMultiplier * usualNoise) continue;
        // Allow ordinary variation on each plateau while requiring a distinct jump at the boundary.
        const tolerance = Math.abs(change) / 8;
        const near = (point, level) => Math.abs(point.value - level) <= tolerance;
        if (!near(before.at(-1), previous) || !near(after[0], current)) continue;
        const plateau = (segment, level) =>
            segment.filter(point => near(point, level)).length >= Math.max(minDays, segment.length - 1);
        if (!plateau(before, previous) || fit(before, usualNoise).direction) continue;
        // A newly separated cluster can look like a steep slope before it has four observations.
        if (after.length < minDays && after.every(point => near(point, current))) {
            return {status: 'unclear', direction: 0, change: null, changePerWeek: null,
                recentDays: recent.length, provisional: false};
        }
        if (!plateau(after, current)) continue;
        const supportingDays = recent.filter(point => point.day >= start && near(point, current)).length;
        if (supportingDays < minDays) continue;
        const direction = Math.sign(change);
        return {status: direction > 0 ? 'stepUp' : 'stepDown', direction, change, changePerWeek: null,
            recentDays: recent.length, provisional: supportingDays < weekDays};
    }
    return null;
}

export function analyzeRecentTrend(observations, asOf) {
    const end = dayNumber(asOf);
    const points = observations.filter(row => row.date <= asOf && Number.isFinite(row.value))
        .map(row => ({day: dayNumber(row.date), value: row.value}))
        .filter(row => row.day > end - 30)
        .sort((a, b) => a.day - b.day);
    const recent = points.filter(point => point.day > end - weekDays);
    const recentDays = recent.length;
    const neutral = status => {
        const change = status === 'steady' ? 0 : null;
        return {status, direction: 0, change, changePerWeek: change, recentDays, provisional: false};
    };
    if (recentDays < minDays) return neutral('insufficient');

    const prior = fit(points.filter(point => point.day <= end - weekDays));
    const step = levelShift(points, recent, end, prior.noise);
    if (step) return step;
    const week = fit(recent, prior.noise);
    const latest = fit(recent.slice(-minDays), prior.noise);
    // A genuine turn can start halfway through an otherwise well-supported week.
    const earlyTurn = latest.direction && prior.direction !== null && latest.direction !== prior.direction;
    const signal = earlyTurn ? latest : week;
    if (!signal.direction) return neutral(signal.direction === 0 ? 'steady' : 'unclear');

    const direction = signal.direction;
    const turn = prior.direction !== null && direction !== prior.direction;
    // A turn is still provisional while the opening half of the week belongs to the old slope.
    const start = recent[0], middle = recent[minDays - 1];
    const openingMovement = direction * (middle.value - start.value);
    const followsTurn = openingMovement + week.noise >= 0.75 * Math.abs(week.slope) * (middle.day - start.day);
    const fullWeek = recentDays === weekDays && week.direction === direction && (!turn || followsTurn);
    const status = turn ? (direction > 0 ? 'turnUp' : 'turnDown') : (direction > 0 ? 'rising' : 'falling');
    const fitUsed = fullWeek ? week : signal;
    return {status, direction, change: fitUsed.slope * fitUsed.span, changePerWeek: weekDays * fitUsed.slope, recentDays, provisional: !fullWeek};
}
