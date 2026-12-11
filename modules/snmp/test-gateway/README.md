# SNMP Test Gateway

An Ignition 8.3.8 gateway for testing the SNMP module, separate from any development gateway.

```sh
docker compose up -d
```

The gateway listens on `http://localhost:8189`, with user `admin` and password `password`. Its data lives in the `gateway-data` volume, so the module, devices and projects survive restarts. Remove the volume to start over:

```sh
docker compose down -v
```

The gateway runs on a two hour trial. Reset it from the gateway home page when it expires.

## Devices

| Device          | Address                          | Writes                |
| --------------- | -------------------------------- | --------------------- |
| `SnmpTestAgent` | `udp:host.docker.internal/1161`  | community `private`   |
| `Bobcat42`      | `udp:10.17.130.42/161`           | none                  |
| `Bobcat45`      | `udp:10.17.130.45/161`           | none                  |

`SnmpTestAgent` is the agent in `../test-agent`.
