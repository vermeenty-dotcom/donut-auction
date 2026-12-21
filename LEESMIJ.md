# Donut Veiling – Fabric mod voor Minecraft 1.21.11

Houd je eigen veiling op DonutSMP:
- Kies een item: open `/ah` (of je inventaris), hou je muis op een item en druk op **B**. Je kunt ook `/dauction hand` gebruiken.
- Het item zweeft op ooghoogte in het midden van je scherm, met lichtstralen eromheen en de naam eronder.
- Mensen bieden door je te betalen met `/pay`. Het hoogste bod, plek 2 en 3 en elke betaling zie je live.
- Gaat iemand over het hoogste bod heen, dan hoor je een geluidje en draait het item even rond.
- Stel een minimumprijs in. Een balk laat zien of het minimum al gehaald is.

## Commando's
| Commando | Wat het doet |
|---|---|
| `/dauction` | Opent het menu |
| `/dauction hand` | Start een veiling met het item in je hand |
| `/dauction min 250k` | Zet de minimumprijs (`/dauction min 0` = geen minimum) |
| `/dauction reset` | Wist alle biedingen |
| `/dauction stop` | Stopt de veiling en zegt of je boven het minimum zit |

In het menu zit ook een knop **Test bid**, zodat je het geluid en de animatie kunt zien zonder echte betaling.

## De .jar bouwen

### Optie A: zonder iets te installeren (GitHub)
1. Maak een gratis account op github.com en maak een nieuwe repository aan.
2. Upload alle bestanden uit deze map (ook de verborgen map `.github`).
3. Ga naar het tabblad **Actions**. Daar wordt de mod automatisch gebouwd (±3 minuten).
4. Klik op de voltooide build en download **donut-veiling-jar** onderaan de pagina.

### Optie B: op je eigen pc
1. Installeer **Java 21 (JDK)** van adoptium.net.
2. Open een terminal in deze map.
3. Windows: `gradlew.bat build` · Mac/Linux: `./gradlew build`
4. De mod staat daarna in `build/libs/donut-veiling-1.0.0.jar` (niet het bestand met `-sources`).

## Installeren
Zet de .jar samen met **Fabric API** (versie voor 1.21.11) in je `.minecraft/mods`-map en start Minecraft met de Fabric Loader.

## Werkt het betalen niet?
De mod herkent chatberichten zoals `Steve paid you $1.5K` en `You received $1.5K from Steve`.
Ziet DonutSMP er anders uit, pas dan `paymentPatterns` aan in `.minecraft/config/donutveiling.json`.
In dat bestand kun je ook de toets (`selectKey`), de hoogte van het item (`height`) en de grootte (`itemScale`) aanpassen.

Let op: de mod laat zien wie er betaald heeft, maar verkoopt of geeft niets automatisch. Het item geven en mensen terugbetalen die niet gewonnen hebben, doe je zelf.
