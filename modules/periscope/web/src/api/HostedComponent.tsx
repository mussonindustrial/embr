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
import type { ComponentProps } from '@inductiveautomation/perspective-client'
import { useIsomorphicLayoutEffect } from '@embr-js/utils'

import { ComponentReactContext } from './context'
import type {
  Child,
  ChildSlotProps,
  ComponentContext,
  ComponentDelegate,
  ComponentMode,
  DefinedComponent,
} from './periscopeApi'
import { Root, RootContext, RootHost, RootOptions } from './Root'
import type { UnknownObject } from './types'
import { useLatest } from './useLatest'
import { PropContext, PropSource, useProp } from './useProp'

type RootAttributes = object & { className?: unknown; style?: unknown }

export type ComponentHost = {
  propSource: PropSource
  root: {
    attributes(options: RootOptions): RootAttributes
    setElement?(element: Element | null): void
  }
  children: Child[]
  ChildSlot: (props: ChildSlotProps) => ReactElement | null
  mode: ComponentMode
  delegate: ComponentDelegate
  componentProps(): ComponentProps<UnknownObject>
  setJavaScriptProxyTarget?(target: unknown): void
}

type HostRef = MutableRefObject<ComponentHost>

type HostedComponentProps = {
  component: DefinedComponent
  host: ComponentHost
}

type RenderedComponentProps = {
  component: DefinedComponent
  props: UnknownObject
  context: ComponentContext
  mountedRootCount: MutableRefObject<number>
}

function createJavaScriptProxyTargetHook(latestHost: HostRef) {
  return function useJavaScriptProxyTarget(target: unknown) {
    useIsomorphicLayoutEffect(() => {
      latestHost.current.setJavaScriptProxyTarget?.(target)
      return () => latestHost.current.setJavaScriptProxyTarget?.(undefined)
    }, [target])
  }
}

function createRootAttributesKey({ className, style }: RootAttributes) {
  return JSON.stringify([className, style])
}

function isEmptyRender(node: ReactNode) {
  return node == null || typeof node === 'boolean'
}

function useMountedRootCount() {
  const mountedRootCount = useRef(0)

  const countMountedRoot = useCallback(() => {
    mountedRootCount.current += 1

    return () => {
      mountedRootCount.current -= 1
    }
  }, [])

  return { mountedRootCount, countMountedRoot }
}

function useRootHost(
  host: ComponentHost,
  latestHost: HostRef,
  countMountedRoot: RootHost['countMountedRoot']
): RootHost {
  const rootAttributesKey = createRootAttributesKey(host.root.attributes({}))

  const setElement = useCallback(
    (element: Element | null) => latestHost.current.root.setElement?.(element),
    [latestHost]
  )

  return useMemo(
    () => ({
      attributes: (options) => latestHost.current.root.attributes(options),
      countMountedRoot,
      setElement,
    }),
    [latestHost, countMountedRoot, setElement, rootAttributesKey]
  )
}

function useHostedContext(
  host: ComponentHost,
  latestHost: HostRef
): ComponentContext {
  const { children, ChildSlot, mode, delegate } = host

  const useJavaScriptProxyTarget = useMemo(
    () => createJavaScriptProxyTargetHook(latestHost),
    [latestHost]
  )

  return useMemo(
    () => ({
      children,
      ChildSlot,
      Root,
      useProp: useProp as ComponentContext['useProp'],
      useJavaScriptProxyTarget,
      mode,
      delegate,
      get component() {
        return latestHost.current.componentProps()
      },
    }),
    [children, ChildSlot, mode, delegate, useJavaScriptProxyTarget, latestHost]
  )
}

const RenderedComponent = memo(function RenderedComponent({
  component,
  props,
  context,
  mountedRootCount,
}: RenderedComponentProps) {
  const node = component.render(props as never, context)
  const rendersNothing = isEmptyRender(node)

  useIsomorphicLayoutEffect(() => {
    if (!rendersNothing && mountedRootCount.current !== 1) {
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
}: HostedComponentProps): ReactElement {
  const latestHost = useLatest(host)
  const { propSource } = host

  const props = useSyncExternalStore(
    propSource.subscribe,
    propSource.read,
    propSource.read
  )

  const { mountedRootCount, countMountedRoot } = useMountedRootCount()
  const rootHost = useRootHost(host, latestHost, countMountedRoot)
  const context = useHostedContext(host, latestHost)

  return (
    <PropContext.Provider value={propSource}>
      <ComponentReactContext.Provider value={context}>
        <RootContext.Provider value={rootHost}>
          <RenderedComponent
            component={component}
            props={props}
            context={context}
            mountedRootCount={mountedRootCount}
          />
        </RootContext.Provider>
      </ComponentReactContext.Provider>
    </PropContext.Provider>
  )
}
