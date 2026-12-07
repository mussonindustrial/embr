/**
 * Splits a property path into its keys.
 * @param path a dotted and bracketed path, such as `options[1].label`, or its keys
 * @returns the keys of the path, in order
 */
export default function toPath(path: string | string[]): string[] {
  if (Array.isArray(path)) {
    return path
  }

  return path.split(/[.[\]]+/).filter(Boolean)
}
