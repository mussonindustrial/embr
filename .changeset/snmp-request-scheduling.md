---
'@embr-modules/snmp': patch
---

(Agents) - Schedule every request to an agent.

- At most two requests are in flight per agent, and tag reads and writes go before browsing and background work.
- Reads send all of their requests at once, and fail immediately while an agent has stopped answering.
- Walks ask for fewer values per request when an agent leaves large requests unanswered.
- The values of one write are sent in a single SET. Values the agent rejects before applying anything are reported, and the rest are sent again.
- Table reads keep rows with missing cells instead of dropping the cells.
