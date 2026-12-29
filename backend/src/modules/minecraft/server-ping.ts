import { Socket } from "net";

export const LOCALHOST = "127.0.0.1";

const HANDSHAKE_PACKET_ID = Buffer.from([0x00]);
const PROTOCOL_VERSION_UNKNOWN = Buffer.from([0xff, 0xff, 0xff, 0xff, 0x0f]);
const NEXT_STATE_STATUS = Buffer.from([0x01]);
const STATUS_REQUEST_PACKET = Buffer.from([0x01, 0x00]);

export interface PingResult {
  online: boolean;
  onlineCount: number;
  maxCount: number;
  players: string[];
}

function connect<T>(host: string, port: number, timeoutMs: number, failed: T, onConnect: SocketHandler<T>): Promise<T> {
  return new Promise((resolve) => {
    const socket = new Socket();
    const finish = (result: T) => {
      socket.destroy();
      resolve(result);
    };
    socket.setTimeout(timeoutMs);
    socket.on("connect", () => onConnect(socket, finish));
    socket.on("timeout", () => finish(failed));
    socket.on("error", () => finish(failed));
    socket.on("close", () => finish(failed));
    socket.connect(port, host);
  });
}

type SocketHandler<T> = (socket: Socket, finish: (result: T) => void) => void;

function statusRequest(host: string, port: number): Buffer {
  const hostBuf = Buffer.from(host, "utf-8");
  const portBuf = Buffer.alloc(2);
  portBuf.writeUInt16BE(port, 0);
  const handshake = Buffer.concat([
    HANDSHAKE_PACKET_ID,
    PROTOCOL_VERSION_UNKNOWN,
    Buffer.from([hostBuf.length]),
    hostBuf,
    portBuf,
    NEXT_STATE_STATUS,
  ]);
  return Buffer.concat([Buffer.from([handshake.length]), handshake, STATUS_REQUEST_PACKET]);
}

function parseStatus(received: Buffer): PingResult | null {
  const text = received.toString("utf-8");
  const start = text.indexOf("{");
  const end = text.lastIndexOf("}");
  if (start === -1 || end <= start) return null;
  try {
    const { players } = JSON.parse(text.slice(start, end + 1));
    return {
      online: true,
      onlineCount: players?.online ?? 0,
      maxCount: players?.max ?? 20,
      players: (players?.sample ?? []).map((p: { name?: string }) => p.name).filter(Boolean),
    };
  } catch {
    return null;
  }
}

export function pingMinecraftServer(host: string, port: number, timeoutMs = 800): Promise<PingResult | null> {
  return connect<PingResult | null>(host, port, timeoutMs, null, (socket, finish) => {
    let received = Buffer.alloc(0);
    socket.on("data", (data) => {
      received = Buffer.concat([received, data]);
      const status = parseStatus(received);
      if (status) finish(status);
    });
    socket.write(statusRequest(host, port));
  });
}

export function pingTcpPort(host: string, port: number, timeoutMs = 500): Promise<boolean> {
  return connect<boolean>(host, port, timeoutMs, false, (_socket, finish) => finish(true));
}
