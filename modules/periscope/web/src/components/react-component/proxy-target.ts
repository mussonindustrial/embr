function isRefObject(target: unknown): target is { current: unknown } {
  return (
    target != null &&
    typeof target === 'object' &&
    Object.keys(target).length === 1 &&
    'current' in target
  )
}

export function findProxyTarget(
  javaScriptProxyTarget: unknown,
  rootElement: Element | null
): object | undefined {
  const target = isRefObject(javaScriptProxyTarget)
    ? javaScriptProxyTarget.current
    : javaScriptProxyTarget

  return (target ?? rootElement ?? undefined) as object | undefined
}
