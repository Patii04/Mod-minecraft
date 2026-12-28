# GBA Mod (NeoForge 1.21.1)

Objeto "Game Boy Advance" que abre una pantalla donde jugar, usando el núcleo mGBA. Solo lo ve y lo oye quien lo usa.

## Obtener el .jar sin instalar nada
1. Crea un repositorio en https://github.com/new
2. Pulsa "uploading an existing file" y arrastra TODO el contenido de este zip (incluida la carpeta `.github`). Confirma con "Commit changes".
3. En la pestaña "Actions" espera a que termine "Compilar mod".
4. Entra en esa ejecución y descarga "gbamod-jar" (abajo, en Artifacts).

## Instalar
1. Copia el .jar en la carpeta `mods` de tu Minecraft con NeoForge 1.21.1.
2. En el juego usa la consola y pulsa "Descargar mGBA" (Windows 64 bits).
3. Pulsa "Abrir carpeta", copia tus `.gba` en `roms` y pulsa "Actualizar".

## Conseguir la consola
Creativo (pestaña Herramientas) o receta: 7 lingotes de hierro, 1 panel de cristal (centro) y 1 redstone (abajo en el centro).

    I I I
    I G I
    I R I

## Controles
X = A, Z = B, A = L, S = R, Intro = Start, Borrar = Select, flechas = cruceta,
Tab (mantener) = avance rápido, F5 = guardar estado, F8 = cargar estado, Esc = salir.

Las partidas quedan en `gbamod\saves\`.

## Estado
- Probado en Linux con una ROM mínima propia: vídeo, botón A, estados, archivo .sav y arranque/parada del hilo.
- Sin probar: la parte de Minecraft (no se ha compilado), el sonido por altavoces y Windows.

## Licencias
mGBA (MPL 2.0) no va incluido. No incluyas ROMs si publicas el mod.
