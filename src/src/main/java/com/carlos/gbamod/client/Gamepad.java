package com.carlos.gbamod.client;

import com.carlos.gbamod.core.PadArt;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.glfw.GLFWGamepadState;

import java.nio.ByteBuffer;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * Lee todos los mandos conectados. Códigos: 0-14 botones estándar, 100+ ejes;
 * en mandos que GLFW no reconoce, 200+ botones, 300+ crucetas y 400+ ejes.
 */
final class Gamepad {
    private static final GLFWGamepadState STATE = GLFWGamepadState.create();

    private Gamepad() { }

    static Set<Integer> pressed() {
        Set<Integer> codes = new HashSet<>();
        for (int id = GLFW.GLFW_JOYSTICK_1; id <= GLFW.GLFW_JOYSTICK_LAST; id++) {
            if (!GLFW.glfwJoystickPresent(id)) continue;
            if (GLFW.glfwJoystickIsGamepad(id) && GLFW.glfwGetGamepadState(id, STATE)) {
                for (int i = 0; i <= GLFW.GLFW_GAMEPAD_BUTTON_LAST; i++) {
                    if (STATE.buttons(i) == GLFW.GLFW_PRESS) codes.add(i);
                }
                for (int axis = 0; axis <= GLFW.GLFW_GAMEPAD_AXIS_LAST; axis++) {
                    float value = STATE.axes(axis);
                    boolean trigger = axis >= GLFW.GLFW_GAMEPAD_AXIS_LEFT_TRIGGER;
                    if (value > (trigger ? 0f : 0.5f)) codes.add(101 + axis * 2);
                    if (!trigger && value < -0.5f) codes.add(100 + axis * 2);
                }
            } else {
                raw(id, codes);
            }
        }
        return codes;
    }

    /** Adivina el diseño por el nombre del primer mando conectado. */
    static PadArt.Style detect() {
        for (int id = GLFW.GLFW_JOYSTICK_1; id <= GLFW.GLFW_JOYSTICK_LAST; id++) {
            if (!GLFW.glfwJoystickPresent(id)) continue;
            String name = (GLFW.glfwGetJoystickName(id) + " " + GLFW.glfwGetGamepadName(id)).toLowerCase(Locale.ROOT);
            if (name.contains("ps5") || name.contains("ps4") || name.contains("dualsense") || name.contains("dualshock")
                    || name.contains("wireless controller") && !name.contains("xbox")) return PadArt.Style.DUALSENSE;
            if (name.contains("nintendo") || name.contains("switch") || name.contains("pro controller")) {
                return PadArt.Style.SWITCH_PRO;
            }
            return PadArt.Style.XBOX;
        }
        return PadArt.Style.XBOX;
    }

    /** El diseño elegido a mano, o el detectado. */
    static PadArt.Style style() {
        PadArt.Style chosen = GbaClient.bindings().style();
        return chosen != null ? chosen : detect();
    }

    /** Hay un mando que no es estándar: el dibujo no le sirve. */
    static boolean nonStandard() {
        for (int id = GLFW.GLFW_JOYSTICK_1; id <= GLFW.GLFW_JOYSTICK_LAST; id++) {
            if (GLFW.glfwJoystickPresent(id) && !GLFW.glfwJoystickIsGamepad(id)) return true;
        }
        return false;
    }

    private static void raw(int id, Set<Integer> codes) {
        ByteBuffer buttons = GLFW.glfwGetJoystickButtons(id);
        if (buttons != null) {
            for (int i = 0; i < Math.min(buttons.limit(), 64); i++) {
                if (buttons.get(i) == GLFW.GLFW_PRESS) codes.add(200 + i);
            }
        }
        ByteBuffer hats = GLFW.glfwGetJoystickHats(id);
        if (hats != null) {
            for (int i = 0; i < Math.min(hats.limit(), 4); i++) {
                for (int direction = 0; direction < 4; direction++) {
                    if ((hats.get(i) & (1 << direction)) != 0) codes.add(300 + i * 4 + direction);
                }
            }
        }
        var axes = GLFW.glfwGetJoystickAxes(id);
        if (axes != null) {
            for (int i = 0; i < Math.min(axes.limit(), 8); i++) {
                if (axes.get(i) > 0.6f) codes.add(401 + i * 2);
                if (axes.get(i) < -0.6f) codes.add(400 + i * 2);
            }
        }
    }

    /** Stick izquierdo: siempre funciona como cruceta. -1 si no es una dirección del stick. */
    static final int STICK_LEFT = 100, STICK_RIGHT = 101, STICK_UP = 102, STICK_DOWN = 103;

    static String name(int code) {
        String[] buttons = {"B (abajo)", "A (derecha)", "Y (izda.)", "X (arriba)", "L1", "R1", "Select", "Start",
                "Inicio", "L3", "R3", "Cruceta arriba", "Cruceta der.", "Cruceta abajo", "Cruceta izq."};
        String[] axes = {"Stick I izq.", "Stick I der.", "Stick I arriba", "Stick I abajo", "Stick D izq.",
                "Stick D der.", "Stick D arriba", "Stick D abajo", "", "L2", "", "R2"};
        if (code < 0) return "-";
        if (code < buttons.length) return buttons[code];
        if (code >= 100 && code < 100 + axes.length) return axes[code - 100];
        if (code >= 400) return "Eje " + (code - 400) / 2 + (code % 2 == 0 ? " -" : " +");
        if (code >= 300) return "Cruceta " + (code - 300);
        return "Botón " + (code - 200);
    }
}
