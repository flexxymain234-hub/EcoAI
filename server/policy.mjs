export const categories = ['PAPER', 'PLASTIC', 'GLASS', 'METAL', 'ORGANIC', 'MIXED', 'ELECTRONICS', 'HAZARDOUS', 'TEXTILE', 'SPECIAL'];
export function applyRules(observation, region, rules, now = new Date()) {
  const confidence = observation.confidence;
  if (!Number.isFinite(confidence) || confidence < 0 || confidence > 1) throw Error('Invalid confidence');
  const match = region && confidence >= .8 && rules.find(r =>
    r.region.toLowerCase() === region.toLowerCase() && r.materialCode === observation.materialCode &&
    r.verified === true && r.source?.startsWith('https://') && new Date(r.validUntil) >= now);
  return {
    name: String(observation.name || 'Неизвестный предмет').slice(0, 200),
    material: String(observation.material || 'Не определён').slice(0, 200), confidence,
    category: match?.category ?? null, instruction: match?.instruction ?? '',
    preparation: match?.preparation ?? '', questions: Array.isArray(observation.questions) ? observation.questions.slice(0, 5).map(String) : [],
    source: match?.source ?? '', region, verified: Boolean(match), special: match?.special === true
  };
}
export function validateCatalog(c) {
  for (const key of ['rules', 'points', 'events', 'products']) if (!Array.isArray(c[key])) throw Error(`Missing array: ${key}`);
  const ruleKeys = new Set();
  for (const r of c.rules) {
    if (!r.region || !r.materialCode || !categories.includes(r.category) || !r.instruction || !r.source?.startsWith('https://') || !Number.isFinite(Date.parse(r.validUntil))) throw Error('Invalid local rule');
    const key = `${r.region.toLowerCase()}|${r.materialCode}`;
    if (ruleKeys.has(key)) throw Error('Conflicting duplicate local rules');
    ruleKeys.add(key);
  }
  for (const p of c.points) {
    if (!p.id || !p.region || !p.name || !p.address || !p.source?.startsWith('https://') || !Number.isFinite(Date.parse(p.verifiedAt)) || !Number.isFinite(Date.parse(p.validUntil)) || !Number.isFinite(p.latitude) || !Number.isFinite(p.longitude) || Math.abs(p.latitude) > 90 || Math.abs(p.longitude) > 180 || !Array.isArray(p.categories) || !p.categories.every(x => categories.includes(x))) throw Error('Invalid collection point');
  }
  for (const e of c.events) if (!e.id || !e.region || !e.name || !e.date || !e.place || !e.organizer || !e.url?.startsWith('https://')) throw Error('Invalid event');
  for (const p of c.products) if (!p.name || !p.url?.startsWith('https://') || p.demo === true) throw Error('Invalid real product');
  if (!c.banner || (c.banner.enabled && (!c.banner.title || !c.banner.url?.startsWith('https://')))) throw Error('Invalid banner');
  return c;
}
