type Props = Record<string, unknown>
type Handler = (...args: unknown[]) => void

function isHandler(name: string, value: unknown): value is Handler {
  return /^on[A-Z]/.test(name) && typeof value === 'function'
}

/**
 * Merges two sets of React element props.
 * A prop in `own` replaces the same prop in `base`, except event handlers: where both have
 * an `onX` handler, the merged handler calls the one in `own` and then the one in `base`.
 * @param base the props to start from
 * @param own the props that take precedence
 * @returns the merged props
 */
export default function mergeProps(base: Props, own: Props): Props {
  const merged: Props = { ...base, ...own }

  Object.entries(own).forEach(([name, handler]) => {
    const inner = base[name]

    if (isHandler(name, handler) && isHandler(name, inner)) {
      merged[name] = (...args: unknown[]) => {
        handler(...args)
        inner(...args)
      }
    }
  })

  return merged
}
