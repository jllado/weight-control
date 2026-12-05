import {analyzeRecentTrend, median} from './RecentTrend.js';

function seriesChange(metric, observations, asOf) {
  const trend = analyzeRecentTrend(observations, asOf);
  if (trend.status === 'insufficient' || trend.status === 'unclear') return null;
  let change = trend.change;
  if (metric.relative) {
    // Scale each exercise/load/measurement separately before combining comparable percentage changes.
    const reference = median(observations.filter(day => day.date <= asOf).map(day => day.value));
    if (reference <= 0) return null;
    change = change * 100 / reference;
  }
  const normalized = change * metric.favorableDirection / metric.unit;
  const turn = ['turnUp', 'turnDown', 'stepUp', 'stepDown'].includes(trend.status);
  return {normalized, provisional: trend.provisional, turn};
}

export function overallRecentTrend(metrics, asOf) {
  let score = 0, coverage = 0, confirmedScore = 0;
  const movements = {
    up: {total: 0, turning: 0, turningMetrics: 0, confirmedTurning: 0},
    down: {total: 0, turning: 0, turningMetrics: 0, confirmedTurning: 0}
  };
  let allSteady = true;
  for (const metric of metrics) {
    const changes = metric.series.map(days => seriesChange(metric, days, asOf)).filter(result => result !== null);
    if (!changes.length) continue;
    const weighted = sum => Math.max(-2, Math.min(2, sum / changes.length)) * metric.weight / 100;
    const contribution = weighted(changes.reduce((sum, item) => sum + item.normalized, 0));
    score += contribution;
    if (contribution !== 0) {
      const movement = contribution > 0 ? movements.up : movements.down;
      const matching = changes.filter(item => Math.sign(item.normalized) === Math.sign(contribution));
      const magnitude = matching.reduce((sum, item) => sum + Math.abs(item.normalized), 0);
      const turning = matching.reduce((sum, item) => sum + (item.turn ? Math.abs(item.normalized) : 0), 0);
      movement.total += Math.abs(contribution);
      if (turning > magnitude / 2) {
        movement.turning += Math.abs(contribution) * turning / magnitude;
        movement.turningMetrics++;
        if (matching.some(item => item.turn && !item.provisional)) movement.confirmedTurning++;
      }
    }
    confirmedScore += weighted(changes.reduce((sum, item) => sum + (item.provisional ? 0 : item.normalized), 0));
    coverage += metric.weight;
    if (changes.some(item => item.normalized !== 0)) allSteady = false;
  }
  // The fixed 100% denominator prevents a single available metric receiving the weight of missing components.
  if (coverage < 50) return {score: null, coverage, label: 'No clear recent change', direction: 0};
  const direction = Math.abs(score) <= 0.2 ? 0 : Math.sign(score);
  const movement = direction > 0 ? movements.up : movements.down;
  const turn = movement.turningMetrics >= 2 && movement.turning > movement.total / 2;
  const provisional = confirmedScore * direction <= 0.2 || (turn && movement.confirmedTurning < 2);
  let label = allSteady ? 'Recently steady' : 'No clear recent change';
  if (direction > 0) {
    label = turn ? (provisional ? 'Possible upturn' : 'Upturn')
      : (provisional ? 'Possible recent improvement' : 'Recent improvement');
  } else if (direction < 0) {
    label = turn ? (provisional ? 'Possible downturn' : 'Downturn')
      : (provisional ? 'Possible recent decline' : 'Recent decline');
  }
  return {score, coverage, label, direction};
}
