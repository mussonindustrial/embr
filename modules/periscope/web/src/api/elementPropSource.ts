import type { UnknownObject } from './types'
import { Listener, PropSource, rootWrite } from './useProp'

type WrittenProp = { givenValue: unknown; writtenValue: unknown }

type WrittenProps = Record<string, WrittenProp>

export type ElementPropSource = PropSource & {
  setGivenProps(givenProps: UnknownObject): void
  notifyListeners(): void
}

function applyWrittenProps(
  givenProps: UnknownObject,
  writtenProps: WrittenProps
): UnknownObject {
  const props = { ...givenProps }

  Object.entries(writtenProps).forEach(
    ([name, { givenValue, writtenValue }]) => {
      const isStillGiven = Object.is(givenValue, givenProps[name])

      if (isStillGiven) {
        props[name] = writtenValue
      }
    }
  )

  return props
}

export function createElementPropSource(): ElementPropSource {
  const listeners = new Set<Listener>()
  let givenProps: UnknownObject = {}
  let writtenProps: WrittenProps = {}
  let props: UnknownObject | undefined

  const read = () => {
    props ??= applyWrittenProps(givenProps, writtenProps)
    return props
  }

  const notifyListeners = () => listeners.forEach((listener) => listener())

  return {
    read,
    setGivenProps(nextGivenProps) {
      if (nextGivenProps !== givenProps) {
        givenProps = nextGivenProps
        props = undefined
      }
    },
    write(path, value) {
      const [name, writtenValue] = rootWrite(read(), path, value)
      const givenValue = givenProps[name]

      writtenProps = { ...writtenProps, [name]: { givenValue, writtenValue } }
      props = undefined
      notifyListeners()
    },
    notifyListeners,
    subscribe(listener) {
      listeners.add(listener)
      return () => listeners.delete(listener)
    },
  }
}
