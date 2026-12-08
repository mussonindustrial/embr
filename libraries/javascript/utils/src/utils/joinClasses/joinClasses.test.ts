import { describe, expect, it } from 'vitest'

import joinClasses from './joinClasses'

describe('joinClasses', () => {
  it('joins class names with spaces', () => {
    expect(joinClasses('card', 'wide')).toBe('card wide')
  })

  it('leaves out empty values', () => {
    expect(joinClasses('card', undefined, null, false, '')).toBe('card')
  })

  it('keeps a repeated class once', () => {
    expect(joinClasses('card wide', 'card')).toBe('card wide')
  })

  it('returns undefined when there are no classes', () => {
    expect(joinClasses()).toBeUndefined()
    expect(joinClasses(undefined, '')).toBeUndefined()
  })
})
