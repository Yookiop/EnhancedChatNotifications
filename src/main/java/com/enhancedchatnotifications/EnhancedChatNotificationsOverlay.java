package com.enhancedchatnotifications;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.regex.Pattern;
import javax.inject.Inject;
import net.runelite.api.Client;
import net.runelite.api.Constants;
import net.runelite.client.ui.ClientUI;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;

public class EnhancedChatNotificationsOverlay extends Overlay
{
	// Same grace period as RuneLite's own screen flash: interactions during the first two seconds are
	// ignored so the click that triggered the notification cannot dismiss it immediately.
	private static final long MINIMUM_DISPLAY_MILLIS = 2000;
	private static final int INTERACTION_IDLE_TICKS = (int) (MINIMUM_DISPLAY_MILLIS / Constants.CLIENT_TICK_LENGTH);

	// The config panel's text field cannot hold a line break reliably, so "**enter**" is used as a marker.
	// It has no angle brackets because RuneLite renders config descriptions as HTML tooltips.
	private static final Pattern LINE_BREAK = Pattern.compile("\\*\\*enter\\*\\*", Pattern.CASE_INSENSITIVE);

	private final List<OverlayEntry> entries = new CopyOnWriteArrayList<>();

	private volatile OverlayEntry preview;

	@Inject
	private Client client;

	@Inject
	private ClientUI clientUI;

	@Inject
	private EnhancedChatNotificationsOverlay()
	{
		setPosition(OverlayPosition.DYNAMIC);
		setMovable(false);
		// Draw on top of the minimap, inventory, chatbox and right-click menu instead of behind them.
		setLayer(OverlayLayer.ALWAYS_ON_TOP);
	}

	public void addEntry(int listIndex, String text, Color color, Color bgColor, int fontSize, OverlayDisplayMode mode, int durationSeconds, int offsetX, int offsetY)
	{
		entries.removeIf(e -> e.listIndex == listIndex);

		Instant addedAt = Instant.now();
		Instant expireTime;
		if (mode == OverlayDisplayMode.SOLID_UNTIL_CANCELLED)
		{
			expireTime = Instant.MAX;
		}
		else
		{
			expireTime = addedAt.plusSeconds(durationSeconds);
		}

		boolean flash = (mode == OverlayDisplayMode.FLASH_TIMED);
		boolean untilCancelled = (mode == OverlayDisplayMode.SOLID_UNTIL_CANCELLED);
		Font font = new Font(Font.SANS_SERIF, Font.BOLD, fontSize);
		entries.add(new OverlayEntry(listIndex, splitLines(text), color, bgColor, font, addedAt, expireTime, flash, untilCancelled, offsetX, offsetY,
			client.getMouseLastPressedMillis()));
	}

	void showPreview(PreviewDrag drag, String text, Color color, Color background, int size, int x, int y)
	{
		OverlayEntry sample = new OverlayEntry(0, splitLines(text), color, background,
			new Font(Font.SANS_SERIF, Font.BOLD, size), Instant.now(), Instant.MAX, false, false, x, y, 0);
		sample.drag = drag;
		preview = sample;
	}

	void clearPreview()
	{
		preview = null;
	}

	public void cancelEntry(int listIndex)
	{
		entries.removeIf(e -> e.listIndex == listIndex);
	}

	public void clearEntries()
	{
		entries.clear();
	}

	public boolean hasEntries()
	{
		return !entries.isEmpty();
	}

	@Override
	public Dimension render(Graphics2D graphics)
	{
		OverlayEntry sample = preview;
		if (entries.isEmpty() && sample == null)
		{
			return null;
		}

		Instant now = Instant.now();
		long currentMs = System.currentTimeMillis();
		entries.removeIf(e -> now.isAfter(e.expireTime) || isCancelled(e, now));

		Dimension size = new Dimension();

		for (OverlayEntry entry : entries)
		{
			// For flashing entries, skip rendering every other 500ms cycle
			if (entry.flash && (currentMs / 500) % 2 == 0)
			{
				continue;
			}

			draw(graphics, entry, size);
		}
		if (sample != null)
		{
			draw(graphics, sample, size);
		}
		return size.height == 0 ? null : size;
	}

	private void draw(Graphics2D graphics, OverlayEntry entry, Dimension size)
	{
		graphics.setFont(entry.font);
		FontMetrics fm = graphics.getFontMetrics();

		int textWidth = 0;
		for (String line : entry.lines)
		{
			textWidth = Math.max(textWidth, fm.stringWidth(line));
		}

		int lineHeight = fm.getHeight();
		int textHeight = lineHeight * entry.lines.size();
		int padding = PreviewDrag.PADDING;
		Rectangle box = new Rectangle(entry.offsetX - padding, entry.offsetY, textWidth + padding * 2, textHeight + 2);
		if (entry.drag != null)
		{
			box = entry.drag.layout(entry.offsetX, entry.offsetY, box.width, box.height,
				client.getCanvasWidth(), client.getCanvasHeight());
		}

		// Draw background
		graphics.setColor(entry.bgColor);
		graphics.fillRect(box.x, box.y, box.width, box.height);
		if (entry.drag != null)
		{
			graphics.setColor(Color.YELLOW);
			graphics.drawRect(box.x, box.y, box.width - 1, box.height - 1);
		}

		// Draw text
		graphics.setColor(entry.color);
		for (int line = 0; line < entry.lines.size(); line++)
		{
			graphics.drawString(entry.lines.get(line), box.x + padding, box.y + fm.getAscent() + line * lineHeight);
		}

		size.width = Math.max(size.width, box.x + box.width);
		size.height = Math.max(size.height, box.y + box.height);
	}

	/**
	 * Splits the configured text into the lines that are drawn. A literal {@code **enter**} is treated
	 * as a line break so multiple lines can be configured from the config panel.
	 */
	static List<String> splitLines(String text)
	{
		return Arrays.asList(LINE_BREAK.matcher(text).replaceAll("\n").split("\\R", -1));
	}

	/**
	 * Solid-until-cancelled notifications are dismissed by the first mouse movement, mouse click or key
	 * press in the client, exactly like RuneLite's own screen flash (see {@code Notifier#processFlash}).
	 */
	private boolean isCancelled(OverlayEntry entry, Instant now)
	{
		if (!entry.untilCancelled
			|| Duration.between(entry.addedAt, now).toMillis() < MINIMUM_DISPLAY_MILLIS
			|| !clientUI.isFocused())
		{
			return false;
		}

		return client.getMouseIdleTicks() < INTERACTION_IDLE_TICKS
			|| client.getKeyboardIdleTicks() < INTERACTION_IDLE_TICKS
			|| client.getMouseLastPressedMillis() > entry.mouseLastPressedMillis;
	}

	private static class OverlayEntry
	{
		PreviewDrag drag;
		final int listIndex;
		final List<String> lines;
		final Color color;
		final Color bgColor;
		final Font font;
		final Instant addedAt;
		final Instant expireTime;
		final boolean flash;
		final boolean untilCancelled;
		final int offsetX;
		final int offsetY;
		final long mouseLastPressedMillis;

		OverlayEntry(int listIndex, List<String> lines, Color color, Color bgColor, Font font, Instant addedAt, Instant expireTime, boolean flash, boolean untilCancelled, int offsetX, int offsetY, long mouseLastPressedMillis)
		{
			this.listIndex = listIndex;
			this.lines = lines;
			this.color = color;
			this.bgColor = bgColor;
			this.font = font;
			this.addedAt = addedAt;
			this.expireTime = expireTime;
			this.flash = flash;
			this.untilCancelled = untilCancelled;
			this.offsetX = offsetX;
			this.offsetY = offsetY;
			this.mouseLastPressedMillis = mouseLastPressedMillis;
		}
	}
}
