import type { ESModule } from '@embr-js/utils/types'
import {
  ClientState,
  ClientStore,
} from '@inductiveautomation/perspective-client'

import { readComponent, createPeriscopeApi, DefinedComponent } from '@/api'
import {
  ClientBundle,
  ClientResourceDefinition,
  requestHash,
  takeClientBundle,
} from './clientBundle'
import { reloadWithFreshViews } from './reloadPage'
import { routes } from './routes'

const SYSTEM_PREFIX = 'system:'

const PROTOCOL = {
  REFRESH: 'periscope-client-resource-refresh',
}

function preloadModules(urls: string[]) {
  urls.forEach((href) => {
    const link = document.createElement('link')
    link.rel = 'modulepreload'
    link.href = href
    document.head.appendChild(link)
  })
}

export class ClientResourceStore {
  private readonly bundle: Promise<ClientBundle>
  private readonly ready: Promise<void>
  private disconnected = false
  private reloading = false

  readonly resources = new Map<string, ESModule>()
  readonly systemModules = new Map<string, object>()
  readonly components = new Map<string, DefinedComponent>()

  private readonly resourcePromises = new Map<
    string,
    Promise<ESModule | null>
  >()

  readonly clientStore: ClientStore

  constructor(clientStore: ClientStore) {
    this.clientStore = clientStore
    this.bundle = takeClientBundle(clientStore.projectName)
    this.installScriptingGlobals()
    this.setupSystemModules()
    this.installListener()
    this.ready = this.loadComponents()
  }

  whenReady(): Promise<void> {
    return this.ready
  }

  findComponent(id: string): DefinedComponent | undefined {
    return this.components.get(id)
  }

  async getComponent(id: string): Promise<DefinedComponent | null> {
    await this.ready
    return this.findComponent(id) ?? null
  }

  async getComponents(): Promise<Map<string, DefinedComponent>> {
    await this.ready
    return this.components
  }

  async resource(path: string): Promise<ESModule> {
    const resource = await this.getResource(path)

    if (resource == null) {
      throw new Error(`Resource '${path}' not found.`)
    }

    return resource
  }

  getSystemModule(name: string): object {
    return this.systemModules.get(name) ?? {}
  }

  async getResource(path: string): Promise<ESModule | null> {
    const cached = this.resources.get(path)

    if (cached != null) {
      return cached
    }

    let promise = this.resourcePromises.get(path)

    if (promise == null) {
      promise = this.fetchResource(path)
      this.resourcePromises.set(path, promise)
    }

    return promise
  }

  private resourcePath(hash: string, path: string) {
    return routes.clientResource(this.clientStore.projectName, hash, path)
  }

  private async fetchResource(path: string): Promise<ESModule | null> {
    try {
      const { manifest, urls } = await this.bundle

      const resource = manifest.resources.find(
        (resource) => resource.path === path
      )

      if (!resource) {
        return null
      }

      const module = await import(
        urls.get(path) ?? this.resourcePath(manifest.hash, path)
      )

      this.resources.set(path, module)

      return module
    } catch (error) {
      console.error(`Failed to load ClientResource '${path}':`, error)

      return null
    } finally {
      this.resourcePromises.delete(path)
    }
  }

  private importedUrls({ manifest, urls }: ClientBundle, paths: string[]) {
    const resourcesByPath = new Map(
      manifest.resources.map((resource) => [resource.path, resource])
    )
    const visited = new Set<string>()
    const sharedUrls = new Set<string>()
    const localUrls: string[] = []

    const moduleUrl = (specifier: string) => {
      if (specifier.startsWith(SYSTEM_PREFIX)) {
        const name = specifier.slice(SYSTEM_PREFIX.length)
        return routes.systemModule(manifest.hash, name)
      }

      return routes.globalModule(manifest.hash, specifier)
    }

    const visit = (path: string) => {
      const resource = resourcesByPath.get(path)

      if (resource == null || visited.has(path)) {
        return
      }

      visited.add(path)

      if (!urls.has(path)) {
        localUrls.push(this.resourcePath(manifest.hash, path))
      }

      resource.imports?.modules.forEach((specifier) => {
        sharedUrls.add(moduleUrl(specifier))
      })
      resource.imports?.resources.forEach(visit)
    }

    paths.forEach(visit)

    return [...sharedUrls, ...localUrls]
  }

  private registerComponent(
    { path, component }: ClientResourceDefinition,
    module: ESModule | null
  ) {
    if (module == null || component == null) {
      return
    }

    try {
      const definedComponent = readComponent(module)
      definedComponent.displayName = component.name || component.id
      this.components.set(component.id, definedComponent)
    } catch (error) {
      console.warn(`Cannot load component '${path}'.`, error)
    }
  }

  private async loadComponents() {
    const bundle = await this.bundle

    const components = bundle.manifest.resources.filter(
      (resource) => resource.component != null
    )

    this.preloadImportsOf(bundle, components)
    await this.registerComponents(components)
    this.loadRemainingResources(bundle)
  }

  private preloadImportsOf(
    bundle: ClientBundle,
    components: ClientResourceDefinition[]
  ) {
    const paths = components.map((resource) => resource.path)
    preloadModules(this.importedUrls(bundle, paths))
  }

  private async registerComponents(components: ClientResourceDefinition[]) {
    const modules = await Promise.all(
      components.map((resource) => this.getResource(resource.path))
    )

    components.forEach((resource, index) => {
      this.registerComponent(resource, modules[index])
    })
  }

  private loadRemainingResources(bundle: ClientBundle) {
    bundle.manifest.resources.forEach((resource) => {
      void this.getResource(resource.path)
    })
  }

  /* TODO: Getting resources should be synchronous, or at least fully resolved by the first render.
     TODO: Until this is implemented, we should not expose a stable interface
  */
  private installScriptingGlobals() {
    Embr.scripting.add('periscope', 'UNSTABLE_resource', (path: string) =>
      this.resource(path)
    )
  }

  private setupSystemModules() {
    const modules = Embr.scripting.createGlobals({
      client: this.clientStore,
      page: this.clientStore.page,
    })

    this.systemModules.set('perspective', modules['perspective'])
    this.systemModules.set('periscope', createPeriscopeApi(this))
  }

  private installListener() {
    const { clientStore } = this

    clientStore.connection.handlers.set(PROTOCOL.REFRESH, () => {
      this.reload()
    })

    clientStore.registerStateReaction(ClientState.RUNNING_DISCONNECTED, () => {
      this.disconnected = true
    })

    clientStore.registerStateReaction(ClientState.RUNNING_CONNECTED, () => {
      if (this.disconnected) {
        this.disconnected = false
        void this.reloadIfChanged()
      }
    })
  }

  private reload() {
    if (this.reloading) {
      return
    }

    this.reloading = true
    void reloadWithFreshViews(this.clientStore)
  }

  private async reloadIfChanged() {
    try {
      const { manifest } = await this.bundle
      const hash = await requestHash(this.clientStore.projectName)

      if ((hash ?? '') !== manifest.hash) {
        this.reload()
      }
    } catch (error) {
      console.warn('Cannot check client resources after reconnecting.', error)
    }
  }
}

declare module '@embr-js/perspective-client' {
  interface EmbrStoreExtensions {
    clientResources: ClientResourceStore
  }
}
