import toPath from '../toPath'

const INDEX = /^\d+$/

function copyOrCreate(source: unknown, key: string): Record<string, unknown> {
  if (Array.isArray(source)) {
    return [...source] as never
  }

  if (source != null && typeof source === 'object') {
    return { ...source } as Record<string, unknown>
  }

  return (INDEX.test(key) ? [] : {}) as Record<string, unknown>
}

function setKeys(source: unknown, keys: string[], value: unknown): unknown {
  if (keys.length === 0) {
    return value
  }

  const [key, ...rest] = keys
  const copy = copyOrCreate(source, key)

  copy[key] = setKeys(copy[key], rest, value)
  return copy
}

/**
 * Sets the value at a path on a copy of a nested object or array.
 * The source is not changed. Missing steps are created, as an array when the key is an index.
 * @param source the object or array to copy
 * @param path a dotted and bracketed path, such as `options[1].label`, or its keys
 * @param value the value to set
 * @returns the copy, sharing every branch the path does not pass through
 */
export default function setIn(
  source: unknown,
  path: string | string[],
  value: unknown
): unknown {
  return setKeys(source, toPath(path), value)
}
