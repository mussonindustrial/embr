import { toMessage } from '@embr-js/utils'
import type { Connect, Dispatch, SendReply } from './bridgeProtocol'
import { compiler as cssCompiler } from './css/compiler'
import { compiler as typescriptCompiler } from './typescript/compiler'
import { languageService } from './typescript/language'

const services: Record<string, Record<string, object>> = {
  typescript: { compiler: typescriptCompiler, language: languageService },
  css: { compiler: cssCompiler },
}

export const invoke = async function (
  service: string,
  method: string,
  payloadJson: string
) {
  const payload = JSON.parse(payloadJson)

  const [language, capability] = service.split('.')
  const target = services[language]?.[capability]
  if (!target) {
    throw new Error(`Unknown service: ${service}`)
  }

  const fn = (target as Record<string, unknown>)[method]
  if (typeof fn !== 'function') {
    throw new Error(`Unknown service method: ${service}.${method}`)
  }

  const result = await fn(payload)
  return JSON.stringify(result ?? null)
}

let sendReply: SendReply | undefined

export const connect: Connect = function (reply) {
  sendReply = reply
}

export const dispatch: Dispatch = function (id, service, method, payloadJson) {
  const reply = sendReply

  if (reply == null) {
    throw new Error('The Designer bridge is not connected.')
  }

  const onSuccess = (result: string) => reply(id, true, result)
  const onFailure = (error: unknown) => reply(id, false, toMessage(error))

  setTimeout(() => {
    invoke(service, method, payloadJson).then(onSuccess, onFailure)
  })
}
