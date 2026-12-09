# @mussonindustrial/embr-jvm-core-common

## 0.9.1

### Patch Changes

- d059602: Introduce `LruCache`, and the `sha256`, `sha256Delimited` and `toHex` hashing helpers.
- d059602: Introduce the `ResourcePath.pathString` extension.
- 5b22f80: (Build) - Rebuilt with Gradle 9. No functional changes.

## 0.9.0

### Minor Changes

- 02f9d32: Initial 2027 Release

## 0.8.4

### Patch Changes

- 3d50687: Update Designer supporter message. Changes (UNSUPPORTED) to (Become a Supporter!).

## 0.8.3

### Patch Changes

- 7f5ebc0: Version bump to retrigger publishing.

## 0.8.2

### Patch Changes

- 4675d8f: Introduce `setPrivateProperty` extension function.

## 0.8.1

## 0.8.0

### Minor Changes

- 424d5ce: Introduce `PyCompletableFuture`.
- 6dd3999: `PyArgOverload`: Enforce strong return typing.
- 0a98ae5: `PyArgOverload`: Add support for parameterized types (`List`, `Map`, etc.).
  - Recursively up-check parameterized/generic/wildcard types until a base class is found.

## 0.7.1

### Patch Changes

- 59bafb8: Added `class.getLoggerEx` extension function.

## 0.7.0

### Minor Changes

- a8b2973: Add shared Perspective component loading utilities.

## 0.6.1

### Patch Changes

- 40ad4a7: Introduce `DelegatedClassLoader`, which will search through a list of `ClassLoaders` in order to find a class or resource.

## 0.6.0

### Minor Changes

- 7f90e53: (BREAKING) Add support to `PyArgOverload` for nullable types. Arguments are now defined using `KType`'s, and nullability checks are applied during function matching. If an argument is missing it is considered null and if the argument is allowed to be null it is considered a valid match.
- 7f90e53: (BREAKING) PyArgOverload overloads are passed function arguments as a map instead of a list. It should have been this way from the beginning, in order to reduce human error in extracting parameters.

## 0.5.0

### Minor Changes

- 4d7f150: (BREAKING) `PyArgOverloadBuilder` now works with KTypes instead of KClasses. This is to allow for nullability checks (KType contains nullability information).

## 0.4.1

### Patch Changes

- 0a9d03e: (ReflectUtils) Add methods for accessing private methods and properties through super classes.

## 0.4.0

### Minor Changes

- 9182d09: Break resources into shared libraries to support future inter-module work.

### Patch Changes

- 9182d09: New Feature: `PyArgOverload` and `PyArgOverloadBuilder` allow for creating overloaded functions using Python keyword arguments.

## 0.3.0

### Minor Changes

- 6e4abb8: Retarget to Ignition SDK version 8.1.33 (first version on Java 17)

## 0.2.0

### Minor Changes

- 944e17a: Introduced new Nx based build system and CI workflow. Version bumping and patch notes are powered by changesets, with automatic publishing on the main branch.

## 0.1.1

### Patch Changes

- 003ec12: another test patch
- bb93e9f: linting
