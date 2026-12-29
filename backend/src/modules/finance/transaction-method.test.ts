import { describe, expect, it } from "bun:test";
import { camtDocument, camtEntry, camtStatement } from "./fixtures/camt";
import { parseCamt053 } from "./camt053";
import { parseIngFile } from "./ing-csv";
import { ingMethod, isoMethod } from "./transaction-method";

describe("transaction method", () => {
  it("maps ING codes and names", () => {
    expect(ingMethod("BA", "Betaalautomaat")).toBe("terminal");
    expect(ingMethod("", "Direct debit")).toBe("directDebit");
    expect(ingMethod("ID", "iDEAL | Wero")).toBe("ideal");
    expect(ingMethod("", "Wero")).toBe("wero");
    expect(ingMethod("??", "Something else")).toBeNull();
    expect(isoMethod("PMNT", "CCRD", "POSD")).toBe("terminal");
    expect(isoMethod("PMNT", "RDDT", "ESDD")).toBe("directDebit");
  });

  it("reads the Code column of an ING export", () => {
    const csv = [
      "Datum;Naam / Omschrijving;Rekening;Code;Af Bij;Bedrag (EUR);Mutatiesoort;Saldo na mutatie",
      "20250102;Sample shop;NL00INGB0000000001;BA;Af;10,00;Betaalautomaat;90,00",
    ].join("\n");
    expect(parseIngFile(csv, "ascending").sources[0].transactions[0].method).toBe("terminal");
  });

  it("reads the bank transaction code of a CAMT.053 entry", () => {
    const code = (inner: string) =>
      parseCamt053(camtDocument(camtStatement({ entries: camtEntry({ extra: `<BkTxCd>${inner}</BkTxCd>` }) })))
        .sources[0].transactions[0].method;
    expect(code("<Domn><Cd>PMNT</Cd><Fmly><Cd>CCRD</Cd><SubFmlyCd>POSD</SubFmlyCd></Fmly></Domn>")).toBe("terminal");
    expect(code("<Prtry><Cd>ID</Cd></Prtry>")).toBe("ideal");
  });
});
