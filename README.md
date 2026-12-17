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
- **Generación natural (rara, por noches):** un planificador persistente decide una sola vez por noche si hay visita. Sólo puede aparecer **una visita natural a la vez**, nunca en noches consecutivas: tras cada visita descansa un mínimo de **2 noches** más una espera aleatoria de **0–3 noches** (2–5 noches de descanso; por defecto la siguiente visita permitida cae entre 3 y 6 noches después). La primera noche elegible es la **noche 2** (48.000 ticks de mundo) y la probabilidad por noche elegible es del **25 %**, así que muchas noches no aparece nada. Aparece en superficie del Overworld a **44–64 bloques** del jugador, preferentemente **detrás o a un lado** y fuera de su vista, y de forma **totalmente silenciosa** (sin sonido ni partículas). Todo esto se ajusta en `config/obsessedknocker.json`.
- **Ciclo día/noche:** las visitas naturales terminan en silencio al **amanecer** o al agotar su **presupuesto de tiempo** (180 s por defecto). Los Knockers invocados con el menú (`Find me`/`Help`), el huevo de generación o `/summon` se marcan como `bypass`: no cuentan para el planificador, y si les pilla el día se vuelven invisibles y desaparecen a los 15 segundos (si vuelve a hacerse de noche antes de ese tiempo, despiertan).

### Comportamiento durante la noche (acecho sigiloso)
- **Acecho oculto:** durante una visita natural el Knocker **no camina hacia ti ni da vueltas**. Acecha inmóvil desde un punto oculto (sin línea de visión) situado a una distancia que depende de tu vínculo: **Stranger 20–32**, **Watched 16–26**, **Familiar 12–20**, **Obsessed 9–15** bloques. Sólo cambia de escondite con un teletransporte silencioso cuando **nadie lo está mirando**, a otro punto oculto detrás o a un lado de ti, con un máximo de ~10 reubicaciones por visita.
- **Si lo miras, se congela:** cuando te fijas en él (hasta 48 bloques, con línea de visión real y la mira apuntándole) se queda quieto, te devuelve la mirada y empieza a contar. Si mantienes la mirada fija (**5 s** en Stranger, **4,5 s** en Watched, **4 s** en Familiar, **3,5 s** en Obsessed) o te acercas a su **distancia de huida** (**12 / 11 / 9 / 7** bloques según el vínculo), **desaparece en silencio** y la visita termina. En niveles Familiar u Obsessed puede reengancharse **una sola vez** (35 %) teletransportándose a un escondite más lejano en vez de marcharse.
- **Jumpscare raro:** sólo con vínculo **Familiar u Obsessed**, si estás **solo** en la dimensión, no estás en modo pacifista, han pasado más de **60 s** de visita y el enfriamiento por jugador lo permite (**20 min** por defecto), tiene una pequeña probabilidad (~5 % por segundo) de aparecer de golpe a 2,4 bloques frente a ti, sonar el susto y decirte una frase. Se queda mirándote un segundo y la visita termina.
- **Modo furia:** sólo se activa **si lo atacas** (con el combate activado). Entonces te persigue y ataca, puede abrir puertas y romper cristales; se calma si huyes o pasa el tiempo.
- **Modo guardián ("Help"):** durante 20 segundos ataca a los monstruos cercanos para protegerte (sólo mientras el modo guardián está activo).
- **Modo pacifista:** con el combate desactivado desde "Check bond" no entra en furia ni te ataca aunque lo golpees.
- **Atmósfera de terror (sutil y oculta):** los sustos ambientales sólo ocurren mientras el Knocker natural está acechando **sin que lo veas**; si lo tienes a la vista o lo estás mirando, **silencio absoluto**. Con un cupo máximo de 3–5 avisos por noche y jugador (según vínculo) y al menos 30 s entre avisos, pueden oírse: respiración cercana (4–16 bloques), un silbido lejano (24–48 bloques), un murmullo (18–40 bloques), **golpes en una puerta cercana** o **voces en un cristal** si estás bajo techo o junto a una ventana, **pasos en el techo**, oscuridad pasajera (3–8 bloques) y algún susurro muy raro en la barra de acción (`...`, `I'm still here.`, `You are not alone.`).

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

- **Español** (`es`) y **English** (`en`): las 55 categorías de diálogo (865 respuestas), las 4 tandas de amenazas, las 4 páginas del menú, The Event, Check bond, los mensajes de `.bond`/`.lang`, los textos de combate, los regalos, los robos, las frases de furia, los jumpscares, las frases de las acciones con bloques y los susurros ambientales (`ambient`) están traducidos en ambos idiomas.
- **Configuración del servidor (`config/obsessedknocker.json`):** se crea automáticamente con todos los valores por defecto:

  ```json
  {
    "language": "es",
    "allow_natural_spawn": true,
    "spawn_chance_per_night": 0.25,
    "min_nights_between_visits": 2,
    "extra_random_nights": 3,
    "visit_duration_seconds": 180,
    "jumpscare_enabled": true,
    "jumpscare_cooldown_seconds": 1200
  }
  ```

  - `language`: `"es"` (español, **por defecto**) o `"en"` (inglés original).
  - `allow_natural_spawn`: activa/desactiva las visitas naturales (los Knockers `bypass` del menú/huevo no se ven afectados).
  - `spawn_chance_per_night`: probabilidad (0–1) de que haya visita en cada noche elegible tras el descanso.
  - `min_nights_between_visits` (1–30) y `extra_random_nights` (0–30): noches completas de descanso mínimas más un extra aleatorio de 0 a `extra_random_nights`.
  - `visit_duration_seconds` (5–900): presupuesto máximo de una visita natural antes de retirarse en silencio.
  - `jumpscare_enabled`: activa/desactiva el jumpscare raro.
  - `jumpscare_cooldown_seconds` (0–7200): enfriamiento por jugador entre jumpscares (20 min por defecto).

  El archivo se relee al arrancar; las claves ausentes o con valores fuera de rango usan su valor por defecto (con un aviso en el registro) y no hace falta reescribir configs antiguos que sólo tengan `language`. El estado del planificador (última noche evaluada, última visita y próxima noche permitida) se guarda en el mundo con los objetivos de scoreboard `ok_last_night`, `ok_last_visit` y `ok_next_night` del marcador `#knocker`.
- **Idioma por defecto del servidor:** se toma de la clave `language` de `config/obsessedknocker.json`; si el valor no es válido se usa `es`.
- **Idioma por jugador (sin tocar el config):**
  - En el menú **Ver vínculo / Check bond** hay un botón de idioma (`Idioma: Español` / `Language: English`): al pulsarlo cambia tu idioma y recarga la pantalla.
  - Comando de chat:
    - `.lang` → muestra tu idioma actual.
    - `.lang es` / `.lang en` → fija tu idioma.
    - `.lang reset` → vuelve al idioma por defecto del servidor.
  - La preferencia por jugador se guarda en sus etiquetas (`k_lang_es` / `k_lang_en`) y se mantiene entre sesiones.
- **Nombres de objetos, entidad, pestaña creativa y subtítulos:** usan los archivos de idioma normales de Minecraft (`assets/obsessedknocker/lang/es_es.json`, `es_mx`, `es_ar`, `es_cl`, `es_ec`, `es_uy`, `es_ve` y `en_us.json`), por lo que siguen el idioma seleccionado en el cliente.
- **"The Knocker"** se conserva como nombre propio del personaje (también en el prefijo `[ The Knocker ]`); el resto del texto sí cambia de idioma.
- Los textos están en `assets/obsessedknocker/i18n/en.json` y `assets/obsessedknocker/i18n/es.json` (misma estructura: `ui`, `messages`, `lines`, `responses`, `threats`, `ambient`).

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
  - `entity/KnockerEntity.java`, `KnockerMode.java`, `KnockerGoals.java` – entidad y su IA (acecho en anclas ocultas, congelación al ser observado, huida/desaparición, furia, guardián y sueño de los `bypass`).
  - `config/KnockerConfig.java` – lectura tolerante y valores por defecto de `config/obsessedknocker.json`.
  - `game/KnockerManager.java`, `KnockerVisitManager.java`, `StalkManager.java`, `AmbientManager.java`, `KnockerActions.java` – coordinación general, planificador persistente de visitas raras y presupuesto de visita, enfriamiento de jumpscare, capa de atmósfera oculta y utilidades de acciones.
  - `i18n/ModLanguage.java`, `KnockerLang.java`, `Translations.java` – sistema de idiomas, carga del config (`config/obsessedknocker.json`), etiquetas por jugador y comando `.lang`.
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
- Los diálogos, frases, niveles de vínculo, ganancias de vínculo y varias reglas numéricas (20 s de guardián, 48.000 ticks de primera aparición, etc.) son los del script original.
- **Rediseño de terror sobre el addon:** la rutina nocturna original (perseguir al jugador, tocar puertas/ventanas, jugar con bloques, robar cofres y regalar objetos) se sustituyó por un **stalker sigiloso**: planificador de visitas raras con noches de descanso, acecho inmóvil en escondites ocultos, congelación/desaparición al ser observado o abordado, jumpscare muy raro y una capa de sonidos y susurros ambientales que sólo se oyen cuando el Knocker está oculto. Las visitas naturales ya no tocan puertas ni ventanas físicamente, no juegan con bloques, no roban ni dejan regalos; los golpes en puertas, voces en cristales y pasos en el techo son ahora avisos fantasma de la capa de atmósfera. La furia sólo se desencadena al atacar al Knocker y el guardián sólo actúa desde el menú ("Help").
- No se ha portado el *camera shake* (`camerashake` no tiene equivalente directo sencillo en Fabric), ni el bloqueo de luz `light_block_7` que el addon usaba con la antorcha de alma (truco visual de Bedrock), ni estados internos que el propio addon dejaba sin usar (`morgen`, `allowkx`/`allowkh`, etc.).
- El texto del menú se muestra en una pantalla propia de Java con el mismo aspecto (título, cuerpo y botones; los saltos de línea de los botones se muestran como espacio para que quepan).
- Los sonidos son los archivos `.ogg` originales del resource pack.

## Créditos

- Addon original **The Obsessed Knocker** v1.2.7 (Bedrock): **Poosh**.
- Concepto original (Java): **m_productions15**.
- Port a mod de Fabric para Minecraft 26.4, sistema de traducción (español / inglés) y textos en español: **Jose76Tron** ([github.com/Jose76Tron](https://github.com/Jose76Tron)).

No afiliado a Mojang Studios ni Microsoft.
