import type { ClientResourceStore } from '@/stores'

let resolveRegistered: (store: ClientResourceStore) => void = () => {}

const registered = new Promise<ClientResourceStore>((resolve) => {
  resolveRegistered = resolve
})

export function announceClientResourceStore(store: ClientResourceStore) {
  resolveRegistered(store)
}

export default function waitForClientResourceStore(): Promise<ClientResourceStore> {
  return registered
}
