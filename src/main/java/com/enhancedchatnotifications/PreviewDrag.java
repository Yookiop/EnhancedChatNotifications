package com.enhancedchatnotifications;

import java.awt.Point;
import java.awt.Rectangle;
import java.awt.event.MouseEvent;
import java.util.function.BiConsumer;
import net.runelite.client.input.MouseAdapter;

/** MouseManager supplies canvas coordinates, including in stretched mode. */
final class PreviewDrag extends MouseAdapter
{
	static final int PADDING = 4;
	private final BiConsumer<Integer, Integer> save;
	private Rectangle bounds;
	private Point position;
	private Point grab;
	private int maxX;
	private int maxY;

	PreviewDrag(BiConsumer<Integer, Integer> save)
	{
		this.save = save;
	}

	synchronized void reset()
	{
		bounds = null;
		position = null;
		grab = null;
	}

	synchronized Rectangle layout(int x, int y, int width, int height, int canvasWidth, int canvasHeight)
	{
		maxX = Math.max(0, canvasWidth - width);
		maxY = Math.max(0, canvasHeight - height);
		Point current = position;
		Rectangle box = new Rectangle(clamp(current == null ? x - PADDING : current.x, maxX),
			clamp(current == null ? y : current.y, maxY), width, height);
		bounds = box;
		return box;
	}

	private static int clamp(int value, int max)
	{
		return Math.max(0, Math.min(value, max));
	}

	@Override
	public synchronized MouseEvent mousePressed(MouseEvent event)
	{
		if (event.getButton() != MouseEvent.BUTTON1)
		{
			return event;
		}
		grab = null;
		position = null;
		Rectangle box = bounds;
		if (event.isAltDown() && box != null && box.contains(event.getPoint()))
		{
			grab = new Point(event.getX() - box.x, event.getY() - box.y);
			event.consume();
		}
		return event;
	}

	@Override
	public synchronized MouseEvent mouseDragged(MouseEvent event)
	{
		if (grab != null)
		{
			position = new Point(clamp(event.getX() - grab.x, maxX), clamp(event.getY() - grab.y, maxY));
			event.consume();
		}
		return event;
	}

	@Override
	public synchronized MouseEvent mouseReleased(MouseEvent event)
	{
		if (grab != null && event.getButton() == MouseEvent.BUTTON1)
		{
			event.consume();
			grab = null;
			Point end = position;
			position = null;
			if (end != null)
			{
				save.accept(end.x + PADDING, end.y);
			}
		}
		return event;
	}
}
