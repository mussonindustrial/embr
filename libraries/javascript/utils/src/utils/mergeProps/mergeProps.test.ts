import { describe, expect, it } from 'vitest'

import mergeProps from './mergeProps'

describe('mergeProps', () => {
  it('lets its own prop replace the one it is given', () => {
    expect(mergeProps({ id: 'a', title: 'A' }, { id: 'b' })).toEqual({
      id: 'b',
      title: 'A',
    })
  })

  it('runs its own handler and then the one it is given', () => {
    const calls: string[] = []
    const merged = mergeProps(
      { onClick: () => calls.push('given') },
      { onClick: () => calls.push('own') }
    )

    ;(merged.onClick as () => void)()

    expect(calls).toEqual(['own', 'given'])
  })

  it('keeps a handler only one side has', () => {
    const onClick = () => {}
    const onFocus = () => {}

    expect(mergeProps({ onClick }, { onFocus })).toEqual({ onClick, onFocus })
  })

  it('does not chain props that only look like handlers', () => {
    const merged = mergeProps({ once: () => 'given' }, { once: () => 'own' })

    expect((merged.once as () => string)()).toBe('own')
  })
})
