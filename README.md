# Visual Snow Zones (Fabric, Minecraft 26.3)

Csak **látványként** megjelenő hóesés azokban a chunkokban, amelyeket a szerver
operátorai egy felülnézeti minitérképen kijelölnek.

- Nem rak le hóréteget, nem fagyaszt vizet, nem állítja át a szerver időjárását.
- A hópelyheket a kliens rajzolja (részecskék), csak a legfelső blokk fölé, így
  házakba, barlangokba nem esik be.
- A zónák világonként mentődnek: `<világ>/data/visualsnow_zones.json`.

## Telepítés
A modnak **a szerveren és a játékosok kliensén is** fent kell lennie (Fabric API-val együtt).
Akinek nincs fent, az ugyanúgy be tud lépni, csak nem látja a havazást.

## Használat (operátoroknak)
- **H** gomb (átállítható a Beállítások → Irányítás menüben) vagy `/havazas szerkeszt`: megnyitja a szerkesztőt.
  - Bal klikk / húzás: hó be
  - Jobb klikk / húzás: hó ki
  - Görgő: nagyítás (2–12 chunk sugár)
  - WASD: térkép mozgatása, „Középre” gomb: vissza a játékoshoz
  - **Mentés**: elküldi a szervernek, és minden játékosnál azonnal frissül
- `/havazas be` / `/havazas ki`: az aktuális chunk be/ki kapcsolása
- `/havazas torol`: minden zóna törlése az aktuális dimenzióban
- `/havazas lista`: zónák száma dimenziónként

A térkép csak a kliens által betöltött chunkokat tudja megmutatni (látótávolságon belül), a többi sötétszürke.

## Fordítás
JDK 25 kell hozzá.

```
gradlew build
```

A kész jar a `build/libs/` mappában lesz (a `-sources` nélküli).

GitHubon: töltsd fel a projektet egy repóba, a `.github/workflows/build.yml` automatikusan lefordítja,
a jar az Actions futás „Artifacts” részéből tölthető le.

## Finomhangolás
A hóesés sűrűsége és sugara a `SnowParticles.java` elején lévő konstansokkal állítható
(`RADIUS`, `ATTEMPTS_PER_TICK`).
