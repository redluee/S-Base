import { describe, expect, it } from "bun:test";
import { isPublicAddress } from "./link-address";

describe("isPublicAddress", () => {
  it("allows public addresses", () => {
    for (const address of [
      "93.184.216.34",
      "8.8.8.8",
      "2606:4700:4700::1111",
      "[2606:4700:4700::1111]",
      "100.63.0.1",
    ]) {
      expect(isPublicAddress(address)).toBe(true);
    }
  });

  it("blocks every private, special and malformed range", () => {
    const blocked = [
      "0.0.0.0",
      "10.1.2.3",
      "127.0.0.1",
      "100.64.0.1",
      "100.127.255.255",
      "169.254.169.254",
      "172.16.0.1",
      "172.31.255.255",
      "192.168.1.1",
      "192.0.2.1",
      "198.18.0.1",
      "224.0.0.1",
      "239.255.255.255",
      "255.255.255.255",
      "::",
      "::1",
      "fc00::1",
      "fd12:3456::1",
      "fe80::1",
      "ff02::1",
      "2001:db8::1",
      "::ffff:127.0.0.1",
      "::ffff:7f00:1",
      "::ffff:10.0.0.1",
      "::ffff:a9fe:a9fe",
      "64:ff9b::7f00:1",
      "2002:7f00:1::",
      "not-an-address",
      "999.1.1.1",
      "",
    ];
    for (const address of blocked) expect(isPublicAddress(address)).toBe(false);
  });

  it("allows an IPv4-mapped public address", () => {
    expect(isPublicAddress("::ffff:8.8.8.8")).toBe(true);
  });
});
