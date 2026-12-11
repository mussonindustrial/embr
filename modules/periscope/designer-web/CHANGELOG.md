# @embr-modules/periscope-designer-web

## 0.17.1

### Patch Changes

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

- Updated dependencies [d059602]
- Updated dependencies [d059602]
- Updated dependencies [d059602]
  - @embr-js/perspective-client@0.8.1
  - @embr-js/utils@0.7.1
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

### Patch Changes

- @embr-modules/periscope-web@0.16.0

## 0.15.0

### Minor Changes

- 02f9d32: Initial 2027 Release

### Patch Changes

- Updated dependencies [02f9d32]
  - @embr-js/utils@0.7.0

## 0.14.7

## 0.14.6

## 0.14.5

## 0.14.4

## 0.14.3

## 0.14.2

### Patch Changes

- d11ca3b: Assign correct `groupId`.

## 0.14.1

## 0.14.0

### Minor Changes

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
