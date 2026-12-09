import React, {
  memo,
  MutableRefObject,
  ReactElement,
  ReactNode,
  useCallback,
  useMemo,
  useRef,
  useSyncExternalStore,
} from 'react'
import { useIsomorphicLayoutEffect } from '@embr-js/utils'

import { ComponentReactContext } from './context'
import type { ComponentContext, DefinedComponent } from './periscopeApi'
import { Root, RootContext, RootHost, RootOptions } from './Root'
import type { UnknownObject } from './types'
import { PropContext, PropSource, useProp } from './useProp'

type RootAttributes = object & { className?: unknown; style?: unknown }

export type ComponentHost = {
  props: PropSource
  root: {
    attributes(options: RootOptions): RootAttributes
    setElement?(element: Element | null): void
  }
  context: Pick<
    ComponentContext,
    'children' | 'ChildSlot' | 'mode' | 'delegate'
  >
  setProxyTarget?(target: unknown): void
  perspective(): ComponentContext['perspective']
}

function createJavaScriptProxyHook(latest: MutableRefObject<ComponentHost>) {
  return function useJavaScriptProxy(target: unknown) {
    useIsomorphicLayoutEffect(() => {
      latest.current.setProxyTarget?.(target)
      return () => latest.current.setProxyTarget?.(undefined)
    }, [target])
  }
}

function createAttributesKey({ className, style }: RootAttributes) {
  return JSON.stringify([className, style])
}

function isEmpty(node: ReactNode) {
  return node == null || typeof node === 'boolean'
}

const RenderedComponent = memo(function RenderedComponent({
  component,
  values,
  context,
  mountedRootCount,
}: {
  component: DefinedComponent
  values: UnknownObject
  context: ComponentContext
  mountedRootCount: MutableRefObject<number>
}) {
  const node = component.render(values as never, context)
  const empty = isEmpty(node)

  useIsomorphicLayoutEffect(() => {
    if (!empty && mountedRootCount.current !== 1) {
      throw new Error(
        `'${component.displayName}' must render one Root as its outermost element.`
      )
    }
  })

  return <>{node}</>
})

export function HostedComponent({
  component,
  host,
}: {
  component: DefinedComponent
  host: ComponentHost
}): ReactElement {
  const latest = useRef(host)
  latest.current = host
  const mountedRootCount = useRef(0)

  const { read, subscribe } = host.props
  const values = useSyncExternalStore(subscribe, read, read)

  const mount = useMemo(
    () => () => {
      mountedRootCount.current += 1
      return () => {
        mountedRootCount.current -= 1
      }
    },
    []
  )

  const element = useCallback(
    (node: Element | null) => latest.current.root.setElement?.(node),
    []
  )

  const useJavaScriptProxy = useMemo(
    () => createJavaScriptProxyHook(latest),
    []
  )

  const attributesKey = createAttributesKey(host.root.attributes({}))

  const rootHost = useMemo<RootHost>(
    () => ({
      attributes: (options) => latest.current.root.attributes(options),
      mount,
      element,
    }),
    [mount, element, attributesKey]
  )

  const { children, ChildSlot, mode, delegate } = host.context

  const context = useMemo<ComponentContext>(
    () => ({
      children,
      ChildSlot,
      Root,
      useProp: useProp as ComponentContext['useProp'],
      useJavaScriptProxy,
      mode,
      delegate,
      get perspective() {
        return latest.current.perspective()
      },
    }),
    [children, ChildSlot, mode, delegate, useJavaScriptProxy]
  )

  return (
    <PropContext.Provider value={host.props}>
      <ComponentReactContext.Provider value={context}>
        <RootContext.Provider value={rootHost}>
          <RenderedComponent
            component={component}
            values={values}
            context={context}
            mountedRootCount={mountedRootCount}
          />
        </RootContext.Provider>
      </ComponentReactContext.Provider>
    </PropContext.Provider>
  )
}
