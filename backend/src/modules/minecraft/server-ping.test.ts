import { afterEach, describe, expect, it } from "bun:test";
import { createServer, type Server, type Socket } from "net";
import { LOCALHOST, pingMinecraftServer, pingTcpPort } from "./server-ping";

describe("server ping", () => {
  const servers: Server[] = [];

  function listen(onRequest: (socket: Socket, request: Buffer) => void): Promise<number> {
    const server = createServer((socket) => {
      socket.on("error", () => {});
      socket.on("data", (request) => onRequest(socket, request));
    });
    servers.push(server);
    return new Promise((resolve) => {
      server.listen(0, LOCALHOST, () => {
        const address = server.address();
        resolve(typeof address === "object" && address ? address.port : 0);
      });
    });
  }

  afterEach(() => {
    for (const server of servers.splice(0)) server.close();
  });

  const status = (value: unknown) =>
    Buffer.concat([Buffer.from([0x7f, 0x00, 0x7d]), Buffer.from(JSON.stringify(value))]);

  it("asks for the status and reads an answer that arrives in pieces", async () => {
    const requests: Buffer[] = [];
    const port = await listen((socket, request) => {
      requests.push(request);
      const answer = status({
        description: { text: "Café {1}" },
        players: { online: 2, max: 10, sample: [{ name: "Alex", id: "1" }, { id: "2" }] },
      });
      socket.write(answer.subarray(0, 30));
      setTimeout(() => socket.write(answer.subarray(30)), 5);
    });
    expect(await pingMinecraftServer(LOCALHOST, port)).toEqual({
      online: true,
      onlineCount: 2,
      maxCount: 10,
      players: ["Alex"],
    });
    const [request] = requests;
    expect(request[0]).toBe(request.length - 3);
    expect(request.readUInt16BE(request.length - 5)).toBe(port);
    expect([...request.subarray(-3)]).toEqual([0x01, 0x01, 0x00]);
  });

  it("counts nobody when the server leaves the players out", async () => {
    const port = await listen((socket) => socket.write(status({ version: { name: "1.21" } })));
    expect(await pingMinecraftServer(LOCALHOST, port)).toMatchObject({ onlineCount: 0, maxCount: 20, players: [] });
  });

  it("answers null for silence, nonsense and a closed port", async () => {
    const silent = await listen(() => {});
    const nonsense = await listen((socket) => socket.end("{not json}"));
    expect(await pingMinecraftServer(LOCALHOST, silent, 30)).toBeNull();
    expect(await pingMinecraftServer(LOCALHOST, nonsense)).toBeNull();
    expect(await pingTcpPort(LOCALHOST, silent)).toBe(true);
    await new Promise((resolve) => servers.splice(0, 1)[0].close(resolve));
    expect(await pingMinecraftServer(LOCALHOST, silent)).toBeNull();
    expect(await pingTcpPort(LOCALHOST, silent)).toBe(false);
  });
});
