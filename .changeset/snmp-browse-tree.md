---
'@embr-modules/snmp': minor
---

(OPC UA) - Browse each agent as a tree of OIDs.

- Folders load as they are browsed, and the top of the tree, mib-2, enterprises and the agent's vendor subtree are ready once the agent connects.
- Chains of single children appear as one folder, such as `1.3.6.1`, and keep the form they were first shown in.
- Browsing a folder waits for its children to load, and folders list up to 500 children.
- Diagnostics count the folders that failed to load.
- Subscriptions no longer wait for an agent to be discovered.
