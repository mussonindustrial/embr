import type { PerspectiveApi } from '@embr-js/perspective-client/api'
import type { toast } from 'react-toastify'

export type {
  CreateView,
  MessageScope,
  PerspectiveApi,
  PerspectiveApiContext,
  SendMessage,
} from '@embr-js/perspective-client/api'

export type PeriscopeGlobal = {
  /**
   * Shows a toast notification on the page.
   * This is the `toast` function of [react-toastify](https://fkhadra.github.io/react-toastify/introduction/).
   */
  toast: typeof toast
}

/** Perspective functions for the page the JavaScript runs in. */
export declare const perspective: PerspectiveApi

/** Periscope functions for the page the JavaScript runs in. */
export declare const periscope: PeriscopeGlobal
