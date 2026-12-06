const MOLAR_MASS = "21.T11969/6c4d3deac9a49b65886a";
const PUBCHEM_URL = "21.T11969/f9cb9b53273ce0da7739";
const CHEBI_URL = "21.T11969/2d73f89f4c5b50db60b4";

const PUBCHEM = /^https?:\/\/pubchem\.ncbi\.nlm\.nih\.gov\/compound\/\d+$/;
const CHEBI = /^https?:\/\/purl\.obolibrary\.org\/obo\/CHEBI_(\d+)$/;

export type CompoundLink = { source: "PubChem" | "ChEBI"; href: string };

export type Compound = { molarMass: number | undefined; links: CompoundLink[] };

/** Reads a value of the Compound type: a JSON object with a molar mass and/or the URLs of PubChem and ChEBI. */
export function parseCompound(value: string): Compound | undefined {
  const trimmed = value.trim();
  if (!trimmed.startsWith("{")) return undefined;
  let data: unknown;
  // records of the Python project hold single-quoted "JSON"
  for (const candidate of [trimmed, trimmed.replace(/'/g, '"')]) {
    try {
      data = JSON.parse(candidate);
      break;
    } catch {
      // try the next reading
    }
  }
  if (data === null || typeof data !== "object" || Array.isArray(data)) return undefined;
  const object = data as Record<string, unknown>;
  if (!(MOLAR_MASS in object) && !(PUBCHEM_URL in object) && !(CHEBI_URL in object)) return undefined;

  const links: CompoundLink[] = [];
  const pubchem = object[PUBCHEM_URL];
  if (typeof pubchem === "string" && PUBCHEM.test(pubchem.trim())) {
    links.push({ source: "PubChem", href: pubchem.trim().replace(/^http:/, "https:") });
  }
  const chebi = typeof object[CHEBI_URL] === "string" ? CHEBI.exec((object[CHEBI_URL] as string).trim()) : null;
  if (chebi) {
    links.push({ source: "ChEBI", href: `https://www.ebi.ac.uk/chebi/searchId.do?chebiId=CHEBI:${chebi[1]}` });
  }
  const mass = object[MOLAR_MASS];
  return { molarMass: typeof mass === "number" && Number.isFinite(mass) ? mass : undefined, links };
}

/** The molar mass to two decimals at most, e.g., `541.33 g/mol`. */
export function molarMassText(mass: number): string {
  return `${Number(mass.toFixed(2))} g/mol`;
}
