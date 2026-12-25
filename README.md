# The Obsessed Knocker — Fabric (Minecraft Java 26.4)

[![Minecraft](https://img.shields.io/badge/Minecraft-26.4-62b47a)](https://www.minecraft.net/) [![Fabric](https://img.shields.io/badge/Fabric-0.20.1-dbb965)](https://fabricmc.net/) [![License](https://img.shields.io/badge/License-All--Rights--Reserved-lightgrey)](#créditos)

Port a **Minecraft Java Edition (Fabric)** del addon de Bedrock **"The Obsessed Knocker" v1.2.7** de Poosh (concepto original de m_productions15), con **traducción completa al español e inglés**.

> **Port a Fabric, traducción y sistema de idiomas por [Jose76Tron](https://github.com/Jose76Tron)** · Repositorio: [Jose76Tron/The-Obsessed-Knocker-Fabric](https://github.com/Jose76Tron/The-Obsessed-Knocker-Fabric)
>
> Descarga directa del mod compilado: [dist/obsessed-knocker-1.4.0.jar](dist/obsessed-knocker-1.4.0.jar) (también en la pestaña *Releases* del repositorio, donde cada versión tiene su propia release y notas; ver [CHANGELOG.md](CHANGELOG.md)).

- **Versión del mod:** 1.4.0
- **Minecraft:** 26.4
- **Fabric Loader:** 0.20.1
- **Fabric API:** 0.169.4+26.4
- **Java:** 25

El JAR compilado listo para usar está en [`dist/obsessed-knocker-1.4.0.jar`](dist/obsessed-knocker-1.4.0.jar) (y en `build/libs/` tras compilar).

> **PatPat es opcional:** si tienes instalado el mod [PatPat](https://modrinth.com/mod/patpat), el Knocker sentirá celos cuando hagas *pat pat* a otros seres vivos o jugadores (ver [Integración opcional con PatPat](#integración-opcional-con-patpat-140)). The Obsessed Knocker no lo necesita para funcionar.

## Instalación

1. Instala Fabric Loader 0.20.1 para Minecraft 26.4.
2. Coloca en la carpeta `mods`:
   - `obsessed-knocker-1.4.0.jar`
   - [Fabric API 0.169.4+26.4](https://modrinth.com/mod/fabric-api)
3. Inicia el juego con el perfil de Fabric 26.4.

## Qué incluye el mod

### The Knocker
- Entidad `obsessedknocker:knocker` ("The Knocker"), 200 PS, velocidad 0.24, daño 9, resistencia al empuje y al fuego, inmune a caídas, explosiones, proyectiles, fuego, lava, ahogamiento, asfixia, magia, wither, rayos y espinas.
- Modelo, texturas (incluidas las variantes `knockerx`, `knockert`, `knockers`, `knockerm` e `invisible`) y las animaciones originales (`knock`, `chest`, `stutter`, `look`).
- Sonidos originales del addon (respiración, silbidos, aparición, susto, golpes, voces en puerta/ventana) más 4 sonidos nuevos sintetizados para las interacciones: melodía turbia corta y larga (`knocker.sing_short` / `knocker.sing_long`), golpecito educado (`knocker.knock_polite`) y bufido de fastidio (`knocker.huff`).
- **Generación natural nocturna (rara):** un planificador persistente decide una sola vez por noche si hay visita. Sólo puede aparecer **una visita natural a la vez**, nunca en noches consecutivas: tras cada visita descansa un mínimo de **2 noches** más una espera aleatoria de **0–3 noches** (2–5 noches de descanso; por defecto la siguiente visita permitida cae entre 3 y 6 noches después). La primera noche elegible es la **noche 2** (48.000 ticks de mundo) y la probabilidad por noche elegible es del **25 %**, así que muchas noches no aparece nada. Aparece en superficie del Overworld a **44–64 bloques** del jugador, preferentemente **detrás o a un lado** y fuera de su vista, y de forma **totalmente silenciosa** (sin sonido ni partículas).
- **Acecho diurno (seguidor):** el planificador también puede enviar al Knocker **de día**, con su propia probabilidad y descanso: ventana de mañana/tarde (`tod` 1000–9000), desde el **día 2**, **12 %** por día elegible y **4–8 días** de descanso entre acechos diurnos (por defecto; `day_stalk_*` en el config), también una sola visita natural a la vez. Aparece en superficie a 44–64 bloques por detrás o a un lado y **echa a andar hacia ti**.
- **El día avisa de la noche:** si en un ciclo hubo acecho diurno, esa noche la tirada nocturna **ignora el descanso** y usa `night_chance_after_day_stalk` (**90 %** por defecto). Si sale, es la visita nocturna completa de siempre; si falla ese 10 %, no pasa nada y el descanso sigue igual.
- **Ciclo día/noche:** las visitas naturales terminan en silencio al **amanecer** (nocturnas, `DAWN`) o **al atardecer** (diurnas, `DUSK`, `tod` 12000) o al agotar su **presupuesto de tiempo** (180 s las nocturnas, 120 s las diurnas por defecto). Los Knockers invocados con el menú (`Find me`/`Help`), el huevo de generación o `/summon` se marcan como `bypass`: no cuentan para el planificador, y si les pilla el día (sin estar en conversación ni en guardián) se vuelven invisibles y desaparecen a los 15 segundos (si vuelve a hacerse de noche antes de ese tiempo, despiertan).

### Comportamiento durante el día (el que te sigue)
- **Te sigue caminando:** aparece a 44–64 bloques por detrás o a un lado y camina hacia ti con pathfinding normal; te sigue por el terreno manteniéndose a **18–26 bloques** (si te alejas más de 26 arranca a andar, si te acercas a 19 se para y espera). Tiene `STEP_HEIGHT` 1.0 para subir escalones de un bloque; no abre puertas cerradas, no rompe bloques y **no ataca primero** (si lo golpeas, entra en furia como siempre). Mientras camina no deja de mirarte.
- **Si te alejas o se atasca:** si lo dejas a más de **56 bloques** durante 4 s, o se queda atascado sin avanzar 5 s a más de 28 bloques, **reaparece en silencio** en un punto oculto/fuera de tu vista a **22–32 bloques** de ti y retoma el seguimiento. Si falla dos veces (cueva cerrada, sin suelo, etc.) se rinde y desaparece.
- **Si lo encaras, se para:** cuando lo miras (≤48 bloques, LOS real y mira encima) **se queda quieto y te devuelve la mirada**; si dejas de mirarlo, reanuda el paso.
- **Gato y ratón:** si mantienes la mirada fija **3 s** en Stranger, **2,75 s** en Watched, **2,5 s** en Familiar o **2,25 s** en Obsessed, o te acercas a **14 / 13 / 12 / 11 bloques** según vínculo, **se escabulle**: desaparición silenciosa y reaparición a **26–38 bloques** por detrás o a un lado (fuera de tu cono de visión; primero busca un escondite sin línea de visión y, si no hay cobertura, un punto fuera de tu vista). Se escabulle **3 veces**; a la **4ª** desaparece del todo y la visita termina (`SCARED`). Nunca hay jumpscare ni reenganche de día.
- **Duración:** 120 s por defecto (`day_stalk_duration_seconds`) o hasta el atardecer.
- **Atmósfera diurna (mínima):** solo si está **tapado sin línea de visión** y nunca si lo tienes a la vista: 1 aviso (Stranger/Watched) o 2 (Familiar/Obsessed) por visita, separados ≥30 s, alternando un **silbido lejano** (24–48 bloques) o un **murmullo** (18–40 bloques). Sin oscuridad, sin susurros, sin golpes en puertas/ventanas ni pasos.

### Comportamiento durante la noche (acecho sigiloso)
- **Acecho oculto:** durante una visita natural el Knocker **no camina hacia ti ni da vueltas**. Acecha inmóvil desde un punto oculto (sin línea de visión) situado a una distancia que depende de tu vínculo: **Stranger 20–32**, **Watched 16–26**, **Familiar 12–20**, **Obsessed 9–15** bloques. Sólo cambia de escondite con un teletransporte silencioso cuando **nadie lo está mirando**, a otro punto oculto detrás o a un lado de ti, con un máximo de ~10 reubicaciones por visita.
- **Si lo miras, se congela:** cuando te fijas en él (hasta 48 bloques, con línea de visión real y la mira apuntándole) se queda quieto, te devuelve la mirada y empieza a contar. Si mantienes la mirada fija (**5 s** en Stranger, **4,5 s** en Watched, **4 s** en Familiar, **3,5 s** en Obsessed) o te acercas a su **distancia de huida** (**12 / 11 / 9 / 7** bloques según el vínculo), **desaparece en silencio** y la visita termina. En niveles Familiar u Obsessed puede reengancharse **una sola vez** (35 %) teletransportándose a un escondite más lejano en vez de marcharse.
- **Jumpscare raro:** sólo con vínculo **Familiar u Obsessed**, si estás **solo** en la dimensión, no estás en modo pacifista, han pasado más de **60 s** de visita y el enfriamiento por jugador lo permite (**20 min** por defecto), tiene una pequeña probabilidad (~5 % por segundo) de aparecer de golpe a 2,4 bloques frente a ti, sonar el susto y decirte una frase. Se queda mirándote un segundo y la visita termina.
- **Modo furia:** sólo se activa **si lo atacas** (con el combate activado). Entonces te persigue y ataca, puede abrir puertas y romper cristales; se calma si huyes o pasa el tiempo.
- **Modo guardián ("Help"):** durante 20 segundos ataca a los monstruos cercanos para protegerte (sólo mientras el modo guardián está activo).
- **Modo pacifista:** con el combate desactivado desde "Check bond" no entra en furia ni te ataca aunque lo golpees.
- **Atmósfera de terror (sutil y oculta):** los sustos ambientales sólo ocurren mientras el Knocker natural está acechando **sin que lo veas**; si lo tienes a la vista o lo estás mirando, **silencio absoluto**. Con un cupo máximo de 3–5 avisos por noche y jugador (según vínculo) y al menos 30 s entre avisos, pueden oírse: respiración cercana (4–16 bloques), un silbido lejano (24–48 bloques), un murmullo (18–40 bloques), **golpes en una puerta cercana** o **voces en un cristal** si estás bajo techo o junto a una ventana, **pasos en el techo**, oscuridad pasajera (3–8 bloques) y algún susurro muy raro en la barra de acción (`...`, `I'm still here.`, `You are not alone.`).

### Música de ambiente

- Mientras hay una **visita natural activa** (de noche o de día) y el Knocker está cargado cerca de ti (≤96 bloques), suena en bucle una **música de caja de música muy sutil y algo inquietante** (notas ligeramente desafinadas, zumbido grave, aire y reverberación). Las noches en que viene el Knocker **se reconocen por la música**.
- **4 pistas distintas:**
  - **Noche (se elige al azar entre las tres, sin repetir la misma dos visitas seguidas):** `knocker.music` → `music_box_ambient.ogg` (128 s, nana nocturna en Re menor con campanillas y pad), `knocker.music_lullaby` → `music_box_lullaby.ogg` (120 s, caja de música frágil en La menor a ritmo de vals 3/4, 54 BPM, con notas fantasma), `knocker.music_shadows` → `music_box_shadows.ogg` (100 s, más tensa: campanillas muy espaciadas, tritono, pulsos graves de corazón y reverberación larga).
  - **Día (cuando te persigue/sigue el seguidor diurno):** `knocker.music_day` → `music_box_daylight.ogg` (106,7 s, melodía de caja de música más juguetona-inquietante en Mi dórico a 72 BPM con pasitos «de puntillas» alternando izquierda/derecha).
- **Sustituye a la música de Minecraft:** si había música sonando se corta al empezar y no deja que empiece otra mientras dura; al terminar la visita (o si el Knocker desaparece) se desvanece y Minecraft vuelve a su ritmo normal. Si cambia el tipo de visita en caliente (día↔noche) cambia de pista.
- Entra con un fundido suave (~3,5 s) y sale en ~2 s; de noche suena a volumen 0,8 y de día a 0,6 (más presente que antes para que se note cuando te sigue a plena luz). Respeta el deslizador de música del juego. No suena con Knockers `bypass` (menú/huevo) ni con invocaciones de `/summon`.

### Pedirle lo que tiene en la mano

- Cuando el Knocker está en **modo guardián** ("Help") y mata bichos, **recoge lo que sueltan y se queda con un objeto en la mano** (si tiene la mano vacía persigue el objeto más cercano a ≤10 bloques y lo coge al llegar); también puede recoger objetos que pise.
- Pídeselo con el botón **Dame lo que tienes** (página 5) o por chat: `> dame lo que tienes`, `> dame lo que llevas`, `> dame eso`, `> ¿qué llevas en la mano?`, `> give me what you have`, `> hand it over`…
- **Él decide si dartelo o no**, con una probabilidad que sube con el vínculo: **Stranger 20 %, Watched 40 %, Familiar 65 %, Obsessed 85 %**.
  - Si acepta: saca el objeto de su mano y va a tu inventario (o cae a tus pies si lo tienes lleno) y te dice una frase con el nombre del objeto (`Tuyo. Dandelion. Que no se diga que no te doy nada.`).
  - Si se niega: se lo queda y contesta con una negativa (`No. Es mío.`, `Aún no te lo has ganado.`…). Puedes volver a pedírselo.
  - Si no lleva nada en la mano te lo dice (`No llevo nada en la mano.`); si no hay ningún Knocker cerca en tu dimensión: `No tengo nada que darte... todavía.`

### Lo que te gusta (página 6)

- La **página 6 «Lo que te gusta»** tiene 7 gustos (*Me gustan las flores, Me gusta la lluvia, Me gustan los animales, Me gusta la noche, Me gusta la música, Me gustan las estrellas, Me gusta el sol*) y **¿Qué me gusta?**.
- Decirle un gusto (botón del menú o por chat: `> me gustan las flores`, `> me gusta la lluvia`, `> me gusta la música`, `> i like flowers`…) hace que **lo recuerde** (etiqueta del jugador `k_like_<tema>`) y te contesta con una respuesta propia por nivel de vínculo.
- Al preguntarle **¿Qué me gusta?** (`> ¿qué me gusta?`, `> te acuerdas de lo que me gusta`, `> what do i like`) responde enumerando lo que le hayas contado (unido con « y » / « and »): `Te gustan las flores y la lluvia...`; si todavía no le has dicho nada, te lo recuerda.

### Órdenes que funcionan: «Sígueme» y «Cántame algo»

- **Sígueme** (botón de la página 5 o por chat: `> sígueme`, `> ven detrás de mí`, `> camina conmigo`, `> follow me`…): el Knocker decide si te obedece **según tu vínculo** y, si acepta, te sigue de verdad (abre puertas, se para a tu lado y te alcanza en silencio si te quedas atrás). Puede atenderte cualquier Knocker cercano que no esté ocupado (un `bypass` o una visita nocturna; el acecho diurno no obedece órdenes):
  - Probabilidad de obedecer: **Stranger 25 %, Watched 55 %, Familiar 85 %, Obsessed 100 %**.
  - Duración del seguimiento: **20 s / 1 min / 3 min / 6 min** según el nivel.
  - Distancia a la que se queda: **9 / 6 / 4 / 3 bloques**. Si te alejas más de 40 bloques aparece a tu lado; si se atasca 2,5 s, también.
  - Si se niega contesta con una negativa propia (`No. Hoy no.`, `¿Por qué debería seguirte?`…). Sin ningún Knocker a ≤24 bloques: `No hay nadie aquí para seguirte... todavía.`
  - **Deja de seguirme** (`> deja de seguirme` / botón) corta el seguimiento en el momento (`Como quieras. Desapareceré... por ahora.`); si no te estaba siguiendo funciona como una frase normal.
- **Cántame algo** (botón o por chat: `> cántame algo`, `> cántame una canción`, `> tararea algo`, `> sing for me`…): según el vínculo se niega o te canta una **melodía turbia de caja de música** allí mismo, mirándote y sin moverse mientras dura:
  - Probabilidad de negarse: **Stranger 70 %, Watched 35 %, Familiar 0 %, Obsessed 0 %**.
  - Melodía **corta (7,6 s)** en Stranger/Watched o **larga (18,6 s)** en Familiar/Obsessed (`knocker.sing_short` / `knocker.sing_long`, radio audible de 32 bloques).
  - Si no hay ningún Knocker cerca, la melodía suena igualmente a tu alrededor con un susurro (`No estoy ahí... pero oirás algo igualmente.`).
  - Las respuestas de aceptación/negación están en `follow.*` y `sing.*` (11 y 11 frases por idioma).

### Celos, ofensa, territorio, tu espacio y tus sueños

- **Celos de mascotas y aldeanos:** si acaricias a una mascota domesticada (lobo, gato, loro, caballo domado…) o interactúas con un aldeano/comerciante mientras hay un Knocker cerca (≤32 bloques), puede sentir celos (**15 % / 30 % / 55 % / 100 %** según vínculo; 12 s de espera entre intentos):
  - Lo mira fijamente desde lejos, se acerca y **empuja** a la mascota/aldeano alejándolo de ti mientras suelta un bufido de fastidio (`knocker.huff`) y una frase posesiva (`Es mío.`, `No lo toques.`…). **Nunca le hace daño**: solo lo empuja, no lo ataca.
  - Si vuelves a hablar o acariciar a ese mismo animal o aldeano durante el episodio, **se interpone entre los dos** mirándolo de frente durante ~3,5 s.
  - El episodio de celos dura **11 / 15 / 19 / 23 s** según vínculo.
- **Se ofende si lo ignoras:** si te ve mirándolo (aunque sea un instante) y luego le das la espalda y lo ignoras durante 2 s (por ejemplo para ordenar cofres), tiene **35 % / 60 % / 90 % / 100 %** de probabilidad según vínculo de **ofenderse**: aparece junto a la puerta más cercana (≤10 bloques) y **golpea fuerte y rápido** (6 golpes seguidos, más volumen y más agudos que un golpe normal), suelta un bufido y una frase dolida (`¿Tus cofres son más importantes que yo?`…), y ~2 s después **se asoma por otra ventana** distinta de la anterior (≤14 bloques, con un golpecito en el cristal) antes de volver a su acecho. Recuerda la última ventana por la que se asomó para cambiar siempre que haya más de una.
- **Defensa territorial (sin que se lo pidas):** si estás **dentro de casa** (bajo techo) y un **zombi, esqueleto (o variantes), creeper, araña o enderman** se acerca a menos de 15 bloques de ti mientras un Knocker ronda a ≤40 bloques, hay un 45 % por segundo (con 60 s de enfriamiento global entre episodios) de que **vaya a matarlo él solo**: abre puertas, lo persigue y lo mata a golpes (si se atasca 3 s aparece junto al intruso) y luego te mira y sentencia `Aquí solo entro yo.` / `Este territorio es mío. Tú también.` (no depende del vínculo).
- **Ocupar tu espacio sin avisar:** al **cerrar un cofre, horno, ahumador, alto horno, tolva o caja de shulker** (con un Knocker acechando a ≤48 bloques y 2 min de espera desde la última vez), él aparece **justo detrás de ti** (a ~1–1,5 bloques, de espaldas a tu mirada), quieto y en silencio, **respirando** de vez en cuando. Si te giras o te mueves más de un bloque, **desaparece** (con un silbido tenue y 22 bloques detrás) y **te deja un regalo tímido** en el suelo: flor, pluma, carbón, manzana, bayas… o, con más probabilidad cuanto mayor es tu vínculo (**10 % / 22 % / 34 % / 46 %**), un objeto raro (diamante, esmeralda, amatista, manzana dorada, perla de ender, pata de conejo, concha de nautilo, fragmento de eco, tinta luminosa, cristales de prismarina o corazón del mar) y una frase tímida (`...`, `Era para ti.`, `No sabía qué darte.`). Si pasan 10 s sin que te gires, también desaparece dejando el regalo.
- **Mirarte dormir:** algunas noches, cuando te acuestas en la cama, si hay un Knocker cerca (≤96 bloques), hay **30 % / 45 % / 60 % / 75 %** de probabilidad según vínculo (una tirada por noche) de que **entre en casa y te observe dormir**: elige un hueco libre a unos **2–4 bloques** de la cama con línea de visión a ti (si la habitación es demasiado pequeña o está cerrada, busca una **ventana** cerca de la cama y se asoma desde fuera). Mientras duermes no se mueve, te mira, **respira** y **susurra** sus frases de `mood.sleep` en la barra de acción (`Duerme. Yo vigilo.`, `Nadie te hará daño esta noche. Solo yo puedo.`…). Al despertarte (o si te levantas) se acaba la vigilia y vuelve a su rutina.

### La visita del mediodía

- Una vez al día, **a pleno sol** (`tod` 6000–7200; desde el índice de día 1, el segundo día del mundo), el planificador hace una tirada (`noon_knock_enabled` y `noon_knock_chance_per_day`, 12 % por defecto; tras un aviso espera de 1 a 3 días) entre los jugadores que tengan una **puerta a ≤16 bloques**.
- Si toca: se oyen **tres golpecitos educados** en la puerta (10 ticks de separación, `knocker.knock_polite`) y, justo después, aparece un **objeto absurdo/aleatorio en el felpudo** (un bloque libre junto a la puerta): flor, pluma, carbón, huevo, pez globo, hueso, hilo, bola de slime, ojo de araña, pata de conejo, concha de nautilo, pepita de oro, fragmento de prismarina, amatista, tinta luminosa, carne podrida, miel, escama de tortuga… **No aparece ningún Knocker**: si abres la puerta no hay nadie, solo el regalo. Tiene su propio interruptor y no depende de `allow_natural_spawn` ni del vínculo.
- Estado en scoreboard: `ok_last_noon_day`, `ok_next_noon_day` y `ok_noon_day` bajo `#knocker`.

### Integración opcional con PatPat (1.4.0)

- **No es obligatorio:** The Obsessed Knocker funciona exactamente igual sin PatPat. Si el mod [PatPat](https://modrinth.com/mod/patpat) está instalado (probado con `1.3.3+26.4+fabric`), la integración se activa sola; PatPat no entra en el JAR ni se añade a las dependencias obligatorias.
- **Qué hace:** cuando haces **pat pat** con PatPat (por defecto **Mayús + clic derecho** con la mano vacía) a cualquier ser vivo que no sea un Knocker —mascotas, animales, aldeanos u otros jugadores—, el Knocker reacciona con las mismas rutinas de celos que al acariciar mascotas o hablar con aldeanos: mismas probabilidades (**15 % / 30 % / 55 % / 100 %** según vínculo), 12 s de espera, mirada fija, acercamiento, **empujón sin daño** (también a otros jugadores) e **interposición** si repites el pat pat durante el episodio. Acariciar al propio Knocker no provoca celos.
- **Cómo se engancha:** PatPat 1.3.x no expone una API pública de eventos, así que se intercepta de forma opcional su paquete de pat en el servidor mediante un mixin condicional que solo se aplica si `patpat` está cargado (y con `require = 0`, para que un cambio futuro del método no rompa la partida: simplemente dejaría de aplicarse).
- **Interruptor:** `patpat_jealousy_enabled` en `config/obsessedknocker.json` (`true` por defecto); ponlo a `false` para desactivar solo estos celos.

### Contacto físico y control del espacio (novedades de 1.3.0)

- **Agarrarte o bloquearte el paso (sin pegarte):** si te acercas a una puerta mirándola (≤3,5 bloques) o avanzas por un pasillo estrecho y hay un Knocker libre cerca (≤32 bloques), puede plantarse de golpe **en el marco o en medio del pasillo** (a ~2 bloques de ti, mirándote). No se aparta, no ataca y **no se mueve aunque lo empujes** (`isPushable = false` y además ignora empujes mientras bloquea); suelta un susurro (`Por aquí no.`, `No pasas.`, `Espera.`). Tienes que **rodearlo** (si hay espacio: al pasar a más de 3,6 bloques se aparta) o **quedarte quieto mirándolo** unos segundos (**4 s** en Obsessed, 5 s en Familiar, 6 s en Watched, 7 s en Stranger) hasta que **se aparte despacio** deslizándose de lado (~2 bloques a 1 bloque/s). El bloqueo empieza con probabilidad **35 % / 55 % / 80 % / 100 %** según vínculo, con 2 min de espera entre bloqueos.
- **Empujarte y girarte la cámara:** si te quedas quieto o trasteando con un cofre (≥2 s) y un Knocker cercano (≤6,5 bloques) no está a la vista, puede aparecer **justo detrás de ti** (a ~1,15 bloques), quedarse un instante y darte un **empujón seco** (te desplaza ~0,5 bloques hacia delante) mientras **te gira la cámara ~75° hacia él** durante un momento, con un golpe sordo/bufido, un susurro y una frase (`Mírame cuando te hablo.`, `Aquí estoy.`, `No me ignores.`…). Después se esfuma 22 bloques detrás. Probabilidad **20 % / 40 % / 65 % / 100 %** según vínculo; 90 s de espera.
- **Pegarse a tu espalda:** mientras caminas (al menos ~0,75 s andando), un Knocker cerca (≤40 bloques) puede colocarse **a un solo bloque detrás de ti** y seguirte **copiando exactamente tu velocidad y tus paradas** (si te detienes, frena en seco y se queda ahí detrás; si sigues, se desliza contigo). Si **giras la cámara rápido** o lo encaras, lo pillas **justo antes de dar un paso atrás**: se queda tieso medio segundo (0,25–0,4 s) y luego retrocede 2,8 bloques de golpe; a partir de ahí vuelve su rutina normal (si lo sigues mirando de cerca, se escabulle o desaparece). Si una pared o puerta cerrada se interpone, pierde el rastro y se esfuma. Probabilidad **25 % / 45 % / 65 % / 100 %**; 2 min de espera.
- **Trueque en la mano secundaria (off-hand):** en un encuentro cara a cara (por ejemplo al llamarlo/conversar, o si lo tienes de frente a ≤4,5 bloques) y si llevas algo en la **mano secundaria**, tras un **parpadeo** (ceguera de 0,7 s + partículas + sonido) descubres que **te han cambiado el objeto de la off-hand**: lo que tenías pasa a tu **inventario** (nunca se pierde; si está lleno cae a tus pies) y en la off-hand aparece **otro objeto de tu propio inventario** (la mitad de las veces) o **un regalo suyo** (flor, hueso, pluma, carbón, manzana, bayas, ámbar, concha de nautilo, un **libro escrito con un mensaje dentro**…). Frase en `mood.swap`. Probabilidad **35 % / 55 % / 75 % / 100 %**; 60 s de espera.
- **Regalo arrojado y devolución:** si **tiras un objeto como regalo** (tecla Q / soltarlo del inventario) cerca de un Knocker libre (≤6 bloques de él y ≤10 de ti), lo recoge y **lo recuerda** (`Lo guardaré.`, `Es mío ahora. Gracias.`…, **+2 de vínculo**). Unos **10 s después** (cuando vuelva a estar a ≤24 bloques de ti) te devuelve el favor con **un regalo hecho con ítems aleatorios** (flor, pluma, carbón, manzana, pan, galleta, panal, pepita de oro, amatista, pata de conejo, hueso, hilo, bayas, concha de nautilo, tinta…, 1–3 unidades; **+1 de vínculo** y frase `Toma. Por lo tuyo.`). Si le tiras varios, va devolviendo uno por uno.
- **Reaccionar a tus gestos (agacharse / saltar / mirar):**
  - Si **te agachas** (Shift) delante de él (≤22 bloques con línea de visión o ≤6) y te ve, **a veces te imita**: se agacha también (pose `CROUCHING`) mientras sigas agachado y se incorpora medio segundo después de que te levantes. Probabilidad **35 % / 50 % / 75 % / 100 %** según vínculo.
  - Si **saltas** estando a la vista, **ladea la cabeza** (animación de inclinación de cabeza ~1,2 s).
  - Si lo **ignoras** (te das la vuelta y sigues a lo tuyo, quieto o con un cofre abierto), **se acerca todavía más**: empieza a **arrastrarse hacia ti** hasta quedarse a unos 2,5 bloques de tu espalda (con 5 s de espera entre arrastres). Si te giras y lo miras, el arrastre se corta y pasa a su rutina normal (congelarse y desaparecer si te acercas demasiado).
- **«Intercambio» forzado (la trampa del regalo):** si te quedas quieto sin mirarlo (≥3 s) y hay un Knocker libre a **6,5–40 bloques**, puede acercarse **despacio** con un **objeto aleatorio en la mano** (manzana dorada, disco de música, lingote de hierro, esmeralda, diamante, perla de ender, pata de conejo, etc.), pararse a ~2,6 bloques y **quedarse quieto extendiéndotelo**. Si **te acercas a menos de 1,75 bloques** o **haces clic sobre él** (o lo golpeas), **desaparece al instante**: el objeto era señuelo y, en su lugar, te deja un efecto breve (**ceguera ~1,2 s** o **lentitud II ~3,5 s**, al azar) y una frase (`Cobrado.`, `Me lo quedo yo.`, `Gracias por el favor.`, `Mala suerte.`), además de esfumarse 22 bloques detrás. Si lo ignoras hasta que se cansa (~19 s), se guarda el objeto y se marcha ofendido (**−1 de vínculo**, `Ni siquiera lo querías.`…). Probabilidad **20 % / 40 % / 60 % / 100 %**; 2,5 min de espera.
- **Castigo por darle la espalda:** si lo ves (lo miras de frente) y en los siguientes **5 s** sales corriendo (>4 bloques) o te escondes tras paredes/puertas (>1,5 bloques sin línea de visión), se lo toma como un desprecio (**−2 de vínculo**, `No corras.`, `Te vi.`, `Si te vas... insistiré.`): durante **4 s** golpea las paredes cercanas a toda velocidad y luego **aparece directamente delante de ti** (a ~2,8 bloques, mire donde mire) y se queda ahí bloqueándote; si huyes a otro cuarto/pasillo, **reaparece en el siguiente** que elijas (cada vez que te alejas >5,5 bloques). Si en cualquier momento **te quedas quieto, sin espada ni hacha en la mano, y lo miras**, se calma.
- **Calma e «inquietante educación» (premio):** si lo miras de frente, **quieto y sin arma en la mano** durante **1,5 s** (también si te calmas frente a él durante el castigo anterior), se vuelve **mucho más calmado, pausado y educado** (`Con permiso.`, `No era mi intención molestar.`, `Como usted diga.`, `Me aparto. Sin prisa.`…, **+2 de vínculo**): deja de congelarse/expulsarte, se queda mirándote y, si te acercas a menos de 2 bloques, **retrocede muy despacio** (~0,5 s por paso) hasta mantener las distancias. Dura ~16 s; si le hablas o lo llamas mientras está así, sigue calmado; al terminar se queda otro rato mirándote antes de volver a su rutina.
- **Exceso de atención (castigo):** si lo encaras con **espada o hacha en la mano** y lo taladras con la mirada (~1,75 s), se agobia (`Demasiado.`, `Me agobias.`, `Baja eso y mírame de verdad.`…, **−2 de vínculo**): bufa y se escabulle/desaparece (en visitas naturales puede terminar la visita; los `bypass` se esfuman a un escondite). También se cancela su fase educada si sacas el arma. 60 s de espera.
- **Rechazo y excesos de atención:** en resumen, **ignorarlo o huir** tiene castigo (se arrastra hasta tu espalda, te empuja, se ofende, te castiga con golpes y apariciones, o te quita vínculo) y **atenderlo con calma y sin armas** tiene premio (se vuelve educado y sube el vínculo); **agobiarlo con un arma** lo hace marcharse y baja el vínculo.

### Rendimiento y correcciones (1.3.1)

Parche de rendimiento **solo en servidor** (sin cambios de comportamiento ni de cliente) y una corrección de los regalos devueltos:

- **Una sola consulta de Knockers por nivel y tick** en `KnockerMoodManager` (antes se repetía en cada rutina y por jugador); los Knockers cercanos se reutilizan para bloqueo, trueque, empujón, oferta, arrastre, sombra, gestos, vigilia, «detrás de ti», atención, regalos y defensa territorial. En la defensa territorial, la lista de Knockers candidatos se consulta una vez por nivel (solo si hay algún jugador bajo techo) y la de monstruos una vez por jugador, reutilizándose para todos los Knockers.
- **Regalos:** el escaneo de objetos en el suelo se hace como máximo **cada 10 ticks** (antes cada 5), con el mismo radio de 9 bloques y **solo si hay un Knocker libre a ≤10 bloques**; mientras no lo haya no se consulta ninguna entidad `ItemEntity` y, en cuanto aparece uno, el escaneo es inmediato.
- **Bloqueo:** la búsqueda de puerta/pasillo (escaneo de ~405 bloques) se **cachea por posición y orientación del jugador** durante 1 s; antes se repetía 4 veces por segundo aunque no hubiera puerta cerca.
- **Menos raycasts (mismo resultado):** `isLookingAtMe` comprueba primero con aritmética pura si la mirilla atraviesa la caja del Knocker y solo entonces lanza el raycast de línea de visión; las condiciones que ya se cumplen por producto escalar/orientación se evalúan antes, y las de «no te está mirando» (`dot < 0,35`) descartan al candidato antes de llamar a `isLookingAtMe`.
- **Corrección:** si un regalo pendiente de devolución vencía sin ningún Knocker cerca, antes quedaba atascado en 0 y no se entregaba hasta regalar otra cosa; ahora reintenta en cada muestra y se entrega en cuanto un Knocker vuelve a estar a ≤24 bloques.

### Hablar con él

**Por el chat del juego (siempre disponible, también en supervivencia):**
- Escribe en el chat normal un mensaje que empiece por **`>`** (también en un jugador): `> ¿quién eres?`, `> vete`, `> te quiero`, `> ven`, `> ayuda`…
- Tu mensaje no se envía al chat público: se muestra solo a ti como tu susurro (`Tú: ...`) y el Knocker te responde **en privado** (`[ The Knocker ] ...`) ~1,25 s después, con las mismas respuestas por nivel de vínculo e idioma que el menú. Los mensajes sin `>` (y `.bond` / `.lang`) funcionan como siempre.
- Entiende frases libres en **español e inglés** (sin distinguir mayúsculas, tildes ni signos): alias por categoría, las propias etiquetas de los botones del menú y similitud de palabras; si no reconoce nada, contesta una frase genérica inquietante. Ejemplos: `> hola`, `> vete de aquí`, `> déjame en paz`, `> ¿me estás mirando?`, `> te extraño`, `> ¿a dónde vas de día?`, `> were you ever human`, `> sígueme`, `> ¿estás bien?`, `> ¿estás ahí?`, `> no me mires`, `> cántame algo`, `> ¿jugamos?`, `> buenas noches`, `> me gustan las flores`, `> ¿qué me gusta?`, `> dame lo que tienes`.
- Límite de un mensaje cada ~1,5 s (cola máxima de 3 respuestas). Repetir una misma frase no acumula vínculo infinito: el vínculo por chat de cada categoría se concede como mucho una vez por día de juego (la respuesta sí llega siempre).
- Funciona siempre, haya o no visita. Durante una visita el acecho sigue su curso mientras charlas; `> ven` y `> ayuda` son los que lo llaman (ver abajo).
- Escribir solo `>` muestra una ayuda con el ejemplo.

**Respuestas privadas:** todas las respuestas del Knocker —tanto las del **menú** (clic derecho sobre él o The Whisper) como las del chat o de una llamada— se muestran **solo al jugador que pregunta**; los demás jugadores no las ven.

**Llamarlo (Find me / Help) y conversar:**
- **Find me** (`> ven`, botón del menú o `> encuéntrame`): si hay una visita natural en curso (de día o de noche), la visita se interrumpe en silencio (motivo `CALLED`), ese mismo Knocker pasa a `bypass` y aparece a tu lado. Se queda **quieto mirándote** mientras hablas (ventana de conversación de ~30 s que se renueva con cada pregunta, por menú o chat) sin congelarse, huir ni reubicarse. Al terminar deja de estar a tu lado: de día se esfuma; de noche vuelve a esconderse para acechar.
- **Help** (`> ayuda` o botón): igual, pero además entra en **modo guardián** durante 20 s protegiéndote de monstruos.
- Si no hay ninguna visita natural activa, Find me/Help usan el Knocker `bypass` existente o invocan uno nuevo a tu lado (como antes).
- **Clic derecho sobre el Knocker** cuando lo tienes al lado (tras llamarlo) abre el menú y renueva la conversación.

### The Whisper y el menú de diálogo
- **The Whisper** (`obsessedknocker:whisper`) es un objeto de la pestaña creativa **The Obsessed Knocker**: no se entrega automáticamente al entrar al mundo ni se repone solo; si lo quieres en creativo o para abrir el menú visual con botones, consíguelo con `/give` o desde el inventario de creativo. Para hablarle en supervivencia no hace falta: usa el chat con `>`.
- Haz clic derecho con The Whisper, o directamente sobre el Knocker, para abrir el menú de diálogo:
  - **6 páginas:** las 4 originales (46 preguntas + Find me / Help / Check bond / The Event), una **quinta página de interacciones** con 17 frases: *Sígueme, ¿Estás bien?, ¿Estás ahí?, ¿Qué haces?, Deja de seguirme, No me mires, Espérame, No me toques, Buenas noches, Buenos días, ¿Estás solo?, ¿Te gusto?, ¿Por qué estás aquí?, Cántame algo, ¿Tienes hambre?, ¿Jugamos?, Dame lo que tienes* y una **sexta página «Lo que te gusta»** con 7 gustos y *¿Qué me gusta?* (ver arriba). *Sígueme*, *Deja de seguirme*, *Cántame algo*, *Dame lo que tienes* y *¿Qué me gusta?* tienen comportamiento propio (órdenes reales, entrega de objeto y recuerdo de gustos, respectivamente; ver arriba); el resto son respuestas de diálogo (con su vínculo y memoria como el resto), sin efectos sobre la IA salvo los ya existentes de Find me/Help. Todo disponible también por chat con `>`.
  - El submenú **The Event** (6 preguntas de trasfondo).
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

- **Español** (`es`) y **English** (`en`): las 78 categorías de diálogo (1.233 respuestas: las 55 originales, las 16 interacciones de la página 5 y los 7 gustos de la página 6), las 4 tandas de amenazas, las 6 páginas del menú, The Event, Check bond, los mensajes de `.bond`/`.lang`, los textos de combate, los regalos, los robos, las frases de furia, los jumpscares, las frases de las acciones con bloques, los susurros ambientales (`ambient`), la conversación por chat (`chat`: eco, respuestas genéricas y 77 categorías con alias en ambos idiomas), las líneas de la mano (`hand`: dado/negado/vacío/sin Knocker), los gustos (`likes`: nombres, «y», recuerdo y «aún no me has dicho nada») las **48 frases nuevas por idioma** de órdenes y reacciones de la ronda anterior (`follow`: obedecer/negarse/sin Knocker/detenerse; `sing`: obedecer/negarse/sin Knocker; `mood`: celos, ofensa, territorio, regalo tímido y susurros para dormir) y las **44 cadenas nuevas por idioma de 1.3.0** dentro de `mood` (`swap` 4, `lookAtMe` 4, `block` 3, `offerTrap` 4, `offerRefused` 3, `giftAccepted` 4, `giftReturn` 4, `polite` 5, `spite` 4, `overwhelmed` 4, `bookPage` 4 y el título de libro `bookTitle` como texto) están traducidos en ambos idiomas.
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
    "jumpscare_cooldown_seconds": 1200,
    "day_stalk_enabled": true,
    "day_stalk_chance_per_day": 0.12,
    "day_stalk_min_days_between": 3,
    "day_stalk_extra_random_days": 4,
    "day_stalk_duration_seconds": 120,
    "night_chance_after_day_stalk": 0.9,
    "noon_knock_enabled": true,
    "noon_knock_chance_per_day": 0.12,
    "patpat_jealousy_enabled": true
  }
  ```

  - `language`: `"es"` (español, **por defecto**) o `"en"` (inglés original).
  - `allow_natural_spawn`: activa/desactiva las visitas naturales de día y noche (los Knockers `bypass` del menú/huevo y la visita del mediodía no se ven afectados; esta última tiene su propia clave).
  - `spawn_chance_per_night`: probabilidad (0–1) de que haya visita en cada noche elegible tras el descanso.
  - `min_nights_between_visits` (1–30) y `extra_random_nights` (0–30): noches completas de descanso mínimas más un extra aleatorio de 0 a `extra_random_nights`.
  - `visit_duration_seconds` (5–900): presupuesto máximo de una visita natural nocturna antes de retirarse en silencio.
  - `jumpscare_enabled`: activa/desactiva el jumpscare raro.
  - `jumpscare_cooldown_seconds` (0–7200): enfriamiento por jugador entre jumpscares (20 min por defecto).
  - `day_stalk_enabled`: activa/desactiva el acecho diurno.
  - `day_stalk_chance_per_day`: probabilidad (0–1) de acecho diurno en cada día elegible (0.12 por defecto).
  - `day_stalk_min_days_between` (1–30) y `day_stalk_extra_random_days` (0–30): días completos de descanso mínimos más un extra aleatorio de 0 a `day_stalk_extra_random_days` (4–8 días con los valores por defecto).
  - `day_stalk_duration_seconds` (5–600): presupuesto máximo de una visita diurna (120 s por defecto).
  - `night_chance_after_day_stalk` (0–1): probabilidad de visita nocturna la noche del mismo ciclo en que hubo acecho diurno (0.90 por defecto); esa noche ignora el descanso.
  - `noon_knock_enabled`: activa/desactiva la visita del mediodía (los tres golpecitos y el objeto en el felpudo; `true` por defecto).
  - `noon_knock_chance_per_day` (0–1): probabilidad de la visita del mediodía en cada día elegible (0.12 por defecto).
  - `patpat_jealousy_enabled`: activa/desactiva los celos cuando el jugador hace *pat pat* con el mod opcional PatPat (`true` por defecto; si PatPat no está instalado no hace nada).

  El archivo se relee al arrancar; las claves ausentes o con valores fuera de rango usan su valor por defecto (con un aviso en el registro) y no hace falta reescribir configs antiguos: las claves nuevas que falten (por ejemplo `patpat_jealousy_enabled` en un config de 1.3.1) toman su valor por defecto con un aviso. El estado del planificador se guarda en el mundo con los objetivos de scoreboard `ok_last_night`, `ok_last_visit`, `ok_next_night`, `ok_last_day`, `ok_next_day`, `ok_day_stalk`, `ok_last_noon_day`, `ok_next_noon_day` y `ok_noon_day` del marcador `#knocker`.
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
- Los textos están en `assets/obsessedknocker/i18n/en.json` y `assets/obsessedknocker/i18n/es.json` (misma estructura: `ui`, `messages`, `lines`, `responses`, `threats`, `ambient`, `chat`, `likes`, `hand`, `follow`, `sing`, `mood`).

## Compilar desde el código

Requisitos: JDK 25 (`JAVA_HOME` apuntando a él). El wrapper de Gradle incluido descarga Gradle 9.9.4, Loom 1.20.2, Minecraft 26.4 y Fabric API.

```powershell
$env:JAVA_HOME = "C:\ruta\a\jdk-25"
.\gradlew.bat build
```

El JAR queda en `build/libs/obsessed-knocker-1.4.0.jar`.

Para probar en desarrollo:

```powershell
.\gradlew.bat runClient   # cliente con el mod
.\gradlew.bat runServer   # servidor dedicado
```

## Estructura del proyecto

- `src/main/java/io/github/jose76tron/obsessedknocker/`
  - `ObsessedKnocker.java` – inicialización, red, eventos, `.bond`, `.lang`, chat `>` y ganchos `UseEntityCallback`/`AttackEntityCallback` para los celos.
  - `mixin/ObsessedKnockerMixinPlugin.java`, `mixin/compat/patpat/PatPatServerPacketManagerMixin.java` y `src/main/resources/obsessedknocker.mixins.json` – integración **opcional** con PatPat: el plugin solo aplica el mixin si el mod `patpat` está cargado; `build.gradle` lo declara `compileOnly` desde el Maven de Modrinth y PatPat no se empaqueta ni es dependencia de `fabric.mod.json`.
  - `registry/` – registro de entidad, objetos, sonidos y pestaña creativa.
  - `entity/KnockerEntity.java`, `KnockerMode.java`, `KnockerGoals.java` – entidad y su IA (acecho nocturno en anclas ocultas con congelación/huida/jumpscare raro; seguidor diurno que camina, se congela al mirarlo y se escabulle; estado de conversación; rutinas de seguir, cantar, celos, ofensa con golpes y ventana, momento «detrás de ti», vigilia al dormir y defensa territorial; y las rutinas de 1.3.0: bloquear el paso, empujón de hombro con giro de cámara, sombra pegada a la espalda, acecho que se acerca al ser ignorado, intercambio forzado con señuelo, calma/educación, castigo por huir e imitación de agacharse y ladeo de cabeza; datos sincronizados `DATA_VISIT_KIND` y `DATA_HEAD_TILT`; el guardián recoge objetos del suelo y los sostiene en la mano; furia, guardián y sueño de los `bypass`).
  - `config/KnockerConfig.java` – lectura tolerante y valores por defecto de `config/obsessedknocker.json` (17 claves: noche, día, aviso nocturno, jumpscare, visita del mediodía y `patpat_jealousy_enabled` para la integración opcional con PatPat).
  - `game/KnockerManager.java`, `KnockerVisitManager.java`, `KnockerMoodManager.java`, `StalkManager.java`, `AmbientManager.java`, `KnockerActions.java` – coordinación general, planificador persistente de visitas nocturnas y diurnas con presupuesto y aviso de noche, planificador y evento de la visita del mediodía (tres golpecitos + objeto en el felpudo), disparadores de las rutinas sociales y de contacto (cofres/hornos, dormir, celos, defensa territorial; bloquear paso en puertas/pasillos, trueque de off-hand, empujón, oferta señuelo, arrastre al ser ignorado, sombra al caminar, calma/educación, castigo por huir, exceso de atención, gestos de agacharse/saltar, regalos arrojados con devolución) y regalos, enfriamiento de jumpscare, capa de atmósfera oculta (catálogo nocturno completo y mínimo diurno) y utilidades de acciones.
  - `chat/ChatService.java` – conversación por el chat del juego con prefijo `>`: emparejamiento local ES/EN (alias, etiquetas del menú y similitud), respuestas privadas y límite de frecuencia.
  - `menu/MenuService.java` – 6 páginas del menú de diálogo, llamada (Find me/Help) que convierte la visita natural en `bypass` + conversación/guardián, pedir lo que lleva en la mano (decisión y entrega), gustos recordados (`k_like_*` y «¿Qué me gusta?»), respuestas privadas para chat y anti-abuso del vínculo.
  - `i18n/ModLanguage.java`, `KnockerLang.java`, `Translations.java` – sistema de idiomas, carga del config (`config/obsessedknocker.json`), etiquetas por jugador y comando `.lang`.
  - `menu/Dialogue.java`, `MenuService.java` – datos de diálogo por idioma y lógica de menús (con botón de cambio de idioma).
  - `bond/BondManager.java` – scoreboard `bond` y mensajes.
  - `network/` – paquetes `OpenMenuPayload` / `MenuSelectPayload` para la interfaz.
  - `item/WhisperItem.java`, `util/` – objeto y utilidades.
- `src/client/java/io/github/jose76tron/obsessedknocker/client/`
  - `KnockerModel.java`, `KnockerRenderer.java`, `KnockerRenderState.java` – modelo y render (incluye la pose de agacharse y la inclinación de cabeza al saltar).
  - `KnockerAmbientMusic.java` – música de ambiente en bucle mientras hay una visita natural cerca: 3 pistas nocturnas al azar (sin repetir seguidas) y 1 pista diurna propia para el seguidor; sustituye a la música de Minecraft y hace fundido de entrada/salida.
  - `KnockerScreen.java` – pantalla tipo formulario (título, cuerpo y botones; 2 columnas en páginas con más de 8 botones).
- `src/main/resources/assets/obsessedknocker/` – texturas, sonidos OGG originales + `sounds/mob/scary_knocker/music/` con las 4 pistas (`music_box_ambient.ogg` 128 s, `music_box_lullaby.ogg` 120 s, `music_box_shadows.ogg` 100 s, `music_box_daylight.ogg` 106,7 s) + `sounds/mob/scary_knocker/sing/` (`sing_short.ogg` 7,6 s, `sing_long.ogg` 18,6 s) + `sounds/mob/scary_knocker/fx/` (`knock_polite.ogg` 0,5 s, `huff.ogg` 0,95 s), `sounds.json`, idiomas de Minecraft (`en_us`, `es_es`, `es_mx`, `es_ar`, `es_cl`, `es_ec`, `es_uy`, `es_ve`), modelos de objeto, icono, y `i18n/en.json` + `i18n/es.json` con todo el contenido traducido (incluidos `follow`, `sing` y `mood`).

## Notas sobre la conversión y diferencias con el addon de Bedrock

El addon original mezcla JSON de entidad, scripts `@minecraft/server` (JavaScript), `ActionFormData` y funciones `.mcfunction` con scoreboards y comandos. En Java no existe ese conjunto de comandos, así que la lógica se ha **reimplementado en Java** intentando mantener el mismo comportamiento y todo el contenido (textos, cifras, sonidos, texturas y animaciones):

- Todo el texto visible del Knocker (diálogos, menús, mensajes y frases) está externalizado en `i18n/en.json` y `i18n/es.json`; el inglés reproduce el texto original del addon y el español es su traducción completa.
- Los diálogos, frases, niveles de vínculo, ganancias de vínculo y varias reglas numéricas (20 s de guardián, 48.000 ticks de primera aparición, etc.) son los del script original.
- **Rediseño de terror sobre el addon:** la rutina nocturna original (perseguir al jugador, tocar puertas/ventanas, jugar con bloques, robar cofres y regalar objetos) se sustituyó por un **stalker sigiloso**: planificador de visitas raras con noches de descanso, acecho inmóvil en escondites ocultos, congelación/desaparición al ser observado o abordado, jumpscare muy raro y una capa de sonidos y susurros ambientales que sólo se oyen cuando el Knocker está oculto. Las visitas naturales ya no tocan puertas ni ventanas físicamente, no juegan con bloques, no roban ni dejan regalos; los golpes en puertas, voces en cristales y pasos en el techo son ahora avisos fantasma de la capa de atmósfera. La furia sólo se desencadena al atacar al Knocker y el guardián sólo actúa desde el menú ("Help").
- **Acecho diurno, llamada, chat, páginas 5–6, música, interacciones sociales y contacto físico (añadidos propios de la versión Fabric):** el planificador diurno con seguidor que camina, el «aviso» que refuerza la noche tras un acecho diurno, la conversión de una visita en llamada (Find me/Help) con estado de conversación, el chat privado con prefijo `>`, la página 5 con 17 interacciones (Sígueme, ¿Estás bien?, ¿Estás ahí?, ¿Qué haces?, Deja de seguirme, No me mires, Espérame, No me toques, Buenas noches, Buenos días, ¿Estás solo?, ¿Te gusto?, ¿Por qué estás aquí?, Cántame algo, ¿Tienes hambre?, ¿Jugamos?, Dame lo que tienes), la página 6 «Lo que te gusta» (7 gustos + ¿Qué me gusta?), la recogida de objetos por el guardián para pedírselos después, la música de caja de música que sustituye a la de Minecraft durante las visitas naturales, las rutinas de compañero/celos/territorio/espacio/sueño/mediodía (seguir y cantar de verdad según vínculo, celos de mascotas y aldeanos sin dañarlos, ofensa con golpes rápidos y otra ventana, defensa territorial automática, aparecer detrás al cerrar un cofre u horno con regalo tímido, mirarte dormir dentro o desde la ventana y los tres golpecitos del mediodía con objeto en el felpudo) las rutinas de **contacto físico y control del espacio de 1.3.0** (bloquearte la puerta o el pasillo y apartarse solo tras esperar mirándolo, empujón de hombro con giro de cámara, sombra pegada a un bloque de tu espalda, trueque de la mano secundaria en un parpadeo, regalos que recuerda y devuelve, imitación al agacharte y ladeo de cabeza al saltar, arrastre si lo ignoras, oferta señuelo con efecto breve, calma «educada» como premio y castigo por huir o agobiarlo con un arma), el parche de rendimiento de 1.3.1 y la **integración opcional con PatPat de 1.4.0** (celos cuando haces pat pat a otros seres vivos o jugadores, sin que PatPat sea obligatorio) son funciones nuevas que no existían en el addon de Bedrock; reutilizan el sistema de diálogo, vínculo y memoria originales.
- **Versionado (desde 1.3.0):** cada tanda nueva de cambios va en su propia versión, etiqueta y release (con su JAR y notas); las releases anteriores se conservan intactas. Consulta [CHANGELOG.md](CHANGELOG.md).
- No se ha portado el *camera shake* (`camerashake` no tiene equivalente directo sencillo en Fabric), ni el bloqueo de luz `light_block_7` que el addon usaba con la antorcha de alma (truco visual de Bedrock), ni estados internos que el propio addon dejaba sin usar (`morgen`, `allowkx`/`allowkh`, etc.).
- El texto del menú se muestra en una pantalla propia de Java con el mismo aspecto (título, cuerpo y botones; los saltos de línea de los botones se muestran como espacio para que quepan).
- Los sonidos son los archivos `.ogg` originales del resource pack.

## Créditos

- Addon original **The Obsessed Knocker** v1.2.7 (Bedrock): **Poosh**.
- Concepto original (Java): **m_productions15**.
- Port a mod de Fabric para Minecraft 26.4, sistema de traducción (español / inglés) y textos en español: **Jose76Tron** ([github.com/Jose76Tron](https://github.com/Jose76Tron)).

No afiliado a Mojang Studios ni Microsoft.
