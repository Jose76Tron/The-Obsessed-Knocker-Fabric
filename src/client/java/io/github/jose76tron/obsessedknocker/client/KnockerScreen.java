package io.github.jose76tron.obsessedknocker.client;

import io.github.jose76tron.obsessedknocker.network.MenuSelectPayload;
import io.github.jose76tron.obsessedknocker.network.OpenMenuPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Java equivalent of the Bedrock ActionFormData forms used by the addon:
 * a dark screen with a title, a body and a vertical list of buttons.
 */
public class KnockerScreen extends Screen {
	private final String body;
	private final List<String> labels;
	private final List<String> bodyLines;
	private List<String> wrappedBody = new ArrayList<>();
	private final List<Button> buttons = new ArrayList<>();

	public KnockerScreen(OpenMenuPayload payload) {
		super(Component.literal(payload.title()));
		this.body = payload.body();
		this.labels = payload.buttons();
		this.bodyLines = List.of(this.body.split("\n", -1));
	}

	@Override
	protected void init() {
		this.buttons.clear();
		this.wrappedBody = wrapBody();
		int count = labels.size();
		if (count == 0) {
			return;
		}
		int columns = count > 10 && this.width >= 340 ? 2 : 1;
		int rows = (count + columns - 1) / columns;
		int buttonHeight = count > 14 ? 15 : 20;
		int gap = count > 14 ? 1 : 3;
		int contentHeight = rows * (buttonHeight + gap) - gap;

		int columnWidth;
		if (columns == 2) {
			columnWidth = Math.min(176, (this.width - 24 - 6) / 2);
		} else {
			columnWidth = Math.min(260, this.width - 24);
		}
		int totalWidth = columns * columnWidth + (columns - 1) * 6;
		int startX = (this.width - totalWidth) / 2;

		int header = 24 + this.wrappedBody.size() * 9 + 6;
		int startY = Math.max(header, (this.height - contentHeight) / 2 + 6);
		if (startY + contentHeight > this.height - 4) {
			startY = Math.max(header, this.height - 4 - contentHeight);
		}

		for (int i = 0; i < count; i++) {
			int row = i / columns;
			int col = i % columns;
			int x = startX + col * (columnWidth + 6);
			int y = startY + row * (buttonHeight + gap);
			final int index = i;
			String label = labels.get(i).replace("\n", " ");
			Button button = Button.builder(Component.literal(label), b -> select(index))
					.bounds(x, y, columnWidth, buttonHeight)
					.build();
			this.buttons.add(button);
			this.addRenderableWidget(button);
		}
	}

	private List<String> wrapBody() {
		int maxWidth = Math.max(80, this.width - 24);
		List<String> result = new ArrayList<>();
		for (String rawLine : this.bodyLines) {
			if (rawLine.isEmpty()) {
				result.add("");
				continue;
			}
			String current = "";
			for (String word : rawLine.split(" ")) {
				String candidate = current.isEmpty() ? word : current + " " + word;
				if (this.font.width(candidate) <= maxWidth) {
					current = candidate;
				} else {
					if (!current.isEmpty()) {
						result.add(current);
						current = "";
					}
					if (this.font.width(word) > maxWidth) {
						// Very long single word: hard split by characters.
						StringBuilder piece = new StringBuilder();
						for (int i = 0; i < word.length(); i++) {
							char c = word.charAt(i);
							if (this.font.width(piece.toString() + c) > maxWidth && piece.length() > 0) {
								result.add(piece.toString());
								piece.setLength(0);
							}
							piece.append(c);
						}
						current = piece.toString();
					} else {
						current = word;
					}
				}
			}
			if (!current.isEmpty()) {
				result.add(current);
			}
		}
		return result;
	}

	private void select(int index) {
		ClientPlayNetworking.send(new MenuSelectPayload(index));
		if (this.minecraft != null) {
			this.minecraft.setScreenAndShow(null);
		}
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics) {
		super.extractBackground(graphics);
		graphics.fill(0, 0, this.width, this.height, 0x88000000);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics) {
		graphics.centeredText(this.font, this.title, this.width / 2, 10, 0xFFFFFFFF);
		int y = 23;
		for (String line : this.wrappedBody) {
			if (!line.isEmpty()) {
				graphics.centeredText(this.font, Component.literal(line), this.width / 2, y, 0xFFDDDDDD);
			}
			y += 9;
		}
		super.extractRenderState(graphics);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
