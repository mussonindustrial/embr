import { describe, expect, it } from 'vitest'

import toPath from './toPath'

describe('toPath', () => {
  it('splits dots and brackets into keys', () => {
    expect(toPath('options[1].label')).toEqual(['options', '1', 'label'])
  })

  it('returns keys as they are', () => {
    const keys = ['options', '1']

    expect(toPath(keys)).toBe(keys)
  })

  it('reads an empty path as no keys', () => {
    expect(toPath('')).toEqual([])
  })
})
