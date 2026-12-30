package com.carlos.gbamod.core;

/** Acciones configurables, con su botón de libretro y sus valores por defecto. */
public enum Action {
    UP("Arriba", 4, 265, 11), DOWN("Abajo", 5, 264, 13), LEFT("Izquierda", 6, 263, 14), RIGHT("Derecha", 7, 262, 12),
    A("A", 8, 88, 1), B("B", 0, 90, 0), X("X", 9, 86, 3), Y("Y", 1, 67, 2),
    L("L", 10, 65, 4), R("R", 11, 83, 5), START("Start", 3, 257, 7), SELECT("Select", 2, 259, 6),
    UP2("2ª arriba", 16, 73, 106), DOWN2("2ª abajo", 17, 75, 107),
    LEFT2("2ª izq.", 18, 74, 104), RIGHT2("2ª der.", 19, 76, 105),
    FAST("Rápido", -1, 258, 111), SAVE("Guardar", -1, 294, 9), LOAD("Cargar", -1, 297, 10),
    SLOT("Cambiar hueco", -1, 295, 109),
    TOUCH("Tocar", -1, 32, -1), LAYOUT("Pantallas", -1, 296, -1), SHARE("Qué ven", -1, 298, -1),
    EXIT("Salir", -1, -1, -1);

    public final String label;
    /** Bit en la máscara de botones del emulador, o -1 si no es un botón de la consola. */
    public final int button;
    final int keyboardDefault, padDefault;

    Action(String label, int button, int keyboardDefault, int padDefault) {
        this.label = label;
        this.button = button;
        this.keyboardDefault = keyboardDefault;
        this.padDefault = padDefault;
    }
}
