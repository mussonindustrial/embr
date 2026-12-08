function isSameDate(previous: unknown, next: unknown) {
  return (
    previous instanceof Date &&
    next instanceof Date &&
    previous.getTime() === next.getTime()
  )
}

/**
 * Returns a value equal to `next` that reuses every part of `previous` that did not change.
 * Objects and arrays that are deeply equal keep their previous identity, so a consumer that
 * compares by identity only sees a change where there is one.
 * @param previous the value handed out last time
 * @param next the new value
 * @returns `previous` when nothing changed, otherwise `next` with its unchanged branches replaced
 */
export default function replaceEqualDeep<T>(previous: unknown, next: T): T {
  if (Object.is(previous, next)) {
    return next
  }

  if (
    typeof previous !== 'object' ||
    typeof next !== 'object' ||
    previous == null ||
    next == null
  ) {
    return next
  }

  if (previous instanceof Date || next instanceof Date) {
    return isSameDate(previous, next) ? (previous as T) : next
  }

  if (Array.isArray(previous) !== Array.isArray(next)) {
    return next
  }

  const before = previous as Record<string, unknown>
  const after = next as Record<string, unknown>
  const keys = Object.keys(after)
  const result = (Array.isArray(next) ? [] : {}) as Record<string, unknown>
  let isSame = Object.keys(before).length === keys.length

  keys.forEach((key) => {
    result[key] = replaceEqualDeep(before[key], after[key])

    if (result[key] !== before[key]) {
      isSame = false
    }
  })

  return (isSame ? previous : result) as T
}
