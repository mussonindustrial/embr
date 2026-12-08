import { describe, expect, it } from 'vitest'

import getIn from './getIn'

describe('getIn', () => {
  const props = {
    options: [{ label: 'A' }, { label: 'B' }],
    config: { on: true },
  }

  it('reads nested values', () => {
    expect(getIn(props, 'options[1].label')).toBe('B')
    expect(getIn(props, 'config.on')).toBe(true)
  })

  it('reads by keys', () => {
    expect(getIn(props, ['options', '0', 'label'])).toBe('A')
  })

  it('reads undefined where a step is missing', () => {
    expect(getIn(props, 'missing.deep')).toBeUndefined()
  })
})
