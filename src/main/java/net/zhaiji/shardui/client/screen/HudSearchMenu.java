package net.zhaiji.shardui.client.screen;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import net.zhaiji.shardui.client.hud.HudSearch;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;

final class HudSearchMenu {
    private static final int ROW_HEIGHT = 16;
    private record Choice(String value, String description) {}

    private final EditBox input;
    private final Supplier<List<String>> namespaces;
    private final List<Choice> choices = new ArrayList<>();
    private final Font font = Minecraft.getInstance().font;
    private final String help = HudPanel.text("search_hint").getString();
    private HudSearch.Term term;
    private String query;
    private int cursor;
    private int selected;
    private int first;
    private int pressed = -1;
    private int left;
    private int top;
    private int width;
    private int capacity;
    private boolean footer;

    HudSearchMenu(EditBox input, Supplier<List<String>> namespaces) {
        this.input = input;
        this.namespaces = namespaces;
        input.setMaxLength(HudSearch.MAX_LENGTH);
        close();
    }

    void close() {
        choices.clear();
        selected = -1;
        pressed = -1;
        first = 0;
        query = input.getValue();
        cursor = input.getCursorPosition();
    }

    void open() {
        close();
        if (!input.getHighlighted().isEmpty()) {
            return;
        }
        term = HudSearch.termAt(query, cursor);
        String prefix = term.prefix();
        if (prefix.isEmpty() && term.start() != term.end()) {
            return;
        }
        if (prefix.startsWith("@")) {
            String filter = prefix.substring(1);
            for (String namespace : namespaces.get()) {
                String name = HudPanelList.mod(namespace);
                if (namespace.contains(filter) || name.toLowerCase(Locale.ROOT).contains(filter)) {
                    choices.add(new Choice("@" + namespace, name));
                }
            }
        } else if (prefix.startsWith("#")) {
            for (String state : HudSearch.STATES) {
                if (state.startsWith(prefix)) {
                    add(state, state.substring(1));
                }
            }
        } else if (prefix.isEmpty()) {
            add("@", "mod");
            add("#", "state");
            add("name:", "name");
            add("id:", "id");
        }
        if (choices.size() == 1 && choices.getFirst().value().equals(prefix) && term.end() == cursor) {
            choices.clear();
        }
        if (choices.isEmpty()) {
            return;
        }
        var screen = Minecraft.getInstance().screen;
        int above = input.getY() - 4;
        int below = screen.height - input.getBottom() - 4;
        int space = Math.max(above, below);
        capacity = Math.min(Math.min(6, choices.size()), (space - 2) / ROW_HEIGHT);
        if (capacity < 1) {
            close();
            return;
        }
        width = Math.min(screen.width - 8, Math.max(input.getWidth(), 172));
        left = Math.clamp(input.getX(), 4, screen.width - width - 4);
        footer = prefix.isEmpty() && space >= capacity * ROW_HEIGHT + ROW_HEIGHT + 2 && font.width(help) <= width - 10;
        top = below >= above ? input.getBottom() + 2 : input.getY() - height() - 2;
    }

    private void add(String value, String key) {
        choices.add(new Choice(value, HudPanel.text("search." + key).getString()));
    }

    private int height() {
        return (capacity + (footer ? 1 : 0)) * ROW_HEIGHT + 2;
    }

    private void sync() {
        if (!input.isFocused()) {
            if (!choices.isEmpty()) {
                close();
            }
        } else if (!query.equals(input.getValue()) || cursor != input.getCursorPosition()) {
            open();
        }
    }

    boolean contains(double x, double y) {
        sync();
        return !choices.isEmpty() && x >= left && x < left + width && y >= top && y < top + height();
    }

    private int index(double x, double y) {
        if (!contains(x, y) || y < top + 1 || y >= top + 1 + capacity * ROW_HEIGHT) {
            return -1;
        }
        return first + (int) (y - top - 1) / ROW_HEIGHT;
    }

    boolean press(double x, double y, int button) {
        if (!contains(x, y)) {
            close();
            return false;
        }
        pressed = button == 0 ? index(x, y) : -1;
        return true;
    }

    boolean release(double x, double y, int button) {
        if (button != 0 || pressed < 0) {
            return false;
        }
        int choice = pressed;
        pressed = -1;
        if (choice == index(x, y) && query.equals(input.getValue())) {
            accept(choice);
        }
        return true;
    }

    boolean scroll(double x, double y, double amount) {
        if (!contains(x, y)) {
            return false;
        }
        first = Math.clamp(first - (int) Math.signum(amount), 0, choices.size() - capacity);
        selected = -1;
        pressed = -1;
        return true;
    }

    boolean key(int key, int modifiers) {
        sync();
        if (choices.isEmpty()) {
            return false;
        }
        switch (key) {
            case InputConstants.KEY_ESCAPE -> close();
            case InputConstants.KEY_DOWN, InputConstants.KEY_UP -> {
                boolean down = key == InputConstants.KEY_DOWN;
                selected = selected < 0 ? (down ? first : first + capacity - 1)
                        : Math.floorMod(selected + (down ? 1 : -1), choices.size());
                first = Math.clamp(first, selected - capacity + 1, selected);
            }
            case InputConstants.KEY_TAB -> {
                if ((modifiers & GLFW.GLFW_MOD_SHIFT) != 0 || selected < 0 && term.prefix().isEmpty()) {
                    close();
                    return false;
                }
                accept(selected < 0 ? first : selected);
            }
            case InputConstants.KEY_RETURN, InputConstants.KEY_NUMPADENTER -> {
                if (selected < 0) {
                    close();
                    return false;
                }
                accept(selected);
            }
            default -> { return false; }
        }
        return true;
    }

    private void accept(int index) {
        String value = choices.get(index).value();
        String result = term.replace(query, value);
        if (!result.equals(query)) {
            input.setValue(result);
            input.moveCursorTo(term.start() + value.length(), false);
        }
        if (value.equals("#") || value.equals("@")) {
            open();
        } else {
            close();
        }
    }

    void render(GuiGraphics graphics, int mouseX, int mouseY) {
        sync();
        if (choices.isEmpty()) {
            return;
        }
        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, 300);
        int right = left + width;
        graphics.fill(left, top, right, top + height(), 0xFF101010);
        graphics.renderOutline(left, top, width, height(), 0xFFAAAAAA);
        int hovered = index(mouseX, mouseY);
        for (int row = 0; row < capacity; row++) {
            int position = first + row;
            Choice choice = choices.get(position);
            int y = top + 1 + row * ROW_HEIGHT;
            if (position == selected || position == hovered) {
                graphics.fill(left + 1, y, right - 1, y + ROW_HEIGHT, 0xFF393939);
            }
            if (position == selected) {
                graphics.fill(left + 1, y, left + 3, y + ROW_HEIGHT, 0xFFFFFFFF);
            }
            String label = font.plainSubstrByWidth(choice.description(), width / 2 - 8);
            int split = right - 7 - font.width(label);
            graphics.drawString(font, font.plainSubstrByWidth(choice.value(), split - left - 12), left + 6, y + 4, 0xFFFFFFFF);
            graphics.drawString(font, label, split, y + 4, 0xFFCCCCCC);
        }
        if (choices.size() > capacity) {
            int track = capacity * ROW_HEIGHT;
            int start = top + 1 + first * track / choices.size();
            graphics.fill(right - 3, start, right - 1, start + track * capacity / choices.size(), 0xFFCCCCCC);
        }
        if (footer) {
            graphics.drawString(font, help, left + 5, top + height() - 13, 0xFFAAAAAA);
        }
        graphics.pose().popPose();
    }
}
