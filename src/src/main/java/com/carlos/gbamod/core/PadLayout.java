package com.carlos.gbamod.core;

import java.util.ArrayList;
import java.util.List;

/** Dónde va cada etiqueta de la pantalla del mando y por dónde pasa su línea. */
public final class PadLayout {
    public static final int WIDTH = 340, HEIGHT = 212;
    public static final int ART_X = 70, ART_Y = 32;

    public enum Anchor { LEFT, RIGHT, CENTER }

    /** x es el borde izquierdo, el derecho o el centro según anchor. path: puntos x,y hasta el botón. */
    public record Label(int code, Anchor anchor, int x, int y, int[] path) { }

    /** Código especial de la etiqueta fija "Stick: mover". */
    public static final int STICK_MOVE = -2, STICK_POINT = -3;

    private PadLayout() { }

    public static List<Label> labels(PadArt.Style style, ConsoleType profile) {
        boolean sony = style == PadArt.Style.DUALSENSE;
        List<Label> list = new ArrayList<>();
        list.add(new Label(109, Anchor.LEFT, 12, 30, new int[]{112, 40}));
        list.add(new Label(4, Anchor.LEFT, 12, 49, new int[]{106, 53}));
        if (sony) {
            list.add(new Label(6, Anchor.CENTER, 154, 28, new int[]{136, 66}));
            list.add(new Label(7, Anchor.CENTER, 192, 28, new int[]{204, 66}));
            list.add(new Label(11, Anchor.LEFT, 12, 80, new int[]{96, 86, 116, 80}));
            list.add(new Label(9, Anchor.LEFT, 12, 108, new int[]{100, 112, 118, 112}));
            list.add(new Label(STICK_MOVE, Anchor.LEFT, 12, 146, new int[]{104, 150, 122, 126}));
        } else {
            list.add(new Label(6, Anchor.CENTER, 154, 28, new int[]{153, 82}));
            list.add(new Label(7, Anchor.CENTER, 192, 28, new int[]{188, 82}));
            list.add(new Label(9, Anchor.LEFT, 12, 74, new int[]{92, 78, 106, 84}));
            list.add(new Label(STICK_MOVE, Anchor.LEFT, 12, 96, new int[]{94, 100, 112, 96}));
            list.add(new Label(11, Anchor.LEFT, 12, 130, new int[]{112, 134, 136, 120}));
        }
        list.add(new Label(111, Anchor.RIGHT, 328, 30, new int[]{228, 40}));
        list.add(new Label(5, Anchor.RIGHT, 328, 49, new int[]{234, 53}));
        list.add(new Label(3, Anchor.RIGHT, 328, 68, new int[]{230, 73}));
        list.add(new Label(1, Anchor.RIGHT, 328, 87, new int[]{244, 88}));
        list.add(new Label(0, Anchor.RIGHT, 328, 106, new int[]{246, 110, 229, 101}));
        list.add(new Label(2, Anchor.RIGHT, 328, 125, sony
                ? new int[]{236, 128, 236, 112, 213, 93} : new int[]{232, 129, 217, 114, 213, 94}));
        if (sony) {
            list.add(new Label(10, Anchor.RIGHT, 328, 154, new int[]{240, 158, 218, 126}));
        } else {
            list.add(new Label(10, Anchor.RIGHT, 328, 154, new int[]{232, 158, 208, 126}));
        }
        if (profile == ConsoleType.DS) { // el stick derecho mueve el puntero táctil
            list.add(new Label(STICK_POINT, Anchor.RIGHT, 328, 169, new int[]{sony ? 222 : 208, 124}));
        }
        return list;
    }

    /** Nombre del botón tal y como viene escrito en ese mando. */
    public static String buttonName(PadArt.Style style, int code) {
        int n = style.ordinal(); // Xbox, DualSense, Switch Pro
        return switch (code) {
            case 0 -> pick(n, "A", "Cruz", "B");
            case 1 -> pick(n, "B", "Círculo", "A");
            case 2 -> pick(n, "X", "Cuadrado", "Y");
            case 3 -> pick(n, "Y", "Triángulo", "X");
            case 4 -> pick(n, "LB", "L1", "L");
            case 5 -> pick(n, "RB", "R1", "R");
            case 6 -> pick(n, "View", "Create", "Menos");
            case 7 -> pick(n, "Menu", "Options", "Más");
            case 8 -> pick(n, "Xbox", "PS", "Home");
            case 9 -> "L3";
            case 10 -> "R3";
            case 11 -> "Cruceta arriba";
            case 12 -> "Cruceta derecha";
            case 13 -> "Cruceta abajo";
            case 14 -> "Cruceta izquierda";
            case 109 -> pick(n, "LT", "L2", "ZL");
            case 111 -> pick(n, "RT", "R2", "ZR");
            default -> "Botón " + code;
        };
    }

    private static String pick(int n, String xbox, String sony, String nintendo) {
        return n == 0 ? xbox : n == 1 ? sony : nintendo;
    }

    /** Lo que pone la etiqueta de un botón con los controles actuales. */
    public static String text(PadArt.Style style, int code, Bindings bindings, ConsoleType profile) {
        if (code == STICK_MOVE) return "Stick: mover";
        if (code == STICK_POINT) return "Stick D: puntero";
        if (code == 11) {
            boolean normal = bindings.get(Action.UP, profile, true) == 11 && bindings.get(Action.RIGHT, profile, true) == 12
                    && bindings.get(Action.DOWN, profile, true) == 13 && bindings.get(Action.LEFT, profile, true) == 14;
            return normal ? "Cruceta: mover" : "Cruceta: cambiada";
        }
        String action = null;
        for (Action each : Action.values()) {
            if (bindings.get(each, profile, true) != code) continue;
            String name = each == Action.SLOT ? "Hueco" : each.label;
            action = action == null ? name : action.endsWith("+") ? action : action + "+";
        }
        if (action == null) action = "-";
        boolean prefix = code == 4 || code == 5 || code == 9 || code == 10 || code == 109 || code == 111;
        return prefix ? buttonName(style, code) + ": " + action : action;
    }
}
