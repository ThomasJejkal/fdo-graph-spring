import { describe, expect, it } from "vitest";
import { molarMassText, parseCompound } from "./compound";

const MASS = "21.T11969/6c4d3deac9a49b65886a";
const PUBCHEM = "21.T11969/f9cb9b53273ce0da7739";
const CHEBI = "21.T11969/2d73f89f4c5b50db60b4";

describe("parseCompound", () => {
  it("links PubChem and reads the molar mass", () => {
    const value = JSON.stringify({ [MASS]: 232.4, [PUBCHEM]: "https://pubchem.ncbi.nlm.nih.gov/compound/1108" });
    expect(parseCompound(value)).toEqual({
      molarMass: 232.4,
      links: [{ source: "PubChem", href: "https://pubchem.ncbi.nlm.nih.gov/compound/1108" }],
    });
  });

  it("links the ChEBI term to its page", () => {
    const value = JSON.stringify({ [CHEBI]: "http://purl.obolibrary.org/obo/CHEBI_15377" });
    expect(parseCompound(value)?.links).toEqual([
      { source: "ChEBI", href: "https://www.ebi.ac.uk/chebi/searchId.do?chebiId=CHEBI:15377" },
    ]);
  });

  it("has no link for a PubChem URL without a compound number", () => {
    const value = JSON.stringify({ [MASS]: 10, [PUBCHEM]: "https://pubchem.ncbi.nlm.nih.gov/compound/" });
    expect(parseCompound(value)).toEqual({ molarMass: 10, links: [] });
  });

  it("reads single quotes", () => {
    expect(parseCompound(`{'${MASS}': 5.5}`)).toEqual({ molarMass: 5.5, links: [] });
  });

  it("leaves other values alone", () => {
    expect(parseCompound('{"id": "https://orcid.org/0000"}')).toBeUndefined();
    expect(parseCompound("Dataset")).toBeUndefined();
    expect(parseCompound("{not json")).toBeUndefined();
    expect(parseCompound("[1]")).toBeUndefined();
  });
});

describe("molarMassText", () => {
  it("rounds to two decimals", () => {
    expect(molarMassText(541.3250399999998)).toBe("541.33 g/mol");
    expect(molarMassText(160)).toBe("160 g/mol");
  });
});
