package com.enhancedchatnotifications;

import java.awt.Canvas;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.List;
import org.junit.Test;

import static java.awt.event.MouseEvent.*;
import static org.junit.Assert.*;

public class PreviewDragTest
{
	private final Canvas canvas = new Canvas();
	private final List<Point> saves = new ArrayList<>();
	private final PreviewDrag drag = new PreviewDrag((x, y) -> saves.add(new Point(x, y)));

	private MouseEvent mouse(int id, int x, int y, int modifiers)
	{
		return new MouseEvent(canvas, id, 0, modifiers, x, y, 1, false,
			id == MOUSE_DRAGGED ? NOBUTTON : BUTTON1);
	}

	@Test
	public void onlyAltPressInsideVisiblePreviewStartsDrag()
	{
		assertFalse(drag.mousePressed(mouse(MOUSE_PRESSED, 12, 22, ALT_DOWN_MASK)).isConsumed());
		drag.layout(14, 20, 80, 25, 765, 503);
		assertFalse(drag.mousePressed(mouse(MOUSE_PRESSED, 12, 22, 0)).isConsumed());
		assertFalse(drag.mousePressed(mouse(MOUSE_PRESSED, 9, 22, ALT_DOWN_MASK)).isConsumed());
		assertFalse(drag.mouseDragged(mouse(MOUSE_DRAGGED, 23, 45, 0)).isConsumed());
		assertFalse(drag.mouseReleased(mouse(MOUSE_RELEASED, 23, 45, 0)).isConsumed());
		assertTrue(saves.isEmpty());
	}

	@Test
	public void preservesGrabOffsetAndSavesOnlyOnRelease()
	{
		drag.layout(14, 20, 80, 25, 765, 503);
		assertTrue(drag.mousePressed(mouse(MOUSE_PRESSED, 12, 22, ALT_DOWN_MASK)).isConsumed());
		assertTrue(drag.mouseDragged(mouse(MOUSE_DRAGGED, 102, 52, 0)).isConsumed());
		assertEquals(new Rectangle(100, 50, 80, 25), drag.layout(14, 20, 80, 25, 765, 503));
		assertTrue(saves.isEmpty());
		assertTrue(drag.mouseReleased(mouse(MOUSE_RELEASED, 102, 52, 0)).isConsumed());
		assertEquals(List.of(new Point(104, 50)), saves);
	}

	@Test
	public void clampsAndCancelsWhenSwitchingLists()
	{
		assertEquals(new Rectangle(0, 0, 80, 25), drag.layout(0, 0, 80, 25, 765, 503));
		drag.mousePressed(mouse(MOUSE_PRESSED, 5, 5, ALT_DOWN_MASK));
		drag.mouseDragged(mouse(MOUSE_DRAGGED, 900, 600, 0));
		assertEquals(new Rectangle(685, 478, 80, 25), drag.layout(0, 0, 80, 25, 765, 503));
		drag.reset();
		drag.mouseReleased(mouse(MOUSE_RELEASED, 900, 600, 0));
		assertTrue(saves.isEmpty());
	}

	@Test
	public void sharedCoordinatesDoNotOverwriteIndividualLists()
	{
		assertEquals("overlayX5", EnhancedChatNotificationsPlugin.positionKey(false, "X", 5));
		assertEquals("overlayY6", EnhancedChatNotificationsPlugin.positionKey(false, "Y", 6));
		assertEquals("sharedX", EnhancedChatNotificationsPlugin.positionKey(true, "X", 5));
		assertEquals("sharedX", EnhancedChatNotificationsPlugin.positionKey(true, "X", 6));
		assertEquals("sharedY", EnhancedChatNotificationsPlugin.positionKey(true, "Y", 25));
	}
}
