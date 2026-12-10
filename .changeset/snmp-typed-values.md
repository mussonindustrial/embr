---
'@embr-modules/snmp': minor
---

(OPC UA) - Report agent values with their SNMP data types instead of as strings.

- Integer32 values are Int32, Counter32, Gauge32, TimeTicks and Unsigned32 values are UInt32, and Counter64 values are UInt64.
- The original SNMP data type of each value is available from its `DataType` property.
- Written values are converted to the data type the agent reports for the OID.
- SET failures report the OPC UA status code that matches the agent's error.
