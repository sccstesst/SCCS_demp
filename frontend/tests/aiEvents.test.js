import test from 'node:test'
import assert from 'node:assert/strict'
import { createAiClient, filterEvents, formatEventTime, makeDetectionFrame, parseDetections, sampleZones } from '../src/aiEvents.js'

test('requests health and encodes session identifiers', async () => {
  const calls = []
  const client = createAiClient('/ai/', async (url, options) => {
    calls.push([url, options.signal])
    return { ok: true, json: async () => [] }
  })
  const signal = new AbortController().signal
  await client.health(signal)
  await client.events('session A/B', signal)
  assert.deepEqual(calls, [['/ai/health', signal], ['/ai/sessions/session%20A%2FB/events', signal]])
})

test('reports missing sessions and other HTTP failures', async () => {
  const client = createAiClient('/ai', async () => ({ ok: false, status: 404 }))
  await assert.rejects(client.events('missing'), error => error.status === 404 && /Không tìm thấy/.test(error.message))
})

test('filters and sorts without mutating the source', () => {
  const events = [
    { action: 'TAKE', cabinet_id: 'A', timestamp: '2026-01-01T00:00:00Z' },
    { action: 'RETURN', cabinet_id: 'A', timestamp: '2026-01-02T00:00:00Z' },
    { action: 'TAKE', cabinet_id: 'B', timestamp: '2026-01-03T00:00:00Z' }
  ]
  assert.deepEqual(filterEvents(events, 'TAKE', 'A'), [events[0]])
  assert.deepEqual(filterEvents(events, 'ALL', 'ALL'), [events[2], events[1], events[0]])
  assert.equal(events[0].cabinet_id, 'A')
  assert.equal(formatEventTime('invalid'), '—')
})

test('starts, sends frames and ends a session', async () => {
  const calls = []
  const client = createAiClient('/ai', async (url, options) => {
    calls.push([url, options.method, JSON.parse(options.body)])
    return { ok: true, json: async () => ({}) }
  })
  const frame = makeDetectionFrame(0, 123, 'PEPSI', 'tray')
  await client.start('S-1', 'CAB-1')
  await client.frame('S-1', frame)
  await client.end('S-1')
  assert.deepEqual(calls, [
    ['/ai/sessions/start', 'POST', { session_id: 'S-1', cabinet_id: 'CAB-1' }],
    ['/ai/sessions/S-1/frames', 'POST', frame], ['/ai/sessions/S-1/end', 'POST', {}]
  ])
})

test('validates custom detections and builds the sample sequence', () => {
  assert.deepEqual(parseDetections('[]'), [])
  const frame = makeDetectionFrame(2, 123, 'PEPSI', 'interaction')
  assert.deepEqual(parseDetections(JSON.stringify(frame.detections)), frame.detections)
  assert.throws(() => parseDetections('{'), /JSON/)
  assert.throws(() => parseDetections('[{"track_id":1,"sku":"X","confidence":2,"bbox":[0,0,1,1]}]'))
  assert.deepEqual(sampleZones(), ['tray', 'tray', 'interaction', 'outside', 'outside', 'interaction', 'tray', 'tray'])
})
