import toPath from '../toPath'

/**
 * Reads the value at a path inside a nested object or array.
 * @param source the object or array to read
 * @param path a dotted and bracketed path, such as `options[1].label`, or its keys
 * @returns the value at the path, or undefined when any step is missing
 */
export default function getIn(
  source: unknown,
  path: string | string[]
): unknown {
  return toPath(path).reduce<unknown>(
    (value, key) =>
      value == null ? undefined : (value as Record<string, unknown>)[key],
    source
  )
}
