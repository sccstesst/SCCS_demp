import test from 'node:test'
import assert from 'node:assert/strict'
import { appendReading, parseCabinetQr, scaleReading } from '../src/scanScale.js'

test('reads cabinet QR URLs and tokens', () => {
  assert.equal(parseCabinetQr('https://example.test/cabinet.html?qr=abc-123'), 'abc-123')
  assert.equal(parseCabinetQr('/cabinet.html?qr=abc_123'), 'abc_123')
  assert.equal(parseCabinetQr(' abc-123 '), 'abc-123')
  assert.throws(() => parseCabinetQr('https://example.test/other?qr=abc'))
  assert.throws(() => parseCabinetQr(''))
})

test('only shows fresh readings for the matching online cabinet', () => {
  const now = Date.parse('2027-01-02T08:00:00Z')
  const cabinet = { code: 'CAB-01' }
  const monitor = { cabinetId: 'cab-01', staleAfterSeconds: 10, lastWeightReceivedAt: '2027-01-02T08:00:00Z',
    state: { brokerConnected: true, deviceOnline: true, scaleOnline: true, grams: 123.4 } }
  assert.deepEqual(scaleReading(cabinet, monitor, now), { kind: 'fresh', grams: 123.4, timestamp: now })
  assert.equal(scaleReading({ code: 'CAB-02' }, monitor, now).kind, 'mismatch')
  assert.equal(scaleReading(cabinet, monitor, now + 11000).kind, 'stale')
  assert.equal(scaleReading(cabinet, { ...monitor, state: { ...monitor.state, scaleOnline: false } }, now).kind, 'offline')
  assert.equal(scaleReading(cabinet, { ...monitor, lastWeightReceivedAt: 'invalid' }, now).kind, 'stale')
  assert.equal(scaleReading(cabinet, { ...monitor, state: { ...monitor.state, grams: null } }, now).kind, 'stale')
})

test('keeps at most 60 distinct fresh samples', () => {
  let history = []
  for (let i = 0; i < 65; i++) history = appendReading(history, { kind: 'fresh', timestamp: i, grams: i })
  assert.equal(history.length, 60)
  assert.equal(appendReading(history, { kind: 'fresh', timestamp: 64, grams: 99 }), history)
  assert.equal(appendReading(history, { kind: 'stale' }), history)
})
