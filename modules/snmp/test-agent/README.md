# SNMP Test Agent

A net-snmp agent for exercising the SNMP module against known values.

```sh
docker compose up -d --build
```

The agent listens on UDP port `1161` of the host. Point an SNMP agent device at the host's address and that port.

A second agent on UDP port `1162` serves the same objects behind 50 ms of network delay, like an agent at the far end of a WAN link.

The agent refuses to send responses larger than 1024 bytes, like the constrained devices behind `tooBig` errors.

## Credentials

| Version   | Access     | Settings                                                                    |
| --------- | ---------- | --------------------------------------------------------------------------- |
| v1 / v2c  | read       | community `public`                                                          |
| v1 / v2c  | read/write | community `private`                                                         |
| v3        | read       | user `embr-auth`, SHA `embr-auth-password`, no privacy                      |
| v3        | read/write | user `embr-priv`, SHA `embr-auth-password`, AES `embr-priv-password`        |

## Objects

All test objects live under `NET-SNMP-MIB::netSnmpPlaypen` (`1.3.6.1.4.1.8072.9999.9999`).

| OID                         | Type                          | Value                                   |
| --------------------------- | ----------------------------- | --------------------------------------- |
| `.1.1.0`                    | Integer32                     | `-42`                                   |
| `.1.2.0`                    | Gauge32                       | `4294967000`                            |
| `.1.3.0`                    | Counter32                     | `4000000000`                            |
| `.1.4.0`                    | TimeTicks                     | `3000000000`                            |
| `.1.5.0`                    | OID                           | `1.3.6.1.4.1.8072`                      |
| `.1.6.0`                    | OctetString                   | `embr`                                  |
| `.2.1.0`                    | Integer32, writable           | `0`                                     |
| `.2.2.0`                    | OctetString, writable         | `writable`                              |
| `.2.3.0`                    | Gauge32, writable             | `0`                                     |
| `.3.1.0` to `.3.48.0`       | OctetString                   | 408 character strings, one per "port"   |

Counter64 and IpAddress values come from the agent's own tables, such as `IF-MIB::ifHCInOctets.1` (`1.3.6.1.2.1.31.1.1.1.6.1`) and `IP-MIB::ipAdEntAddr.127.0.0.1` (`1.3.6.1.2.1.4.20.1.1.127.0.0.1`).

`sysContact.0` is writable with the read/write credentials.
