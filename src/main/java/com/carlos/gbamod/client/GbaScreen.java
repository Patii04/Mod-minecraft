package com.carlos.gbamod.client;

import com.carlos.gbamod.core.Action;
import com.carlos.gbamod.core.Bindings;
import com.carlos.gbamod.core.ConsoleType;
import com.carlos.gbamod.core.DsView;
import com.carlos.gbamod.core.EmulatorThread;
import com.carlos.gbamod.core.GbaCore;
import com.carlos.gbamod.core.GameList;
import com.carlos.gbamod.core.Skin;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;
import org.lwjgl.glfw.GLFW;

import java.nio.file.Path;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.Set;

public class GbaScreen extends Screen {
    private final Path rom;
    private final ConsoleType type;
    private final boolean ds;
    private final BlockPos machine;
    private final boolean resume;
    private final ScreenTexture screen = new ScreenTexture();
    private final Bindings bindings = GbaClient.bindings();
    private final Set<Integer> keys = new HashSet<>();
    private Set<Action> before = EnumSet.noneOf(Action.class);
    private EmulatorThread emulator;
    private long comboSince;
    private int slot = 1;

    private final Button[] slotButtons = new Button[3];
    private long slotsRead;
    /** Lo último que dio el emulador, para poder recolocarlo sin esperar. */
    private EmulatorThread.Frame latest;
    private boolean rearrange;
    /** Rectángulo de la imagen en pantalla. */
    private float left, top, scale = 1;
    /** Dónde ha quedado la pantalla táctil en la ventana. */
    private float touchX, touchY, touchW = DsView.WIDTH, touchH = DsView.HEIGHT;
    private DsFrame frameArt;
    // Puntero táctil (DS), en píxeles de la pantalla de abajo
    private float cursorX = DsView.WIDTH / 2f, cursorY = DsView.HEIGHT / 2f;
    private boolean mouseTouch, padTouch;
    private long lastInput, movingSince, cursorShownUntil;

    public GbaScreen(Path rom, BlockPos machine, boolean resume) {
        super(Component.literal(machine == null ? "Game Boy Advance" : "Máquina arcade"));
        this.machine = machine;
        this.rom = rom;
        this.resume = resume;
        this.type = ConsoleType.of(rom);
        this.ds = type == ConsoleType.DS;
    }

    BlockPos machine() { return machine; }

    private Button add(String label, int x, int y, int w, Runnable action) {
        return addRenderableWidget(Button.builder(Component.literal(label), b -> {
            action.run();
            setFocused(null); // que Intro o Espacio no vuelvan a pulsarlo
        }).bounds(x, y, w, 18).build());
    }

    @Override
    protected void init() {
        keys.clear();
        if (emulator == null) { // init() se repite al cambiar el tamaño de la ventana
            GbaCore.dsFast = !"no".equals(bindings.option("ds.rapida", "si"));
            emulator = new EmulatorThread(GbaClient.coreFile(type), rom, GbaClient.saves());
            if (machine != null) emulator.enableTap();
            if (resume) emulator.resumeAuto();
            before = actions(Gamepad.pressed()); // lo que ya venía pulsado no cuenta
            slot = GameList.slot(GbaClient.saves(), rom.getFileName().toString());
            emulator.setSlot(slot);
            emulator.start();
            if (machine != null) {
                ArcadeClient.title(machine, rom.getFileName().toString().replaceFirst("\\.[^.]+$", ""));
            }
        }

        int x = width / 2 - 154;
        for (int i = 0; i < 3; i++) {
            int chosen = i + 1;
            slotButtons[i] = add("", x + i * 80, height - 42, 78, () -> choose(chosen));
        }
        slotsRead = 0;
        add("Guar.", x + 240, height - 42, 33, () -> emulator.requestSaveState());
        add("Carg.", x + 275, height - 42, 33, () -> emulator.requestLoadState());

        add(imageLabel(), x, height - 22, ds ? 100 : 308, () -> {
            bindings.setOption("imagen", sharp() ? "ajustada" : "nitida");
            rebuildWidgets();
        });
        if (ds) {
            add("Pantallas: " + bindings.dsLayout().label, x + 102, height - 22, 98, this::nextLayout);
            add("Ven: " + bindings.dsShare().label, x + 202, height - 22, 106, this::nextShare);
        }
    }

    private boolean sharp() {
        return "nitida".equals(bindings.option("imagen", "ajustada"));
    }

    private String imageLabel() {
        return "Imagen: " + (sharp() ? "Nítida" : "Ajustada");
    }

    private void choose(int value) {
        slot = value;
        emulator.setSlot(slot);
        GameList.setSlot(GbaClient.saves(), rom.getFileName().toString(), slot);
        slotsRead = 0;
    }

    private void nextLayout() {
        DsView.Layout[] all = DsView.Layout.values();
        bindings.setOption("ds.pantallas", all[(bindings.dsLayout().ordinal() + 1) % all.length].name());
        rearrange = true;
        rebuildWidgets();
    }

    private void nextShare() {
        DsView.Share[] all = DsView.Share.values();
        bindings.setOption("ds.ven", all[(bindings.dsShare().ordinal() + 1) % all.length].name());
        rearrange = true;
        rebuildWidgets();
    }

    /** Qué acciones están activas ahora mismo, juntando teclado y mando. */
    private Set<Action> actions(Set<Integer> pad) {
        Set<Action> active = EnumSet.noneOf(Action.class);
        for (Action action : Action.values()) {
            if (keys.contains(bindings.get(action, type, false)) || pad.contains(bindings.get(action, type, true))) {
                active.add(action);
            }
        }
        if (pad.contains(Gamepad.STICK_UP)) active.add(Action.UP);
        if (pad.contains(Gamepad.STICK_DOWN)) active.add(Action.DOWN);
        if (pad.contains(Gamepad.STICK_LEFT)) active.add(Action.LEFT);
        if (pad.contains(Gamepad.STICK_RIGHT)) active.add(Action.RIGHT);
        return active;
    }

    private static boolean pressedNow(Action action, Set<Action> now, Set<Action> before) {
        return now.contains(action) && !before.contains(action);
    }

    /** Devuelve false si se ha pedido salir. */
    private boolean input() {
        Set<Integer> pad = minecraft.isWindowActive() ? Gamepad.pressed() : new HashSet<>();
        Set<Action> now = actions(pad);
        boolean select = pad.contains(bindings.get(Action.SELECT, type, true));

        // En DS, Select + L cambia las pantallas y Select + R lo que ven los demás
        if (ds && select) {
            if (pressedNow(Action.L, now, before)) nextLayout();
            if (pressedNow(Action.R, now, before)) nextShare();
        }
        int mask = 0;
        for (Action action : now) {
            if (ds && select && (action == Action.L || action == Action.R)) continue;
            if (action.button >= 0) mask |= 1 << action.button;
        }
        emulator.setButtons(mask);
        emulator.setFastForward(now.contains(Action.FAST));
        if (pressedNow(Action.SLOT, now, before)) choose(slot % 3 + 1);
        if (pressedNow(Action.SAVE, now, before)) emulator.requestSaveState();
        if (pressedNow(Action.LOAD, now, before)) emulator.requestLoadState();
        if (ds) {
            if (pressedNow(Action.LAYOUT, now, before)) nextLayout();
            if (pressedNow(Action.SHARE, now, before)) nextShare();
            movePointer(now);
        }

        // Con el mando también se sale manteniendo Select + Start un segundo
        boolean combo = select && pad.contains(bindings.get(Action.START, type, true));
        if (!combo) comboSince = 0;
        else if (comboSince == 0) comboSince = System.currentTimeMillis();
        boolean exit = pressedNow(Action.EXIT, now, before)
                || combo && System.currentTimeMillis() - comboSince > 1000;
        before = now;
        return !exit;
    }

    /** El stick derecho (o I J K L) mueve el puntero; cuanto más se mantiene, más corre. */
    private void movePointer(Set<Action> now) {
        long time = System.currentTimeMillis();
        float seconds = Math.min(50, time - lastInput) / 1000f;
        lastInput = time;
        int dx = (now.contains(Action.RIGHT2) ? 1 : 0) - (now.contains(Action.LEFT2) ? 1 : 0);
        int dy = (now.contains(Action.DOWN2) ? 1 : 0) - (now.contains(Action.UP2) ? 1 : 0);
        if (dx == 0 && dy == 0) {
            movingSince = 0;
        } else {
            if (movingSince == 0) movingSince = time;
            float speed = Math.min(220, 60 + (time - movingSince) * 0.4f);
            cursorX = Math.max(0, Math.min(DsView.WIDTH - 1, cursorX + dx * speed * seconds));
            cursorY = Math.max(0, Math.min(DsView.HEIGHT - 1, cursorY + dy * speed * seconds));
        }
        padTouch = now.contains(Action.TOUCH);
        if (dx != 0 || dy != 0 || padTouch) cursorShownUntil = time + 3000;
        sendTouch();
    }

    private void sendTouch() {
        emulator.setTouch(DsView.pointerX(cursorX), DsView.pointerY(cursorY), mouseTouch || padTouch);
    }

    private boolean console() {
        return ds && bindings.dsLayout() == DsView.Layout.CONSOLE;
    }

    private boolean mouseOnTouchScreen(double x, double y, boolean start) {
        float px = (float) (x - touchX) / touchW * DsView.WIDTH, py = (float) (y - touchY) / touchH * DsView.HEIGHT;
        if (start && (px < 0 || py < 0 || px >= DsView.WIDTH || py >= DsView.HEIGHT)) return false;
        cursorX = Math.max(0, Math.min(DsView.WIDTH - 1, px));
        cursorY = Math.max(0, Math.min(DsView.HEIGHT - 1, py));
        sendTouch();
        return true;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (super.mouseClicked(mouseX, mouseY, button)) return true;
        if (!ds || button != 0 || emulator == null) return false;
        mouseTouch = true;
        if (!mouseOnTouchScreen(mouseX, mouseY, true)) mouseTouch = false;
        else sendTouch();
        return mouseTouch;
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (mouseTouch && button == 0) return mouseOnTouchScreen(mouseX, mouseY, false);
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (mouseTouch && button == 0) {
            mouseTouch = false;
            sendTouch();
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    /** Coloca el fotograma para mí y, en la máquina, lo que ven los demás. */
    private void present(EmulatorThread.Frame frame) {
        if (!ds || frame.width() != DsView.WIDTH || frame.height() != DsView.HEIGHT * 2) {
            screen.upload(frame.pixels(), frame.width(), frame.height(), frame.aspect());
            if (machine != null) ArcadeClient.show(machine, frame);
            return;
        }
        DsView.Picture mine = DsView.show(frame.pixels(), DsView.Share.BOTH, bindings.dsLayout());
        screen.upload(mine.pixels(), mine.width(), mine.height(), (float) mine.width() / mine.height());
        if (machine != null) {
            DsView.Picture theirs = DsView.show(frame.pixels(), bindings.dsShare(), bindings.dsLayout());
            ArcadeClient.show(machine, new EmulatorThread.Frame(theirs.width(), theirs.height(),
                    (float) theirs.width() / theirs.height(), theirs.pixels()));
        }
    }

    /** Fondo liso: el desenfoque normal de Minecraft gasta rendimiento en cada fotograma. */
    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fill(0, 0, width, height, 0xE0101018);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        if (emulator == null) return;
        if (!input()) {
            onClose();
            return;
        }
        long time = System.currentTimeMillis();
        if (time - slotsRead > 500) {
            slotsRead = time;
            for (int i = 0; i < 3; i++) {
                String text = (i + 1) + ": " + GameList.slotTime(GbaClient.saves(), rom, i + 1);
                slotButtons[i].setMessage(Component.literal(text));
            }
        }
        super.render(graphics, mouseX, mouseY, partialTick);
        emulator.setVolume(bindings.volume() / 100f * minecraft.options.getSoundSourceVolume(SoundSource.MASTER));

        // Marco amarillo en el hueco elegido
        Button chosen = slotButtons[slot - 1];
        graphics.renderOutline(chosen.getX() - 1, chosen.getY() - 1, chosen.getWidth() + 2, chosen.getHeight() + 2,
                0xFFFFE14D);

        EmulatorThread.Frame frame = emulator.pollFrame();
        if (frame != null) latest = frame;
        if (latest != null && (frame != null || rearrange)) {
            rearrange = false;
            present(latest);
        }
        if (machine != null) {
            short[] block;
            while ((block = emulator.pollAudio()) != null) ArcadeClient.sendAudio(machine, block);
        }

        if (screen.id() != null) draw(graphics);

        String error = emulator.error();
        if (error != null) {
            graphics.drawCenteredString(font, "Error: " + error, width / 2, height / 2 - 30, 0xFF5555);
        }
        graphics.drawString(font, emulator.message(), 4, 4, 0xFFFF55);
        String help = "Esc = lista";
        graphics.drawString(font, help, width - font.width(help) - 4, 4, 0xAAAAAA);
    }

    private void draw(GuiGraphics graphics) {
        int w = screen.width(), h = screen.height();
        boolean framed = console() && w == DsView.WIDTH && h == DsView.HEIGHT * 2;
        if (framed && frameArt == null) frameArt = DsFrame.load();
        float availableW = width - 16, availableH = height - 62;
        float pictureW = framed ? frameArt.width : ds ? w : h * screen.aspect;
        float pictureH = framed ? frameArt.height : h;
        scale = Math.min(availableW / pictureW, availableH / pictureH);
        if (sharp()) { // un número entero de píxeles del monitor por cada píxel del juego
            float gui = (float) minecraft.getWindow().getGuiScale();
            // con marco, lo que tiene que quedar entero es el píxel de la pantalla, no el del dibujo
            float unit = framed ? frameArt.top.w() / DsView.WIDTH : 1;
            float whole = (float) Math.floor(scale * unit * gui);
            if (whole >= 1) scale = whole / gui / unit;
        }
        float shownW = pictureW * scale, shownH = pictureH * scale;
        left = (width - shownW) / 2;
        top = 15 + (availableH - shownH) / 2;

        if (framed) {
            graphics.pose().pushPose();
            graphics.pose().translate(left, top, 0);
            graphics.pose().scale(scale, scale, 1);
            frameArt.draw(graphics, font, before);
            graphics.pose().popPose();
            half(graphics, frameArt.top, 0);
            half(graphics, frameArt.bottom, DsView.HEIGHT);
            touchX = left + frameArt.bottom.x() * scale;
            touchY = top + frameArt.bottom.y() * scale;
            touchW = frameArt.bottom.w() * scale;
            touchH = frameArt.bottom.h() * scale;
        } else {
            graphics.fill((int) left - 2, (int) top - 2, (int) (left + shownW) + 2, (int) (top + shownH) + 2, 0xFF303040);
            graphics.pose().pushPose();
            graphics.pose().translate(left, top, 0);
            graphics.pose().scale(shownW / w, shownH / h, 1);
            graphics.blit(screen.id(), 0, 0, w, h, 0, 0, w, h, w, h);
            graphics.pose().popPose();
            boolean side = bindings.dsLayout() == DsView.Layout.SIDE;
            touchX = left + (side ? DsView.WIDTH * scale : 0);
            touchY = top + (side ? 0 : DsView.HEIGHT * scale);
            touchW = DsView.WIDTH * scale;
            touchH = DsView.HEIGHT * scale;
        }

        if (ds && System.currentTimeMillis() < cursorShownUntil) {
            int x = (int) (touchX + cursorX / DsView.WIDTH * touchW), y = (int) (touchY + cursorY / DsView.HEIGHT * touchH);
            int color = mouseTouch || padTouch ? 0xFFFFE14D : 0xFFFFFFFF;
            graphics.fill(x - 5, y - 1, x + 6, y + 2, 0xFF000000);
            graphics.fill(x - 1, y - 5, x + 2, y + 6, 0xFF000000);
            graphics.fill(x - 4, y, x + 5, y + 1, color);
            graphics.fill(x, y - 4, x + 1, y + 5, color);
        }
    }

    /** Una de las dos pantallas del fotograma dentro de su hueco del marco. */
    private void half(GuiGraphics graphics, Skin.Area area, int fromY) {
        graphics.pose().pushPose();
        graphics.pose().translate(left + area.x() * scale, top + area.y() * scale, 0);
        graphics.pose().scale(area.w() * scale / DsView.WIDTH, area.h() * scale / DsView.HEIGHT, 1);
        graphics.blit(screen.id(), 0, 0, DsView.WIDTH, DsView.HEIGHT, 0, fromY, DsView.WIDTH, DsView.HEIGHT,
                DsView.WIDTH, DsView.HEIGHT * 2);
        graphics.pose().popPose();
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        keys.add(keyCode);
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) onClose();
        return true;
    }

    @Override
    public boolean keyReleased(int keyCode, int scanCode, int modifiers) {
        keys.remove(keyCode);
        return true;
    }

    @Override
    public void onClose() {
        minecraft.setScreen(new RomListScreen(machine));
    }

    /** Se llama siempre que la pantalla se cierra, sea por Esc o por otra causa. */
    @Override
    public void removed() {
        if (emulator != null) {
            emulator.shutdown();
            emulator = null;
            screen.release();
            if (frameArt != null) {
                frameArt.release();
                frameArt = null;
            }
            if (machine != null) ArcadeClient.title(machine, "");
        }
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
