package org.projectcardinal.neuron;

import static org.projectcardinal.neuron.ThemePreference.theme;

import java.io.IOException;
import java.security.GeneralSecurityException;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

/** Trust is established by the configuration exchange, never by typing a key. */
final class ServerEditor extends DeckScreen {
    private final ServersScreen parent;
    private final Directory original;
    private EditBox name, address;
    private String error;

    ServerEditor(ServersScreen parent, Directory original) {
        super(original == null ? "ADD SERVER" : "EDIT SERVER");
        this.parent = parent;
        this.original = original;
    }

    private int left() { return width / 2 - 129; }
    private int top() { return height / 2 - 52; }

    @Override
    protected void init() {
        name = field(name, "Server name", original == null ? "" : original.label(), 0, 24);
        address = field(address, "Server address", original == null ? "" : original.address(), 38, 259);
        address.setHint(Component.literal("play.example.org"));
        if (original != null && original.pinned()) {
            button("Forget trust", left() + 161, top() + 65, 97, false, this::forget);
        }
        int x = left(), y = top() + 110;
        button("Cancel", x, y, 72, false, this::onClose);
        if (original != null) button("Remove", x + 77, y, 73, false, this::confirmRemove);
        button("Save", x + 155, y, 103, true, this::save);
    }

    @Override
    protected void setInitialFocus() {
        setInitialFocus(name);
    }

    private EditBox field(EditBox previous, String label, String initial, int offset, int length) {
        EditBox box = new EditBox(font, left(), top() + offset, 258, 19, Component.literal(label));
        box.setMaxLength(length);
        box.setValue(previous == null ? initial : previous.getValue());
        box.setResponder(value -> error = null);
        return addRenderableWidget(box);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.isConfirmation() && getFocused() instanceof EditBox) {
            save();
            return true;
        }
        return super.keyPressed(event);
    }

    private void save() {
        try {
            write(original == null ? Directory.fromForm(name.getValue(), address.getValue())
                    : original.edited(name.getValue(), address.getValue()));
        } catch (GeneralSecurityException | IllegalArgumentException invalid) {
            error = "Invalid server entry.";
        } catch (IOException invalid) {
            error = invalid.getMessage();
        }
    }

    private void forget() {
        minecraft.gui.setScreen(new ConfirmScreen(yes -> {
            if (!yes || !write(original.withIdentity(null))) minecraft.gui.setScreen(this);
        }, Component.literal("Forget trust for " + original.label() + "?"),
                Component.literal("Confirm the change with your host first. The next connection will ask for approval again. Unsaved edits will be discarded.")));
    }

    private void confirmRemove() {
        minecraft.gui.setScreen(new ConfirmScreen(yes -> {
            if (!yes || !write(null)) minecraft.gui.setScreen(this);
        }, Component.literal("Remove " + original.label() + "?"),
                Component.literal("This removes the saved address and network trust from this profile.")));
    }

    private boolean write(Directory entry) {
        try {
            Directory.update(FILE, original, entry);
            parent.saved(entry);
            return true;
        } catch (GeneralSecurityException | IllegalArgumentException invalid) {
            error = "Check config/neuron-servers.txt";
        } catch (IOException failure) {
            error = failure.getMessage();
        }
        return false;
    }

    @Override public void onClose() { minecraft.gui.setScreen(parent); }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g) {
        int x = left(), y = top();
        g.text(font, "Server name", x, y - 11, theme().text, false);
        g.text(font, "Server address", x, y + 27, theme().text, false);
        g.text(font, original != null && original.pinned() ? "Network remembered" : "Confirm trust on first connection.", x, y + 71, theme().muted, false);
        if (error != null) g.text(font, font.plainSubstrByWidth(error, 258), x, y + 92, ERROR, false);
        super.extractRenderState(g);
    }
}
