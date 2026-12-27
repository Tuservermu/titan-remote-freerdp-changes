/*
   Android Session view

   Copyright 2013 Thincast Technologies GmbH, Author: Martin Fleisz

   This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
   If a copy of the MPL was not distributed with this file, You can obtain one at
   http://mozilla.org/MPL/2.0/.
*/

package com.freerdp.freerdpcore.presentation;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Point;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.BitmapDrawable;
import android.text.InputType;
import android.util.AttributeSet;
import android.view.HapticFeedbackConstants;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.inputmethod.BaseInputConnection;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;

import androidx.annotation.NonNull;

import com.freerdp.freerdpcore.application.SessionState;
import com.freerdp.freerdpcore.utils.TouchGestures;

import java.util.Stack;

public class SessionView extends View
{
	public static final int MOUSE_INPUT_MODE_CLASSIC = 0;
	public static final int MOUSE_INPUT_MODE_MODERN = 1;
	public static final float MAX_SCALE_FACTOR = 5.0f;
	public static final float MIN_SCALE_FACTOR = 0.25f;
	private static final int DEFAULT_LONG_PRESS_TIMEOUT_MS = 500;
	private static final float SCALE_FACTOR_DELTA = 0.0001f;
	private int width;
	private int height;
	private BitmapDrawable surface;
	private Stack<Rect> invalidRegions;
	private int touchPointerPaddingWidth = 0;
	private int touchPointerPaddingHeight = 0;
	private SessionViewListener sessionViewListener = null;
	// helpers for scaling gesture handling
	private float scaleFactor = 1.0f;
	private Matrix scaleMatrix;
	private Matrix invScaleMatrix;
	private RectF invalidRegionF;
	private float minScaleFactor = MIN_SCALE_FACTOR;
	private TouchGestures touchGestures;
	private int pressedMouseButtons = 0;
	private SessionState currentSession;
	private int mouseInputMode = MOUSE_INPUT_MODE_CLASSIC;
	private HoldRingView holdRing;

	public SessionView(Context context)
	{
		super(context);
		initSessionView(context);
	}

	public SessionView(Context context, AttributeSet attrs)
	{
		super(context, attrs);
		initSessionView(context);
	}

	public SessionView(Context context, AttributeSet attrs, int defStyle)
	{
		super(context, attrs, defStyle);
		initSessionView(context);
	}

	private void initSessionView(Context context)
	{
		invalidRegions = new Stack<>();
		touchGestures = new TouchGestures(this, new SessionGestureListener());
		touchGestures.configure(true, DEFAULT_LONG_PRESS_TIMEOUT_MS);

		scaleFactor = 1.0f;
		scaleMatrix = new Matrix();
		invScaleMatrix = new Matrix();
		invalidRegionF = new RectF();

		setSystemUiVisibility(View.SYSTEM_UI_FLAG_HIDE_NAVIGATION |
		                      View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
		setFocusable(true);
		setFocusableInTouchMode(true);
	}

	/* External Mouse Hover */
	@Override public boolean onHoverEvent(MotionEvent event)
	{
		if (currentSession != null && event.getActionMasked() == MotionEvent.ACTION_HOVER_MOVE)
		{
			final Point point = mapLocalPoint(event.getX(), event.getY());
			sessionViewListener.onSessionViewMouse(point.x, point.y, 0, 0);
		}
		// Return true to indicate that you've handled the event
		return true;
	}

	// a real mouse connected to the phone: its buttons go straight to the remote desktop
	private void handleMouseEvent(MotionEvent event)
	{
		int buttons;
		switch (event.getActionMasked())
		{
			case MotionEvent.ACTION_DOWN:
				requestFocus();
				// the scroll view must not take over a drag made with the mouse
				getParent().requestDisallowInterceptTouchEvent(true);
				buttons = event.getButtonState();
				if (buttons == 0)
					buttons = MotionEvent.BUTTON_PRIMARY;
				break;
			case MotionEvent.ACTION_MOVE:
				buttons = (event.getButtonState() != 0) ? event.getButtonState()
				                                       : pressedMouseButtons;
				break;
			case MotionEvent.ACTION_UP:
			case MotionEvent.ACTION_CANCEL:
				buttons = 0;
				break;
			default:
				return;
		}
		final int down = buttons & ~pressedMouseButtons;
		final int up = pressedMouseButtons & ~buttons;
		pressedMouseButtons = buttons;
		final Point point = mapLocalPoint(event.getX(), event.getY());
		sessionViewListener.onSessionViewMouse(point.x, point.y, down, up);
	}

	public void clearSession()
	{
		touchGestures.cancel();
		currentSession = null;
	}

	public void setSessionViewListener(SessionViewListener sessionViewListener)
	{
		this.sessionViewListener = sessionViewListener;
	}

	/** Shows around the finger when a hold has turned into a drag; used in modern mode only. */
	public void setHoldRing(HoldRingView holdRing)
	{
		this.holdRing = holdRing;
	}

	public void setMouseInputMode(int mode, int longPressTimeoutMs)
	{
		mouseInputMode =
		    (mode == MOUSE_INPUT_MODE_MODERN) ? MOUSE_INPUT_MODE_MODERN : MOUSE_INPUT_MODE_CLASSIC;
		final int timeout =
		    (longPressTimeoutMs > 0) ? longPressTimeoutMs : DEFAULT_LONG_PRESS_TIMEOUT_MS;
		touchGestures.configure(mouseInputMode == MOUSE_INPUT_MODE_CLASSIC, timeout);
	}

	// position inside this view => position on the remote desktop
	private Point mapLocalPoint(float x, float y)
	{
		float[] coordinates = { x, y };
		invScaleMatrix.mapPoints(coordinates);
		return new Point((int)Math.floor(coordinates[0]), (int)Math.floor(coordinates[1]));
	}

	// position on the phone's screen => position on the remote desktop
	private Point mapScreenPoint(float x, float y)
	{
		final int[] location = new int[2];
		getLocationOnScreen(location);
		return mapLocalPoint(x - location[0], y - location[1]);
	}

	public void addInvalidRegion(Rect invalidRegion)
	{
		// correctly transform invalid region depending on current scaling
		invalidRegionF.set(invalidRegion);
		scaleMatrix.mapRect(invalidRegionF);
		invalidRegionF.roundOut(invalidRegion);

		invalidRegions.add(invalidRegion);
	}

	public void invalidateRegion()
	{
		invalidate(invalidRegions.pop());
	}

	public void onSurfaceChange(SessionState session)
	{
		surface = session.getSurface();
		Bitmap bitmap = surface.getBitmap();
		width = bitmap.getWidth();
		height = bitmap.getHeight();
		surface.setBounds(0, 0, width, height);

		updateMatrices();
		requestLayout();
		currentSession = session;
	}

	public float getZoom()
	{
		return scaleFactor;
	}

	public void setZoom(float factor)
	{
		// calc scale matrix and inverse scale matrix (to correctly transform the view and moues
		// coordinates)
		scaleFactor = factor;
		updateMatrices();

		// update layout
		requestLayout();
		invalidate();
	}

	private void updateMatrices()
	{
		scaleMatrix.setScale(scaleFactor, scaleFactor);
		scaleMatrix.postTranslate(getContentOffsetX(scaleFactor), getContentOffsetY(scaleFactor));
		scaleMatrix.invert(invScaleMatrix);
	}

	// A desktop smaller than the visible area is shown in the middle of it.
	private static int centerOffset(int available, int padding, float content)
	{
		return Math.max(0, (int)((available - padding - content) / 2.0f));
	}

	public int getContentOffsetX(float zoom)
	{
		final View parent = (View)getParent();
		return (parent == null)
		    ? 0
		    : centerOffset(parent.getWidth(), touchPointerPaddingWidth, width * zoom);
	}

	public int getContentOffsetY(float zoom)
	{
		final View parent = (View)getParent();
		return (parent == null)
		    ? 0
		    : centerOffset(parent.getHeight(), touchPointerPaddingHeight, height * zoom);
	}

	/** The smallest useful zoom is the one that shows the whole desktop. */
	public void setMinZoom(float factor)
	{
		minScaleFactor = Math.max(MIN_SCALE_FACTOR, Math.min(factor, MAX_SCALE_FACTOR));
	}

	public float getMinZoom()
	{
		return minScaleFactor;
	}

	public boolean isAtMaxZoom()
	{
		return (scaleFactor > (MAX_SCALE_FACTOR - SCALE_FACTOR_DELTA));
	}

	public boolean isAtMinZoom()
	{
		return (scaleFactor < (minScaleFactor + SCALE_FACTOR_DELTA));
	}

	public void setTouchPointerPadding(int width, int height)
	{
		touchPointerPaddingWidth = width;
		touchPointerPaddingHeight = height;
		requestLayout();
	}

	public int getTouchPointerPaddingWidth()
	{
		return touchPointerPaddingWidth;
	}

	public int getTouchPointerPaddingHeight()
	{
		return touchPointerPaddingHeight;
	}

	@Override public void onMeasure(int widthMeasureSpec, int heightMeasureSpec)
	{
		// fill at least the visible area, whose size comes as a hint from the scroll view
		this.setMeasuredDimension(Math.max((int)(width * scaleFactor) + touchPointerPaddingWidth,
		                                   MeasureSpec.getSize(widthMeasureSpec)),
		                          Math.max((int)(height * scaleFactor) + touchPointerPaddingHeight,
		                                   MeasureSpec.getSize(heightMeasureSpec)));
	}

	@Override protected void onLayout(boolean changed, int left, int top, int right, int bottom)
	{
		super.onLayout(changed, left, top, right, bottom);
		updateMatrices();
	}

	@Override protected void onDetachedFromWindow()
	{
		touchGestures.cancel();
		super.onDetachedFromWindow();
	}

	@Override public void onDraw(@NonNull Canvas canvas)
	{
		super.onDraw(canvas);

		canvas.save();
		canvas.concat(scaleMatrix);
		canvas.drawColor(Color.BLACK);
		if (surface != null)
		{
			surface.draw(canvas);
		}
		canvas.restore();
	}

	// dirty hack: we call back to our activity and call onBackPressed as this doesn't reach us when
	// the soft keyboard is shown ...
	@Override public boolean dispatchKeyEventPreIme(KeyEvent event)
	{
		if (event.getKeyCode() == KeyEvent.KEYCODE_BACK &&
		    event.getAction() == KeyEvent.ACTION_DOWN)
			((SessionActivity)this.getContext()).onBackPressed();
		return super.dispatchKeyEventPreIme(event);
	}

	@Override public boolean onTouchEvent(MotionEvent event)
	{
		if (currentSession == null)
			return true;
		if (event.getToolType(0) == MotionEvent.TOOL_TYPE_MOUSE)
			handleMouseEvent(event);
		else
			touchGestures.onTouchEvent(event);
		return true;
	}

	/** Positions are pixels of the remote desktop, distances (dx, dy) are pixels of the phone. */
	public interface SessionViewListener {
		void onSessionViewBeginTouch();

		void onSessionViewEndTouch();

		void onSessionViewSingleTap(int x, int y);

		void onSessionViewDoubleTap(int x, int y);

		void onSessionViewHold(int x, int y);

		void onSessionViewRightClick(int x, int y);

		void onSessionViewDragStart(int x, int y);

		void onSessionViewDragMove(int x, int y, float dx, float dy);

		void onSessionViewDragEnd(int x, int y);

		boolean onSessionViewSwipeStart(int x, int y);

		void onSessionViewSwipe(float dx, float dy);

		void onSessionViewScrollStart(int x, int y);

		void onSessionViewScroll(float dx, float dy);

		// here the focus is a position on the phone's screen
		void onSessionViewPinch(float focusX, float focusY, float scale, float dx, float dy);

		void onSessionViewPinchEnd();

		// the buttons are MotionEvent.BUTTON_* bits
		void onSessionViewMouse(int x, int y, int buttonsDown, int buttonsUp);
	}

	private class SessionGestureListener implements TouchGestures.Listener
	{
		@Override public void onTouchBegin()
		{
			sessionViewListener.onSessionViewBeginTouch();
		}

		@Override public void onTouchEnd()
		{
			sessionViewListener.onSessionViewEndTouch();
		}

		@Override public void onTap(float x, float y)
		{
			final Point point = mapScreenPoint(x, y);
			sessionViewListener.onSessionViewSingleTap(point.x, point.y);
		}

		@Override public void onDoubleTap(float x, float y)
		{
			final Point point = mapScreenPoint(x, y);
			sessionViewListener.onSessionViewDoubleTap(point.x, point.y);
		}

		@Override public void onHoldPending(float x, float y, int timeoutMs)
		{
			if (holdRing != null && mouseInputMode == MOUSE_INPUT_MODE_MODERN)
				holdRing.start(x, y, timeoutMs);
		}

		@Override public void onHoldEnded()
		{
			if (holdRing != null)
				holdRing.hide();
		}

		@Override public void onHold(float x, float y)
		{
			if (holdRing != null)
				holdRing.close();
			performHapticFeedback(HapticFeedbackConstants.LONG_PRESS,
			                      HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING);
			final Point point = mapScreenPoint(x, y);
			sessionViewListener.onSessionViewHold(point.x, point.y);
		}

		@Override public void onHoldReleased(float x, float y)
		{
			final Point point = mapScreenPoint(x, y);
			sessionViewListener.onSessionViewRightClick(point.x, point.y);
		}

		@Override public void onDragStart(float x, float y)
		{
			final Point point = mapScreenPoint(x, y);
			sessionViewListener.onSessionViewDragStart(point.x, point.y);
		}

		@Override public void onDragMove(float x, float y, float dx, float dy)
		{
			if (holdRing != null)
				holdRing.moveTo(x, y);
			final Point point = mapScreenPoint(x, y);
			sessionViewListener.onSessionViewDragMove(point.x, point.y, dx, dy);
		}

		@Override public void onDragEnd(float x, float y)
		{
			final Point point = mapScreenPoint(x, y);
			sessionViewListener.onSessionViewDragEnd(point.x, point.y);
		}

		@Override public boolean onSwipeStart(float x, float y)
		{
			final Point point = mapScreenPoint(x, y);
			return sessionViewListener.onSessionViewSwipeStart(point.x, point.y);
		}

		@Override public void onSwipe(float dx, float dy)
		{
			sessionViewListener.onSessionViewSwipe(dx, dy);
		}

		@Override public void onTwoFingerTap(float x, float y)
		{
			final Point point = mapScreenPoint(x, y);
			sessionViewListener.onSessionViewRightClick(point.x, point.y);
		}

		@Override public void onTwoFingerScrollStart(float x, float y)
		{
			final Point point = mapScreenPoint(x, y);
			sessionViewListener.onSessionViewScrollStart(point.x, point.y);
		}

		@Override public void onTwoFingerScroll(float dx, float dy)
		{
			sessionViewListener.onSessionViewScroll(dx, dy);
		}

		@Override public void onPinch(float x, float y, float scale, float dx, float dy)
		{
			sessionViewListener.onSessionViewPinch(x, y, scale, dx, dy);
		}

		@Override public void onPinchEnd()
		{
			sessionViewListener.onSessionViewPinchEnd();
		}
	}

	@Override public InputConnection onCreateInputConnection(EditorInfo outAttrs)
	{
		super.onCreateInputConnection(outAttrs);
		// Disable IME composition/autocorrect buffering so characters are sent immediately.
		outAttrs.inputType =
		    InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD |
		    InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS;
		outAttrs.imeOptions = EditorInfo.IME_ACTION_NONE | EditorInfo.IME_FLAG_NO_EXTRACT_UI |
		                      EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING;
		return new BaseInputConnection(this, true) {
			private String composingText = "";

			private void sendChars(CharSequence text)
			{
				if (text == null || text.length() == 0)
					return;
				if (!(getContext() instanceof SessionActivity))
					return;
				SessionActivity activity = (SessionActivity)getContext();
				for (int i = 0; i < text.length(); i++)
				{
					activity.processUnicodeKey(text.charAt(i));
				}
			}

			private void sendBackspace(int count)
			{
				if (count <= 0)
					return;
				if (!(getContext() instanceof SessionActivity))
					return;
				SessionActivity activity = (SessionActivity)getContext();
				for (int i = 0; i < count; i++)
				{
					activity.processUnicodeKey('\b');
				}
			}

			private int commonPrefixLength(String a, String b)
			{
				int len = Math.min(a.length(), b.length());
				int i = 0;
				while (i < len && a.charAt(i) == b.charAt(i))
					i++;
				// an emoji is two chars: never keep only its first half
				return i > 0 && Character.isHighSurrogate(a.charAt(i - 1)) ? i - 1 : i;
			}

			// Windows deletes a whole emoji with one Backspace
			private int characters(CharSequence text)
			{
				return text == null ? 0 : Character.codePointCount(text, 0, text.length());
			}

			@Override public boolean setComposingText(CharSequence text, int newCursorPosition)
			{
				String next = (text == null) ? "" : text.toString();
				int prefix = commonPrefixLength(composingText, next);
				sendBackspace(characters(composingText.substring(prefix)));
				sendChars(next.substring(prefix));
				composingText = next;
				super.setComposingText(text, newCursorPosition);
				return true;
			}

			@Override public boolean commitText(CharSequence text, int newCursorPosition)
			{
				String committed = (text == null) ? "" : text.toString();
				if (!composingText.isEmpty())
				{
					if (committed.startsWith(composingText))
					{
						sendChars(committed.substring(composingText.length()));
					}
					else
					{
						sendBackspace(characters(composingText));
						sendChars(committed);
					}
				}
				else
				{
					sendChars(committed);
				}
				composingText = "";
				super.commitText(text, newCursorPosition);
				return true;
			}

			@Override public boolean finishComposingText()
			{
				composingText = "";
				super.finishComposingText();
				return true;
			}

			@Override public boolean deleteSurroundingText(int beforeLength, int afterLength)
			{
				final CharSequence before = getTextBeforeCursor(beforeLength, 0);
				final int halves = before == null ? 0 : before.length() - characters(before);
				sendBackspace(beforeLength - halves);
				super.deleteSurroundingText(beforeLength, afterLength);
				return true;
			}

			@Override public boolean sendKeyEvent(KeyEvent event)
			{
				if (event == null || event.getAction() != KeyEvent.ACTION_DOWN)
					return true;
				if (!(getContext() instanceof SessionActivity))
					return true;
				SessionActivity activity = (SessionActivity)getContext();
				if (event.getKeyCode() == KeyEvent.KEYCODE_DEL)
				{
					activity.processUnicodeKey('\b');
					return true;
				}
				if (event.getKeyCode() == KeyEvent.KEYCODE_ENTER)
				{
					activity.processUnicodeKey('\n');
					return true;
				}
				int unicode = event.getUnicodeChar();
				if (unicode != 0)
					activity.processUnicodeKey(unicode);
				return true;
			}
		};
	}

	@Override public boolean onCheckIsTextEditor()
	{
		return true;
	}
}
