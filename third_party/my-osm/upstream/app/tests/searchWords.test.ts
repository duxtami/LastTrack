import { describe, expect, it } from "vitest";
import { searchWords } from "../src/services/offline/searchWords";

describe("les mots de la recherche hors ligne", () => {
  it("ne change rien aux noms latins : les zones déjà téléchargées restent lisibles", () => {
    expect(searchWords("12 Rue de Rivoli")).toEqual(["12", "rue", "de", "rivoli"]);
    expect(searchWords("Sacré-Cœur")).toEqual(["sacre", "ur"]);
    expect(searchWords("Straße 2024")).toEqual(["stra", "2024"]);
  });

  it("garde en entier les mots d'un autre alphabet, sans accents ni casse", () => {
    expect(searchWords("Σύνταγμα")).toEqual(["συνταγμα"]);
    expect(searchWords("ΣΥΝΤΑΓΜΑ")).toEqual(["συνταγμα"]);
    expect(searchWords("Арбатская улица 12")).toEqual(["12", "арбатская", "улица"]);
    expect(searchWords("新宿駅")).toEqual(["新宿駅"]);
  });

  it("ne coupe pas un mot à ses signes combinants", () => {
    expect(searchWords("ながの")).toHaveLength(1);
  });
});
