import {
  createContext,
  useCallback,
  useContext,
  useSyncExternalStore,
} from 'react'

import { getIn, setIn, toPath } from '@embr-js/utils'

import type { UnknownObject } from './types'

export type Listener = () => void

export type PropSource<T extends UnknownObject = UnknownObject> = {
  read(): T
  write(path: string, value: unknown): void
  subscribe(listener: Listener): () => void
}

export type PropSetter<T> = (value: T) => void

export const PropContext = createContext<PropSource | null>(null)

export function rootWrite(
  base: UnknownObject,
  path: string,
  value: unknown
): [name: string, value: unknown] {
  const [name, ...rest] = toPath(path)
  return [name, setIn(base[name], rest, value)]
}

export function useProp<T = unknown>(path: string): [T, PropSetter<T>] {
  const source = useContext(PropContext)

  if (source == null) {
    throw new Error('useProp must be used inside a React Component.')
  }

  const readValue = useCallback(
    () => getIn(source.read(), path),
    [source, path]
  )
  const value = useSyncExternalStore(
    source.subscribe,
    readValue,
    readValue
  ) as T

  const setValue = useCallback<PropSetter<T>>(
    (next) => source.write(path, next),
    [source, path]
  )

  return [value, setValue]
}
