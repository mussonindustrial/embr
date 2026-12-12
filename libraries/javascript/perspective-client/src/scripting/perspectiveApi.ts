import type { ClientStore } from '@inductiveautomation/perspective-client'

import type { CallingContext } from '../stores/ScriptingStore'
import { type CreateView, createViewFunction } from './createView'
import { makeSendMessage, type SendMessage } from './sendMessage'

export type { CreateView } from './createView'
export type { MessageScope, SendMessage } from './sendMessage'

export type PerspectiveApiContext = CallingContext & { client: ClientStore }

export type PerspectiveApi = {
  /** The Perspective stores the script runs in. */
  context: PerspectiveApiContext
  /** Sends a message to message handlers on the Gateway. */
  sendMessage: SendMessage
  /** Renders a Perspective view, for use in a React component. */
  createView: CreateView
}

export function createPerspectiveApi(
  context: PerspectiveApiContext
): PerspectiveApi {
  return {
    context,
    sendMessage: makeSendMessage(context),
    createView: createViewFunction(context),
  }
}
