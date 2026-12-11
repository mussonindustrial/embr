# @embr-modules/periscope

## 0.17.1

### Patch Changes

- 16cfccd: (React Component) Fix props added to a component's definition not reaching its existing instances when they belong to an object prop the instance already sets, or when the instance's view was already running.
  - @embr-modules/periscope-web@0.17.1

## 0.17.0

### Minor Changes

- d059602: (React Component) Add Component client resources, which add React components to Perspective as component types of their own.
  - A Component resource holds one component made with `defineComponent`. Its Component ID, name and Palette Path are set on the resource, so moving or renaming it never changes the type views use.
  - `prop` and `event` describe a component's props and events, which the Designer's property editor and event configuration show. Props are typed from their description.
  - A component with `position` props is a container. Its `ChildSlot` renders the children, and the Designer drops, moves, reorders and resizes children in it.
  - `Root` applies Perspective's position, style, classes and DOM events to the component's outermost element, and `useProp` reads and writes a prop.
  - Variants are ready-made configurations of a component, shown under it in the palette.
  - The Designer's React Components palette groups components by their Palette Path, with search, pinned and recent components, and opens a component's definition. A component with no Palette Path, or marked hidden, is left out.
  - A component can be rendered as a React element inside another.
  - A Component resource can have a delegate, written in Python, that runs on the Gateway for each instance. `create(component)` returns an object whose `onStartup`, `onShutdown` and `handleEvent` are called as a module's delegate would be, and whose other methods can be called from scripts. The component reaches it through `delegate`, with `fireEvent` and `onEvent`.
  - A component supports `getJavaScriptProxy()`, like other Embr components. JavaScript run through it has the component's Root element as `this`, or the target passed to `useJavaScriptProxyTarget`, which can be a React ref. The event names `js-run`, `js-resolve` and `js-error` are reserved for it.
  - Client resources now load from a single cached bundle.
  - The existing React and Portal components are now labelled React (Deprecated) and Portal (Deprecated). They keep working in existing views and will be removed before v1.0.0 in favour of Component resources.
  - **Breaking:** the deprecated `ReactComponent`, `ReactComponentContext` and `ReactComponentProps` types are renamed `ReactLegacyComponent`, `ReactLegacyComponentContext` and `ReactLegacyComponentProps`. Client resources that import them need the new names.

### Patch Changes

- d059602: (Client Resource) Fix client resource changes not reaching every open page when one page has lost its connection, and reload a page that reconnects after its client resources changed.
- ee55ed4: (Periscope) - Drop accidentally included Jetty JARs.
- 5b22f80: (Build) - Rebuilt with Gradle 9. No functional changes.
- Updated dependencies [d059602]
- Updated dependencies [d059602]
- Updated dependencies [d059602]
- Updated dependencies [d059602]
- Updated dependencies [d059602]
- Updated dependencies [5b22f80]
  - @embr-jvm/core-common@0.9.1
  - @embr-jvm/core-designer@0.9.1
  - @embr-jvm/perspective-designer@0.10.1
  - @embr-jvm/perspective-gateway@0.10.1
  - @embr-jvm/perspective-common@0.10.1
  - @embr-modules/periscope-web@0.17.0

## 0.16.0

### Minor Changes

- 0cfe794: (Client Resource) Upgrade the TypeScript editor with a project-wide TypeScript language service.
  - Accurate, type-aware syntax highlighting for TypeScript and TSX.
  - Completions across client resources, with automatic imports, and completions for `@/` resource paths and `system:` modules in imports.
  - Ctrl+click (or F12) goes to a definition, in this resource or another, including the resource an import names.
  - Hover information, signature help, symbol highlights and Find References (Shift+F12).
  - Type checking across resources, typed against the DOM, React, Periscope's system modules and Perspective's client library (the `PerspectiveClient` global, and `perspective.context`). Type errors are reported but never block saving.
  - Quick fixes (Alt+Enter), Organize Imports (Shift+Alt+O), Format (Shift+Alt+F), and inline find and replace (Ctrl+F / Ctrl+R).
  - An outline of the resource's declarations, Go to Symbol across resources (Ctrl+T), inlay hints for types and parameter names, automatic closing and linked renaming of JSX tags, and formatting as you type (on `;`, `}` and Enter).
  - The Run JavaScript action's script editor gets the same language features, checked as JavaScript, with `self` typed as the component's `ComponentStore`.
  - `react`, `react-dom`, `mobx`, `mobx-react-lite` and `@inductiveautomation/perspective-client` can be imported, with automatic imports, and load the copies Perspective already has on the page. Imports of other packages are reported as errors; type-only imports of their types are allowed.
  - `import { resource } from 'system:periscope'` now loads the resource function instead of `undefined`.

- 0cfe794: (React Component) Suggest exports for `resource.export`.
  - Suggests the exports of the resource at `resource.path` that are typed as a `ReactComponent`.
  - `ReactComponent`, `ReactComponentProps` and `ReactComponentContext` are new types exported from `system:periscope`, for typing a component's props and `this`.

### Patch Changes

- 0cfe794: (React Component) Fix the `resource.path` suggestions, which had stopped appearing.
  - @embr-modules/periscope-web@0.16.0

## 0.15.0

### Minor Changes

- 02f9d32: Initial 2027 Release

### Patch Changes

- Updated dependencies [02f9d32]
  - @embr-jvm/core-common@0.9.0
  - @embr-jvm/core-designer@0.9.0
  - @embr-jvm/perspective-common@0.10.0
  - @embr-jvm/perspective-designer@0.10.0
  - @embr-jvm/perspective-gateway@0.10.0
  - @embr-modules/periscope-web@0.15.0

## 0.14.7

### Patch Changes

- aa80b36: (Client Resource): Fix 404 errors for inherited resources.
  - Inherited resources were visible in the manifest, but not accessible through the resource handler endpoint.
  - @embr-modules/periscope-web@0.14.7

## 0.14.6

### Patch Changes

- 9e4841f: Add the following component events: `onMount`, `onUnmount`, `onVisible`, `onHidden`, `onPageVisible`, and `onPageHidden`.
- 9e4841f: Add a new `JavaScript` component action, which directly runs JavaScript on the client without a round trip to the Gateway.
- Updated dependencies [9e4841f]
- Updated dependencies [3d50687]
- Updated dependencies [9e4841f]
  - @embr-modules/periscope-web@0.14.6
  - @embr-jvm/core-designer@0.8.4
  - @embr-jvm/core-common@0.8.4

## 0.14.5

### Patch Changes

- Updated dependencies [3444568]
  - @embr-jvm/perspective-common@0.9.4
  - @embr-jvm/perspective-designer@0.9.4
  - @embr-jvm/perspective-gateway@0.9.4
  - @embr-modules/periscope-web@0.14.5

## 0.14.4

### Patch Changes

- Updated dependencies [7093468]
  - @embr-jvm/perspective-gateway@0.9.3
  - @embr-jvm/perspective-common@0.9.3
  - @embr-jvm/perspective-designer@0.9.3
  - @embr-modules/periscope-web@0.14.4

## 0.14.3

### Patch Changes

- Updated dependencies [7f5ebc0]
  - @embr-jvm/core-common@0.8.3
  - @embr-jvm/core-designer@0.8.3
  - @embr-modules/periscope-web@0.14.3

## 0.14.2

### Patch Changes

- d11ca3b: Assign correct `groupId`.
- Updated dependencies [d11ca3b]
  - @embr-modules/periscope-web@0.14.2

## 0.14.1

### Patch Changes

- d0b53bd: Resolve NPE related to `ClientResourceManager` initialization for `ClientResourceWorkspace`'s Welcome Page.
  - @embr-modules/periscope-web@0.14.1

## 0.14.0

### Minor Changes

- 4675d8f: Refactor Embr global stores.
- 4675d8f: (Client Resource) Introduce Periscope Client Resource

  Client Resources are files compiled to JavaScript that are loaded by the Perspective client on launch.

  There are currently two supported types:
  1. **TypeScript** (supports JavaScript, TypeScript, JSX, and TSX)
  2. **CSS Modules**

  All Client Resources run on page load/refresh, serving as a direct, robust alternative to Markdown Injection. They can also provide React components, which can be used via a new dedicated React Perspective component or anywhere you would normally use an `EmbeddedView`.

  #### Technical Details:
  - **ES Module Delivery:** Each Client Resource is served to the client as an ES Module.
  - **Aggressive Caching:** Client Resources are fully cached by the client and are available immediately on disk when it is time to render.
  - **Cache Busting:** The gateway performs URL rewriting when serving resources to handle cache busting.
  - **Hash-Based Invalidation:** URLs are rewritten using a combined hash of all Client Resources in the current project. If no resources are modified, they remain cached by the client indefinitely. If any single resource changes, all resources will be re-downloaded to ensure consistency.

- 4675d8f: (React Component) Add `React` component. This component allows you to render a Client Resource as a React component.

### Patch Changes

- Updated dependencies [36067e1]
- Updated dependencies [4675d8f]
- Updated dependencies [24dd437]
- Updated dependencies [4675d8f]
- Updated dependencies [4675d8f]
  - @embr-jvm/perspective-gateway@0.9.2
  - @embr-jvm/core-common@0.8.2
  - @embr-jvm/core-designer@0.8.2
  - @embr-modules/periscope-web@0.14.0
  - @embr-jvm/perspective-common@0.9.2
  - @embr-jvm/perspective-designer@0.9.2

## 0.13.0

### Minor Changes

- dd650fb: Introduce an optional licensing model.

  ## Embr Module Licensing
  - To offer a more complete support model, Musson Industrial is introducing optional licensing for the Embr suite.
  - Don't worry, these modules will always remain free to use and open source.

  Here's what's changing:

  **Standard Edition**
  - Embr modules are free to use but will run in trial mode when unlicensed.
  - **No functionality will be impacted by an expired trial.**
  - You can remove the trial status by purchasing a low-cost license from our web store.

  **Maker Edition**
  - Embr modules are free to use with no trial mode.
    Licenses can be purchased at the [Musson Industrial Web Store](https://mussonindustrial.com/store).

  ## Expected Questions
  - **Q:** Is Embr still open source?
  - **A:** Yes! The entire Embr suite is still MIT-licensed, and this will never change.
  - **Q:** Can I continue to use Embr Charts/Periscope/Thermo/SNMP for free?
  - **A:** Yes! The modules will report as being in trial mode, but no functionality will be impacted. You will still continue to receive updates.
  - **Q:** Why should I purchase a license?
  - **A:** A license removes the trial banner and supports continued development of the Embr suite, helping ensure these modules remain useful, reliable, and actively maintained.
  - **Q:** What if I upgrade from 8.1 to 8.3?
  - **A:** License keys are not tied to a specific Ignition version and will never expire.
  - **Q:** Will you offer redundant gateway, integrator, or bulk purchase discounts?
  - **A:** We aim to keep licensing simple, affordable, and automated, so there are currently no additional discounts.
  - **Q:** I have questions regarding licenses, special setups, or long-term support guarantees.
  - **A:** We're here for you! For setups that fall outside the standard automated licensing process, please reach out so we can provide guidance.

### Patch Changes

- Updated dependencies [dd650fb]
- Updated dependencies [dd650fb]
- Updated dependencies [dd650fb]
  - @embr-jvm/core-designer@0.8.1
  - @embr-jvm/core-common@0.8.1
  - @embr-modules/periscope-web@0.13.0

## 0.12.0

### Minor Changes

- 4bed2b3: `runJavaScript` functions now expose `perspective.context.component`. This is the client-side `ComponentModel` of the component that made the `runJavaScript` function call.
  - This is `undefined` when targeting a specific `session`/`page`.
- 4bed2b3: `runJavaScript` functions now expose `perspective.context.view`, the client-side `ViewModel` of the view that made the `runJavaScript` call.
  - This is `undefined` when targeting a specific `session`/`page`.

### Patch Changes

- 55faec5: Toast container now smoothly transitions when docks are open/closed.
- 1022b9a: Remove dock padding when screen size suggests a mobile device. This allows the toast to span the full device width when docks are present on mobile.
- 6142766: Move z-index to the toast root container. Resolves #435.
- Updated dependencies [55faec5]
- Updated dependencies [1022b9a]
- Updated dependencies [6142766]
- Updated dependencies [4bed2b3]
- Updated dependencies [4bed2b3]
- Updated dependencies [73c0810]
  - @embr-modules/periscope-web@0.12.0

## 0.11.0

### Minor Changes

- 4789034: Introduce `system.perspective.invokeOnQueue`.

  This function schedules a runnable for execution on the Perspective session’s execution queue.
  - The runnable must accept a single parameter representing the requested scope element.
    - This enables interaction across sessions.
  - The optional `scope` parameter ensures the specified scope remains available at execution time.
    - For example, `scope='view'` ensures the runnable will only be executed if the originating view is still active.

### Patch Changes

- Updated dependencies [4789034]
  - @embr-jvm/perspective-gateway@0.9.1
  - @embr-jvm/perspective-common@0.9.1
  - @embr-jvm/perspective-designer@0.9.1
  - @embr-modules/periscope-web@0.11.0

## 0.10.1

### Patch Changes

- 6dd3999: `PyArgOverload`: Enforce strong return typing.
- Updated dependencies [424d5ce]
- Updated dependencies [6dd3999]
- Updated dependencies [0a98ae5]
  - @embr-jvm/core-common@0.8.0
  - @embr-jvm/core-designer@0.8.0
  - @embr-modules/periscope-web@0.10.1

## 0.10.0

### Minor Changes

- 3a45993: Modules no longer include `kotlin-stdlib`.
  - All modules now rely on the Kotlin standard library provided with Ignition.
- 7af46dd: (`Flex Repeater +`): Clear non-running `ViewModel` instances from cache on access.

### Patch Changes

- c7b1b13: (`Flex Repeater +`): Fix a bug causing the creation of extra ViewModels for non-existent view instances.
- Updated dependencies [59bafb8]
  - @embr-jvm/core-common@0.7.1
  - @embr-jvm/core-designer@0.7.1
  - @embr-modules/periscope-web@0.10.0

## 0.9.0

### Minor Changes

- 09a404b: Rename `style.css` to `embr-periscope.css` to match new Vite defaults.

### Patch Changes

- Updated dependencies [09a404b]
- Updated dependencies [b59fe0c]
- Updated dependencies [b59fe0c]
  - @embr-modules/periscope-web@0.9.0

## 0.8.1

### Patch Changes

- 48ac511: (JsonView Component) Do not attempt to initialize a view without a root component.
  - @embr-modules/periscope-web@0.8.1

## 0.8.0

### Patch Changes

- 36a7970: Migrate from deprecated `moduleDependencies` to supported `moduleDependencySpecs` in `build.gradle.kts`.
- Updated dependencies [36a7970]
- Updated dependencies [36a7970]
  - @embr-jvm/perspective-gateway@0.9.0
  - @embr-modules/periscope-web@0.8.0
  - @embr-jvm/perspective-designer@0.9.0
  - @embr-jvm/perspective-common@0.9.0

## 0.7.5

### Patch Changes

- 8ae60a4: (Swiper Component) Add JavaScript proxy support via `component.getJavaScriptProxy('swiper')`.
- Updated dependencies [8ae60a4]
  - @embr-modules/periscope-web@0.7.5

## 0.7.4

### Patch Changes

- Updated dependencies [a8b2973]
  - @embr-jvm/perspective-designer@0.8.0
  - @embr-jvm/perspective-gateway@0.8.0
  - @embr-jvm/perspective-common@0.8.0
  - @embr-jvm/core-common@0.7.0
  - @embr-jvm/core-designer@0.7.0
  - @embr-modules/periscope-web@0.7.4

## 0.7.3

### Patch Changes

- 3ea4d36: (FlexRepeaterPlus) Add instance `key` as an implicit parameter to the instance view.
- 1bd2a1a: (FlexRepeaterPlus) Improve ViewModel caching.
  - Move ViewModel caching from the instance level to the component level, allowing the ViewModel reference to be retained for the lifetime of the component.
  - Previously, a ViewModel instance was only cached for the lifetime of its associated InstancePropsHandler, and not much care was taken to remember InstancePropsHandlers.

  This resolves a bug that would occur when simultaneously (in a single update to `props.instances`):
  1. Moving existing instances.
  2. Adding new instances.
  3. Changing the final size of the instances array.

- 3b53009: (Toasts) Move `pointerEvents` setting from inline styles to CSS.
  - This makes it easier for users to use the `style` property of the toast function.
  - Users no longer need to add `pointerEvents: 'all'` to every inline style definition.

- Updated dependencies [3ea4d36]
- Updated dependencies [3b53009]
  - @embr-modules/periscope-web@0.7.3

## 0.7.2

### Patch Changes

- 40ad4a7: Fix Perspective component schema validation errors on startup. #265
  - This patch uses `DelegatedClassLoader` to simultaneously resolve schema definitions from both Perspective's and our own resources.

- Updated dependencies [40ad4a7]
  - @embr-jvm/core-common@0.6.1
  - @embr-jvm/core-designer@0.6.1
  - @embr-modules/periscope-web@0.7.2

## 0.7.1

### Patch Changes

- 7d41dd1: Perspective Toasts have been changed to respect mounted docked views.
  - Toasts are now contained within the center viewport.
  - @embr-modules/periscope-web@0.7.1

## 0.7.0

### Minor Changes

- b2f5657: Add Perspective client toast feature powered by https://github.com/fkhadra/react-toastify.

  This feature is accessed through the JavaScript scoped object `periscope.toast` using the Python function `system.perspective.runJavaScriptAsync`.

  Example:

  ```python
  system.perspective.runJavaScriptAsync('''() => {
      periscope.toast('This is a toast!')
  }''')
  ```

  `periscope.toast()` is directly mapped to `react-toastify`'s `toast()` object, enabling all features of the library.

  For full documentation, see https://fkhadra.github.io/react-toastify

- b2f5657: Add `perspective.createView(props)` JavaScript-scoped function.

  This helper function enabled easier creation of views in user supplied JavaScript.
  The minimum set of parameters provided by the user is:
  - `resourcePath` - Path to the view.
  - `mountPath` - The unique mount path of the view. Must be stable.

  Example:

  ```javascript
  ;(viewPath, options) => {
    periscope.toast(({ toastProps, isPaused }) => {
      return perspective.createView({
        resourcePath: viewPath,
        mountPath: `toast-${toastProps.toastId}`,
        params: {
          text: 'Embedded View!',
        },
      })
    }, options)
  }
  ```

### Patch Changes

- Updated dependencies [b2f5657]
- Updated dependencies [b2f5657]
  - @embr-modules/periscope-web@0.7.0

## 0.6.0

### Minor Changes

- dde1698: Add `Portal` component.

### Patch Changes

- Updated dependencies [4709891]
- Updated dependencies [dde1698]
  - @embr-modules/periscope-web@0.6.0

## 0.5.6

### Patch Changes

- @embr-modules/periscope-web@0.5.6

## 0.5.5

### Patch Changes

- @embr-modules/periscope-web@0.5.5

## 0.5.4

### Patch Changes

- a01a32e: Add `View Json` component. Allows rendering a view from a `view.json` schema, enabling dunamic view creation from inside of Ignition.
- Updated dependencies [a01a32e]
- Updated dependencies [a01a32e]
  - @embr-modules/periscope-web@0.5.4
  - @embr-jvm/perspective-gateway@0.7.4
  - @embr-jvm/perspective-common@0.7.4
  - @embr-jvm/perspective-designer@0.7.4

## 0.5.3

### Patch Changes

- 4186e27: Make all `runJavaScript` functions share the same timeout values (30 seconds).
- Updated dependencies [464e49a]
  - @embr-jvm/perspective-gateway@0.7.3
  - @embr-jvm/perspective-common@0.7.3
  - @embr-jvm/perspective-designer@0.7.3
  - @embr-modules/periscope-web@0.5.3

## 0.5.2

### Patch Changes

- 730396c: Fix #221 by injecting Periscope browser resource requirement into Perspective components.
- Updated dependencies [730396c]
  - @embr-jvm/perspective-common@0.7.2
  - @embr-jvm/perspective-designer@0.7.2
  - @embr-jvm/perspective-gateway@0.7.2
  - @embr-modules/periscope-web@0.5.2

## 0.5.1

### Patch Changes

- 7a3d56e: (FlexRepeater+) Apply emitted style properties _after_ flex container specific styles. Fixes Issue #218.
- Updated dependencies [7a3d56e]
  - @embr-modules/periscope-web@0.5.1

## 0.5.0

### Minor Changes

- 7f90e53: (BREAKING) New `this` and global context.

  In `system.perspective.runJavaScript~` functions:
  1. `this` is now a reference to the `clientStore`.
  2. A new Perspective specific namespace, accessible through the global `perspective` object is provided.
     - This object contains a `context` that can be used to access the `clientStore` (i.e. `perspective.context.client`).
     - This object will be the home of future Perspective specific utilities.

- 7f90e53: (BREAKING) Major changes in `toUserScript` parsing.
  1. Strict mode is now enabled.
  2. Function body now follows standard arrow function syntax. If the body of the arrow function is a block (contained within brackets {...}) then the body **MUST** use the _return_ keyword. If the body of the arrow function is not a block (like `() => 1 + 2`) then the body **MUST NOT** use the return keyword.

### Patch Changes

- 7f90e53: (`runJavaScript` Functions) More robust error handling. Errors are now properly logged in the gateway for both Async and Blocking calls.

  (`runJavaScriptAsync`) The original view, page, and session thread local variables are now correctly restored before running the callback function.

- Updated dependencies [7f90e53]
- Updated dependencies [7f90e53]
- Updated dependencies [7f90e53]
- Updated dependencies [7f90e53]
  - @embr-jvm/core-common@0.6.0
  - @embr-jvm/perspective-gateway@0.7.1
  - @embr-jvm/perspective-designer@0.7.1
  - @embr-jvm/perspective-common@0.7.1
  - @embr-jvm/core-designer@0.6.0
  - @embr-modules/periscope-web@0.5.0

## 0.4.4

### Patch Changes

- 0302b5e: (Fix) Reduce `runJavaScript` timeout from 30,000 seconds to 30 seconds.
  - @embr-modules/periscope-web@0.4.4

## 0.4.3

### Patch Changes

- 4d7f150: (Scripting) Added `system.perspective.runJavaScriptBlocking()` and `system.perspective.runJavaScriptAsync()` functions.
- Updated dependencies [4d7f150]
  - @embr-jvm/core-common@0.5.0
  - @embr-modules/periscope-web@0.4.3
  - @embr-jvm/core-designer@0.5.0

## 0.4.1

### Patch Changes

- 6f46916: (chore) Correct package.json dependencies to included `perspective-common`, `perspective-designer`, and `perspective-gateway` references.
- Updated dependencies [6f46916]
  - @embr-jvm/perspective-common@0.7.0
  - @embr-jvm/perspective-designer@0.7.0
  - @embr-jvm/perspective-gateway@0.7.0
  - @embr-modules/periscope-web@0.4.1

## 0.4.0

### Minor Changes

- 2daa7d5: (Embedded View +): Introduce `Embedded View +` component.
- 2daa7d5: (Flex Repeater +): Rewrite `Flex Repeater +` based on experiences learned from `Embedded View +`.

### Patch Changes

- @embr-modules/periscope-web@0.4.0

## 0.2.0

### Minor Changes

- 0a9d03e: Initial Release (Flex Repeater + and Swiper components)

### Patch Changes

- 0a9d03e: Move Perspective component descriptor extensions to shared libraries.
- Updated dependencies [0a9d03e]
  - @embr-jvm/core-common@0.4.1
  - @embr-jvm/core-designer@0.4.1
  - @embr-modules/periscope-web@0.2.0
