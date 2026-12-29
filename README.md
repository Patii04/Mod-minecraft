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
- Máquina arcade: GB, GBC, GBA (.gb .gbc .gba), NES (.nes), SNES (.sfc .smc) y Virtual Boy (.vb .vboy).
  Receta P G P / P R P / P I P (P tablones, G panel de cristal, R redstone, I hierro).

## Controles
Se cambian en la lista de juegos, botón "Controles y volumen" (teclado y mando, para todas las consolas o una).
Por defecto: X = A, Z = B, V = X, C = Y, A = L, S = R, Intro = Start, Borrar = Select, Tab = rápido,
F5/F8 = guardar/cargar, Esc = salir. Mando: botones por posición, gatillo derecho = rápido,
L3/R3 = guardar/cargar, Select+Start 1 s = salir.

## Multijugador
Agachado + clic derecho con la mano vacía en una máquina ocupada: escuchar o silenciar.
Límites en config/gbamod-common.toml.

## Pendiente
Nintendo DS y segundo jugador.
