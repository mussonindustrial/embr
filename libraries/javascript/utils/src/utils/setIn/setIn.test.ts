import { describe, expect, it } from 'vitest'

import setIn from './setIn'

describe('setIn', () => {
  const source = { a: { b: 1 }, list: [{ x: 1 }] }

  it('sets a nested value on a copy', () => {
    expect(setIn(source, 'list[0].x', 5)).toEqual({
      a: { b: 1 },
      list: [{ x: 5 }],
    })
    expect(source.list[0].x).toBe(1)
  })

  it('creates what is missing', () => {
    expect(setIn(source, ['a', 'c', 'd'], 2)).toEqual({
      a: { b: 1, c: { d: 2 } },
      list: [{ x: 1 }],
    })
    expect(setIn(undefined, 'name', 'ben')).toEqual({ name: 'ben' })
  })

  it('replaces a value that is not an object where the path passes through it', () => {
    expect(setIn({ name: 'text' }, 'name.first', 'b')).toEqual({
      name: { first: 'b' },
    })
  })

  it('creates an array for an index', () => {
    expect(setIn(undefined, 'options[0].label', 'a')).toEqual({
      options: [{ label: 'a' }],
    })
  })

  it('shares the branches the path does not pass through', () => {
    const next = setIn(source, 'a.b', 2) as typeof source

    expect(next.list).toBe(source.list)
  })

  it('returns the value for an empty path', () => {
    expect(setIn(source, [], 7)).toBe(7)
  })
})
