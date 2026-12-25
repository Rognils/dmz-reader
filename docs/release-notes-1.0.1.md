# DMZ Reader 1.0.1

En uppdatering som gör nedladdningarna pålitligare och skonsammare mot arkivet. Alla som har 1.0.0 bör uppdatera.

## Rättat

- **Appen belastar inte längre arkivet i onödan när det är nere.** På Android 14 och senare kunde appen skicka mängder av förfrågningar i följd om ett nummer stod i kö samtidigt som sökindexet skulle hämtas.
- **Stora nummer laddas ned utan avbrott.** När servern bryter en lång överföring fortsätter nedladdningen av sig själv, även när du trycker **Läs**.
- **Nya nedladdningar börjar direkt,** även om ett tidigare försök misslyckades.
- **Android 8–13:** kön försöker igen av sig själv när arkivet inte har svarat, så länge appen är öppen.
- **En färdighämtad fil går inte förlorad** om appen stängs i sista stund.
- **Sökindexet:** Avbryt gäller alltid, hämtningen startar när du stänger av **Ladda ned endast via wifi**, och appen märker själv när nätet är tillbaka.

Alla versioner finns i [versionsloggen](https://github.com/Rognils/dmz-reader/blob/main/CHANGELOG.md).

## Uppdatera

Hämta `dmz-reader-1.0.1-release.apk` nedan, öppna filen på telefonen och välj **Installera**. Den installeras ovanpå den gamla versionen. Läsdata, bokmärken, nedladdade nummer och sökindex ligger kvar.

Appen kräver Android 8.0 eller senare och finns inte i Google Play. Första gången frågar Android om webbläsaren eller filhanteraren får installera appar.

### Kontrollera filen

| | SHA-256 |
|---|---|
| `dmz-reader-1.0.1-release.apk` | `32813945cef0534772c93031f04f7f9d97b610de4a49b61effbdc7e3c3ce5c97` |
| Signeringscertifikatet | `5a3679ecc4ccbf9b61247e3580b178028f03e6e47e6d6d7f325d2a295475f727` |

APK:n är byggd från taggen `v1.0.1`, commit `8ad85f1541765bcfb5ad2f097aca70f25f628ee8`.

## Sökindex

Sökindexet är oförändrat. Har du redan hämtat det behöver du inte göra något. Annars hämtar appen det med **Ladda ned sökindex** i Sök-fliken. Filen ligger kvar i [releasen för 1.0.0](https://github.com/Rognils/dmz-reader/releases/tag/v1.0.0).

## Licens

Källkoden är licensierad under MIT. **Licensen gäller bara DMZ Readers källkod**, inte tidningsmaterial, omslag, OCR-text, sökindex eller annan arkivdata. Se [NOTICE.md](https://github.com/Rognils/dmz-reader/blob/main/NOTICE.md).
