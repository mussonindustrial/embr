---
'@embr-modules/snmp': patch
---

(Agents) - Fix `PDU encoding too big` failures when reading many large values. Requests are sized to what each agent accepts, and requests the agent still answers with tooBig are split.
