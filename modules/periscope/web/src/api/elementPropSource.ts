import type { UnknownObject } from './types'
import { Listener, PropSource, rootWrite } from './useProp'

type WrittenProps = Record<string, { base: unknown; value: unknown }>

export type ElementPropSource = PropSource & {
  deliver(given: UnknownObject): void
}

function mergeWritten(given: UnknownObject, written: WrittenProps) {
  const merged = { ...given }

  Object.entries(written).forEach(([name, { base, value }]) => {
    if (Object.is(base, given[name])) {
      merged[name] = value
    }
  })

  return merged
}

export function createElementPropSource(): ElementPropSource {
  const listeners = new Set<Listener>()
  let given: UnknownObject = {}
  let written: WrittenProps = {}
  let merged: UnknownObject | undefined

  const read = () => {
    merged ??= mergeWritten(given, written)
    return merged
  }

  return {
    read,
    deliver(next) {
      if (next !== given) {
        given = next
        merged = undefined
      }
    },
    write(path, value) {
      const [name, next] = rootWrite(read(), path, value)
      written = { ...written, [name]: { base: given[name], value: next } }
      merged = undefined
      listeners.forEach((listener) => listener())
    },
    subscribe(listener) {
      listeners.add(listener)
      return () => listeners.delete(listener)
    },
  }
}
