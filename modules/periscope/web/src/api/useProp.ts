import {
  createContext,
  useCallback,
  useContext,
  useSyncExternalStore,
} from 'react'

import type { UnknownObject } from './types'

type Listener = () => void

type PropStore = {
  props: UnknownObject
  write(path: string, value: unknown): void
  subscribe(listener: Listener): () => void
  notify(): void
}

export type PropSetter<T> = (value: T) => void

const INDEX = /^\d+$/

export function createPropStore(
  writeToHost: (path: string, value: unknown) => void
): PropStore {
  const listeners = new Set<Listener>()

  const store: PropStore = {
    props: {},
    write(path, value) {
      store.props = setIn(store.props, toPath(path), value) as UnknownObject
      store.notify()
      writeToHost(path, value)
    },
    subscribe(listener) {
      listeners.add(listener)
      return () => listeners.delete(listener)
    },
    notify() {
      listeners.forEach((listener) => listener())
    },
  }

  return store
}

export const PropContext = createContext<PropStore | null>(null)

function toPath(path: string) {
  return path.split(/[.[\]]+/).filter(Boolean)
}

export function getIn(source: unknown, path: string): unknown {
  return toPath(path).reduce<unknown>(
    (value, key) => (value == null ? undefined : (value as UnknownObject)[key]),
    source
  )
}

function containerFor(source: unknown, key: string): UnknownObject {
  if (Array.isArray(source)) {
    return [...source] as never
  }

  if (source != null && typeof source === 'object') {
    return { ...source } as UnknownObject
  }

  return (INDEX.test(key) ? [] : {}) as UnknownObject
}

export function setIn(
  source: unknown,
  keys: string[],
  value: unknown
): unknown {
  if (keys.length === 0) {
    return value
  }

  const [key, ...rest] = keys
  const copy = containerFor(source, key)

  copy[key] = setIn(copy[key], rest, value)
  return copy
}

export function rootWrite(
  base: UnknownObject,
  path: string,
  value: unknown
): [name: string, value: unknown] {
  const [name, ...rest] = toPath(path)
  return [name, setIn(base[name], rest, value)]
}

export function replaceEqualDeep<T>(previous: unknown, next: T): T {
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
    const isSame =
      previous instanceof Date &&
      next instanceof Date &&
      previous.getTime() === next.getTime()
    return isSame ? (previous as T) : next
  }

  if (Array.isArray(previous) !== Array.isArray(next)) {
    return next
  }

  const before = previous as UnknownObject
  const after = next as UnknownObject
  const keys = Object.keys(after)
  const result = (Array.isArray(next) ? [] : {}) as UnknownObject
  let isSame = Object.keys(before).length === keys.length

  keys.forEach((key) => {
    result[key] = replaceEqualDeep(before[key], after[key])

    if (result[key] !== before[key]) {
      isSame = false
    }
  })

  return (isSame ? previous : result) as T
}

export function useProp<T = unknown>(path: string): [T, PropSetter<T>] {
  const store = useContext(PropContext)

  if (store == null) {
    throw new Error('useProp must be used inside a React Component.')
  }

  const readValue = useCallback(() => getIn(store.props, path), [store, path])
  const value = useSyncExternalStore(store.subscribe, readValue, readValue) as T

  const setValue = useCallback<PropSetter<T>>(
    (next) => store.write(path, next),
    [store, path]
  )

  return [value, setValue]
}
