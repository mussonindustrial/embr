import React, {
  memo,
  MutableRefObject,
  ReactElement,
  ReactNode,
  useCallback,
  useEffect,
  useMemo,
  useRef,
} from 'react'
import { useIsomorphicLayoutEffect } from '@embr-js/utils'

import { ComponentReactContext } from './context'
import type { ComponentContext, DefinedComponent } from './periscopeApi'
import { Root, RootContext, RootHost, RootOptions } from './Root'
import type { UnknownObject } from './types'
import { createPropStore, PropContext, useProp } from './useProp'

export type ComponentHost = {
  props: {
    values: UnknownObject
    write(path: string, value: unknown): void
  }
  root: {
    attributes(options: RootOptions): object
    attributesKey: string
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

export function createAttributesKey(className: unknown, style: unknown) {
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

  const propStore = useMemo(
    () =>
      createPropStore((path, value) => latest.current.props.write(path, value)),
    []
  )

  propStore.props = host.props.values
  useEffect(() => propStore.notify())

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

  const rootHost = useMemo<RootHost>(
    () => ({
      attributes: (options) => latest.current.root.attributes(options),
      mount,
      element,
    }),
    [mount, element, host.root.attributesKey]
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
    <PropContext.Provider value={propStore}>
      <ComponentReactContext.Provider value={context}>
        <RootContext.Provider value={rootHost}>
          <RenderedComponent
            component={component}
            values={host.props.values}
            context={context}
            mountedRootCount={mountedRootCount}
          />
        </RootContext.Provider>
      </ComponentReactContext.Provider>
    </PropContext.Provider>
  )
}
