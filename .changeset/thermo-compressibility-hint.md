---
'@embr-modules/thermo': patch
---

(Scripting) Each `system.thermo.if97` hint explains the property it calculates, and lists its accepted parameters straight from the function's overloads. The `compressibility` hint listed `(p, s)` twice and left out `(p, h)`.
