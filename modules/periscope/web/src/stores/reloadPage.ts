import type { ClientStore } from '@inductiveautomation/perspective-client'

type Page = ClientStore['page']

function stopViews(page: Page) {
  const views = [...page.views.values()]

  views.forEach((view) => page.stopView(view))
}

function closeSocket(socket: WebSocket): Promise<void> {
  return new Promise((resolve) => {
    socket.addEventListener('close', () => resolve(), { once: true })
    socket.close()
  })
}

export async function reloadWithFreshViews(clientStore: ClientStore) {
  const socket = clientStore.connection.webSocket

  stopViews(clientStore.page)

  if (socket?.readyState === WebSocket.OPEN) {
    await closeSocket(socket)
  }

  window.location.reload()
}
