import type { ResourceManifest } from './clientBundle'

export type ModuleUrls = Map<string, string>

export type BundledImport = [start: number, end: number, resource?: string]

export type BundledModule = {
  source: string
  imports: BundledImport[]
}

type BundledModules = {
  manifest: ResourceManifest
  modules: Record<string, BundledModule>
  toUrl: (path: string) => string
}

type Dependencies = (path: string) => string[]

function readDependencies(manifest: ResourceManifest): Dependencies {
  const resourcesByPath = new Map(
    manifest.resources.map((resource) => [resource.path, resource])
  )

  return (path: string) => {
    const imports = resourcesByPath.get(path)?.imports?.resources ?? []
    return imports.filter((resource) => resourcesByPath.has(resource))
  }
}

function importOrder(manifest: ResourceManifest, dependencies: Dependencies) {
  const cyclic = new Set<string>()
  const visitState = new Map<string, 'open' | 'done'>()
  const order: string[] = []

  const visit = (path: string) => {
    const state = visitState.get(path)

    if (state === 'open') {
      cyclic.add(path)
    }

    if (state != null) {
      return
    }

    visitState.set(path, 'open')

    dependencies(path).forEach(visit)

    visitState.set(path, 'done')
    order.push(path)
  }

  manifest.resources.forEach((resource) => visit(resource.path))

  return { order, cyclic }
}

function addImportsSoEachResourceLoadsOnce(
  paths: Set<string>,
  dependencies: Dependencies
) {
  const addImported = (path: string) => {
    dependencies(path).forEach((dependency) => {
      if (!paths.has(dependency)) {
        paths.add(dependency)
        addImported(dependency)
      }
    })
  }

  ;[...paths].forEach(addImported)
}

export function replaceImports(
  source: string,
  imports: BundledImport[],
  resolve: (specifier: string, resource?: string) => string
): string {
  const parts: string[] = []
  let position = 0

  imports.forEach(([start, end, resource]) => {
    parts.push(
      source.slice(position, start),
      resolve(source.slice(start, end), resource)
    )
    position = end
  })
  parts.push(source.slice(position))

  return parts.join('')
}

function blobUrl(
  { modules, toUrl }: BundledModules,
  path: string,
  urls: ModuleUrls
): string {
  const origin = window.location.origin
  const { source, imports } = modules[path]

  const resolve = (specifier: string, resource?: string) => {
    if (resource != null) {
      return urls.get(resource) ?? origin + toUrl(resource)
    }

    return specifier.startsWith('/') ? origin + specifier : specifier
  }

  const blob = new Blob(
    [
      `${replaceImports(source, imports, resolve)}\n//# sourceURL=${origin}${toUrl(path)}\n`,
    ],
    { type: 'text/javascript' }
  )

  return URL.createObjectURL(blob)
}

export function moduleUrls(bundled: BundledModules): ModuleUrls {
  const dependencies = readDependencies(bundled.manifest)
  const { order, cyclic } = importOrder(bundled.manifest, dependencies)

  const loadedByAddress = new Set(cyclic)

  order.forEach((path) => {
    const isMissingFromBundle = bundled.modules[path] == null

    if (isMissingFromBundle) {
      loadedByAddress.add(path)
    }
  })

  addImportsSoEachResourceLoadsOnce(loadedByAddress, dependencies)

  const urls: ModuleUrls = new Map()

  order.forEach((path) => {
    if (!loadedByAddress.has(path)) {
      urls.set(path, blobUrl(bundled, path, urls))
    }
  })

  return urls
}
