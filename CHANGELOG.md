# Historial de versiones — The Obsessed Knocker (Fabric)

Cada tanda nueva de cambios se publica en su **propia versión**, con su etiqueta (`vX.Y.Z`), su **release** en GitHub (con notas y JAR adjunto) y su JAR también en `dist/`. Las releases anteriores no se modifican.

- **Última versión:** [v1.3.1](../../releases/tag/v1.3.1)
- **Versiones anteriores conservadas:** [v1.3.0](../../releases/tag/v1.3.0) · [v1.2.7](../../releases/tag/v1.2.7)

## 1.3.1 — Rendimiento (servidor) y regalos devueltos

Parche de rendimiento sin cambios de comportamiento ni de cliente, más una corrección:

- **Una sola consulta de Knockers por nivel y tick** en `KnockerMoodManager` (antes se repetía en cada rutina y por jugador); la lista se reutiliza para todo (bloqueo, trueque, empujón, oferta, arrastre, sombra, gestos, vigilia, «detrás de ti», atención, regalos y defensa territorial). En la defensa territorial, los Knockers candidatos se consultan una vez por nivel (solo si hay un jugador bajo techo) y los monstruos una vez por jugador, reutilizándose entre Knockers.
- **Escaneo de objetos para regalos más ligero:** como máximo cada 10 ticks (antes cada 5), mismo radio de 9 bloques y **solo si hay un Knocker libre a ≤10 bloques**; mientras no lo haya no se consulta ninguna entidad `ItemEntity` y el escaneo es inmediato en cuanto aparece uno.
- **Búsqueda de puerta/pasillo cacheada:** el escaneo de ~405 bloques de `findBlockingSpot` se guarda por posición y orientación del jugador durante 1 s (antes se repetía 4 veces por segundo aunque no hubiera puerta cerca).
- **Menos raycasts (mismo resultado):** `isLookingAtMe` comprueba primero con aritmética pura si la mirilla atraviesa la caja del Knocker (con margen de 0,3) y solo entonces lanza el raycast de línea de visión; las condiciones que ya se cumplen por producto escalar/orientación se evalúan antes, y las de «no te está mirando» (`dot < 0,35`) descartan al candidato antes de llamar a `isLookingAtMe`.
- **Corrección de regalos devueltos:** si el temporizador de devolución vencía sin ningún Knocker cerca, antes se quedaba en 0 y el regalo pendiente no se entregaba hasta regalar otra cosa; ahora reintenta en cada muestra y se entrega en cuanto un Knocker vuelve a estar a ≤24 bloques.
- **Verificación:** 61/61 comprobaciones automáticas en cliente real (arnés temporal eliminado antes del build final), incluyendo la devolución con Knocker ausente y reaparecido, bloqueo, trueque, gestos, oferta, arrastre→empujón, sombra, calma/castigo, exceso de atención y regresiones.
- **Artefactos:** `obsessed-knocker-1.3.1.jar` (7.080.775 bytes; SHA-256 `22ed069f2d667349c66fff6f1c8f4b4a34b03c862dd40ec27f36ad183b6d35bd`) y `obsessed-knocker-1.3.1-sources.jar` (6.982.696 bytes), en `dist/` y en la release `v1.3.1`.

## 1.3.0 — Contacto físico y control del espacio

Primera versión con número propio después de la serie 1.2.7. Incluye todo lo de 1.2.7 y añade:

- **Bloquearte el paso (sin pegarte):** se planta en el marco de una puerta o en un pasillo estrecho al que te enfrentas (≤32 bloques de distancia), no se mueve aunque lo empujes y no ataca. Se aparta despacio (~2 bloques de lado) si lo rodeas o si te quedas quieto mirándolo unos segundos (4 s en Obsessed; 5–7 s en niveles menores). Probabilidad 35/55/80/100 % por vínculo; 2 min de espera.
- **Empujón de hombro + giro de cámara:** si te quedas quieto o con un cofre abierto y no lo miras, aparece detrás de ti, te empuja ligeramente hacia delante y te gira la cámara ~75° hacia él con un golpe sordo, un susurro y una frase («Mírame cuando te hablo.», etc.). Después se esfuma. Probabilidad 20/40/65/100 %; 90 s de espera.
- **Pegado a tu espalda:** mientras caminas, se coloca a ~1 bloque detrás de ti y copia exactamente tu velocidad y tus paradas. Si giras rápido la cámara lo pillas justo antes de dar un paso atrás (reacción de 0,25–0,4 s y retroceso de 2,8 bloques). Si una pared o puerta se interpone, pierde el rastro. Probabilidad 25/45/65/100 %; 2 min de espera.
- **Trueque en la mano secundaria (off-hand):** en un encuentro cara a cara, tras un parpadeo (ceguera breve + partículas + sonido) el objeto de tu off-hand pasa a tu inventario (nunca se destruye) y en la off-hand aparece otro objeto de tu inventario o un regalo suyo (flor, hueso, pluma, carbón, bayas, ámbar, concha de nautilo, un libro escrito con un mensaje dentro…). Probabilidad 35/55/75/100 %; 60 s de espera.
- **Regalos arrojados y devolución:** si le tiras un objeto cerca, lo recoge, lo recuerda (+2 de vínculo) y ~10 s después te devuelve un regalo hecho con ítems aleatorios (1–3 unidades, +1 de vínculo).
- **Reacción a gestos:** si te agachas delante de él a veces te imita (pose de agachado mientras sigas agachado; 35/50/75/100 % por vínculo); si saltas, ladea la cabeza (~1,2 s). Si lo ignoras (quieto o con cofre abierto), empieza a acercarse hasta ~2,5 bloques de tu espalda.
- **Intercambio forzado (señuelo):** se acerca despacio con un objeto aleatorio en la mano (manzana dorada, disco, lingote de hierro, diamante…) y lo extiende hacia ti. Si te acercas a menos de 1,75 bloques, haces clic sobre él o lo golpeas, desaparece al instante y te deja un efecto breve (ceguera ~1,2 s o lentitud II ~3,5 s) con una frase («Cobrado.», «Me lo quedo yo.»…). Si lo ignoras hasta que se cansa, se marcha ofendido (−1 de vínculo). Probabilidad 20/40/60/100 %; 2,5 min de espera.
- **Castigo por darle la espalda y calma «educada»:** si lo ves y huyes >4 bloques o te escondes tras paredes/puertas (>1,5 bloques sin línea de visión), pierde 2 de vínculo, golpea las paredes a toda velocidad durante 4 s y luego aparece delante de ti (o en el siguiente pasillo/cuarto al que huyas). Si te quedas quieto, sin espada ni hacha en la mano, y te dejas ver ~1,5 s, se calma y se vuelve pausado y educado (+2 de vínculo): retrocede despacio si te acercas y deja de expulsarte durante ~16 s.
- **Exceso de atención:** mirarlo con espada o hacha en la mano durante ~1,75 s lo agobia (−2 de vínculo, bufa y se escabulle/desaparece; también cancela su fase educada). 60 s de espera.
- **Textos:** 44 cadenas nuevas por idioma en `mood` (`swap`, `lookAtMe`, `block`, `offerTrap`, `offerRefused`, `giftAccepted`, `giftReturn`, `polite`, `spite`, `overwhelmed`, `bookPage` y `bookTitle`).
- **Artefactos:** `obsessed-knocker-1.3.0.jar` (7.080.211 bytes; SHA-256 `b591fd25379ce0ee61b23a8d1b3610b92039ca89c467eaf0ee78ba67334dd59c`) y `obsessed-knocker-1.3.0-sources.jar` (6.981.331 bytes), en `dist/` y en la release `v1.3.0`.
- **Verificación:** 60/60 comprobaciones automáticas en cliente real (arnés temporal eliminado antes del build final), incluidas las regresiones de seguir, cantar, «detrás de ti» y visitas naturales.

## 1.2.7 — Base del port y fases Fabric

Versión inicial del port a Fabric del addon de Bedrock **The Obsessed Knocker v1.2.7** de Poosh (concepto original de m_productions15), con:

- Traducción completa español/inglés, configuración tolerante (`config/obsessedknocker.json`, 16 claves), comandos de chat `.lang` y `.bond`.
- Rediseño de terror stalker nocturno: visitas naturales raras (25 % por noche elegible, 2–5 noches de descanso, una visita a la vez, spawn silencioso a 44–64 bloques), acecho oculto, congelación/expulsión al mirarlo o acercarse, jumpscare muy raro, furia solo al ser atacado, guardián solo desde Help y capa de atmósfera oculta.
- Acecho diurno con seguidor que camina, escapes y catch-up, más «aviso» de noche reforzada tras un acecho diurno.
- Llamada/conversación (Find me/Help) con estado de conversación, chat privado con prefijo `>` (ES/EN) y respuestas privadas en menú/chat.
- Páginas 5 y 6 del menú (interacciones, gustos recordados, pedir el objeto en la mano).
- Música de caja de música (4 pistas) que sustituye a la música de Minecraft durante las visitas naturales.
- Órdenes reales de seguir y cantar según vínculo, celos de mascotas y aldeanos, ofensa con golpes rápidos y cambio de ventana, defensa territorial automática, «detrás de ti» al cerrar cofre/horno con regalo tímido, vigilia al dormir (en la habitación o asomado a la ventana) y visita del mediodía (tres golpecitos + objeto en el felpudo).

> Nota histórica: durante la serie 1.2.7 estas fases se fueron publicando sobre la misma etiqueta `v1.2.7`; a partir de **1.3.0** cada tanda de novedades usa su propia versión, etiqueta y release.
