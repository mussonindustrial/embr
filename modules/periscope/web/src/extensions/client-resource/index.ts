import { ClientStore } from '@inductiveautomation/perspective-client'
import { installViewClientResourceSupport } from './viewClientResourceSupport'
import { registerStore } from '@embr-js/perspective-client'
import { ClientResourceStore } from '@/stores'
import { announceClientResourceStore } from '@/util'

export * from './ClientResourceComponent'
export * from './viewClientResourceSupport'

export async function installClientResources(clientStore: ClientStore) {
  const clientResourceStore = registerStore(
    'clientResources',
    () => new ClientResourceStore(clientStore)
  )
  announceClientResourceStore(clientResourceStore)
  await clientResourceStore.whenReady()
  return clientResourceStore
}
installViewClientResourceSupport()
