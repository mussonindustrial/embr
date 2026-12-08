export type SendReply = (id: string, isSuccess: boolean, value: string) => void

export type Connect = (sendReply: SendReply) => void

export type Dispatch = (
  id: string,
  service: string,
  method: string,
  payloadJson: string
) => void
