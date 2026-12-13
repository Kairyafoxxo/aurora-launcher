package dev.aurora.client.legacy;

import dev.aurora.client.common.HudEditorUi;
import dev.aurora.client.common.PauseUi;
import dev.aurora.client.common.SettingsUi;
import dev.aurora.client.common.Sprites;
import dev.aurora.client.common.TitleUi;
import dev.aurora.client.common.AuroraCore;
import net.minecraft.client.gui.screen.GameMenuScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import org.lwjgl.input.Mouse;

/** Aurora's screens for 1.8.9. */
final class LegacyScreens {
	private LegacyScreens() {
	}

	/** Base: remembers the parent screen; Esc goes back to it. */
	abstract static class AuroraScreen extends Screen {
		final Screen parent;

		AuroraScreen(Screen parent) {
			this.parent = parent;
		}

		LegacyCanvas canvas() {
			return new LegacyCanvas(this.client);
		}

		@Override
		protected void keyPressed(char character, int code) {
			if (code == 1) { // Escape
				this.client.setScreen(parent);
			}
		}
	}

	static final class Settings extends AuroraScreen {
		private final SettingsUi ui = new SettingsUi();

		Settings(Screen parent) {
			super(parent);
		}

		@Override
		protected void keyPressed(char character, int code) {
			if (ui.editing()) {
				if (code == 14) ui.backspace(); // Backspace
				else if (code == 28 || code == 156) ui.stopEditing(true); // Enter
				else if (code == 1) ui.stopEditing(false); // Escape
				else ui.typed(String.valueOf(character));
				return;
			}
			super.keyPressed(character, code);
		}

		@Override
		public void removed() {
			ui.stopEditing(true);
		}

		@Override
		public void render(int mouseX, int mouseY, float delta) {
			if (this.client.world == null) canvas().sprite(Sprites.TITLE_BACKGROUND, 0, 0, this.width, this.height);
			else this.renderBackground();
			ui.render(canvas(), this.width, this.height, mouseX, mouseY);
		}

		@Override
		protected void mouseClicked(int mouseX, int mouseY, int button) {
			if (button == 0) ui.click(mouseX, mouseY);
		}

		@Override
		public void handleMouse() {
			try {
				super.handleMouse();
			} catch (Exception e) {
				throw new RuntimeException(e);
			}
			int wheel = Mouse.getEventDWheel();
			if (wheel != 0) ui.scroll(wheel > 0 ? 1 : -1);
		}
	}

	static final class HudEditor extends AuroraScreen {
		private final HudEditorUi ui = new HudEditorUi();
		private final LegacyState state;

		HudEditor(Screen parent, LegacyState state) {
			super(parent);
			this.state = state;
		}

		@Override
		public void render(int mouseX, int mouseY, float delta) {
			lastMouseX = mouseX;
			lastMouseY = mouseY;
			ui.render(canvas(), state, this.width, this.height, mouseX, mouseY);
		}

		@Override
		protected void mouseClicked(int mouseX, int mouseY, int button) {
			ui.mouseDown(mouseX, mouseY, button);
		}

		@Override
		protected void mouseDragged(int mouseX, int mouseY, int button, long time) {
			ui.mouseDrag(mouseX, mouseY);
		}

		@Override
		protected void mouseReleased(int mouseX, int mouseY, int button) {
			ui.mouseUp();
		}

		private int lastMouseX, lastMouseY;

		@Override
		public void handleMouse() {
			try {
				super.handleMouse();
			} catch (Exception e) {
				throw new RuntimeException(e);
			}
			int wheel = Mouse.getEventDWheel();
			if (wheel != 0) ui.scroll(lastMouseX, lastMouseY, wheel > 0 ? 1 : -1);
		}

		@Override
		public boolean shouldPauseGame() {
			return false;
		}
	}

	/** The full-screen world map (M). */
	static final class WorldMap extends AuroraScreen {
		private final dev.aurora.client.common.WorldMapUi ui = new dev.aurora.client.common.WorldMapUi();
		private int lastMouseX, lastMouseY;

		WorldMap(Screen parent) {
			super(parent);
		}

		@Override
		public void render(int mouseX, int mouseY, float delta) {
			lastMouseX = mouseX;
			lastMouseY = mouseY;
			ui.render(canvas(), this.width, this.height, mouseX, mouseY);
		}

		@Override
		protected void mouseClicked(int mouseX, int mouseY, int button) {
			if (button == 0 || button == 1) ui.mouseDown(mouseX, mouseY, button, this.width, this.height);
		}

		@Override
		protected void mouseDragged(int mouseX, int mouseY, int button, long time) {
			ui.mouseDrag(mouseX, mouseY);
		}

		@Override
		protected void mouseReleased(int mouseX, int mouseY, int button) {
			ui.mouseUp();
		}

		@Override
		public void handleMouse() {
			try {
				super.handleMouse();
			} catch (Exception e) {
				throw new RuntimeException(e);
			}
			int wheel = Mouse.getEventDWheel();
			if (wheel != 0) ui.scroll(lastMouseX, lastMouseY, wheel > 0 ? 1 : -1, this.width, this.height);
		}

		@Override
		protected void keyPressed(char character, int code) {
			if (code == org.lwjgl.input.Keyboard.KEY_M) {
				this.client.setScreen(parent);
				return;
			}
			super.keyPressed(character, code);
		}

		@Override
		public void removed() {
			ui.closed();
		}

		@Override
		public boolean shouldPauseGame() {
			return false;
		}
	}

	static final class Title extends AuroraScreen {
		private final TitleUi ui = new TitleUi();

		Title() {
			super(null);
		}

		@Override
		public void render(int mouseX, int mouseY, float delta) {
			ui.render(canvas(), this.width, this.height, mouseX, mouseY, "1.8.9");
		}

		@Override
		protected void mouseClicked(int mouseX, int mouseY, int button) {
			if (button == 0) ui.click(mouseX, mouseY);
		}

		@Override
		protected void keyPressed(char character, int code) {
			// Esc does nothing on the title screen.
		}
	}

	/** The vanilla pause menu plus an Aurora button and branding. */
	static final class Pause extends GameMenuScreen {
		private static final int AURORA_BUTTON = 2026;

		@Override
		public void init() {
			super.init();
			this.buttons.add(new ButtonWidget(AURORA_BUTTON, 10, 30, 110, 20, "Aurora settings"));
		}

		@Override
		protected void buttonClicked(ButtonWidget button) {
			if (button.id == AURORA_BUTTON) {
				AuroraCore.get().host.openSettings();
				return;
			}
			try {
				super.buttonClicked(button);
			} catch (Exception e) {
				throw new RuntimeException(e);
			}
		}

		@Override
		public void render(int mouseX, int mouseY, float delta) {
			super.render(mouseX, mouseY, delta);
			PauseUi.branding(new LegacyCanvas(this.client), this.width);
		}
	}
}
