import { describe, expect, it } from 'vitest'

import replaceEqualDeep from './replaceEqualDeep'

describe('replaceEqualDeep', () => {
  it('keeps the identity of everything that did not change', () => {
    const previous = {
      title: 'Pump',
      rows: [{ id: 1 }, { id: 2 }],
      config: { on: true },
    }
    const next = {
      title: 'Pump',
      rows: [{ id: 1 }, { id: 3 }],
      config: { on: true },
    }

    const shared = replaceEqualDeep(previous, next)

    expect(shared).toEqual(next)
    expect(shared).not.toBe(previous)
    expect(shared.config).toBe(previous.config)
    expect(shared.rows).not.toBe(previous.rows)
    expect(shared.rows[0]).toBe(previous.rows[0])
    expect(shared.rows[1]).not.toBe(previous.rows[1])
  })

  it('returns the previous value when nothing changed', () => {
    const previous = { rows: [{ id: 1 }], style: { classes: '' } }

    expect(
      replaceEqualDeep(previous, { rows: [{ id: 1 }], style: { classes: '' } })
    ).toBe(previous)
    expect(replaceEqualDeep(previous, { rows: [{ id: 1 }] })).not.toBe(previous)
    expect(replaceEqualDeep([1, 2], { 0: 1, 1: 2 })).toEqual({ 0: 1, 1: 2 })
  })
})
