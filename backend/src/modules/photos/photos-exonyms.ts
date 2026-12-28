const DUTCH: Record<string, string> = {
  "BE:Antwerpen": "Antwerpen",
  "BE:Brussels": "Brussel",
  "BE:Bruges": "Brugge",
  "BE:Brugge": "Brugge",
  "BE:Gent": "Gent",
  "BE:Liège": "Luik",
  "BE:Leuven": "Leuven",
  "BE:Ostend": "Oostende",
  "DE:Aachen": "Aken",
  "DE:Berlin": "Berlijn",
  "DE:Köln": "Keulen",
  "DE:Cologne": "Keulen",
  "DE:Hamburg": "Hamburg",
  "DE:Munich": "München",
  "DE:München": "München",
  "FR:Paris": "Parijs",
  "FR:Dunkerque": "Duinkerke",
  "GB:London": "Londen",
  "IT:Rome": "Rome",
  "IT:Venice": "Venetië",
  "IT:Milan": "Milaan",
  "IT:Naples": "Napels",
  "IT:Turin": "Turijn",
  "IT:Genoa": "Genua",
  "AT:Vienna": "Wenen",
  "CZ:Prague": "Praag",
  "PT:Lisbon": "Lissabon",
  "DK:Copenhagen": "Kopenhagen",
  "GR:Athens": "Athene",
  "PL:Warsaw": "Warschau",
  "HU:Budapest": "Boedapest",
  "RO:Bucharest": "Boekarest",
  "RS:Belgrade": "Belgrado",
  "CH:Genève": "Genève",
  "CH:Geneva": "Genève",
  "ES:Sevilla": "Sevilla",
  "ES:Seville": "Sevilla",
  "RU:Moscow": "Moskou",
  "TR:Istanbul": "Istanboel",
  "EG:Cairo": "Caïro",
  "CN:Beijing": "Peking",
  "US:New York City": "New York",
  "NL:The Hague": "Den Haag",
  "NL:'s-Gravenhage": "Den Haag",
};

export const dutchCityName = (country: string, name: string): string => DUTCH[`${country}:${name}`] ?? name;

const dutchRegions = new Intl.DisplayNames(["nl"], { type: "region" });
const englishRegions = new Intl.DisplayNames(["en"], { type: "region" });

export function countryName(code: string): string | null {
  return /^[A-Z]{2}$/.test(code) ? (dutchRegions.of(code) ?? null) : null;
}

let englishByDutch: Map<string, string> | null = null;

export function englishCountryName(dutch: string): string | null {
  if (!englishByDutch) {
    englishByDutch = new Map();
    for (let first = 65; first <= 90; first++) {
      for (let second = 65; second <= 90; second++) {
        const code = String.fromCharCode(first, second);
        const name = dutchRegions.of(code);
        const english = englishRegions.of(code);
        if (name && english && name !== code) englishByDutch.set(name, english);
      }
    }
  }
  return englishByDutch.get(dutch) ?? null;
}
