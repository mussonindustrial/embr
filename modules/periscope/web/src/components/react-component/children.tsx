import React, {
  ElementType,
  ForwardedRef,
  forwardRef,
  useCallback,
  useLayoutEffect,
  useMemo,
  useRef,
  useSyncExternalStore,
} from 'react'
import {
  ComponentStore,
  ComponentStoreState,
  layoutCallbackCreator,
} from '@inductiveautomation/perspective-client'
import type { DesignerComponentStore } from '@inductiveautomation/perspective-designer'
import { comparer, reaction } from 'mobx'
import { assignRef, replaceEqualDeep, uniqueClasses } from '@embr-js/utils'
import {
  getSelectedPaths,
  isDesigning,
  isPreviewing,
} from '@embr-js/perspective-client'

import {
  Child,
  ChildSlotComponent,
  ChildSlotProps,
  slotChildren,
  useComponentContext,
  UnknownObject,
  useLatest,
} from '@/api'
import { DROP_ZONE, PLACEHOLDER, registerSlot, SlotOptions } from './placement'
import { onPreviewPosition, findPreviewPosition } from './position-previews'

export type Children = { stores: ComponentStore[]; items: Child[] }

type ChildEntry = {
  store: ComponentStore
  position: UnknownObject
  child: Child
}

type MeasuredChild = ComponentStore &
  Pick<DesignerComponentStore, 'deferredForceUpdateComputedStyleValues'>

type ChildrenSource = {
  read(defaults: UnknownObject): Children
  subscribe(onChange: () => void): () => void
}

const NO_CHILDREN: Children = { stores: [], items: [] }

function subscribeToNothing() {
  return () => {}
}

function useSlotRef(
  ref: ForwardedRef<HTMLElement>,
  isDesignable: boolean,
  options: SlotOptions
) {
  const latestOptions = useLatest(options)

  return useCallback(
    (element: HTMLElement | null) => {
      assignRef(ref, element)

      if (element != null && isDesignable) {
        registerSlot(element, () => latestOptions.current)
      }
    },
    [ref, isDesignable, latestOptions]
  )
}

export const ChildSlot = forwardRef<HTMLElement, ChildSlotProps>(
  function ChildSlot(
    {
      as,
      where,
      positionChild,
      resize,
      placeholder,
      children: renderChild,
      ...attributes
    },
    ref
  ) {
    const { children, mode } = useComponentContext()
    const isDesignable = mode !== 'session'
    const slotOptions = { positionChild, resize }
    const slotRef = useSlotRef(ref, isDesignable, slotOptions)

    const Tag = (as ?? 'div') as ElementType
    const placedChildren = slotChildren(children, where, renderChild)
    const shownPlaceholder =
      mode === 'design' && placedChildren.length === 0 ? placeholder : undefined
    const dropZone = isDesignable
      ? { [DROP_ZONE]: JSON.stringify(where ?? {}) }
      : {}

    return (
      <Tag {...attributes} ref={slotRef} {...dropZone}>
        {placedChildren}
        {shownPlaceholder == null ? null : (
          <div {...{ [PLACEHOLDER]: '' }}>{shownPlaceholder}</div>
        )}
      </Tag>
    )
  }
) as ChildSlotComponent

function getName(store: ComponentStore): string {
  return String(store.meta.read('name') ?? '')
}

function createChild(
  store: ComponentStore,
  index: number,
  position: UnknownObject
): Child {
  const key = store.addressPathString

  return {
    key,
    index,
    name: getName(store),
    type: store.def.type,
    position,
    selected: false,
    render: (options) => {
      const Component = store.getComponent()
      const layout = layoutCallbackCreator.forClassAndStyle(
        () => options?.style ?? {},
        uniqueClasses(options?.className)
      )

      return <Component key={key} layout={layout} />
    },
  }
}

function updateEntry(
  previous: ChildEntry | undefined,
  store: ComponentStore,
  index: number,
  defaults: UnknownObject
): ChildEntry {
  const isSameStore = previous?.store === store
  const position = replaceEqualDeep(
    isSameStore ? previous?.position : undefined,
    {
      ...defaults,
      ...(store.position.read() as UnknownObject),
      ...findPreviewPosition(store),
    }
  )

  const isSameName = previous?.child.name === getName(store)

  if (isSameStore && isSameName && previous?.position === position) {
    return previous
  }

  return { store, position, child: createChild(store, index, position) }
}

function isSameItems<T>(next: T[], previous: T[]): boolean {
  if (next.length !== previous.length) {
    return false
  }

  return next.every((item, index) => item === previous[index])
}

function subscribeToEachChild(
  stores: ComponentStore[],
  onChange: () => void
): () => void {
  const unsubscribes = stores.flatMap((child) => [
    child.position.subscribe(onChange),
    child.meta.subscribe(onChange),
  ])

  return () => unsubscribes.forEach((unsubscribe) => unsubscribe())
}

export function createChildrenSource(store: ComponentStore): ChildrenSource {
  let entries: ChildEntry[] = []
  let children = NO_CHILDREN

  return {
    read(defaults) {
      const next = store.children.map((child, index) =>
        updateEntry(entries[index], child, index, defaults)
      )

      if (!isSameItems(next, entries)) {
        entries = next
        children = {
          stores: next.map((entry) => entry.store),
          items: next.map((entry) => entry.child),
        }
      }

      return children
    },
    subscribe(onChange) {
      let unsubscribeChildren = subscribeToEachChild(store.children, onChange)

      const onChildrenChange = () => {
        unsubscribeChildren()
        unsubscribeChildren = subscribeToEachChild(store.children, onChange)
        onChange()
      }

      const stopWatchingOrder = reaction(
        () => [...store.children],
        onChildrenChange,
        { equals: comparer.shallow }
      )
      const unsubscribeStore = store.subscribe(
        onChildrenChange,
        ComponentStoreState.children
      )
      const unsubscribePreviews = onPreviewPosition(onChange)

      return () => {
        stopWatchingOrder()
        unsubscribeStore?.()
        unsubscribePreviews()
        unsubscribeChildren()
      }
    },
  }
}

function isMeasuredChild(store: ComponentStore): store is MeasuredChild {
  return 'deferredForceUpdateComputedStyleValues' in store
}

function findStoresToMeasure(children: Children, previous: Children) {
  const previousItems = new Set(previous.items)
  const selected = getSelectedPaths()

  return children.stores.filter(
    (store, index) =>
      !previousItems.has(children.items[index]) ||
      holdsSelection(store.path, selected)
  )
}

function useMeasureAfterRender(children: Children) {
  const previousChildren = useRef(NO_CHILDREN)

  useLayoutEffect(() => {
    const stale = findStoresToMeasure(children, previousChildren.current)
    previousChildren.current = children

    stale
      .filter(isMeasuredChild)
      .forEach((store) => store.deferredForceUpdateComputedStyleValues())
  }, [children])
}

export function useChildren(
  store: ComponentStore,
  defaults?: UnknownObject
): Children {
  const source = useMemo(() => createChildrenSource(store), [store])
  const subscribe = defaults == null ? subscribeToNothing : source.subscribe
  const read = () => (defaults == null ? NO_CHILDREN : source.read(defaults))
  const children = useSyncExternalStore(subscribe, read, read)

  useMeasureAfterRender(children)

  return children
}

function holdsSelection(path: string | undefined, selected: string[]) {
  if (path == null) {
    return false
  }

  return selected.some((item) => item === path || item.startsWith(`${path}:`))
}

function subscribeToSelection(onChange: () => void) {
  return reaction(() => getSelectedPaths().join('|'), onChange)
}

export function useSelectedChild(children: Children): Child | undefined {
  const isWatching = children.stores.length > 0 && isDesigning()

  return useSyncExternalStore(
    isWatching ? subscribeToSelection : subscribeToNothing,
    () => findSelectedChild(children, isWatching)
  )
}

function findSelectedChild(
  children: Children,
  isWatching: boolean
): Child | undefined {
  if (!isWatching || isPreviewing()) {
    return undefined
  }

  const selected = getSelectedPaths()
  const index = children.stores.findIndex((store) =>
    holdsSelection(store.path, selected)
  )

  return children.items[index]
}
