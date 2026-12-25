# ADR 0026: Omförsök mot arkivet och omstart av nedladdningsjobbet

## Status
Accepted (rättningar på `fix/1.0.1`, 2026-12-25). Kompletterar ADR 0013, 0017 och 0025.

## Context
En genomgång av 1.0.0 hittade fel i hur nedladdningarna försöker igen:

- På Android 14 och senare började nedladdningsjobbet om direkt, utan paus, när arkivet inte svarade och en hämtning av sökindexet samtidigt var beställd. Sökindexet, som ligger på GitHub, hämtades aldrig. I ett prov på Android 15 mot en lokal server som stängde varje anslutning blev det 1 669 förfrågningar på omkring tio sekunder.
- På Android 8–13 gjordes i stället inget nytt försök alls förrän nätet ändrades eller appen öppnades på nytt.
- Ett nytt nummer i kön startade inte ett jobb som låg i systemets väntan efter ett nätfel. Väntan växer för varje försök.
- Arkivservern bryter överföringar vid cirka 200 MB. Läs visade då ett fel.

Arkivet körs på en privat uppkoppling. Det får varken frågas i en loop eller i onödan.

## Decision

1. **En körning frågar arkivet högst en gång efter ett nätfel.** `runTransfers` kör PDF-kön och sedan sökindexet, även när kön stannade på ett nätfel. Den börjar om direkt bara när nytt arbete hann komma i slutet av en körning, aldrig efter ett nätfel. Samma funktion används på alla Androidversioner.
2. **Nya försök görs med växande pauser.** Android 14 och senare: systemets egen väntan för jobbet. Android 8–13: 30 sekunder, 1, 2 och sedan 5 minuter, bara medan appen syns och nätet är tillåtet.
3. **Användaren går före pausen.** Ett nytt nummer, eller en ny beställning, startar ett jobb som bara väntar. Ett jobb som arbetar störs inte.
4. **Ett omstartat jobb väntar in det förra** innan det rör kön.
5. **En bruten överföring fortsätter av sig själv om den gav något.** Efter minst 10 MB nya data fortsätter `PdfDownloader` på `.part`-filen efter två sekunder. Det gäller både Läs och kön. Gav försöket mindre avslutas det med nätfel som förut.
6. **En komplett `.part`-fil tas till vara.** Svarar servern 416 med samma storlek som filen har, och validerarna stämmer, läggs den på plats. Annars börjar nedladdningen om från början, högst en gång.
7. **Manifestet hämtas igen när nätet kommer tillbaka,** en gång per återkomst. Ett GitHub som inte svarar på ett fungerande nät pollas inte.

## Reason
- Regeln i punkt 5 tar alltid slut: varje nytt försök kräver att filen har vuxit med minst 10 MB. En server som är nere, eller som alltid börjar om från början, ger högst ett försök till.
- Sökindexet belastar inte arkivet och behöver inte vänta på det.
- En gemensam funktion för körningen går att pröva i JVM-tester. Den tidigare loopen låg i en Android-tjänst utan test.

## Consequences
- Sökindexet kan hämtas medan arkivet är nere. PDF-kön försöker igen efteråt.
- En nedladdning på över 200 MB behöver inte längre användarens hjälp, men tar fortfarande en ny anslutning per bruten del.
- Ett väntande UIDT-jobb schemaläggs om vid varje ny beställning, och systemets väntan börjar då om från början. Bara användarens egna tryck och att appen öppnas gör det.
- Gränsen 10 MB är vald för arkivserverns beteende. På ett nät som bryts oftare än så visar Läs fortfarande felet, och Försök igen fortsätter där det slutade.
