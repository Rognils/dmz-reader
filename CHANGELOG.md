# Versionslogg

Vad som är nytt i varje publicerad version av DMZ Reader. Filerna finns under [Releases](https://github.com/Rognils/dmz-reader/releases).

## 1.0.1 – 2026-12-25

En uppdatering som gör nedladdningarna pålitligare och skonsammare mot arkivet.

### Rättat

- Appen skickar inte längre mängder av förfrågningar i följd när arkivet är nere. Det kunde hända på Android 14 och senare om ett nummer stod i kö samtidigt som sökindexet skulle hämtas.
- Nummer på över 200 MB laddas ned utan avbrott. När servern bryter en lång överföring fortsätter nedladdningen av sig själv, även med **Läs**.
- Nya nedladdningar börjar direkt, även om ett tidigare försök misslyckades.
- På Android 8–13 försöker kön igen av sig själv när arkivet inte har svarat, så länge appen är öppen.
- En färdighämtad fil går inte förlorad om appen stängs i sista stund.
- En nedladdning som startas om väntar in den förra, så att kön inte blir stående.
- Sökindexet: **Avbryt** gäller även medan hämtningen väntar.
- Sökindexet: hämtningen startar när **Ladda ned endast via wifi** stängs av.
- Sökindexet: appen märker själv när nätet är tillbaka.

## 1.0.0 – 2026-10-31

Den första publika versionen.

- 185 nummer av Datormagazin och HighScore från DMZArkivet, årgång för årgång, med omslag.
- Läs direkt, eller ladda ned för läsning utan nät.
- Läsprogress, favoriter, bokmärken och statistik.
- HQ-läge med originalskanningen av en sida.
- Fulltextsökning i tidningarnas text, med ett valfritt sökindex.
- Säkerhetskopiering och återställning av läsdata.
