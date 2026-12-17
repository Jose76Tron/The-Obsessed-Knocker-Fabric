# The Obsessed Knocker — Fabric (Minecraft Java 26.4)

[![Minecraft](https://img.shields.io/badge/Minecraft-26.4-62b47a)](https://www.minecraft.net/) [![Fabric](https://img.shields.io/badge/Fabric-0.20.1-dbb965)](https://fabricmc.net/) [![License](https://img.shields.io/badge/License-All--Rights--Reserved-lightgrey)](#créditos)

Port a **Minecraft Java Edition (Fabric)** del addon de Bedrock **"The Obsessed Knocker" v1.2.7** de Poosh (concepto original de m_productions15), con **traducción completa al español e inglés**.

> **Port a Fabric, traducción y sistema de idiomas por [Jose76Tron](https://github.com/Jose76Tron)** · Repositorio: [Jose76Tron/The-Obsessed-Knocker-Fabric](https://github.com/Jose76Tron/The-Obsessed-Knocker-Fabric)
>
> Descarga directa del mod compilado: [dist/obsessed-knocker-1.2.7.jar](dist/obsessed-knocker-1.2.7.jar) (también en la pestaña *Releases* del repositorio).

- **Minecraft:** 26.4
- **Fabric Loader:** 0.20.1
- **Fabric API:** 0.169.4+26.4
- **Java:** 25

El JAR compilado listo para usar está en [`dist/obsessed-knocker-1.2.7.jar`](dist/obsessed-knocker-1.2.7.jar) (y en `build/libs/` tras compilar).

## Instalación

1. Instala Fabric Loader 0.20.1 para Minecraft 26.4.
2. Coloca en la carpeta `mods`:
   - `obsessed-knocker-1.2.7.jar`
   - [Fabric API 0.169.4+26.4](https://modrinth.com/mod/fabric-api)
3. Inicia el juego con el perfil de Fabric 26.4.

## Qué incluye el mod

### The Knocker
- Entidad `obsessedknocker:knocker` ("The Knocker"), 200 PS, velocidad 0.24, daño 9, resistencia al empuje y al fuego, inmune a caídas, explosiones, proyectiles, fuego, lava, ahogamiento, asfixia, magia, wither, rayos y espinas.
- Modelo, texturas (incluidas las variantes `knockerx`, `knockert`, `knockers`, `knockerm` e `invisible`) y las animaciones originales (`knock`, `chest`, `stutter`, `look`).
- Sonidos originales del addon (respiración, silbidos, aparición, susto, golpes, voces en puerta/ventana).
- **Generación natural:** sólo de noche, en superficie del Overworld, a 24–64 bloques del jugador, después de **2 días completos de mundo** (48.000 ticks), y sólo puede existir **un Knocker natural a la vez**. También se puede invocar con el huevo de generación o `/summon obsessedknocker:knocker`.
- **Ciclo día/noche:** al amanecer se vuelve invisible, busca una cama cercana y desaparece a los 15 segundos; al anochecer despierta.

### Comportamiento durante la noche
- **Observar / acechar:** si lo miras fijamente (hasta 40 bloques, con línea de visión real) se congela, tiembla y te devuelve la mirada; si dejas de mirarlo, se recoloca a tu espalda. La distancia depende de tu vínculo (Stranger/Watched/Familiar/Obsessed).
- **Jumpscare:** con vínculo Familiar u Obsessed, si estás solo y se acerca a menos de 5 bloques, puede aparecer de golpe frente a ti, sonar el susto y decirte una frase; luego se vuelve invisible y se retira.
- **Tocar puertas y ventanas**, romper ventanas cuando no hay nadie cerca, y hablar mientras lo hace.
- **Regalos** en niveles Familiar y Obsessed (comida, esmeraldas, diamantes, perlas de ender, manzanas doradas...).
- **Jugar con bloques** (equivalente a `spelen.mcfunction`): fogatas, camas, yunques, mesas de trabajo, libros, cofres, mesas de encantamiento, TNT, tocadiscos, telares, muelas, shulker, colmenas, calderos, compostadores, mesas de cartografía, etc.
- **Robar cofres** en niveles Stranger/Watched cuando estás lejos: abre el cofre, roba 1–2 montones (20 % de probabilidad) y esconde el botín en un cofre trampa a 18–30 bloques.
- **Modo furia:** si lo atacas (o si te acercas demasiado en niveles Watched/Familiar sin estar en modo pacifista), te persigue y ataca; puede abrir puertas y romper cristales. Se calma si huyes o pasa el tiempo.
- **Modo guardián ("Help"):** durante 20 segundos ataca a los monstruos cercanos para protegerte. En nivel Obsessed lo hace de forma pasiva.
- **Modo pacifista:** con el combate desactivado desde "Check bond" sólo te lanza amenazas (mensajes según tu nivel) cuando te acercas demasiado, sin atacarte.
- Efectos ambientales: respiración cercana, silbidos lejanos, mensajes en la barra de acción (`...`, `You are not alone.`) y oscuridad repentina cuando está muy cerca.

### The Whisper y el menú de diálogo
- **The Whisper** (`obsessedknocker:whisper`) es un objeto de la pestaña creativa **The Obsessed Knocker**: no se entrega automáticamente al entrar al mundo ni se repone solo; si lo quieres en supervivencia, consíguelo con `/give` o desde el inventario de creativo.
- Haz clic derecho con The Whisper, o directamente sobre el Knocker, para abrir el menú de diálogo:
  - 4 páginas con las 52 preguntas originales y el submenú **The Event** (6 preguntas de trasfondo).
  - Respuestas aleatorias por nivel de vínculo, con las mismas frases, colores y bonificaciones de vínculo que el script original.
  - **Memoria:** recuerda si le dijiste "Go away"/"Please leave me alone" o "I love you" y reacciona en consecuencia.
  - **Check bond:** muestra el vínculo (0–500), permite activar/desactivar el combate (modo pacifista) y cambiar el idioma del Knocker para ese jugador.
  - **Find me / Help:** trae al Knocker a tu lado (o lo invoca si no existe).
- **Vínculo (bond):** objetivo de scoreboard `bond` (0–500), exactamente como en el addon:
  - 0–99 Stranger · 100–249 Watched · 250–399 Familiar · 400–500 Obsessed.
- Comando de chat **`.bond`** (como en el original): `.bond` muestra el vínculo, `.bond 300` lo fija, `.bond +50` / `.bond -50` lo modifican.

### Objetos
- **The Whisper** (`obsessedknocker:whisper`): objeto de pila máxima 1 con la textura original, disponible en la pestaña creativa **The Obsessed Knocker** (no se da automáticamente a los jugadores).
- **Huevo de generación de The Knocker** (`obsessedknocker:knocker_spawn_egg`): en la pestaña creativa propia "The Obsessed Knocker" y en la pestaña de Huevos de generación.

## Idioma y traducción

El mod incluye un sistema de traducción propio para **todo el contenido del Knocker** (diálogos, respuestas, amenazas, menús, mensajes del sistema y frases de eventos):

- **Español** (`es`) y **English** (`en`): las 55 categorías de diálogo (865 respuestas), las 4 tandas de amenazas, las 4 páginas del menú, The Event, Check bond, los mensajes de `.bond`/`.lang`, los textos de combate, los regalos, los robos, las frases de furia, los jumpscares y las frases de las acciones con bloques están traducidos en ambos idiomas.
- **Configuración del idioma por defecto del servidor:** se crea automáticamente `config/obsessedknocker.json`:

  ```json
  {
    "language": "es"
  }
  ```

  Valores admitidos: `"es"` (español, **por defecto**) o `"en"` (inglés original). El archivo se relee al arrancar el servidor; si el valor no es válido se usa `es`.
- **Idioma por jugador (sin tocar el config):**
  - En el menú **Ver vínculo / Check bond** hay un botón de idioma (`Idioma: Español` / `Language: English`): al pulsarlo cambia tu idioma y recarga la pantalla.
  - Comando de chat:
    - `.lang` → muestra tu idioma actual.
    - `.lang es` / `.lang en` → fija tu idioma.
    - `.lang reset` → vuelve al idioma por defecto del servidor.
  - La preferencia por jugador se guarda en sus etiquetas (`k_lang_es` / `k_lang_en`) y se mantiene entre sesiones.
- **Nombres de objetos, entidad, pestaña creativa y subtítulos:** usan los archivos de idioma normales de Minecraft (`assets/obsessedknocker/lang/es_es.json`, `es_mx`, `es_ar`, `es_cl`, `es_ec`, `es_uy`, `es_ve` y `en_us.json`), por lo que siguen el idioma seleccionado en el cliente.
- **"The Knocker"** se conserva como nombre propio del personaje (también en el prefijo `[ The Knocker ]`); el resto del texto sí cambia de idioma.
- Los textos están en `assets/obsessedknocker/i18n/en.json` y `assets/obsessedknocker/i18n/es.json` (misma estructura: `ui`, `messages`, `lines`, `responses`, `threats`).

## Compilar desde el código

Requisitos: JDK 25 (`JAVA_HOME` apuntando a él). El wrapper de Gradle incluido descarga Gradle 9.9.4, Loom 1.20.2, Minecraft 26.4 y Fabric API.

```powershell
$env:JAVA_HOME = "C:\ruta\a\jdk-25"
.\gradlew.bat build
```

El JAR queda en `build/libs/obsessed-knocker-1.2.7.jar`.

Para probar en desarrollo:

```powershell
.\gradlew.bat runClient   # cliente con el mod
.\gradlew.bat runServer   # servidor dedicado
```

## Estructura del proyecto

- `src/main/java/io/github/jose76tron/obsessedknocker/`
  - `ObsessedKnocker.java` – inicialización, red, eventos, `.bond`.
  - `registry/` – registro de entidad, objetos, sonidos y pestaña creativa.
  - `entity/KnockerEntity.java`, `KnockerMode.java`, `KnockerGoals.java` – entidad y su IA.
  - `game/KnockerManager.java`, `StalkManager.java`, `AmbientManager.java`, `KnockerActions.java` – aparición natural, acecho/susto, ambiente y acciones con bloques/cofres/regalos.
  - `i18n/ModLanguage.java`, `KnockerLang.java`, `Translations.java` – sistema de idiomas, config (`config/obsessedknocker.json`), etiquetas por jugador y comando `.lang`.
  - `menu/Dialogue.java`, `MenuService.java` – datos de diálogo por idioma y lógica de menús (con botón de cambio de idioma).
  - `bond/BondManager.java` – scoreboard `bond` y mensajes.
  - `network/` – paquetes `OpenMenuPayload` / `MenuSelectPayload` para la interfaz.
  - `item/WhisperItem.java`, `util/` – objeto y utilidades.
- `src/client/java/io/github/jose76tron/obsessedknocker/client/`
  - `KnockerModel.java`, `KnockerRenderer.java`, `KnockerRenderState.java` – modelo y render.
  - `KnockerScreen.java` – pantalla tipo formulario (título, cuerpo y botones).
- `src/main/resources/assets/obsessedknocker/` – texturas, sonidos OGG originales, `sounds.json`, idiomas de Minecraft (`en_us`, `es_es`, `es_mx`, `es_ar`, `es_cl`, `es_ec`, `es_uy`, `es_ve`), modelos de objeto, icono, y `i18n/en.json` + `i18n/es.json` con todo el contenido traducido.

## Notas sobre la conversión y diferencias con el addon de Bedrock

El addon original mezcla JSON de entidad, scripts `@minecraft/server` (JavaScript), `ActionFormData` y funciones `.mcfunction` con scoreboards y comandos. En Java no existe ese conjunto de comandos, así que la lógica se ha **reimplementado en Java** intentando mantener el mismo comportamiento y todo el contenido (textos, cifras, sonidos, texturas y animaciones):

- Todo el texto visible del Knocker (diálogos, menús, mensajes y frases) está externalizado en `i18n/en.json` y `i18n/es.json`; el inglés reproduce el texto original del addon y el español es su traducción completa.
- Los diálogos, frases, niveles de vínculo, ganancias de vínculo y la mayoría de reglas numéricas (rango de reagrupación 80 ticks, jumpscare 4800 ticks, 20 s de guardián, 48.000 ticks de primera aparición, etc.) son los del script original.
- La IA nocturna de Bedrock (funciones `fakkel`, `dief`, `spelen`, eventos `pathx`, `leave`, `window`, etc.) se ha traducido a una máquina de estados en Java: acecho, tocar puertas/ventanas, jugar con bloques, robar, regalos, furia, guardián y sueño diurno.
- No se ha portado el *camera shake* (`camerashake` no tiene equivalente directo sencillo en Fabric), ni el bloqueo de luz `light_block_7` que el addon usaba con la antorcha de alma (truco visual de Bedrock), ni estados internos que el propio addon dejaba sin usar (`morgen`, `allowkx`/`allowkh`, etc.).
- El texto del menú se muestra en una pantalla propia de Java con el mismo aspecto (título, cuerpo y botones; los saltos de línea de los botones se muestran como espacio para que quepan).
- Los sonidos son los archivos `.ogg` originales del resource pack.

## Créditos

- Addon original **The Obsessed Knocker** v1.2.7 (Bedrock): **Poosh**.
- Concepto original (Java): **m_productions15**.
- Port a mod de Fabric para Minecraft 26.4, sistema de traducción (español / inglés) y textos en español: **Jose76Tron** ([github.com/Jose76Tron](https://github.com/Jose76Tron)).

No afiliado a Mojang Studios ni Microsoft.
