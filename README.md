# GBA Mod (NeoForge 1.21.1)

Objeto "Game Boy Advance" que abre una pantalla donde jugar, usando el núcleo mGBA. Solo lo ve y lo oye quien lo usa.

## Obtener el .jar sin instalar nada
1. Crea un repositorio en https://github.com/new
2. Pulsa "uploading an existing file" y arrastra TODO el contenido de este zip (incluida la carpeta `.github`). Confirma con "Commit changes".
3. En la pestaña "Actions" espera a que termine "Compilar mod".
4. Entra en esa ejecución y descarga "gbamod-jar" (abajo, en Artifacts).

## Instalar
1. Borra de `mods` el .jar antiguo y copia el nuevo (en el servidor y en cada jugador).
2. Usa la consola portátil o la máquina arcade y pulsa "Descargar emuladores" (Windows 64 bits).
3. Pulsa "Abrir carpeta", copia tus juegos en `roms` y pulsa "Actualizar".

## Qué hay
- Consola portátil (GBA): receta I I I / I G I / I R I.
- Máquina arcade: GB, GBC, GBA (.gb .gbc .gba), NES (.nes), SNES (.sfc .smc) y Virtual Boy (.vb .vboy) y Nintendo DS (.nds).
  Receta P G P / P R P / P I P (P tablones, G panel de cristal, R redstone, I hierro).

## Controles
Se cambian en la lista de juegos, botón "Controles y volumen" (teclado y mando, para todas las consolas o una).
Por defecto: X = A, Z = B, V = X, C = Y, A = L, S = R, Intro = Start, Borrar = Select, Tab = rápido,
F5/F8 = guardar/cargar, F6 = cambiar de hueco, Esc = menú de pausa. Mando: botones por posición, gatillo derecho = rápido,
L3/R3 = guardar/cargar, gatillo izquierdo = cambiar de hueco, Select+Start 1 s = menú de pausa.

El botón "Mando" abre un dibujo del mando: pincha un botón para cambiarlo. Para volver con el mando, mantén B (Círculo en DualSense).
Los menús se manejan con cruceta o stick; en la lista, LB/RB pasan de página.

## Nintendo DS
No hace falta BIOS. El emulador es DeSmuME. Si un juego de DS cierra Minecraft, pon "DS rápida: No" en Controles
(antes de abrir ningún juego de DS).
Táctil: clic del ratón en la pantalla de abajo; con mando, stick derecho mueve el puntero y gatillo derecho toca
(teclado: I J K L y Espacio). F7 o Select+L: pantallas encima / al lado / consola. F9 o Select+R: qué ven los demás.

### Vista "Consola"
Las dos pantallas dentro de una consola dibujada, que ilumina los botones que pulsas. Los demás ven lo de siempre.
Marcos propios: en la lista de juegos pulsa "Marcos DS" > "Abrir carpeta", deja ahí tus imágenes (PNG o JPG,
en gbamod/consola), pulsa "Actualizar" y elige una. Luego abre un juego de DS en vista Consola y pulsa "Ajustar
marco": cuatro clics, dos esquinas por pantalla. Cada imagen guarda sus huecos en un .txt con su nombre.
"Cambiar marco" los va alternando durante la partida. Los botones solo se iluminan en el marco del mod.

## Carátulas y favoritos
Las carátulas se bajan solas de thumbnails.libretro.com si el archivo se llama como en la colección
(por ejemplo "Mario Kart DS (Europe).nds"; sin región se prueban las habituales). Para poner la tuya:
gbamod/caratulas/<nombre del juego sin extensión>.png
En la lista, ☆ marca un favorito y la pestaña "★ Favoritos" enseña solo esos.

## Guardado
3 huecos de estado por juego, con su fecha; se eligen con clic, F6 o gatillo izquierdo. El hueco 1 es el estado que ya tenías.
Al salir se guarda además un estado aparte para el botón "Continuar".

## Multijugador
Agachado + clic derecho con la mano vacía en una máquina ocupada: escuchar o silenciar.
Límites en config/gbamod-common.toml.

## Pendiente
Segundo jugador.

## Pausa y autoguardado

Esc (o el botón de salir del mando, o Select + Start un segundo) abre el menú: continuar, guardar, cargar, hueco,
volumen, vista y salir. Cada 3 minutos se guarda solo en el hueco de "Continuar". Si el juego se cerró de golpe y
la partida del propio juego es más nueva que ese autoguardado, se respeta la partida.

## La máquina arcade

Hay tres, según el cielo de los laterales: mañana (azul), tarde (naranja) y noche (morada). La de noche se craftea
como siempre; con un tinte azul claro o naranja se convierte en la de mañana o la de tarde, y con tinte morado
vuelve a ser de noche. Las tres están en el creativo, en Herramientas.

Miden 2,5 bloques: ocupan dos y la marquesina sobresale medio por arriba, así que deja libre el tercer bloque.
En el cartel salen quién juega, el juego y su carátula. Todos los jugadores necesitan la misma versión del mod.
