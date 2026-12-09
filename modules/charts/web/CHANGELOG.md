# @mussonindustrial/embr-js-chart-js

## 7.0.1

### Patch Changes

- Updated dependencies [d059602]
- Updated dependencies [d059602]
- Updated dependencies [d059602]
  - @embr-js/perspective-client@0.8.1
  - @embr-js/utils@0.7.1

## 7.0.0

### Major Changes

- 02f9d32: Initial 2027 Release

### Patch Changes

- Updated dependencies [02f9d32]
  - @embr-js/perspective-client@0.8.0
  - @embr-js/utils@0.7.0

## 6.0.5

## 6.0.4

### Patch Changes

- 10c1c0b: Chart.js - Add an inline patch for the Crosshair Plugin to crashes when enabling the plugin. Resolves #603.

## 6.0.3

## 6.0.2

## 6.0.1

## 6.0.0

### Patch Changes

- Updated dependencies [4675d8f]
  - @embr-js/perspective-client@0.7.0

## 5.0.0

## 4.0.3

### Patch Changes

- 73c0810: Refactor to properly distribute functions between `perspective-client` and `utils`. `utils` should be usable by any React project, and `perspective-client` should contain all helpers that are specific to Perspective.
- Updated dependencies [4bed2b3]
- Updated dependencies [d60a939]
- Updated dependencies [73c0810]
  - @embr-js/perspective-client@0.6.2
  - @embr-js/utils@0.6.2

## 4.0.2

## 4.0.1

## 4.0.0

### Minor Changes

- 68ca6f4: Expose chart component's `ComponentDelegate`.
  - Provide's access through `this.delegate` in all props callback functions.
  - Importantly, this allows access to the underlying charting component through `this.delegate.proxy.ref`.

## 3.1.0

### Minor Changes

- 87ab7ad: (Chart.js Component) - Reperform property transformations when the chart's parent is changed.
  - This allows CSS properties to correctly resolve to the parent element.
  - Resolves #354.

## 3.0.3

### Patch Changes

- ec2bb29: ApexCharts (Legacy) - Fix bug #347 that would cause the chart to not detect changes to series/options.
  - This patch updates the legacy component to use the change detection mechanism from the non-legacy component.
- b59fe0c: Pin all JavaScript dependencies to _exact_ version matches, with minor bumps from current versions.
- b59fe0c: Move development and common dependencies to the root `package.json`.
- Updated dependencies [b59fe0c]
- Updated dependencies [b59fe0c]
  - @embr-js/perspective-client@0.6.1
  - @embr-js/utils@0.6.1

## 3.0.2

### Patch Changes

- 151a940: (ApexCharts Component) Use type specific `PropertyTree` accessors.
- 151a940: (ApexCharts Component) Specify that the default schema should contain an empty `series` array.
  - This resolves an issue that would occur when rendering a Radar chart with non-persistent bindings. https://forum.inductiveautomation.com/t/musson-industrial-s-embr-charts-module/91618/271

## 3.0.1

### Patch Changes

- Updated dependencies [0db6cfc]
- Updated dependencies [0db6cfc]
- Updated dependencies [0db6cfc]
  - @embr-js/perspective-client@0.6.0

## 3.0.0

### Major Changes

- 36a7970: **(JavaScript Proxy)** `getJavaScriptProxy` no longer requires a `propertyName`.

  Previously, `getJavaScriptProxy(propertyName)` allowed a component delegate to proxy multiple properties. However, since users couldn't interact with multiple proxy targets simultaneously, this design proved ineffective—requiring multiple proxy objects for multiple properties.

  Now, a component delegate may only return a single proxied object. This encourages bundling proxyable state into one object, improving usability for component consumers.

  The `getJavaScriptProxy(propertyName)` overload is still supported, but the `propertyName` is ignored.

- 36a7970: Add ApexCharts (Legacy) component.
  - This component is a one-for-one replacement of the ApexCharts component from the [Kyvis-Labs/ignition-apexcharts-module](https://github.com/Kyvis-Labs/ignition-apexcharts-module).
  - This component matches the behavior, features, and property schema of the original Kyvis-Labs component version `1.0.23`.
  - If both the Kyvis-Labs module and Embr-Charts are installed simultaneously, Embr-Charts will register and use the ApexCharts (Legacy) component in place of the Kyvis-Labs version, effectively overriding it to ensure compatibility and consistency.

- 36a7970: Add `ApexCharts` component.
  - This is a new implementation of the `ApexCharts` charting library as an Ignition component.
  - Benefits over the `Legacy` component include:
    - Simplified rendering lifecycle (i.e. quicker to render/update)
    - JavaScript proxy support for direct chart interaction.
    - Improved designer property schema support.
    - Expanded selection of default component variants.

### Patch Changes

- Updated dependencies [36a7970]
  - @embr-js/perspective-client@0.5.0

## 2.2.6

### Patch Changes

- cded1e1: Update `chart.js` dependency to `4.4.9`.

## 2.2.5

## 2.2.4

### Patch Changes

- Updated dependencies [b2f5657]
  - @embr-js/perspective-client@0.4.0

## 2.2.3

### Patch Changes

- a670956: Add `chartjs-plugin-dragdata` plugin by @artus9033.
  - Add schema definition for `options.plugins.dragData`
  - Update license to include attribution.

## 2.2.2

## 2.2.1

### Patch Changes

- 4709891: Add `events.chart.lifecycle` callback functions, tied to the lifecycle of the chart reference.
- 8bb076d: Move common property transform logic to shared library.
- 4709891: Move common schema to `common` package
- Updated dependencies [8bb076d]
- Updated dependencies [4709891]
  - @embr-js/perspective-client@0.3.0

## 2.2.0

### Minor Changes

- 69904f1: Deprecate component property `events.beforeRender`.

  This property has been replaced by `events.lifecycle.onUpdate`.

### Patch Changes

- 69904f1: Add DOM and Lifecycle event properties.

  Two new component events categories have been provided; DOM events and Lifecycle events.
  - Lifecycle events: `onMount`, `onRender`, and `onUnmount` events.
  - DOM events: `onCopy`, `onCut`, `onPaste`, `onCompositionEnd`, `onCompositionStart`, `onCompositionUpdate`, `onFocus`, `onBlur`, `onChange`, `onBeforeInput`, `onInput`, `onReset`, `onSubmit`, `onInvalid`, `onLoad`, `onError`, `onKeyDown`, `onKeyPress`, `onKeyUp`, `onAbort`, `onCanPlay`, `onCanPlayThrough`, `onDurationChange`, `onEmptied`, `onEncrypted`, `onEnded`, `onLoadedData`, `onLoadedMetadata`, `onPause`, `onPlay`, `onPlaying`, `onProgress`, `onRateChange`, `onResize`, `onSeeked`, `onSeeking`, `onStalled`, `onSuspend`, `onTimeUpdate`, `onVolumeChange`, `onWaiting`, `onAuxClick`, `onClick`, `onContextMenu`, `onDoubleClick`, `onDrag`, `onDragEnd`, `onDragEnter`, `onDragExit`, `onDragLeave`, `onDragOver`, `onDragStart`, `onDrop`, `onMouseDown`, `onMouseEnter`, `onMouseLeave`, `onMouseMove`, `onMouseOut`, `onMouseOver`, `onMouseUp`, `onSelect`, `onTouchCancel`, `onTouchEnd`, `onTouchMove`, `onTouchStart`, `onPointerDown`, `onPointerMove`, `onPointerUp`, `onPointerCancel`, `onPointerEnter`, `onPointerLeave`, `onPointerOver`, `onPointerOut`, `onScroll`, `onWheel`, `onAnimationStart`, `onAnimationEnd`, `onAnimationIteration`, and `onTransitionEnd`.

- Updated dependencies [69904f1]
  - @embr-js/perspective-client@0.2.2

## 2.1.1

### Patch Changes

- a44e437: (`Chart.js`, Fix) Properly register Hierarchical scale with from plugin `chartjs-plugin-hierarchical`.

## 2.1.0

### Minor Changes

- 8921225: Include `@embr-js/perspective-client` and `@embr-js/utils` as run time dependencies.

### Patch Changes

- Updated dependencies [8921225]
  - @embr-js/perspective-client@0.2.1

## 2.0.4

## 2.0.3

### Patch Changes

- 0500c22: Bump `Chart.js` dependency to `4.4.8`.

## 2.0.2

### Patch Changes

- 39d5957: Add 'timestack' scale by @jkmnt (https://github.com/jkmnt/chartjs-scale-timestack).

  Update License.

## 2.0.1

## 2.0.0

## 1.4.2

## 1.4.1

## 1.4.0

## 1.3.5

## 0.4.2

### Patch Changes

- db13393: Update Chart.js dependency to 4.4.4

## 0.4.1

### Patch Changes

- 9c45437: Fix handling of empty/non-existent data.dataset properties.

## 0.4.0

### Minor Changes

- 6e4abb8: Retarget to Ignition SDK version 8.1.33 (first version on Java 17)

## 0.3.0

### Minor Changes

- 944e17a: Introduced new Nx based build system and CI workflow. Version bumping and patch notes are powered by changesets, with automatic publishing on the main branch.

## 0.2.0

### Minor Changes

- 7f30b05: refactored build system to support changesets

### Patch Changes

- 7f30b05: commit on changeset
