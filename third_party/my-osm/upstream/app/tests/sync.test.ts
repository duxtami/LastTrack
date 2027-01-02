import { describe, expect, it } from "vitest";
import type { BookmarkFolder, SavedPlace } from "../src/hooks/useBookmarks";
import { pairingAppLink, pairingPage, readPairingLink } from "../src/services/pairing";
import { flattenFolders, isLoopback, mergeFolders, pick, serverAddress, stamp, type Items, type Known } from "../src/services/sync";

const place = (id: string, savedAt = 1): SavedPlace => ({ id, name: id, lon: 2, lat: 48, group: null, savedAt });
const folder = (id: string, ...places: SavedPlace[]): BookmarkFolder => ({ id, name: id, color: "#ff3b30", places });
const items = (...folders: BookmarkFolder[]): Items => new Map(flattenFolders(folders));

/** Le serveur, réduit à sa règle : le plus récent l'emporte (`docker/sync.js`). */
function server() {
  const kept = new Map<string, [n: number, t: number, value: unknown]>();
  let seq = 0;
  return (since: number, sent: [string, number, unknown][]) => {
    const mine = new Set<string>();
    for (const [key, t, value] of sent) {
      const old = kept.get(key);
      if (old && t <= old[1]) continue;
      kept.set(key, [++seq, t, value]);
      mine.add(key);
    }
    const back = [...kept].filter(([key, [n]]) => n > since && !mine.has(key));
    return { seq, incoming: new Map(back.map(([key, [, t, value]]) => [key, [t, value] as [number, unknown]])) };
  };
}

/** Un appareil : ses dossiers, et ce qu'il sait du serveur. */
function device(exchange: ReturnType<typeof server>, folders: BookmarkFolder[]) {
  const self = { folders, known: {} as Known, since: 0, joining: true };
  return Object.assign(self, {
    sync(now: number) {
      const local = items(...self.folders);
      const known = stamp(self.known, local, now, self.joining, () => "deleted");
      const sent = Object.keys(known)
        .filter((key) => known[key][2])
        .map((key): [string, number, unknown] => [key, known[key][1], known[key][0] === "" ? null : local.get(key)]);
      const { seq, incoming } = exchange(self.since, sent);
      for (const [key] of sent) {
        if (known[key][0] === "") delete known[key];
        else known[key] = [known[key][0], known[key][1]];
      }
      self.folders = mergeFolders(self.folders, pick(known, local, incoming, now, self.joining));
      Object.assign(self, { known, since: seq, joining: false });
    },
    ids: () => self.folders.map((f) => `${f.id}:${f.places.map((p) => p.id).join(",")}`),
  });
}

describe("synchronisation", () => {
  it("réunit les dossiers et les lieux des deux appareils", () => {
    const exchange = server();
    const docker = device(exchange, [folder("favoris", place("a")), folder("rome", place("b"))]);
    const phone = device(exchange, [folder("favoris", place("c", 2))]);
    docker.sync(100);
    phone.sync(200);
    docker.sync(300);
    expect(phone.ids()).toEqual(["favoris:c,a", "rome:b"]);
    expect(docker.ids()).toEqual(phone.ids());
  });

  it("propage une suppression, un déplacement et un renommage", () => {
    const exchange = server();
    const docker = device(exchange, [folder("favoris", place("a"), place("b")), folder("rome")]);
    const phone = device(exchange, [folder("favoris")]);
    docker.sync(100);
    phone.sync(200);
    phone.folders = [folder("favoris"), { ...folder("rome", place("b")), name: "Rome 2027" }];
    phone.sync(300);
    docker.sync(400);
    expect(docker.ids()).toEqual(["favoris:", "rome:b"]);
    expect(docker.folders[1].name).toBe("Rome 2027");
  });

  it("garde les ajouts faits hors ligne des deux côtés, et la modification la plus récente", () => {
    const exchange = server();
    const docker = device(exchange, [folder("favoris", place("a"))]);
    const phone = device(exchange, [folder("favoris")]);
    docker.sync(100);
    phone.sync(200);
    phone.folders = [folder("favoris", place("hors-ligne", 3), { ...place("a"), name: "téléphone" })];
    docker.folders = [folder("favoris", place("bureau", 2), { ...place("a"), name: "ordinateur" })];
    phone.sync(300);
    docker.sync(400);
    phone.sync(500);
    expect(phone.ids()).toEqual(["favoris:hors-ligne,bureau,a"]);
    expect(docker.ids()).toEqual(phone.ids());
    expect(phone.folders[0].places[2].name).toBe("ordinateur");
  });

  it("n'efface rien en se liant : ce qu'un autre avait supprimé revient", () => {
    const exchange = server();
    const docker = device(exchange, [folder("favoris", place("a"))]);
    docker.sync(100);
    docker.folders = [folder("favoris")];
    docker.sync(200);
    const phone = device(exchange, [folder("favoris", place("a"))]);
    phone.sync(300);
    expect(phone.ids()).toEqual(["favoris:a"]);
    phone.sync(400);
    docker.sync(500);
    expect(docker.ids()).toEqual(["favoris:a"]);
  });

  it("garde, en se liant, la trace rangée dans « Favoris », que tous les appareils ont", () => {
    const exchange = server();
    const track = (lon: number) => [{ lon, lat: 48 }, { lon: lon + 1, lat: 48 }];
    const docker = device(exchange, [folder("favoris")]);
    const phone = device(exchange, [{ ...folder("favoris"), tracks: [track(2)], guidance: [{ lon: 2, lat: 48, name: "À gauche" }] }]);
    docker.sync(100);
    phone.sync(200);
    phone.sync(300);
    docker.sync(400);
    expect(phone.folders[0].tracks).toEqual([track(2)]);
    expect(docker.folders).toEqual(phone.folders);
    // Une trace de chaque côté : les deux restent, et se relier ne les double pas.
    const tablet = device(exchange, [{ ...folder("favoris"), tracks: [track(5), track(2)] }]);
    tablet.sync(500);
    tablet.sync(600);
    phone.sync(700);
    expect(phone.folders[0].tracks).toEqual([track(2), track(5)]);
    expect(phone.folders[0].guidance).toHaveLength(1);
  });

  it("sauve le lieu ajouté dans un dossier que l'autre supprime", () => {
    const exchange = server();
    const docker = device(exchange, [folder("favoris"), folder("rome", place("a"))]);
    const phone = device(exchange, [folder("favoris")]);
    docker.sync(100);
    phone.sync(200);
    docker.folders = [folder("favoris")];
    phone.folders = [folder("favoris"), folder("rome", place("b", 2), place("a"))];
    docker.sync(300);
    phone.sync(400);
    docker.sync(500);
    expect(phone.ids()).toEqual(["favoris:b"]);
    expect(docker.ids()).toEqual(["favoris:b"]);
  });

  it("ne prend pas un trajet expiré ou un stockage illisible pour une suppression", () => {
    const known: Known = { "trip:1": ["h", 5], "place:a": ["h", 5], "place:b": ["h", 5] };
    const next = stamp(known, new Map(), 9, false, (key) => (key === "trip:1" ? "forget" : key === "place:a" ? "unknown" : "deleted"));
    expect(next).toEqual({ "place:a": ["h", 5], "place:b": ["", 9, 1] });
  });

  it("ne garde de l'adresse que l'origine, en https", () => {
    expect(serverAddress(" carte.exemple.fr/ ")).toBe("https://carte.exemple.fr");
    expect(serverAddress("https://nas.exemple.fr:8443/x")).toBe("https://nas.exemple.fr:8443");
    expect(serverAddress("")).toBeNull();
  });

  it("n'accepte le clair que sur le réseau local", () => {
    for (const local of ["192.168.1.10:8080", "10.0.0.5", "172.16.0.2", "172.31.9.9:81", "100.101.1.2", "nas:8080", "nas.local", "[fd00::1]:8080"]) {
      expect(serverAddress(local)).toBe(`http://${local}`);
      expect(serverAddress(`http://${local}/x`)).toBe(`http://${local}`);
    }
    for (const refused of ["http://exemple.fr", "http://8.8.8.8", "http://172.32.0.1", "http://100.128.0.1", "http://10.exemple.fr", "http://192.168.1.10.exemple.fr", "http://nas.local.exemple.fr", "http://192.168.1.1@exemple.fr", "http://3232235777.fr", "ftp://192.168.1.2", "localhost:8080", "http://127.0.0.1:8080", "http://[::1]"]) {
      expect(serverAddress(refused)).toBeNull();
    }
    expect(serverAddress("8.8.8.8:8080")).toBe("https://8.8.8.8:8080");
    expect(isLoopback("http://localhost:8080")).toBe(true);
    expect(isLoopback("192.168.1.2")).toBe(false);
  });

  it("relit le lien du QR code, et refuse une adresse ou un code qui ne valent rien", () => {
    const pairing = { url: "http://192.168.1.10:8080", code: "ABCD-2345" };
    const sent = pairingAppLink(pairing);
    expect(sent).toContain("scheme=myosm-sync;package=org.osmlocal.plans;");
    const received = sent.replace(/^intent:/, "myosm-sync:").split("#")[0]; // ce qu'Android en rend
    expect(readPairingLink(received)).toEqual(pairing);
    expect(pairingPage(pairing)).toBe("http://192.168.1.10:8080/#lier=ABCD-2345");
    expect(readPairingLink("myosm-sync://lier?url=http%3A%2F%2Fexemple.fr&code=ABCD-2345")).toBeNull();
    expect(readPairingLink("myosm-sync://lier?url=http%3A%2F%2F192.168.1.10&code=x")).toBeNull();
    expect(readPairingLink("geo:48,2")).toBeNull();
  });
});
