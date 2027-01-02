import { describe, expect, it } from "vitest";
import { installedByHand, newerRelease } from "../src/services/appUpdate";

const release = (tag: string, ...names: string[]) => ({ tag_name: tag, assets: names.map((name) => ({ name })) });
const REPO = "https://github.com/Gris-S/my-osm/releases";

describe("mise à jour de l'application", () => {
  const releases = [
    release("v0.1.0-alpha.99", "MY-OSM-0.1.0-alpha.99.apk"),
    release("v0.1.0-alpha.142", "MY-OSM-0.1.0-alpha.142.apk", "MY-OSM-0.1.0-alpha.142-no-music.apk"),
    release("v0.1.0-alpha.141", "MY-OSM-0.1.0-alpha.141.apk"),
  ];

  it("propose la plus récente, dans l'édition installée", () => {
    expect(newerRelease(releases, "0.1.0-alpha.137", true)).toEqual({
      version: "0.1.0-alpha.142",
      url: `${REPO}/download/v0.1.0-alpha.142/MY-OSM-0.1.0-alpha.142.apk`,
    });
    expect(newerRelease(releases, "0.1.0-alpha.137", false)?.url).toBe(
      `${REPO}/download/v0.1.0-alpha.142/MY-OSM-0.1.0-alpha.142-no-music.apk`
    );
  });

  it("ouvre la page de la version quand l'édition n'y est pas", () => {
    expect(newerRelease([releases[2]], "0.1.0-alpha.137", false)?.url).toBe(`${REPO}/tag/v0.1.0-alpha.141`);
  });

  it("ne propose ni la même, ni une plus ancienne, ni une étiquette illisible", () => {
    expect(newerRelease(releases, "0.1.0-alpha.142", true)).toBeNull();
    expect(newerRelease(releases, "0.1.0", true)).toBeNull();
    expect(newerRelease([release("nightly"), null, 3], "0.1.0-alpha.1", true)).toBeNull();
    expect(newerRelease({ message: "rate limit" }, "0.1.0-alpha.1", true)).toBeNull();
    expect(newerRelease([release("v0.1.0")], "0.1.0-alpha.900", true)?.version).toBe("0.1.0");
  });

  it("se tait quand un magasin a installé l'application", () => {
    expect(installedByHand(null)).toBe(true);
    expect(installedByHand("com.google.android.packageinstaller")).toBe(true);
    expect(installedByHand("org.fdroid.fdroid")).toBe(false);
    expect(installedByHand("dev.imranr.obtainium")).toBe(false);
  });
});
