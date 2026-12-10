---
'@embr-jvm/core-common': patch
---

Add `size`, `contains`, `remove`, `getOrPut`, `markRecentlyUsed` and `valuesLeastRecentFirst` to `LruCache`, and an optional `initialCapacity` so large or unbounded caches no longer allocate their full capacity up front.
