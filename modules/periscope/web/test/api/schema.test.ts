import { describe, expect, it } from 'vitest'
import { fillDefaults } from '../../src/api'

describe('fillDefaults', () => {
  it('keeps given values over defaults', () => {
    expect(fillDefaults({ text: 'a', size: 1 }, { text: 'b' })).toEqual({
      text: 'b',
      size: 1,
    })
  })

  it('fills fields missing from a given object', () => {
    const defaults = { behaviors: { focus: true, select: true } }

    expect(fillDefaults(defaults, { behaviors: { focus: false } })).toEqual({
      behaviors: { focus: false, select: true },
    })
  })

  it('fills nested objects at any depth', () => {
    const defaults = { a: { b: { c: 1, d: 2 } } }

    expect(fillDefaults(defaults, { a: { b: { c: 3 } } })).toEqual({
      a: { b: { c: 3, d: 2 } },
    })
  })

  it('keeps given arrays and nulls whole', () => {
    const defaults = { items: [1, 2], config: { a: 1 } }

    expect(fillDefaults(defaults, { items: [3], config: null })).toEqual({
      items: [3],
      config: null,
    })
  })
})
