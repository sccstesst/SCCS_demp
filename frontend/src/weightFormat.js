// Preserve the numeric value supplied by the API without rounding it in the UI.
export function formatWeight(grams) {
  if (typeof grams !== 'number' || !Number.isFinite(grams)) return '—'
  return String(Object.is(grams, -0) ? 0 : grams).replace('.', ',')
}
