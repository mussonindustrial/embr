FROM alpine:3.20

RUN apk add --no-cache net-snmp net-snmp-tools

RUN for index in $(seq 1 48); do \
        value="$(printf 'port-%02d-' "$index")$(head -c 400 /dev/zero | tr '\0' 'x')"; \
        echo "override .1.3.6.1.4.1.8072.9999.9999.3.$index.0 octet_str $value"; \
    done > /etc/snmp/large-values.conf

COPY snmpd.conf /etc/snmp/snmpd.conf

EXPOSE 161/udp

CMD ["snmpd", "-f", "-Lo", "-C", "-c", "/etc/snmp/snmpd.conf"]
