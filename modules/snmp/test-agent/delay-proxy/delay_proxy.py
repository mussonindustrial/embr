import asyncio
import os

AGENT = (os.environ["AGENT_HOST"], int(os.environ.get("AGENT_PORT", "161")))
ONE_WAY_DELAY = float(os.environ.get("ONE_WAY_DELAY_MS", "25")) / 1000


class AgentSide(asyncio.DatagramProtocol):
    def __init__(self, manager, client):
        self.manager = manager
        self.client = client

    def connection_made(self, transport):
        self.transport = transport

    def datagram_received(self, data, _):
        self.manager.later(lambda: self.manager.transport.sendto(data, self.client))


class ClientSide(asyncio.DatagramProtocol):
    def __init__(self):
        self.sessions = {}

    def connection_made(self, transport):
        self.transport = transport

    def later(self, action):
        asyncio.get_running_loop().call_later(ONE_WAY_DELAY, action)

    def datagram_received(self, data, client):
        self.later(lambda: asyncio.ensure_future(self.forward(data, client)))

    async def forward(self, data, client):
        if client not in self.sessions:
            transport, _ = await asyncio.get_running_loop().create_datagram_endpoint(
                lambda: AgentSide(self, client), remote_addr=AGENT
            )
            self.sessions[client] = transport
        self.sessions[client].sendto(data)


async def main():
    await asyncio.get_running_loop().create_datagram_endpoint(
        ClientSide, local_addr=("0.0.0.0", 161)
    )
    await asyncio.Event().wait()


asyncio.run(main())
