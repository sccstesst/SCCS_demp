import test from 'node:test'
import assert from 'node:assert/strict'
import { sessionPresentation } from '../src/cabinetSessionPresentation.js'

test('presents known session states and explicit completion', () => {
  assert.equal(sessionPresentation('OPEN_PENDING').step, 1)
  assert.equal(sessionPresentation('ACTIVE').step, 2)
  assert.equal(sessionPresentation(null, true).step, 3)
})

test('does not present an unknown state as active or complete', () => {
  assert.equal(sessionPresentation('OTHER').step, 0)
  assert.equal(sessionPresentation(null).tone, 'idle')
})
