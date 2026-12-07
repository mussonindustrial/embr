import { replaceEqualDeep } from '@embr-js/utils'
import type { PropertyTree } from '@inductiveautomation/perspective-client'

type Listener = () => void

export type PropertyTreeSource<T> = {
  /** The current value. The same object is returned until the tree changes. */
  read(): T
  /** Writes to the tree and tells subscribers at once. */
  write(path: string, value: unknown): void
  /** Calls the listener whenever the value may have changed. Returns a function that stops it. */
  subscribe(listener: Listener): () => void
}

/**
 * Makes a Perspective property tree readable from React with `useSyncExternalStore`.
 *
 * A write shows in the next read without waiting for the tree's own, delayed notification.
 * Reads keep the identity of every part that did not change. The tree is only listened to
 * while something is subscribed.
 * @param tree the property tree to read and write
 * @param read reads the value to hand out from the tree
 * @returns a source with `read`, `write` and `subscribe`
 */
export default function createPropertyTreeSource<T>(
  tree: PropertyTree,
  read: (tree: PropertyTree) => T
): PropertyTreeSource<T> {
  const listeners = new Set<Listener>()
  let value: T | undefined
  let isCurrent = false
  let unsubscribeFromTree = () => {}

  const invalidate = () => {
    isCurrent = false
    listeners.forEach((listener) => listener())
  }

  return {
    read() {
      if (!isCurrent) {
        value = replaceEqualDeep(value, read(tree))
        isCurrent = listeners.size > 0
      }

      return value as T
    },
    write(path, written) {
      tree.write(path, written)
      invalidate()
    },
    subscribe(listener) {
      if (listeners.size === 0) {
        unsubscribeFromTree = tree.subscribe(invalidate)
        isCurrent = false
      }

      listeners.add(listener)

      return () => {
        listeners.delete(listener)

        if (listeners.size === 0) {
          unsubscribeFromTree()
        }
      }
    },
  }
}
