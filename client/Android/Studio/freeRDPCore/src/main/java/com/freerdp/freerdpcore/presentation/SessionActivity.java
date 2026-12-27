/*
   Android Session Activity

   Copyright 2013 Thincast Technologies GmbH, Author: Martin Fleisz

   This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
   If a copy of the MPL was not distributed with this file, You can obtain one at
   http://mozilla.org/MPL/2.0/.
 */

package com.freerdp.freerdpcore.presentation;

import android.app.AlertDialog;
import android.app.Dialog;
import android.app.ProgressDialog;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Bitmap.Config;
import android.content.pm.ActivityInfo;
import android.graphics.Point;
import android.graphics.Rect;
import android.graphics.drawable.BitmapDrawable;
import android.inputmethodservice.Keyboard;
import android.inputmethodservice.KeyboardView;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Message;
import android.os.SystemClock;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.OnApplyWindowInsetsListener;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import android.util.Log;
import android.view.KeyEvent;
import android.view.Menu;
import android.view.MenuItem;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewTreeObserver.OnGlobalLayoutListener;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.Toast;
import android.widget.ZoomControls;

import com.freerdp.freerdpcore.R;
import com.freerdp.freerdpcore.application.GlobalApp;
import com.freerdp.freerdpcore.application.SessionState;
import com.freerdp.freerdpcore.domain.BookmarkBase;
import com.freerdp.freerdpcore.domain.ConnectionReference;
import com.freerdp.freerdpcore.domain.ManualBookmark;
import com.freerdp.freerdpcore.services.LibFreeRDP;
import com.freerdp.freerdpcore.utils.ClipboardManagerProxy;
import com.freerdp.freerdpcore.utils.KeyboardMapper;
import com.freerdp.freerdpcore.utils.Mouse;

import java.util.List;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicBoolean;

public class SessionActivity extends AppCompatActivity
    implements LibFreeRDP.UIEventListener, KeyboardView.OnKeyboardActionListener,
               ScrollView2D.ScrollView2DListener, KeyboardMapper.KeyProcessingListener,
               SessionView.SessionViewListener, TouchPointerView.TouchPointerListener,
               SessionMenu.Listener, AutoKeyboard.Host,
               ClipboardManagerProxy.OnClipboardChangedListener
{
	public static final String EXTRA_ERROR_TEXT = "com.freerdp.freerdpcore.EXTRA_ERROR_TEXT";
	public static final String EXTRA_OPEN_MULTI_SESSION =
	    "com.freerdp.freerdpcore.EXTRA_OPEN_MULTI_SESSION";
	public static final String EXTRA_MOUSE_INPUT_MODE =
	    "com.freerdp.freerdpcore.EXTRA_MOUSE_INPUT_MODE";
	public static final String EXTRA_AUTO_KEYBOARD =
	    "com.freerdp.freerdpcore.EXTRA_AUTO_KEYBOARD";
	// what the user calls this computer, shown in the menu
	public static final String EXTRA_SESSION_NAME = "com.freerdp.freerdpcore.EXTRA_SESSION_NAME";
	public static final String EXTRA_KEEP_SCREEN_ON =
	    "com.freerdp.freerdpcore.EXTRA_KEEP_SCREEN_ON";
	public static final String PARAM_CONNECTION_REFERENCE = "conRef";
	public static final String PARAM_INSTANCE = "instance";
	public static final String MOUSE_INPUT_MODE_CLASSIC = "classic";
	public static final String MOUSE_INPUT_MODE_MODERN = "modern";
	private static final float ZOOMING_STEP = 0.5f;
	private static final int ZOOMCONTROLS_AUTOHIDE_TIMEOUT = 4000;
	// shorter than this, slow taps and scrolling would be taken for a hold
	private static final int MODERN_MODE_LONG_PRESS_TIMEOUT_MS = 350;
	// longer, because on a touchpad the finger often rests before it moves
	private static final int CLASSIC_MODE_LONG_PRESS_TIMEOUT_MS = 700;
	// timeout between subsequent scrolling requests when the touch-pointer is
	// at the edge of the session view
	private static final int SCROLLING_TIMEOUT = 50;
	private static final int SCROLLING_DISTANCE = 20;
	private static final String TAG = "FreeRDP.SessionActivity";
	private static final float TOUCHPAD_SENSITIVITY = 1.35f;
	// how much further the cursor goes when the finger moves fast (finger speed in dp per ms)
	private static final float TOUCHPAD_ACCELERATION = 0.7f;
	private static final float TOUCHPAD_MIN_GAIN = 0.85f;
	private static final float TOUCHPAD_MAX_GAIN = 2.4f;
	private static final int WHEEL_NOTCH = 120;
	// finger movement for one notch of the wheel, about three lines of text
	private static final float WHEEL_STEP_DP = 40.0f;
	private static final int WHEEL_AXIS_UNDECIDED = 0;
	private static final int WHEEL_AXIS_VERTICAL = 1;
	private static final int WHEEL_AXIS_HORIZONTAL = 2;
	// touches this far outside the desktop (in remote pixels) still count as its edge
	private static final int DESKTOP_EDGE_TOLERANCE = 24;
	private static final int REMOTE_RESIZE_MIN_SIDE = 320;
	private static final int REMOTE_RESIZE_DELAY_MS = 250;
	private static final boolean ENABLE_REMOTE_RESIZE = false;
	private static final boolean BUTTON_ONLY_ROTATION_MODE = true;
	// Some servers drop the transport when receiving monitor-layout updates mid-session.
	// Keep manual rotation button local-only to avoid forced disconnects.
	private static final boolean ENABLE_MANUAL_REMOTE_RESIZE = false;
	// mouse moves are sent at most this often; the last position is always sent
	private static final int MOVE_EVENT_INTERVAL_MS = 12;
	// where the tip is in mouse_pointer_arrow.xml, as a part of the picture's size
	private static final float ARROW_TIP_X = 2.5f / 24.0f;
	private static final float ARROW_TIP_Y = 1.5f / 24.0f;
	private static final String HINTS_PREFERENCES = "session_hints";
	private static final String HINT_MODERN_HOLD_SEEN = "modern_hold_seen";
	private static final int VK_LSHIFT = 0xA0;
	private static final int VK_RETURN = 0x0D;
	private Bitmap bitmap;
	private SessionState session;
	private SessionView sessionView;
	private View mouseCursorView;
	private TouchPointerView touchPointerView;
	private ProgressDialog progressDialog;
	private KeyboardView keyboardView;
	private KeyboardView modifiersKeyboardView;
	private ZoomControls zoomControls;
	private KeyboardMapper keyboardMapper;

	private Keyboard specialkeysKeyboard;
	private Keyboard numpadKeyboard;
	private Keyboard cursorKeyboard;
	private Keyboard modifiersKeyboard;
	private int keyboardsWidth;

	private AlertDialog dlgUserCredentials;
	private View userCredView;

	private UIHandler uiHandler;
	private final Handler toolCommandHandler = new Handler();

	private int screen_width;
	private int screen_height;
	private float touchpadCursorX = -1.0f;
	private float touchpadCursorY = -1.0f;
	private boolean touchpadCursorInitialized = false;
	private int lastRemoteResizeWidth = -1;
	private int lastRemoteResizeHeight = -1;

	private boolean connectCancelledByUser = false;
	private boolean sessionRunning = false;
	private boolean onScreen = false;
	private boolean connectionActive = false;

	private LibFreeRDPBroadcastReceiver libFreeRDPBroadcastReceiver;
	private ScrollView2D scrollView;
	// keyboard visibility flags
	private boolean sysKeyboardVisible = false;
	private boolean extKeyboardVisible = false;
	// part of the session screen covered by the Android keyboard, in pixels
	private int coveredByKeyboard = 0;
	private boolean touchpadLeftButtonDown = false;
	private long lastMoveEventTime = 0;
	private long lastTouchpadMoveTime = 0;
	private boolean swipePansView = false;
	private float panRestX = 0.0f;
	private float panRestY = 0.0f;
	private int wheelAxis = WHEEL_AXIS_UNDECIDED;
	private float wheelRestX = 0.0f;
	private float wheelRestY = 0.0f;
	private Point wheelPosition = new Point(0, 0);
	private float mouseWheelRestX = 0.0f;
	private float mouseWheelRestY = 0.0f;
	private float fitZoom = 1.0f;
	// the saved user name and password are used once per connection, then the user is asked
	private volatile boolean savedCredentialsUsed = false;
	private ClipboardManagerProxy mClipboardManager;
	// the text that both sides already have, so it is not sent back to where it came from
	private String sharedClipboardText;
	private final AutoKeyboard autoKeyboard = new AutoKeyboard(this);
	private boolean callbackDialogResult;
	private String lastConnectionError = "";
	private SessionMenu sessionMenu;
	private boolean backKeyLongPressTriggered = false;
	private boolean orientationChangeRequestedByButton = false;
	private boolean reconnectPending = false;
	private boolean reconnectInProgress = false;
	private Uri pendingReconnectOpenUri = null;
	private BookmarkBase pendingReconnectBookmark = null;
	private String pendingReconnectTitle = null;
	private String sessionMouseInputMode = MOUSE_INPUT_MODE_CLASSIC;
	private final Runnable remoteResizeRunnable = new Runnable() {
		@Override public void run()
		{
			sendRemoteResize();
		}
	};
	View mDecor;

	private void createDialogs()
	{
		// build the dialog
		userCredView = getLayoutInflater().inflate(R.layout.credentials, null, true);
		dlgUserCredentials =
		    new AlertDialog.Builder(this)
		        .setView(userCredView)
		        .setTitle(R.string.dlg_title_credentials)
		        .setPositiveButton(android.R.string.ok,
		                           new DialogInterface.OnClickListener() {
			                           @Override
			                           public void onClick(DialogInterface dialog, int which)
			                           {
				                           callbackDialogResult = true;
				                           synchronized (dialog)
				                           {
					                           dialog.notify();
				                           }
			                           }
		                           })
		        .setNegativeButton(android.R.string.cancel,
		                           new DialogInterface.OnClickListener() {
			                           @Override
			                           public void onClick(DialogInterface dialog, int which)
			                           {
				                           callbackDialogResult = false;
				                           connectCancelledByUser = true;
				                           synchronized (dialog)
				                           {
					                           dialog.notify();
				                           }
			                           }
		                           })
		        .setCancelable(false)
		        .create();
	}

	private void applyImmersiveMode()
	{
		if (mDecor == null)
			return;

		final WindowInsetsControllerCompat bars = WindowCompat.getInsetsController(getWindow(), mDecor);
		bars.setSystemBarsBehavior(
		    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
		bars.hide(WindowInsetsCompat.Type.systemBars());
	}

	private void cancelPendingToolCommands()
	{
		toolCommandHandler.removeCallbacksAndMessages(null);
	}

	private boolean canSendInputEvents()
	{
		if (!connectionActive || session == null)
			return false;
		return LibFreeRDP.isInstanceConnected(session.getInstance());
	}

	private boolean sendCursorEventSafe(int x, int y, int flags)
	{
		if (!canSendInputEvents())
			return false;
		return LibFreeRDP.sendCursorEvent(session.getInstance(), x, y, flags);
	}

	private boolean sendKeyEventSafe(int keyCode, boolean down)
	{
		if (!canSendInputEvents())
			return false;
		return LibFreeRDP.sendKeyEvent(session.getInstance(), keyCode, down);
	}

	private void requestSessionDisconnect(boolean clearSessionViewState)
	{
		if (session == null)
			return;
		connectionActive = false;
		cancelDelayedMoveEvent();
		if (sessionView != null)
		{
			sessionView.removeCallbacks(remoteResizeRunnable);
			if (clearSessionViewState)
				sessionView.clearSession();
		}
		LibFreeRDP.disconnect(session.getInstance());
	}

	// The keys of a US keyboard: what each one writes, alone and with Shift, and its code.
	private static final String US_KEYS = " 0123456789;=,-./`[\\]'";
	private static final String US_KEYS_SHIFT = " )!@#$%^&*(:+<_>?~{|}\"";
	private static final int[] US_KEY_CODES = { 0x20, '0',  '1',  '2',  '3',  '4',  '5',  '6',
		                                        '7',  '8',  '9',  0xBA, 0xBB, 0xBC, 0xBD, 0xBE,
		                                        0xBF, 0xC0, 0xDB, 0xDC, 0xDD, 0xDE };

	private static boolean isAsciiLetter(int ch)
	{
		return (ch >= 'a' && ch <= 'z') || (ch >= 'A' && ch <= 'Z');
	}

	private boolean sendAsKey(int ch)
	{
		final boolean useShift;
		final int keyCode;

		if (isAsciiLetter(ch))
		{
			useShift = ch <= 'Z';
			keyCode = useShift ? ch : ch - 'a' + 'A';
		}
		else
		{
			useShift = US_KEYS.indexOf(ch) < 0;
			final int key = (useShift ? US_KEYS_SHIFT : US_KEYS).indexOf(ch);
			if (key < 0)
				return false;
			keyCode = US_KEY_CODES[key];
		}

		if (useShift)
			processVirtualKey(VK_LSHIFT, true);
		processVirtualKey(keyCode, true);
		processVirtualKey(keyCode, false);
		if (useShift)
			processVirtualKey(VK_LSHIFT, false);
		return true;
	}

	// False if the computer accepts only keys, not text.
	private boolean sendAsText(int ch)
	{
		if (ch < 0x20 || ch == 0x7F || !Character.isValidCodePoint(ch))
			return false;
		for (char unit : Character.toChars(ch))
		{
			if (!LibFreeRDP.sendUnicodeKeyEvent(session.getInstance(), unit, true) ||
			    !LibFreeRDP.sendUnicodeKeyEvent(session.getInstance(), unit, false))
				return false;
		}
		return true;
	}

	private void pressEnter()
	{
		processVirtualKey(VK_RETURN, true);
		processVirtualKey(VK_RETURN, false);
	}

	private void lockToCurrentOrientation()
	{
		final int orientation = getResources().getConfiguration().orientation;
		if (orientation == Configuration.ORIENTATION_LANDSCAPE)
			setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE);
		else
			setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
	}

	private void toggleOrientationByButton()
	{
		if (!connectionActive || session == null)
			return;
		if (orientationChangeRequestedByButton || reconnectPending || reconnectInProgress)
			return;

		final int orientation = getResources().getConfiguration().orientation;
		final int targetOrientation =
		    (orientation == Configuration.ORIENTATION_LANDSCAPE) ?
		        ActivityInfo.SCREEN_ORIENTATION_PORTRAIT :
		        ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE;

		orientationChangeRequestedByButton = true;
		setRequestedOrientation(targetOrientation);
	}

	private String resolveSessionTitle()
	{
		if (session == null)
			return getResources().getString(R.string.session_title);
		if (session.getBookmark() != null && session.getBookmark().getLabel() != null &&
		    !session.getBookmark().getLabel().isEmpty())
			return session.getBookmark().getLabel();
		Uri uri = session.getOpenUri();
		if (uri != null && uri.getAuthority() != null && !uri.getAuthority().isEmpty())
			return uri.getAuthority();
		return getResources().getString(R.string.session_title);
	}

	private Uri withConnectionOptions(Uri source, int width, int height, boolean sound)
	{
		if (source == null)
			return null;

		final String encodedQuery = source.getEncodedQuery();
		final StringBuilder queryBuilder = new StringBuilder();
		if (encodedQuery != null && !encodedQuery.isEmpty())
		{
			String[] pairs = encodedQuery.split("&");
			for (String pair : pairs)
			{
				if (pair == null || pair.isEmpty())
					continue;
				int eq = pair.indexOf('=');
				String encodedKey = (eq >= 0) ? pair.substring(0, eq) : pair;
				String key = Uri.decode(encodedKey);
				if ("size".equalsIgnoreCase(key) || SessionState.QUERY_SOUND.equalsIgnoreCase(key))
					continue;
				if (queryBuilder.length() > 0)
					queryBuilder.append('&');
				queryBuilder.append(pair);
			}
		}

		if (queryBuilder.length() > 0)
			queryBuilder.append('&');
		queryBuilder.append("size=").append(width).append("x").append(height);
		if (sound)
			queryBuilder.append('&')
			    .append(SessionState.QUERY_SOUND)
			    .append('=')
			    .append(Uri.encode(SessionState.SOUND_OPTIONS));
		return source.buildUpon().encodedQuery(queryBuilder.toString()).build();
	}

	private void clearPendingReconnect()
	{
		orientationChangeRequestedByButton = false;
		reconnectPending = false;
		reconnectInProgress = false;
		pendingReconnectOpenUri = null;
		pendingReconnectBookmark = null;
		pendingReconnectTitle = null;
	}

	private boolean requestRotationReconnect()
	{
		if (session == null || scrollView == null)
			return false;

		final int viewportWidth = (scrollView.getWidth() > 0) ? scrollView.getWidth() : screen_width;
		final int viewportHeight =
		    (scrollView.getHeight() > 0) ? scrollView.getHeight() : screen_height;
		if (viewportWidth <= 0 || viewportHeight <= 0)
			return false;

		return requestReconnect(resolveRotationReconnectSize(viewportWidth, viewportHeight),
		                        session.isSoundOn(), R.string.info_rotate_reconnect_start);
	}

	/** Size and sound are agreed when connecting. The programs open on the server stay open. */
	private boolean requestReconnect(Point size, boolean sound, int message)
	{
		if (session == null || !connectionActive || reconnectPending || reconnectInProgress)
			return false;

		pendingReconnectTitle = resolveSessionTitle();
		pendingReconnectBookmark = session.getBookmark();
		pendingReconnectOpenUri = session.getOpenUri();

		if (pendingReconnectBookmark != null)
		{
			BookmarkBase.ScreenSettings screenSettings =
			    pendingReconnectBookmark.getActiveScreenSettings();
			screenSettings.setWidth(size.x);
			screenSettings.setHeight(size.y);
		}
		else if (pendingReconnectOpenUri != null)
		{
			pendingReconnectOpenUri =
			    withConnectionOptions(pendingReconnectOpenUri, size.x, size.y, sound);
		}
		else
		{
			clearPendingReconnect();
			return false;
		}

		reconnectPending = true;
		connectCancelledByUser = false;
		uiHandler.sendMessage(
		    Message.obtain(null, UIHandler.DISPLAY_TOAST, getResources().getString(message)));
		requestSessionDisconnect(true);
		return true;
	}

	private Point resolveRotationReconnectSize(int viewportWidth, int viewportHeight)
	{
		int targetWidth;
		int targetHeight;

		// Keep the user's currently working remote resolution profile and only rotate it.
		// This avoids the "icons become tiny" effect caused by switching to raw viewport size.
		if (bitmap != null && bitmap.getWidth() > 0 && bitmap.getHeight() > 0)
		{
			int shortSide = Math.min(bitmap.getWidth(), bitmap.getHeight());
			int longSide = Math.max(bitmap.getWidth(), bitmap.getHeight());
			if (viewportWidth >= viewportHeight)
			{
				targetWidth = longSide;
				targetHeight = shortSide;
			}
			else
			{
				targetWidth = shortSide;
				targetHeight = longSide;
			}
		}
		else
		{
			targetWidth = viewportWidth;
			targetHeight = viewportHeight;
		}

		targetWidth = normalizeReconnectSide(targetWidth);
		targetHeight = normalizeReconnectSide(targetHeight);
		return new Point(targetWidth, targetHeight);
	}

	private int normalizeReconnectSide(int value)
	{
		int normalized = Math.max(REMOTE_RESIZE_MIN_SIDE, value);
		if ((normalized & 1) != 0)
			normalized--;
		return normalized;
	}

	private boolean continuePendingReconnect()
	{
		if (!reconnectPending)
			return false;

		final SessionState oldSession = session;
		if (oldSession != null)
		{
			oldSession.setUIEventListener(null);
			GlobalApp.freeSession(oldSession.getInstance());
		}

		session = null;
		bitmap = null;
		resetTouchpadCursor();
		connectionActive = false;

		if (pendingReconnectBookmark != null)
			session = GlobalApp.createSession(pendingReconnectBookmark, getApplicationContext());
		else if (pendingReconnectOpenUri != null)
			session = GlobalApp.createSession(pendingReconnectOpenUri, getApplicationContext());

		reconnectPending = false;
		if (session == null)
		{
			clearPendingReconnect();
			return false;
		}

		// the new session starts with the default mouse mode, keep the one in use
		applySessionMouseInputMode(session, sessionMouseInputMode);
		reconnectInProgress = true;
		final String title = (pendingReconnectTitle != null) ? pendingReconnectTitle :
		                                                  getResources().getString(R.string.session_title);
		connectWithTitle(title);
		return true;
	}

	@Override public void onCreate(Bundle savedInstanceState)
	{
		super.onCreate(savedInstanceState);

		// show status bar or make fullscreen?
		if (ApplicationSettingsActivity.getHideStatusBar(this))
		{
			getWindow().setFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN,
			                     WindowManager.LayoutParams.FLAG_FULLSCREEN);
		}

		if (getIntent().getBooleanExtra(EXTRA_KEEP_SCREEN_ON, false))
			getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
		WindowCompat.enableEdgeToEdge(getWindow());
		this.setContentView(R.layout.session);
		if (this.getSupportActionBar() != null)
			this.getSupportActionBar().hide();
		if (BUTTON_ONLY_ROTATION_MODE)
			lockToCurrentOrientation();

		Log.v(TAG, "Session.onCreate");

		// ATTENTION: We use the onGlobalLayout notification to start our
		// session.
		// This is because only then we can know the exact size of our session
		// when using fit screen
		// accounting for any status bars etc. that Android might throws on us.
		// A bit weird looking
		// but this is the only way ...
		final View activityRootView = findViewById(R.id.session_root_view);
		activityRootView.getViewTreeObserver().addOnGlobalLayoutListener(
		    new OnGlobalLayoutListener() {
			    @Override public void onGlobalLayout()
			    {
				    updateScreenSize();

				    // start session
				    if (!sessionRunning && getIntent() != null)
				    {
					    processIntent(getIntent());
					    sessionRunning = true;
				    }
				    else if (connectionActive)
				    {
					    requestRemoteResizeIfNeeded();
				    }
			    }
		    });

		getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
			@Override public void handleOnBackPressed()
			{
				handleBack();
			}
		});

		// The window covers the whole screen: make room here for the camera and the keyboard.
		final View decorView = getWindow().getDecorView();
		ViewCompat.setOnApplyWindowInsetsListener(decorView, new OnApplyWindowInsetsListener() {
			@NonNull
			@Override
			public WindowInsetsCompat onApplyWindowInsets(@NonNull View view,
			                                              @NonNull WindowInsetsCompat insets)
			{
				setCoveredEdges(activityRootView,
				                insets.getInsets(WindowInsetsCompat.Type.displayCutout()),
				                insets.getInsets(WindowInsetsCompat.Type.ime()).bottom);
				return ViewCompat.onApplyWindowInsets(view, insets);
			}
		});

		sessionView = findViewById(R.id.sessionView);
		sessionView.setSessionViewListener(this);
		sessionView.setHoldRing(findViewById(R.id.holdRingView));
		applyMouseInputMode();
		sessionView.requestFocus();

		mouseCursorView = findViewById(R.id.mouseCursorView);
		touchPointerView = findViewById(R.id.touchPointerView);
		touchPointerView.setTouchPointerListener(this);

		keyboardMapper = new KeyboardMapper();
		keyboardMapper.init(this);
		keyboardMapper.reset(this);

		// hide keyboard below the sessionView
		keyboardView = findViewById(R.id.extended_keyboard);
		keyboardView.setOnKeyboardActionListener(this);
		modifiersKeyboardView = findViewById(R.id.extended_keyboard_header);
		modifiersKeyboardView.setOnKeyboardActionListener(this);
		loadKeyboards(getResources().getDisplayMetrics().widthPixels);

		scrollView = findViewById(R.id.sessionScrollView);
		scrollView.setScrollViewListener(this);
		scrollView.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
			@Override
			public void onLayoutChange(View v, int left, int top, int right, int bottom,
			                           int oldLeft, int oldTop, int oldRight, int oldBottom)
			{
				if (left == oldLeft && top == oldTop && right == oldRight && bottom == oldBottom)
					return;
				v.post(new Runnable() {
					@Override public void run()
					{
						// the camera of a turned phone takes a part of the width
						if (scrollView.getWidth() > 0 && scrollView.getWidth() != keyboardsWidth)
							loadKeyboards(scrollView.getWidth());
						updateMouseCursorIndicator(currentTouchpadCursor());
					}
				});
			}
		});
		findViewById(R.id.modernHintClose).setOnClickListener(new View.OnClickListener() {
			@Override public void onClick(View v)
			{
				getSharedPreferences(HINTS_PREFERENCES, MODE_PRIVATE)
				    .edit()
				    .putBoolean(HINT_MODERN_HOLD_SEEN, true)
				    .apply();
				updateModernHint();
			}
		});
		uiHandler = new UIHandler();
		libFreeRDPBroadcastReceiver = new LibFreeRDPBroadcastReceiver();
		sessionMenu = new SessionMenu(findViewById(R.id.session_root_view), this);
		sessionMenu.showMouseMode(isModernMouseInputMode());
		// the volume keys change the volume of the session, even while it is silent
		setVolumeControlStream(AudioManager.STREAM_MUSIC);

		zoomControls = findViewById(R.id.zoomControls);
		zoomControls.hide();
		zoomControls.setOnZoomInClickListener(new View.OnClickListener() {
			@Override public void onClick(View v)
			{
				resetZoomControlsAutoHideTimeout();
				zoomByStep(ZOOMING_STEP);
			}
		});
		zoomControls.setOnZoomOutClickListener(new View.OnClickListener() {
			@Override public void onClick(View v)
			{
				resetZoomControlsAutoHideTimeout();
				zoomByStep(-ZOOMING_STEP);
			}
		});

		createDialogs();

		// register freerdp events broadcast receiver
		IntentFilter filter = new IntentFilter();
		filter.addAction(GlobalApp.ACTION_EVENT_FREERDP);
		registerReceiver(libFreeRDPBroadcastReceiver, filter, RECEIVER_NOT_EXPORTED);

		mClipboardManager = ClipboardManagerProxy.getClipboardManager(this);
		mClipboardManager.addClipboardChangedListener(this);

		mDecor = getWindow().getDecorView();
		applyImmersiveMode();
	}

	@Override public void onWindowFocusChanged(boolean hasFocus)
	{
		super.onWindowFocusChanged(hasFocus);
		if (!hasFocus)
			return;
		// something may have been copied in another app meanwhile
		if (mClipboardManager != null)
			mClipboardManager.getPrimaryClipManually();
		applyImmersiveMode();
	}

	@Override protected void onStart()
	{
		super.onStart();
		Log.v(TAG, "Session.onStart");
		onScreen = true;
		applySound();
	}

	@Override protected void onRestart()
	{
		super.onRestart();
		Log.v(TAG, "Session.onRestart");
	}

	@Override protected void onResume()
	{
		super.onResume();
		Log.v(TAG, "Session.onResume");
		applyImmersiveMode();
	}

	@Override protected void onPause()
	{
		super.onPause();
		Log.v(TAG, "Session.onPause");
		cancelPendingToolCommands();
		sessionMenu.close();

		// hide any visible keyboards
		autoKeyboard.release();
		showKeyboard(false, false);
	}

	@Override protected void onStop()
	{
		super.onStop();
		Log.v(TAG, "Session.onStop");
		onScreen = false;
		applySound();
	}

	@Override protected void onDestroy()
	{
		connectionActive = false;
		cancelPendingToolCommands();
		clearPendingReconnect();
		if (sessionView != null)
		{
			sessionView.removeCallbacks(remoteResizeRunnable);
			sessionView.clearSession();
		}

		if (connectThread != null)
		{
			connectThread.interrupt();
			connectThread = null;
		}
		if (session != null)
			session.setUIEventListener(null);
		super.onDestroy();
		Log.v(TAG, "Session.onDestroy");

		// Cancel running disconnect timers.
		GlobalApp.cancelDisconnectTimer();

		// unregister freerdp events broadcast receiver
		unregisterReceiver(libFreeRDPBroadcastReceiver);

		// remove clipboard listener
		mClipboardManager.removeClipboardboardChangedListener(this);

		session = null;
	}

	@Override public void onConfigurationChanged(Configuration newConfig)
	{
		super.onConfigurationChanged(newConfig);

		// reload keyboard resources (changed from landscape)
		loadKeyboards(getResources().getDisplayMetrics().widthPixels);

		applyImmersiveMode();

		sessionView.post(new Runnable() {
			@Override public void run()
			{
				if (orientationChangeRequestedByButton)
				{
					orientationChangeRequestedByButton = false;
					requestRotationReconnect();
				}
			}
		});
	}

	private static String normalizeMouseInputMode(String mode)
	{
		if (mode != null && mode.trim().equalsIgnoreCase(MOUSE_INPUT_MODE_MODERN))
			return MOUSE_INPUT_MODE_MODERN;
		return MOUSE_INPUT_MODE_CLASSIC;
	}

	private String resolveRequestedMouseInputMode(Intent intent, SessionState existingSession)
	{
		if (intent != null)
		{
			String fromIntent = intent.getStringExtra(EXTRA_MOUSE_INPUT_MODE);
			if (fromIntent != null && !fromIntent.trim().isEmpty())
				return normalizeMouseInputMode(fromIntent);
		}
		if (existingSession != null)
			return normalizeMouseInputMode(existingSession.getMouseInputMode());
		return MOUSE_INPUT_MODE_CLASSIC;
	}

	private boolean isModernMouseInputMode()
	{
		return MOUSE_INPUT_MODE_MODERN.equals(sessionMouseInputMode);
	}

	private void applyMouseInputMode()
	{
		if (sessionView == null)
			return;
		int mode = isModernMouseInputMode() ? SessionView.MOUSE_INPUT_MODE_MODERN
		                                    : SessionView.MOUSE_INPUT_MODE_CLASSIC;
		int longPressTimeout = isModernMouseInputMode() ? MODERN_MODE_LONG_PRESS_TIMEOUT_MS
		                                                : CLASSIC_MODE_LONG_PRESS_TIMEOUT_MS;
		sessionView.setMouseInputMode(mode, longPressTimeout);
		if (isModernMouseInputMode() && mouseCursorView != null)
			mouseCursorView.setVisibility(View.GONE);
		if (sessionMenu != null)
			sessionMenu.showMouseMode(isModernMouseInputMode());
	}

	/** Only the desktop on the screen is heard, not the ones left open behind it. */
	private void applySound()
	{
		// a session that was left may already be shown by another activity
		if (session == null || session.getUIEventListener() != this)
			return;
		LibFreeRDP.setSoundOn(session.getInstance(), onScreen && session.isSoundOn());
		sessionMenu.showSound(session.isSoundOn());
	}

	// explains how to select and drag, until the user closes it once
	private void updateModernHint()
	{
		final boolean show = isModernMouseInputMode() &&
		                     !getSharedPreferences(HINTS_PREFERENCES, MODE_PRIVATE)
		                          .getBoolean(HINT_MODERN_HOLD_SEEN, false);
		findViewById(R.id.modernHint).setVisibility(show ? View.VISIBLE : View.GONE);
	}

	private void applySessionMouseInputMode(SessionState targetSession, String requestedMode)
	{
		sessionMouseInputMode = normalizeMouseInputMode(requestedMode);
		if (targetSession != null)
			targetSession.setMouseInputMode(sessionMouseInputMode);
		applyMouseInputMode();
	}

	private void processIntent(Intent intent)
	{
		if (intent == null)
		{
			closeSessionActivity(RESULT_CANCELED);
			return;
		}

		// get either session instance or create one from a bookmark/uri
		Bundle bundle = intent.getExtras();
		Uri openUri = intent.getData();
		if (openUri != null)
		{
			// Launched from URI, e.g:
			// freerdp://user@ip:port/connect?sound=&rfx=&p=password&clipboard=%2b&themes=-
			applySessionMouseInputMode(null, resolveRequestedMouseInputMode(intent, null));
			connect(openUri);
		}
		else if (bundle != null && bundle.containsKey(PARAM_INSTANCE))
		{
			long inst = -1;
			Object instanceObj = bundle.get(PARAM_INSTANCE);
			if (instanceObj instanceof Number)
				inst = ((Number)instanceObj).longValue();

			session = GlobalApp.getSession(inst);
			if (session == null)
			{
				closeSessionActivity(RESULT_CANCELED);
				return;
			}
			applySessionMouseInputMode(
			    session, resolveRequestedMouseInputMode(intent, session));

			if (!LibFreeRDP.isInstanceConnected(inst))
			{
				Log.w(TAG, "Requested session instance " + inst +
				           " is not connected anymore. Reconnecting.");
				reconnectStaleSession(session);
				return;
			}

			if (session.getSurface() == null ||
			    session.getSurface().getBitmap() == null)
			{
				closeSessionActivity(RESULT_CANCELED);
				return;
			}
			connectionActive = true;
			bitmap = session.getSurface().getBitmap();
			bindSession();
		}
		else if (bundle != null && bundle.containsKey(PARAM_CONNECTION_REFERENCE))
		{
			BookmarkBase bookmark = null;
			String refStr = bundle.getString(PARAM_CONNECTION_REFERENCE);
			if (ConnectionReference.isHostnameReference(refStr))
			{
				bookmark = new ManualBookmark();
				bookmark.<ManualBookmark>get().setHostname(ConnectionReference.getHostname(refStr));
			}
			else if (ConnectionReference.isBookmarkReference(refStr))
			{
				if (ConnectionReference.isManualBookmarkReference(refStr))
					bookmark = GlobalApp.getManualBookmarkGateway().findById(
					    ConnectionReference.getManualBookmarkId(refStr));
				else
					assert false;
			}

			if (bookmark != null)
			{
				applySessionMouseInputMode(null, resolveRequestedMouseInputMode(intent, null));
				connect(bookmark);
			}
			else
				closeSessionActivity(RESULT_CANCELED);
		}
		else
		{
			// no session found - exit
			closeSessionActivity(RESULT_CANCELED);
		}
	}

	private void connect(BookmarkBase bookmark)
	{
		session = GlobalApp.createSession(bookmark, getApplicationContext());
		applySessionMouseInputMode(session, sessionMouseInputMode);

		BookmarkBase.ScreenSettings screenSettings =
		    session.getBookmark().getActiveScreenSettings();
		Log.v(TAG, "Screen Resolution: " + screenSettings.getResolutionString());
		if (screenSettings.isAutomatic())
		{
			if ((getResources().getConfiguration().screenLayout &
			     Configuration.SCREENLAYOUT_SIZE_MASK) >= Configuration.SCREENLAYOUT_SIZE_LARGE)
			{
				// large screen device i.e. tablet: simply use screen info
				screenSettings.setHeight(screen_height);
				screenSettings.setWidth(screen_width);
			}
			else
			{
				// small screen device i.e. phone:
				// Automatic uses the largest side length of the screen and
				// makes a 16:10 resolution setting out of it
				int screenMax = Math.max(screen_width, screen_height);
				screenSettings.setHeight(screenMax);
				screenSettings.setWidth((int)((float)screenMax * 1.6f));
			}
		}
		if (screenSettings.isFitScreen())
		{
			screenSettings.setHeight(screen_height);
			screenSettings.setWidth(screen_width);
		}

		connectWithTitle(bookmark.getLabel());
	}

	private void connect(Uri openUri)
	{
		session = GlobalApp.createSession(openUri, getApplicationContext());
		applySessionMouseInputMode(session, sessionMouseInputMode);

		connectWithTitle(openUri.getAuthority());
	}

	private void reconnectStaleSession(@NonNull SessionState staleSession)
	{
		final BookmarkBase staleBookmark = staleSession.getBookmark();
		final Uri staleOpenUri = staleSession.getOpenUri();
		final String staleMouseMode =
		    resolveRequestedMouseInputMode(getIntent(), staleSession);
		final String reconnectTitle;

		if (staleBookmark != null && staleBookmark.getLabel() != null &&
		    !staleBookmark.getLabel().isEmpty())
		{
			reconnectTitle = staleBookmark.getLabel();
		}
		else if (staleOpenUri != null && staleOpenUri.getAuthority() != null &&
		         !staleOpenUri.getAuthority().isEmpty())
		{
			reconnectTitle = staleOpenUri.getAuthority();
		}
		else
		{
			reconnectTitle = getResources().getString(R.string.session_title);
		}

		staleSession.setUIEventListener(null);
		GlobalApp.freeSession(staleSession.getInstance());

		session = null;
		bitmap = null;
		connectionActive = false;

		if (staleOpenUri != null)
			session = GlobalApp.createSession(staleOpenUri, getApplicationContext());
		else if (staleBookmark != null)
			session = GlobalApp.createSession(staleBookmark, getApplicationContext());
		applySessionMouseInputMode(session, staleMouseMode);

		if (session == null)
		{
			closeSessionActivity(RESULT_CANCELED);
			return;
		}
		session.setSoundOn(staleSession.isSoundOn());

		connectWithTitle(reconnectTitle);
	}

	static class ConnectThread extends Thread
	{
		private final SessionState runnableSession;
		private final Context context;

		public ConnectThread(@NonNull Context context, @NonNull SessionState session)
		{
			this.context = context;
			runnableSession = session;
		}

		public void run()
		{
			runnableSession.connect(context.getApplicationContext());
		}
	}

	private ConnectThread connectThread = null;

	private void connectWithTitle(String title)
	{
		session.setUIEventListener(this);
		savedCredentialsUsed = false;

		progressDialog = new ProgressDialog(this);
		progressDialog.setTitle(title);
		progressDialog.setMessage(getResources().getText(R.string.dlg_msg_connecting));
		progressDialog.setButton(
		    ProgressDialog.BUTTON_NEGATIVE, "Cancel", new DialogInterface.OnClickListener() {
			    @Override public void onClick(DialogInterface dialog, int which)
			    {
				    connectCancelledByUser = true;
				    LibFreeRDP.cancelConnection(session.getInstance());
			    }
		    });
		progressDialog.setCancelable(false);
		progressDialog.show();

		LibFreeRDP.beginConnection(session.getInstance());
		connectThread = new ConnectThread(getApplicationContext(), session);
		connectThread.start();
	}

	// binds the current session to the activity by wiring it up with the
	// sessionView and updating all internal objects accordingly
	private void bindSession()
	{
		Log.v(TAG, "bindSession called");
		session.setUIEventListener(this);
		applySound();
		sessionView.onSurfaceChange(session);
		resetTouchpadCursor();
		lastRemoteResizeWidth = -1;
		lastRemoteResizeHeight = -1;
		Point initialCursor = currentTouchpadCursor();
		updateMouseCursorIndicator(initialCursor);
		sendCursorEventSafe(initialCursor.x, initialCursor.y, Mouse.getMoveEvent());
		updateModernHint();
		final String name = getIntent().getStringExtra(EXTRA_SESSION_NAME);
		sessionMenu.setTitle((name != null && !name.isEmpty()) ? name : resolveSessionTitle());
		scrollView.requestLayout();
		keyboardMapper.reset(this);
		applyImmersiveMode();
		sessionView.post(new Runnable() {
			@Override public void run()
			{
				fitSessionToScreen(true);
				requestRemoteResizeIfNeeded();
			}
		});
	}

	private void updateScreenSize()
	{
		final View rootView = findViewById(R.id.session_root_view);
		if (rootView == null)
			return;

		// without the edges covered by the camera or the keyboard
		if (rootView.getWidth() > 0)
			screen_width =
			    rootView.getWidth() - rootView.getPaddingLeft() - rootView.getPaddingRight();
		if (rootView.getHeight() > 0)
			screen_height =
			    rootView.getHeight() - rootView.getPaddingTop() - rootView.getPaddingBottom();
	}

	private void fitSessionToScreen(boolean resetScroll)
	{
		if (sessionView == null || scrollView == null || bitmap == null)
			return;
		if (bitmap.getWidth() <= 0 || bitmap.getHeight() <= 0)
			return;

		updateScreenSize();

		final int viewportWidth = (scrollView.getWidth() > 0) ? scrollView.getWidth() : screen_width;
		final int viewportHeight =
		    (scrollView.getHeight() > 0) ? scrollView.getHeight() : screen_height;
		if (viewportWidth <= 0 || viewportHeight <= 0)
			return;

		float zoomX = (float)viewportWidth / (float)bitmap.getWidth();
		float zoomY = (float)viewportHeight / (float)bitmap.getHeight();
		float targetZoom = Math.min(zoomX, zoomY);
		final boolean landscapeViewport = viewportWidth > viewportHeight;
		final boolean portraitViewport = viewportHeight > viewportWidth;
		final boolean portraitRemote = bitmap.getHeight() > bitmap.getWidth();
		final boolean landscapeRemote = bitmap.getWidth() > bitmap.getHeight();

		// If phone is landscape but remote is still portrait, fit-to-all makes the session a thin
		// strip. Prefer fit-to-width so user gets usable fullscreen width with vertical panning.
		if (landscapeViewport && portraitRemote)
			targetZoom = zoomX;
		// If phone is portrait but remote is still landscape, fit-to-all makes the session tiny.
		// Prefer fit-to-height so the view remains legible with horizontal panning.
		else if (portraitViewport && landscapeRemote)
			targetZoom = zoomY;
		targetZoom = Math.max(SessionView.MIN_SCALE_FACTOR,
		                      Math.min(targetZoom, SessionView.MAX_SCALE_FACTOR));

		fitZoom = targetZoom;
		sessionView.setMinZoom(Math.min(zoomX, zoomY));
		sessionView.setZoom(targetZoom);
		if (resetScroll)
		{
			int scrollX = 0;
			int scrollY = 0;
			final int scaledWidth = Math.round(bitmap.getWidth() * targetZoom);
			if (portraitViewport && landscapeRemote && scaledWidth > viewportWidth)
				scrollX = (scaledWidth - viewportWidth) / 2;
			scrollView.scrollToAfterLayout(scrollX, scrollY);
		}
		updateMouseCursorIndicator(currentTouchpadCursor());
	}

	private void requestRemoteResizeIfNeeded()
	{
		if (!ENABLE_REMOTE_RESIZE)
			return;
		if (!connectionActive || sessionView == null)
			return;

		sessionView.removeCallbacks(remoteResizeRunnable);
		sessionView.postDelayed(remoteResizeRunnable, REMOTE_RESIZE_DELAY_MS);
	}

	private void sendRemoteResize()
	{
		sendRemoteResize(false);
	}

	private boolean sendRemoteResize(boolean force)
	{
		if (!force && !ENABLE_REMOTE_RESIZE)
			return false;
		if (!connectionActive || session == null || scrollView == null)
			return false;
		if (force && !LibFreeRDP.supportsMonitorLayout(session.getInstance()))
		{
			Log.i(TAG, "Manual remote resize ignored: DisplayControl not supported");
			return false;
		}

		final int viewportWidth = (scrollView.getWidth() > 0) ? scrollView.getWidth() : screen_width;
		final int viewportHeight =
		    (scrollView.getHeight() > 0) ? scrollView.getHeight() : screen_height;
		if (viewportWidth <= 0 || viewportHeight <= 0)
			return false;

		int targetWidth = Math.max(REMOTE_RESIZE_MIN_SIDE, viewportWidth);
		int targetHeight = Math.max(REMOTE_RESIZE_MIN_SIDE, viewportHeight);
		if ((targetWidth & 1) != 0)
			targetWidth--;
		if ((targetHeight & 1) != 0)
			targetHeight--;

		if (!force && targetWidth == lastRemoteResizeWidth && targetHeight == lastRemoteResizeHeight)
			return false;

		lastRemoteResizeWidth = targetWidth;
		lastRemoteResizeHeight = targetHeight;

		if (session.getBookmark() != null)
		{
			BookmarkBase.ScreenSettings screenSettings =
			    session.getBookmark().getActiveScreenSettings();
			screenSettings.setWidth(targetWidth);
			screenSettings.setHeight(targetHeight);
		}

		final boolean sent =
		    LibFreeRDP.sendMonitorLayout(session.getInstance(), targetWidth, targetHeight);
		Log.i(TAG, "requestRemoteResize " + targetWidth + "x" + targetHeight + " sent=" + sent);
		return sent;
	}

	private void resetTouchpadCursor()
	{
		touchpadCursorInitialized = false;
		touchpadCursorX = 0.0f;
		touchpadCursorY = 0.0f;
	}

	private int clampInt(int value, int min, int max)
	{
		return Math.max(min, Math.min(max, value));
	}

	private Point currentTouchpadCursor()
	{
		if (bitmap == null)
			return new Point(0, 0);

		final int maxX = Math.max(0, bitmap.getWidth() - 1);
		final int maxY = Math.max(0, bitmap.getHeight() - 1);
		if (!touchpadCursorInitialized)
		{
			touchpadCursorX = maxX / 2.0f;
			touchpadCursorY = maxY / 2.0f;
			touchpadCursorInitialized = true;
		}

		final int x = clampInt(Math.round(touchpadCursorX), 0, maxX);
		final int y = clampInt(Math.round(touchpadCursorY), 0, maxY);
		// keep the fraction, otherwise slow movements would be lost to rounding
		touchpadCursorX = Math.max(0.0f, Math.min(maxX, touchpadCursorX));
		touchpadCursorY = Math.max(0.0f, Math.min(maxY, touchpadCursorY));
		return new Point(x, y);
	}

	private Point moveTouchpadCursor(float deltaX, float deltaY)
	{
		Point current = currentTouchpadCursor();
		if (bitmap == null)
			return current;

		final long now = SystemClock.uptimeMillis();
		final float elapsed = Math.max(4.0f, Math.min(40.0f, now - lastTouchpadMoveTime));
		lastTouchpadMoveTime = now;
		final float density = getResources().getDisplayMetrics().density;
		final float speed = (float)Math.hypot(deltaX, deltaY) / density / elapsed;
		final float gain =
		    Math.min(TOUCHPAD_MAX_GAIN, TOUCHPAD_MIN_GAIN + speed * TOUCHPAD_ACCELERATION);
		final float zoom = Math.max(0.25f, sessionView.getZoom());
		final float scaledDeltaX = (deltaX / zoom) * TOUCHPAD_SENSITIVITY * gain;
		final float scaledDeltaY = (deltaY / zoom) * TOUCHPAD_SENSITIVITY * gain;
		touchpadCursorX += scaledDeltaX;
		touchpadCursorY += scaledDeltaY;
		Point next = currentTouchpadCursor();
		updateMouseCursorIndicator(next);
		return next;
	}

	private Point moveTouchpadCursorAbsolute(int x, int y)
	{
		if (bitmap == null)
			return new Point(0, 0);

		final int maxX = Math.max(0, bitmap.getWidth() - 1);
		final int maxY = Math.max(0, bitmap.getHeight() - 1);
		final int clampedX = clampInt(x, 0, maxX);
		final int clampedY = clampInt(y, 0, maxY);
		touchpadCursorX = clampedX;
		touchpadCursorY = clampedY;
		touchpadCursorInitialized = true;

		Point point = new Point(clampedX, clampedY);
		updateMouseCursorIndicator(point);
		return point;
	}

	private Point resolveGestureCursor(int x, int y)
	{
		if (isModernMouseInputMode())
			return moveTouchpadCursorAbsolute(x, y);
		return currentTouchpadCursor();
	}

	private void updateMouseCursorIndicator(Point cursorPos)
	{
		if (mouseCursorView == null || scrollView == null || sessionView == null || cursorPos == null)
			return;
		if (isModernMouseInputMode())
		{
			mouseCursorView.setVisibility(View.GONE);
			return;
		}
		if (bitmap == null)
		{
			mouseCursorView.setVisibility(View.GONE);
			return;
		}

		// Where the tip belongs in the visible area. Only the tip is kept inside: at the right and
		// bottom edges the rest of the arrow goes off the screen, as it does in Windows.
		final float zoom = Math.max(0.01f, sessionView.getZoom());
		final int tipX = clampInt(Math.round(sessionView.getContentOffsetX(zoom) +
		                                     (cursorPos.x + 0.5f) * zoom - scrollView.getScrollX()),
		                          0, Math.max(0, scrollView.getWidth() - 1));
		final int tipY = clampInt(Math.round(sessionView.getContentOffsetY(zoom) +
		                                     (cursorPos.y + 0.5f) * zoom - scrollView.getScrollY()),
		                          0, Math.max(0, scrollView.getHeight() - 1));

		// The arrow and the visible area start from the same corner, below or beside the phone's camera.
		// Not setX and setY: they are wrong as long as the arrow was hidden and has no place yet.
		mouseCursorView.setTranslationX(tipX - mouseCursorView.getLayoutParams().width * ARROW_TIP_X);
		mouseCursorView.setTranslationY(tipY - mouseCursorView.getLayoutParams().height * ARROW_TIP_Y);
		if (touchPointerView.getVisibility() != View.VISIBLE)
			mouseCursorView.setVisibility(View.VISIBLE);
	}

	private void setTouchPointerEnabled(boolean enabled)
	{
		if (enabled)
		{
			touchPointerView.setVisibility(View.VISIBLE);
			sessionView.setTouchPointerPadding(touchPointerView.getPointerWidth(),
			                                   touchPointerView.getPointerHeight());
			if (mouseCursorView != null)
				mouseCursorView.setVisibility(View.GONE);
		}
		else
		{
			touchPointerView.setVisibility(View.INVISIBLE);
			sessionView.setTouchPointerPadding(0, 0);
			Point cursorPos = currentTouchpadCursor();
			updateMouseCursorIndicator(cursorPos);
		}
	}

	private void setSoftInputState(boolean state)
	{
		InputMethodManager mgr = (InputMethodManager)getSystemService(Context.INPUT_METHOD_SERVICE);

		if (state)
		{
			sessionView.requestFocus();
			mgr.showSoftInput(sessionView, InputMethodManager.SHOW_FORCED);
		}
		else
		{
			mgr.hideSoftInputFromWindow(sessionView.getWindowToken(), 0);
		}
	}

	// The special keys are a row with Esc, Shift, Ctrl, Win and Alt. Below it is the page with the
	// other keys or, if both are asked for, the phone's own keyboard.
	private void showKeyboard(final boolean showSystemKeyboard, final boolean showExtendedKeyboard)
	{
		// no matter what we are doing ... hide the zoom controls
		// onScrollChange notification showing the control again ...
		// i think check for "preference_key_ui_hide_zoom_controls" preference should be there
		uiHandler.removeMessages(UIHandler.SHOW_ZOOMCONTROLS);
		uiHandler.sendEmptyMessage(UIHandler.HIDE_ZOOMCONTROLS);

		sysKeyboardVisible = showSystemKeyboard;
		extKeyboardVisible = showExtendedKeyboard;

		final boolean showKeyPage = showExtendedKeyboard && !showSystemKeyboard;
		if (showKeyPage)
			keyboardView.setKeyboard(specialkeysKeyboard);
		keyboardView.setVisibility(showKeyPage ? View.VISIBLE : View.GONE);
		modifiersKeyboardView.setVisibility(showExtendedKeyboard ? View.VISIBLE : View.GONE);
		setSoftInputState(showSystemKeyboard);

		// Without the row nobody can see that Ctrl is still held. The keys can be released only
		// while the connection is alive.
		if (!showExtendedKeyboard && canSendInputEvents())
			keyboardMapper.clearlAllModifiers();
		else if (!showExtendedKeyboard)
			keyboardMapper.reset(this);
		updateModifierKeyStates();
	}

	private void setCoveredEdges(View root, Insets cutout, int height)
	{
		if (height == coveredByKeyboard)
		{
			root.setPadding(cutout.left, cutout.top, cutout.right, Math.max(cutout.bottom, height));
			return;
		}
		coveredByKeyboard = height;
		final boolean keyboardOpen = height > 0;
		if (!keyboardOpen)
			autoKeyboard.onKeyboardClosed();
		// The keyboard can also be closed with its own button, and then the special keys go with it.
		// And it can open by itself, when a real keyboard is used.
		if (extKeyboardVisible && keyboardOpen != sysKeyboardVisible)
			showKeyboard(keyboardOpen, keyboardOpen);
		sysKeyboardVisible = keyboardOpen;
		root.setPadding(cutout.left, cutout.top, cutout.right, Math.max(cutout.bottom, height));
		scrollView.post(new Runnable() {
			@Override public void run()
			{
				// show the place that was touched last, usually the text field
				keepCursorVisible();
				updateMouseCursorIndicator(currentTouchpadCursor());
			}
		});
	}

	private void closeSessionActivity(int resultCode)
	{
		cancelPendingToolCommands();
		if (sessionView != null)
		{
			sessionView.removeCallbacks(remoteResizeRunnable);
			sessionView.clearSession();
		}

		// Go back to home activity (and send intent data back to home)
		Intent resultIntent = getIntent();
		if ((lastConnectionError != null) && !lastConnectionError.isEmpty())
		{
			resultIntent.putExtra(EXTRA_ERROR_TEXT, lastConnectionError);
		}
		setResult(resultCode, resultIntent);

		// If this activity is task root, finishing would send user to launcher.
		// Bring app main activity to foreground so Disconnect always returns inside app.
		if (isTaskRoot())
		{
			Intent launchIntent = getPackageManager().getLaunchIntentForPackage(getPackageName());
			if (launchIntent != null)
			{
				launchIntent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP |
				                      Intent.FLAG_ACTIVITY_SINGLE_TOP |
				                      Intent.FLAG_ACTIVITY_NEW_TASK);
				startActivity(launchIntent);
			}
		}
		finish();
	}

	private void releaseCurrentSessionFromRegistry()
	{
		if (session == null)
			return;

		cancelPendingToolCommands();
		if (sessionView != null)
			sessionView.clearSession();
		long instance = session.getInstance();
		session.setUIEventListener(null);
		GlobalApp.freeSession(instance);
		session = null;
	}

	private void refreshLastConnectionError()
	{
		if (session == null)
		{
			lastConnectionError = "";
			return;
		}

		lastConnectionError = LibFreeRDP.getLastError(session.getInstance());
		if (lastConnectionError == null)
		{
			lastConnectionError = "";
		}
	}

	private boolean isSuccessErrorText(String errorText)
	{
		if (errorText == null)
			return false;
		final String normalized = errorText.trim();
		if (normalized.isEmpty())
			return false;
		return normalized.equalsIgnoreCase("Success") ||
		       normalized.equalsIgnoreCase("Success.") ||
		       normalized.contains("ERRBASE_SUCCESS");
	}

	private boolean isBenignDisconnectError(String errorText)
	{
		if (isSuccessErrorText(errorText))
			return true;
		if (errorText == null)
			return false;
		final String normalized = errorText.trim().toLowerCase();
		return normalized.contains("cancelled") || normalized.contains("canceled");
	}

	private boolean hasFailureError()
	{
		if (lastConnectionError == null || lastConnectionError.trim().isEmpty())
		{
			return false;
		}
		return !isBenignDisconnectError(lastConnectionError);
	}

	// update the state of our modifier keys
	private void loadKeyboards(int width)
	{
		final Context context = getApplicationContext();
		final int height = getResources().getDisplayMetrics().heightPixels;
		keyboardsWidth = width;
		modifiersKeyboard = new Keyboard(context, R.xml.modifiers_keyboard, 0, width, height);
		specialkeysKeyboard = new Keyboard(context, R.xml.specialkeys_keyboard, 0, width, height);
		numpadKeyboard = new Keyboard(context, R.xml.numpad_keyboard, 0, width, height);
		cursorKeyboard = new Keyboard(context, R.xml.cursor_keyboard, 0, width, height);
		keyboardView.setKeyboard(specialkeysKeyboard);
		modifiersKeyboardView.setKeyboard(modifiersKeyboard);
		updateModifierKeyStates();
	}

	private void updateModifierKeyStates()
	{
		// check if any key is in the keycodes list

		final int switchKey = getResources().getInteger(R.integer.keycode_switch_keyboard);
		List<Keyboard.Key> keys = modifiersKeyboard.getKeys();
		for (Keyboard.Key curKey : keys)
		{
			if (curKey.codes[0] == switchKey)
				curKey.label = getString(sysKeyboardVisible ? R.string.session_keys_special
				                                            : R.string.session_keys_letters);

			// if the key is a sticky key - just set it to off
			if (curKey.sticky)
			{
				switch (keyboardMapper.getModifierState(curKey.codes[0]))
				{
					case KeyboardMapper.KEYSTATE_ON:
						curKey.on = true;
						curKey.pressed = false;
						break;

					case KeyboardMapper.KEYSTATE_OFF:
						curKey.on = false;
						curKey.pressed = false;
						break;

					case KeyboardMapper.KEYSTATE_LOCKED:
						curKey.on = true;
						curKey.pressed = true;
						break;
				}
			}
		}

		// refresh image
		modifiersKeyboardView.invalidateAllKeys();
	}

	private void sendMoveEvent(Point position)
	{
		uiHandler.removeMessages(UIHandler.SEND_MOVE_EVENT);
		final long now = SystemClock.uptimeMillis();
		final long elapsed = now - lastMoveEventTime;
		if (elapsed >= MOVE_EVENT_INTERVAL_MS)
			sendMoveEventNow(position);
		else
			uiHandler.sendMessageDelayed(
			    Message.obtain(null, UIHandler.SEND_MOVE_EVENT, position.x, position.y),
			    MOVE_EVENT_INTERVAL_MS - elapsed);
	}

	private void sendMoveEventNow(Point position)
	{
		uiHandler.removeMessages(UIHandler.SEND_MOVE_EVENT);
		lastMoveEventTime = SystemClock.uptimeMillis();
		sendCursorEventSafe(position.x, position.y, Mouse.getMoveEvent());
	}

	private void cancelDelayedMoveEvent()
	{
		uiHandler.removeMessages(UIHandler.SEND_MOVE_EVENT);
	}

	@Override public boolean onCreateOptionsMenu(Menu menu)
	{
		getMenuInflater().inflate(R.menu.session_menu, menu);
		return true;
	}

	@Override public boolean onOptionsItemSelected(MenuItem item)
	{
		// refer to http://tools.android.com/tips/non-constant-fields why we
		// can't use switch/case here ..
		int itemId = item.getItemId();

		if (itemId == R.id.session_touch_pointer)
		{
			// toggle touch pointer
			setTouchPointerEnabled(touchPointerView.getVisibility() != View.VISIBLE);
			sessionView.post(new Runnable() {
				@Override public void run()
				{
					fitSessionToScreen(false);
				}
			});
		}
		else if (itemId == R.id.session_sys_keyboard)
		{
			showKeyboard(!sysKeyboardVisible, false);
		}
		else if (itemId == R.id.session_ext_keyboard)
		{
			showKeyboard(false, !extKeyboardVisible);
		}
		else if (itemId == R.id.session_disconnect)
		{
			showKeyboard(false, false);
			requestSessionDisconnect(true);
		}

		return true;
	}

	private void handleBack()
	{
		if (sessionMenu.isOpen())
		{
			sessionMenu.close();
			return;
		}

		// hide keyboards (if visible), otherwise detach and keep the session alive
		if (sysKeyboardVisible || extKeyboardVisible)
			showKeyboard(false, false);
		else
			detachSessionActivity();
	}

	private void detachSessionActivity()
	{
		onScreen = false;
		applySound();
		if (session != null)
			session.setUIEventListener(null);
		if (sessionView != null)
			sessionView.removeCallbacks(remoteResizeRunnable);

		// Keep connection alive and return to launcher screen.
		Intent resultIntent = getIntent();
		resultIntent.putExtra(EXTRA_OPEN_MULTI_SESSION, true);
		setResult(RESULT_FIRST_USER, resultIntent);
		finish();
	}

	@Override public boolean onKeyLongPress(int keyCode, KeyEvent event)
	{
		if (keyCode == KeyEvent.KEYCODE_BACK)
		{
			backKeyLongPressTriggered = true;
			requestSessionDisconnect(true);
			return true;
		}
		return super.onKeyLongPress(keyCode, event);
	}

	// android keyboard input handling
	// We always use the unicode value to process input from the android
	// keyboard except if key modifiers
	// (like Win, Alt, Ctrl) are activated. In this case we will send the
	// virtual key code to allow key
	// combinations (like Win + E to open the explorer).
	@Override public boolean onKeyDown(int keycode, KeyEvent event)
	{
		if (keycode == KeyEvent.KEYCODE_BACK)
		{
			if (event.getRepeatCount() == 0)
			{
				backKeyLongPressTriggered = false;
				event.startTracking();
			}
			return true;
		}
		return keyboardMapper.processAndroidKeyEvent(event);
	}

	@Override public boolean onKeyUp(int keycode, KeyEvent event)
	{
		if (keycode == KeyEvent.KEYCODE_BACK)
		{
			if (!backKeyLongPressTriggered)
				handleBack();
			return true;
		}
		return keyboardMapper.processAndroidKeyEvent(event);
	}

	// onKeyMultiple is called for input of some special characters like umlauts
	// and some symbol characters
	@Override public boolean onKeyMultiple(int keyCode, int repeatCount, KeyEvent event)
	{
		return keyboardMapper.processAndroidKeyEvent(event);
	}

	// ****************************************************************************
	// KeyboardView.KeyboardActionEventListener
	@Override public void onKey(int primaryCode, int[] keyCodes)
	{
		if (primaryCode == getResources().getInteger(R.integer.keycode_switch_keyboard))
		{
			autoKeyboard.release();
			showKeyboard(!sysKeyboardVisible, true);
		}
		else if (primaryCode == getResources().getInteger(R.integer.keycode_close_keyboard))
		{
			autoKeyboard.release();
			showKeyboard(false, false);
		}
		else
			keyboardMapper.processCustomKeyEvent(primaryCode);
	}

	@Override public void onText(CharSequence text)
	{
	}

	@Override public void swipeRight()
	{
	}

	@Override public void swipeLeft()
	{
	}

	@Override public void swipeDown()
	{
	}

	@Override public void swipeUp()
	{
	}

	@Override public void onPress(int primaryCode)
	{
	}

	@Override public void onRelease(int primaryCode)
	{
	}

	// ****************************************************************************
	// KeyboardMapper.KeyProcessingListener implementation
	@Override public void processVirtualKey(int virtualKeyCode, boolean down)
	{
		sendKeyEventSafe(virtualKeyCode, down);
	}

	@Override public void processUnicodeKey(int unicodeKey)
	{
		if (!canSendInputEvents())
			return;
		sendCharacter(unicodeKey);
		keyboardMapper.releaseModifiersAfterInput();
	}

	private void sendCharacter(int unicodeKey)
	{
		switch (unicodeKey)
		{
			case '\r':
			case '\n':
				pressEnter();
				return;
			case '\b':
				processVirtualKey(0x08, true);
				processVirtualKey(0x08, false);
				return;
			case '\t':
				processVirtualKey(0x09, true);
				processVirtualKey(0x09, false);
				return;
			default:
				break;
		}

		// Letters, digits and the space go as keys, for shortcuts and games. So does all that has a
		// key while Ctrl, Alt, Shift or Win is held from the special keys. The rest goes as text:
		// where a sign is on the keyboard depends on the language set on the computer.
		final boolean keyFirst = isAsciiLetter(unicodeKey) || unicodeKey == ' ' ||
		                         (unicodeKey >= '0' && unicodeKey <= '9') ||
		                         keyboardMapper.isModifierPressed();
		if (keyFirst && sendAsKey(unicodeKey))
			return;
		if (!sendAsText(unicodeKey) && !keyFirst)
			sendAsKey(unicodeKey);
	}

	@Override public void switchKeyboard(int keyboardType)
	{
		switch (keyboardType)
		{
			case KeyboardMapper.KEYBOARD_TYPE_FUNCTIONKEYS:
				keyboardView.setKeyboard(specialkeysKeyboard);
				break;

			case KeyboardMapper.KEYBOARD_TYPE_NUMPAD:
				keyboardView.setKeyboard(numpadKeyboard);
				break;

			case KeyboardMapper.KEYBOARD_TYPE_CURSOR:
				keyboardView.setKeyboard(cursorKeyboard);
				break;

			default:
				break;
		}
	}

	@Override public void modifiersChanged()
	{
		updateModifierKeyStates();
	}

	// ****************************************************************************
	// LibFreeRDP UI event listener implementation
	@Override public void OnSettingsChanged(int width, int height, int bpp)
	{

		if (bpp > 16)
			bitmap = Bitmap.createBitmap(width, height, Config.ARGB_8888);
		else
			bitmap = Bitmap.createBitmap(width, height, Config.RGB_565);

		session.setSurface(new BitmapDrawable(getResources(), bitmap));
		resetTouchpadCursor();
		uiHandler.sendEmptyMessage(UIHandler.GRAPHICS_CHANGED);

		if (session.getBookmark() == null)
		{
			// Return immediately if we launch from URI
			return;
		}

		// check this settings and initial settings - if they are not equal the
		// server doesn't support our settings
		// FIXME: the additional check (settings.getWidth() != width + 1) is for
		// the RDVH bug fix to avoid accidental notifications
		// (refer to android_freerdp.c for more info on this problem)
		BookmarkBase.ScreenSettings settings = session.getBookmark().getActiveScreenSettings();
		if ((settings.getWidth() != width && settings.getWidth() != width + 1) ||
		    settings.getHeight() != height || settings.getColors() != bpp)
			uiHandler.sendMessage(
			    Message.obtain(null, UIHandler.DISPLAY_TOAST,
			                   getResources().getText(R.string.info_capabilities_changed)));
	}

	@Override public void OnGraphicsUpdate(int x, int y, int width, int height)
	{
		LibFreeRDP.updateGraphics(session.getInstance(), bitmap, x, y, width, height);

		sessionView.addInvalidRegion(new Rect(x, y, x + width, y + height));

		/*
		 * since sessionView can only be modified from the UI thread any
		 * modifications to it need to be scheduled
		 */

		uiHandler.sendEmptyMessage(UIHandler.REFRESH_SESSIONVIEW);
	}

	@Override public void OnGraphicsResize(int width, int height, int bpp)
	{
		// replace bitmap
		if (bpp > 16)
			bitmap = Bitmap.createBitmap(width, height, Config.ARGB_8888);
		else
			bitmap = Bitmap.createBitmap(width, height, Config.RGB_565);
		session.setSurface(new BitmapDrawable(getResources(), bitmap));
		resetTouchpadCursor();

		/*
		 * since sessionView can only be modified from the UI thread any
		 * modifications to it need to be scheduled
		 */
		uiHandler.sendEmptyMessage(UIHandler.GRAPHICS_CHANGED);
	}

	@Override
	public boolean OnAuthenticate(StringBuilder username, StringBuilder domain,
	                              StringBuilder password)
	{
		// Servers without network level authentication ask even when everything is known already.
		if (!savedCredentialsUsed && username.length() > 0 && password.length() > 0)
		{
			savedCredentialsUsed = true;
			return true;
		}

		// this is where the return code of our dialog will be stored
		callbackDialogResult = false;

		// set text fields
		((EditText)userCredView.findViewById(R.id.editTextUsername)).setText(username);
		((EditText)userCredView.findViewById(R.id.editTextDomain)).setText(domain);
		((EditText)userCredView.findViewById(R.id.editTextPassword)).setText(password);

		// start dialog in UI thread
		uiHandler.sendMessage(Message.obtain(null, UIHandler.SHOW_DIALOG, dlgUserCredentials));

		// wait for result
		try
		{
			synchronized (dlgUserCredentials)
			{
				dlgUserCredentials.wait();
			}
		}
		catch (InterruptedException e)
		{
		}

		// clear buffers
		username.setLength(0);
		domain.setLength(0);
		password.setLength(0);

		// read back user credentials
		username.append(
		    ((EditText)userCredView.findViewById(R.id.editTextUsername)).getText().toString());
		domain.append(
		    ((EditText)userCredView.findViewById(R.id.editTextDomain)).getText().toString());
		password.append(
		    ((EditText)userCredView.findViewById(R.id.editTextPassword)).getText().toString());

		return callbackDialogResult;
	}

	@Override
	public boolean OnGatewayAuthenticate(StringBuilder username, StringBuilder domain,
	                                     StringBuilder password)
	{
		// this is where the return code of our dialog will be stored
		callbackDialogResult = false;

		// set text fields
		((EditText)userCredView.findViewById(R.id.editTextUsername)).setText(username);
		((EditText)userCredView.findViewById(R.id.editTextDomain)).setText(domain);
		((EditText)userCredView.findViewById(R.id.editTextPassword)).setText(password);

		// start dialog in UI thread
		uiHandler.sendMessage(Message.obtain(null, UIHandler.SHOW_DIALOG, dlgUserCredentials));

		// wait for result
		try
		{
			synchronized (dlgUserCredentials)
			{
				dlgUserCredentials.wait();
			}
		}
		catch (InterruptedException e)
		{
		}

		// clear buffers
		username.setLength(0);
		domain.setLength(0);
		password.setLength(0);

		// read back user credentials
		username.append(
		    ((EditText)userCredView.findViewById(R.id.editTextUsername)).getText().toString());
		domain.append(
		    ((EditText)userCredView.findViewById(R.id.editTextDomain)).getText().toString());
		password.append(
		    ((EditText)userCredView.findViewById(R.id.editTextPassword)).getText().toString());

		return callbackDialogResult;
	}

	@Override
	public int OnVerifiyCertificateEx(String host, long port, String commonName, String subject,
	                                  String issuer, String fingerprint, long flags)
	{
		final String message = getString(R.string.certificate_new_message, serverName(host, port),
		                                 certificateName(commonName, subject),
		                                 readableFingerprint(fingerprint));
		return askAboutCertificate(R.string.certificate_new_title, message,
		                           R.string.certificate_trust);
	}

	@Override
	public int OnVerifyChangedCertificateEx(String host, long port, String commonName,
	                                        String subject, String issuer, String fingerprint,
	                                        String oldSubject, String oldIssuer,
	                                        String oldFingerprint, long flags)
	{
		final String message =
		    getString(R.string.certificate_changed_message, serverName(host, port),
		              certificateName(commonName, subject),
		              readableFingerprint(fingerprint), readableFingerprint(oldFingerprint));
		return askAboutCertificate(R.string.certificate_changed_title, message,
		                           R.string.certificate_trust_new);
	}

	private static String serverName(String host, long port)
	{
		return (port == 3389) ? host : host + ":" + port;
	}

	private static String certificateName(String commonName, String subject)
	{
		if (commonName != null && !commonName.isEmpty())
			return commonName;
		return (subject == null || subject.isEmpty()) ? "-" : subject;
	}

	private static String readableFingerprint(String fingerprint)
	{
		return (fingerprint == null) ? "-" : fingerprint.toUpperCase(Locale.US);
	}

	/**
	 * Waits, on the connection thread, for the user's decision.
	 * @return 1 to trust the computer and remember it, 0 to stop the connection
	 */
	private int askAboutCertificate(final int title, final String message, final int trustLabel)
	{
		final CountDownLatch answered = new CountDownLatch(1);
		final AtomicBoolean trusted = new AtomicBoolean(false);
		runOnUiThread(new Runnable() {
			@Override public void run()
			{
				if (isFinishing() || isDestroyed())
				{
					answered.countDown();
					return;
				}
				new AlertDialog.Builder(SessionActivity.this)
				    .setTitle(title)
				    .setMessage(message)
				    .setPositiveButton(trustLabel,
				                       new DialogInterface.OnClickListener() {
					                       @Override
					                       public void onClick(DialogInterface dialog, int which)
					                       {
						                       trusted.set(true);
					                       }
				                       })
				    .setNegativeButton(R.string.certificate_do_not_connect,
				                       new DialogInterface.OnClickListener() {
					                       @Override
					                       public void onClick(DialogInterface dialog, int which)
					                       {
						                       connectCancelledByUser = true;
					                       }
				                       })
				    .setOnDismissListener(new DialogInterface.OnDismissListener() {
					    @Override public void onDismiss(DialogInterface dialog)
					    {
						    answered.countDown();
					    }
				    })
				    .setCancelable(false)
				    .show();
			}
		});
		try
		{
			answered.await();
		}
		catch (InterruptedException e)
		{
			Thread.currentThread().interrupt();
		}
		return trusted.get() ? 1 : 0;
	}


	@Override public void OnRemoteClipboardChanged(final String data)
	{
		runOnUiThread(new Runnable() {
			@Override public void run()
			{
				sharedClipboardText = data;
				if (!mClipboardManager.setClipboardData(data))
					Toast
					    .makeText(SessionActivity.this, R.string.clipboard_text_too_long,
					              Toast.LENGTH_LONG)
					    .show();
			}
		});
	}

	@Override public void OnClipboardReady()
	{
		runOnUiThread(new Runnable() {
			@Override public void run()
			{
				sendPhoneClipboard();
			}
		});
	}

	@Override public void OnCursorChanged()
	{
		runOnUiThread(new Runnable() {
			@Override public void run()
			{
				autoKeyboard.onCursorChanged();
			}
		});
	}

	// a new connection knows nothing yet about what is copied on the phone
	private void sendPhoneClipboard()
	{
		sharedClipboardText = null;
		mClipboardManager.getPrimaryClipManually();
	}

	// ****************************************************************************
	// AutoKeyboard.Host
	@Override public boolean isTextCursor()
	{
		return session != null && session.isTextCursor();
	}

	@Override public boolean canShowAutoKeyboard()
	{
		return connectionActive && !extKeyboardVisible && !sessionMenu.isOpen() &&
		    getIntent().getBooleanExtra(EXTRA_AUTO_KEYBOARD, true);
	}

	@Override public void showAutoKeyboard(boolean show)
	{
		if (show != sysKeyboardVisible)
			showKeyboard(show, false);
	}

	// ****************************************************************************
	// ScrollView2DListener implementation
	private void resetZoomControlsAutoHideTimeout()
	{
		uiHandler.removeMessages(UIHandler.HIDE_ZOOMCONTROLS);
		uiHandler.sendEmptyMessageDelayed(UIHandler.HIDE_ZOOMCONTROLS,
		                                  ZOOMCONTROLS_AUTOHIDE_TIMEOUT);
	}

	@Override public void onScrollChanged(ScrollView2D scrollView, int x, int y, int oldx, int oldy)
	{
		zoomControls.setIsZoomInEnabled(!sessionView.isAtMaxZoom());
		zoomControls.setIsZoomOutEnabled(!sessionView.isAtMinZoom());
		updateMouseCursorIndicator(currentTouchpadCursor());

		if (sysKeyboardVisible || extKeyboardVisible)
			return;

		if (!ApplicationSettingsActivity.getHideZoomControls(this))
		{
			uiHandler.sendEmptyMessage(UIHandler.SHOW_ZOOMCONTROLS);
			resetZoomControlsAutoHideTimeout();
		}
	}

	// ****************************************************************************
	// SessionView.SessionViewListener
	@Override public void onSessionViewBeginTouch()
	{
		scrollView.setScrollEnabled(false);
	}

	@Override public void onSessionViewEndTouch()
	{
		scrollView.setScrollEnabled(true);
	}

	// ****************************************************************************
	// SessionMenu.Listener
	@Override public void onMenuKeyboard()
	{
		autoKeyboard.release();
		showKeyboard(!sysKeyboardVisible, false);
	}

	@Override public void onMenuSpecialKeys()
	{
		autoKeyboard.release();
		showKeyboard(false, !extKeyboardVisible);
	}

	@Override public void onMenuRotate()
	{
		// the desktop is fitted into the free place, which must not be only what the keyboard leaves
		autoKeyboard.release();
		showKeyboard(false, false);
		fitSessionToScreen(true);
		toggleOrientationByButton();
	}

	@Override public void onMenuSound(boolean on)
	{
		if (session == null || bitmap == null)
			return;
		if (on && !session.hasSound())
		{
			sessionMenu.close();
			requestReconnect(new Point(bitmap.getWidth(), bitmap.getHeight()), true,
			                 R.string.session_sound_starting);
			return;
		}
		session.setSoundOn(on);
		applySound();
	}

	@Override public void onMenuMouseMode(boolean modern)
	{
		applySessionMouseInputMode(session,
		                           modern ? MOUSE_INPUT_MODE_MODERN : MOUSE_INPUT_MODE_CLASSIC);
		// the home screen gets this intent back and remembers the choice for this computer
		getIntent().putExtra(EXTRA_MOUSE_INPUT_MODE, sessionMouseInputMode);
		updateModernHint();
		if (!modern)
			keepCursorVisible();
		updateMouseCursorIndicator(currentTouchpadCursor());
	}

	@Override public void onMenuLeave()
	{
		detachSessionActivity();
	}

	@Override public void onMenuDisconnect()
	{
		showKeyboard(false, false);
		requestSessionDisconnect(true);
	}

	private boolean isOutsideDesktop(int x, int y)
	{
		return bitmap == null || x < -DESKTOP_EDGE_TOLERANCE || y < -DESKTOP_EDGE_TOLERANCE ||
		    x >= bitmap.getWidth() + DESKTOP_EDGE_TOLERANCE ||
		    y >= bitmap.getHeight() + DESKTOP_EDGE_TOLERANCE;
	}

	private void sendClick(Point position, boolean left)
	{
		// first the move, like a real mouse, so the target knows that the cursor is over it
		sendMoveEventNow(position);
		sendCursorEventSafe(position.x, position.y,
		                    left ? Mouse.getLeftButtonEvent(this, true)
		                         : Mouse.getRightButtonEvent(this, true));
		sendCursorEventSafe(position.x, position.y,
		                    left ? Mouse.getLeftButtonEvent(this, false)
		                         : Mouse.getRightButtonEvent(this, false));
	}

	@Override public void onSessionViewSingleTap(int x, int y)
	{
		if (isModernMouseInputMode() && isOutsideDesktop(x, y))
			return;
		sendClick(resolveGestureCursor(x, y), true);
		autoKeyboard.onTap();
	}

	@Override public void onSessionViewDoubleTap(int x, int y)
	{
		final Point position = resolveGestureCursor(x, y);
		sendClick(position, true);
		sendClick(position, true);
		autoKeyboard.onTap();
	}

	@Override public void onSessionViewHold(int x, int y)
	{
		if (isModernMouseInputMode() && !isOutsideDesktop(x, y))
			sendMoveEventNow(resolveGestureCursor(x, y));
	}

	@Override public void onSessionViewRightClick(int x, int y)
	{
		if (isModernMouseInputMode() && isOutsideDesktop(x, y))
			return;
		sendClick(resolveGestureCursor(x, y), false);
	}

	@Override public void onSessionViewDragStart(int x, int y)
	{
		final Point position = resolveGestureCursor(x, y);
		sendMoveEventNow(position);
		sendCursorEventSafe(position.x, position.y, Mouse.getLeftButtonEvent(this, true));
		touchpadLeftButtonDown = true;
	}

	@Override public void onSessionViewDragMove(int x, int y, float dx, float dy)
	{
		if (isModernMouseInputMode())
			sendMoveEvent(moveTouchpadCursorAbsolute(x, y));
		else
			moveCursorByFinger(dx, dy);
	}

	@Override public void onSessionViewDragEnd(int x, int y)
	{
		if (!touchpadLeftButtonDown)
			return;
		touchpadLeftButtonDown = false;
		final Point position = resolveGestureCursor(x, y);
		sendMoveEventNow(position);
		sendCursorEventSafe(position.x, position.y, Mouse.getLeftButtonEvent(this, false));
	}

	private void moveCursorByFinger(float dx, float dy)
	{
		sendMoveEvent(moveTouchpadCursor(dx, dy));
		keepCursorVisible();
	}

	// when the desktop is larger than the screen, the visible part follows the cursor
	private void keepCursorVisible()
	{
		final Point cursor = currentTouchpadCursor();
		final float zoom = sessionView.getZoom();
		final float margin = 48.0f * getResources().getDisplayMetrics().density;
		final int dx = distanceToVisible(sessionView.getContentOffsetX(zoom) + cursor.x * zoom -
		                                     scrollView.getScrollX(),
		                                 scrollView.getWidth(), margin);
		final int dy = distanceToVisible(sessionView.getContentOffsetY(zoom) + cursor.y * zoom -
		                                     scrollView.getScrollY(),
		                                 scrollView.getHeight(), margin);
		if (dx != 0 || dy != 0)
			scrollView.scrollBy(dx, dy);
	}

	private static int distanceToVisible(float position, int size, float wantedMargin)
	{
		final float margin = Math.min(wantedMargin, size / 4.0f);
		if (position < margin)
			return Math.round(position - margin);
		if (position > size - margin)
			return Math.round(position - (size - margin));
		return 0;
	}

	private boolean canPanView()
	{
		if (bitmap == null)
			return false;
		final float zoom = sessionView.getZoom();
		final float tolerance = 8.0f * getResources().getDisplayMetrics().density;
		return bitmap.getWidth() * zoom > scrollView.getWidth() + tolerance ||
		    bitmap.getHeight() * zoom > scrollView.getHeight() + tolerance;
	}

	@Override public boolean onSessionViewSwipeStart(int x, int y)
	{
		if (!isModernMouseInputMode())
		{
			lastTouchpadMoveTime = SystemClock.uptimeMillis();
			return false;
		}
		swipePansView = canPanView();
		panRestX = 0.0f;
		panRestY = 0.0f;
		if (!swipePansView)
			startWheel(moveTouchpadCursorAbsolute(x, y));
		return true;
	}

	@Override public void onSessionViewSwipe(float dx, float dy)
	{
		if (!isModernMouseInputMode())
			moveCursorByFinger(dx, dy);
		else if (swipePansView)
			panView(dx, dy);
		else
			turnWheel(dx, dy);
	}

	private void panView(float dx, float dy)
	{
		panRestX -= dx;
		panRestY -= dy;
		final int stepX = (int)panRestX;
		final int stepY = (int)panRestY;
		panRestX -= stepX;
		panRestY -= stepY;
		scrollView.scrollBy(stepX, stepY);
	}

	@Override public void onSessionViewScrollStart(int x, int y)
	{
		startWheel(resolveGestureCursor(x, y));
	}

	@Override public void onSessionViewScroll(float dx, float dy)
	{
		turnWheel(dx, dy);
	}

	private void startWheel(Point position)
	{
		wheelAxis = WHEEL_AXIS_UNDECIDED;
		wheelRestX = 0.0f;
		wheelRestY = 0.0f;
		wheelPosition = position;
		// Windows scrolls what is under the cursor
		sendMoveEventNow(position);
	}

	// The content follows the fingers: moving them down shows what is above.
	private void turnWheel(float dx, float dy)
	{
		final float step = WHEEL_STEP_DP * getResources().getDisplayMetrics().density;
		wheelRestX += dx;
		wheelRestY += dy;
		if (wheelAxis == WHEEL_AXIS_UNDECIDED)
		{
			if (Math.max(Math.abs(wheelRestX), Math.abs(wheelRestY)) < step / 2.0f)
				return;
			// one axis per gesture; the first notch comes early so the reaction feels immediate
			if (Math.abs(wheelRestY) >= Math.abs(wheelRestX))
			{
				wheelAxis = WHEEL_AXIS_VERTICAL;
				wheelRestY = Math.copySign(Math.max(step, Math.abs(wheelRestY)), wheelRestY);
			}
			else
			{
				wheelAxis = WHEEL_AXIS_HORIZONTAL;
				wheelRestX = Math.copySign(Math.max(step, Math.abs(wheelRestX)), wheelRestX);
			}
		}

		if (wheelAxis == WHEEL_AXIS_VERTICAL)
		{
			final int notches = (int)(wheelRestY / step);
			wheelRestY -= notches * step;
			sendWheelNotches(notches, false);
		}
		else
		{
			final int notches = (int)(wheelRestX / step);
			wheelRestX -= notches * step;
			sendWheelNotches(-notches, true);
		}
	}

	private void sendWheelNotches(int notches, boolean horizontal)
	{
		final boolean invert =
		    !horizontal && ApplicationSettingsActivity.getInvertScrolling(this);
		final int rotation = ((notches > 0) != invert) ? WHEEL_NOTCH : -WHEEL_NOTCH;
		for (int i = Math.abs(notches); i > 0; i--)
			sendCursorEventSafe(wheelPosition.x, wheelPosition.y,
			                    Mouse.getWheelEvent(rotation, horizontal));
	}

	@Override
	public void onSessionViewPinch(float focusX, float focusY, float scale, float dx, float dy)
	{
		final int[] location = new int[2];
		scrollView.getLocationOnScreen(location);
		zoomAround(sessionView.getZoom() * scale, focusX - location[0], focusY - location[1], dx,
		           dy);
	}

	@Override public void onSessionViewPinchEnd()
	{
		// close to "fits the screen" is taken as exactly that
		if (Math.abs(sessionView.getZoom() / fitZoom - 1.0f) < 0.06f)
			zoomAround(fitZoom, scrollView.getWidth() / 2.0f, scrollView.getHeight() / 2.0f, 0, 0);
	}

	/**
	 * Changes the zoom so that the point of the desktop that was under the fingers stays under them.
	 *
	 * @param focusX position in the visible area, after the fingers moved by dx
	 * @param focusY position in the visible area, after the fingers moved by dy
	 */
	private void zoomAround(float zoom, float focusX, float focusY, float dx, float dy)
	{
		final float oldZoom = sessionView.getZoom();
		final float newZoom =
		    Math.max(sessionView.getMinZoom(), Math.min(zoom, SessionView.MAX_SCALE_FACTOR));
		final float desktopX = (scrollView.getTargetScrollX() + focusX - dx -
		                        sessionView.getContentOffsetX(oldZoom)) /
		                       oldZoom;
		final float desktopY = (scrollView.getTargetScrollY() + focusY - dy -
		                        sessionView.getContentOffsetY(oldZoom)) /
		                       oldZoom;
		sessionView.setZoom(newZoom);
		scrollView.scrollToAfterLayout(
		    Math.round(desktopX * newZoom + sessionView.getContentOffsetX(newZoom) - focusX),
		    Math.round(desktopY * newZoom + sessionView.getContentOffsetY(newZoom) - focusY));
		scrollView.post(new Runnable() {
			@Override public void run()
			{
				updateMouseCursorIndicator(currentTouchpadCursor());
			}
		});
	}

	private void zoomByStep(float step)
	{
		zoomAround(sessionView.getZoom() + step, scrollView.getWidth() / 2.0f,
		           scrollView.getHeight() / 2.0f, 0, 0);
		zoomControls.setIsZoomInEnabled(!sessionView.isAtMaxZoom());
		zoomControls.setIsZoomOutEnabled(!sessionView.isAtMinZoom());
	}

	@Override public void onSessionViewMouse(int x, int y, int buttonsDown, int buttonsUp)
	{
		final Point position = moveTouchpadCursorAbsolute(x, y);
		if (buttonsDown == 0 && buttonsUp == 0)
		{
			sendMoveEvent(position);
			return;
		}
		sendMoveEventNow(position);
		sendMouseButtons(position, buttonsUp, false);
		sendMouseButtons(position, buttonsDown, true);
	}

	private void sendMouseButtons(Point position, int buttons, boolean down)
	{
		if ((buttons & MotionEvent.BUTTON_PRIMARY) != 0)
			sendCursorEventSafe(position.x, position.y, Mouse.getLeftButtonEvent(this, down));
		if ((buttons & MotionEvent.BUTTON_SECONDARY) != 0)
			sendCursorEventSafe(position.x, position.y, Mouse.getRightButtonEvent(this, down));
		if ((buttons & MotionEvent.BUTTON_TERTIARY) != 0)
			sendCursorEventSafe(position.x, position.y, Mouse.getMiddleButtonEvent(down));
	}

	// ****************************************************************************
	// TouchPointerView.TouchPointerListener
	@Override public void onTouchPointerClose()
	{
		setTouchPointerEnabled(false);
	}

	private Point mapScreenCoordToSessionCoord(int x, int y)
	{
		final float zoom = sessionView.getZoom();
		int mappedX =
		    (int)((x + scrollView.getScrollX() - sessionView.getContentOffsetX(zoom)) / zoom);
		int mappedY =
		    (int)((y + scrollView.getScrollY() - sessionView.getContentOffsetY(zoom)) / zoom);
		if (bitmap != null)
		{
			mappedX = clampInt(mappedX, 0, Math.max(0, bitmap.getWidth() - 1));
			mappedY = clampInt(mappedY, 0, Math.max(0, bitmap.getHeight() - 1));
		}
		return new Point(mappedX, mappedY);
	}

	@Override public void onTouchPointerLeftClick(int x, int y, boolean down)
	{
		Point p = mapScreenCoordToSessionCoord(x, y);
		sendCursorEventSafe(p.x, p.y, Mouse.getLeftButtonEvent(this, down));
	}

	@Override public void onTouchPointerRightClick(int x, int y, boolean down)
	{
		Point p = mapScreenCoordToSessionCoord(x, y);
		sendCursorEventSafe(p.x, p.y, Mouse.getRightButtonEvent(this, down));
	}

	@Override public void onTouchPointerMove(int x, int y)
	{
		Point p = mapScreenCoordToSessionCoord(x, y);
		sendCursorEventSafe(p.x, p.y, Mouse.getMoveEvent());

		if (ApplicationSettingsActivity.getAutoScrollTouchPointer(this) &&
		    !uiHandler.hasMessages(UIHandler.SCROLLING_REQUESTED))
		{
			Log.v(TAG, "Starting auto-scroll");
			uiHandler.sendEmptyMessageDelayed(UIHandler.SCROLLING_REQUESTED, SCROLLING_TIMEOUT);
		}
	}

	@Override public void onTouchPointerScroll(boolean down)
	{
		sendCursorEventSafe(0, 0, Mouse.getScrollEvent(this, down));
	}

	@Override public void onTouchPointerToggleKeyboard()
	{
		showKeyboard(!sysKeyboardVisible, false);
	}

	@Override public void onTouchPointerToggleExtKeyboard()
	{
		showKeyboard(false, !extKeyboardVisible);
	}

	@Override public void onTouchPointerResetScrollZoom()
	{
		fitSessionToScreen(true);
	}

	@Override public boolean onGenericMotionEvent(MotionEvent e)
	{
		super.onGenericMotionEvent(e);
		if (e.getAction() == MotionEvent.ACTION_SCROLL)
		{
			// a positive value means that the wheel was turned away from the user: scroll up
			final boolean invert = ApplicationSettingsActivity.getInvertScrolling(this);
			mouseWheelRestY +=
			    e.getAxisValue(MotionEvent.AXIS_VSCROLL) * WHEEL_NOTCH * (invert ? -1 : 1);
			mouseWheelRestX += e.getAxisValue(MotionEvent.AXIS_HSCROLL) * WHEEL_NOTCH;
			mouseWheelRestY = sendMouseWheel(mouseWheelRestY, false);
			mouseWheelRestX = sendMouseWheel(mouseWheelRestX, true);
		}
		return true;
	}

	// sends the whole part and returns the rest
	private float sendMouseWheel(float amount, boolean horizontal)
	{
		final Point position = currentTouchpadCursor();
		int rotation = Math.round(amount);
		final float rest = amount - rotation;
		while (rotation != 0)
		{
			final int part = clampInt(rotation, -WHEEL_NOTCH, WHEEL_NOTCH);
			sendCursorEventSafe(position.x, position.y, Mouse.getWheelEvent(part, horizontal));
			rotation -= part;
		}
		return rest;
	}

	// ****************************************************************************
	// ClipboardManagerProxy.OnClipboardChangedListener
	@Override public void onClipboardChanged(String data)
	{
		if (data == null || data.isEmpty() || data.equals(sharedClipboardText))
			return;
		if (!canSendInputEvents() || session == null)
			return;
		final long instance = session.getInstance();
		if (instance == 0)
			return;
		if (LibFreeRDP.sendClipboardData(instance, data))
			sharedClipboardText = data;
	}

	private class UIHandler extends Handler
	{

		public static final int REFRESH_SESSIONVIEW = 1;
		public static final int DISPLAY_TOAST = 2;
		public static final int HIDE_ZOOMCONTROLS = 3;
		public static final int SEND_MOVE_EVENT = 4;
		public static final int SHOW_DIALOG = 5;
		public static final int GRAPHICS_CHANGED = 6;
		public static final int SCROLLING_REQUESTED = 7;
		public static final int SHOW_ZOOMCONTROLS = 8;

		UIHandler()
		{
			super();
		}

		@Override public void handleMessage(Message msg)
		{
			switch (msg.what)
			{
				case GRAPHICS_CHANGED:
				{
					sessionView.onSurfaceChange(session);
					scrollView.requestLayout();
					sessionView.post(new Runnable() {
						@Override public void run()
						{
							fitSessionToScreen(false);
						}
					});
					break;
				}
				case REFRESH_SESSIONVIEW:
				{
					sessionView.invalidateRegion();
					break;
				}
				case DISPLAY_TOAST:
				{
					Toast errorToast = Toast.makeText(getApplicationContext(), msg.obj.toString(),
					                                  Toast.LENGTH_LONG);
					errorToast.show();
					break;
				}
				case HIDE_ZOOMCONTROLS:
				{
					if (zoomControls.isShown())
						zoomControls.hide();
					break;
				}
				case SHOW_ZOOMCONTROLS:
				{
					if (!zoomControls.isShown())
						zoomControls.show();

					break;
				}
				case SEND_MOVE_EVENT:
				{
					sendMoveEventNow(new Point(msg.arg1, msg.arg2));
					break;
				}
				case SHOW_DIALOG:
				{
					// create and show the dialog
					((Dialog)msg.obj).show();
					break;
				}
				case SCROLLING_REQUESTED:
				{
					int scrollX = 0;
					int scrollY = 0;
					float[] pointerPos = touchPointerView.getPointerPosition();

					if (pointerPos[0] > (screen_width - touchPointerView.getPointerWidth()))
						scrollX = SCROLLING_DISTANCE;
					else if (pointerPos[0] < 0)
						scrollX = -SCROLLING_DISTANCE;

					if (pointerPos[1] > (screen_height - touchPointerView.getPointerHeight()))
						scrollY = SCROLLING_DISTANCE;
					else if (pointerPos[1] < 0)
						scrollY = -SCROLLING_DISTANCE;

					scrollView.scrollBy(scrollX, scrollY);

					// see if we reached the min/max scroll positions
					if (scrollView.getScrollX() == 0 ||
					    scrollView.getScrollX() == (sessionView.getWidth() - scrollView.getWidth()))
						scrollX = 0;
					if (scrollView.getScrollY() == 0 ||
					    scrollView.getScrollY() ==
					        (sessionView.getHeight() - scrollView.getHeight()))
						scrollY = 0;

					if (scrollX != 0 || scrollY != 0)
						uiHandler.sendEmptyMessageDelayed(SCROLLING_REQUESTED, SCROLLING_TIMEOUT);
					else
						Log.v(TAG, "Stopping auto-scroll");
					break;
				}
			}
		}
	}

	private class LibFreeRDPBroadcastReceiver extends BroadcastReceiver
	{
		@Override public void onReceive(Context context, Intent intent)
		{
			// still got a valid session?
			if (session == null)
				return;

			// is this event for the current session?
			if (session.getInstance() != intent.getExtras().getLong(GlobalApp.EVENT_PARAM, -1))
				return;

			switch (intent.getExtras().getInt(GlobalApp.EVENT_TYPE, -1))
			{
				case GlobalApp.FREERDP_EVENT_CONNECTION_SUCCESS:
					OnConnectionSuccess(context);
					break;

				case GlobalApp.FREERDP_EVENT_CONNECTION_FAILURE:
					OnConnectionFailure(context);
					break;
				case GlobalApp.FREERDP_EVENT_DISCONNECTED:
					OnDisconnected(context);
					break;
			}
		}

		private void OnConnectionSuccess(Context context)
		{
			Log.v(TAG, "OnConnectionSuccess");
			connectionActive = true;
			reconnectInProgress = false;
			lastRemoteResizeWidth = -1;
			lastRemoteResizeHeight = -1;
			applyImmersiveMode();

			// bind session
			bindSession();
			sendPhoneClipboard();
			setTouchPointerEnabled(false);
			applyMouseInputMode();
			sessionView.post(new Runnable() {
				@Override public void run()
				{
					fitSessionToScreen(true);
					requestRemoteResizeIfNeeded();
				}
			});

			if (progressDialog != null)
			{
				progressDialog.dismiss();
				progressDialog = null;
			}

			if (session.getBookmark() == null)
			{
				// Return immediately if we launch from URI
				return;
			}

			// add hostname to history if quick connect was used
			Bundle bundle = getIntent().getExtras();
			if (bundle != null && bundle.containsKey(PARAM_CONNECTION_REFERENCE))
			{
				if (ConnectionReference.isHostnameReference(
				        bundle.getString(PARAM_CONNECTION_REFERENCE)))
				{
					assert session.getBookmark().getType() == BookmarkBase.TYPE_MANUAL;
					String item = session.getBookmark().<ManualBookmark>get().getHostname();
					if (!GlobalApp.getQuickConnectHistoryGateway().historyItemExists(item))
						GlobalApp.getQuickConnectHistoryGateway().addHistoryItem(item);
				}
			}
		}

		private void OnConnectionFailure(Context context)
		{
			Log.v(TAG, "OnConnectionFailure");
			if (continuePendingReconnect())
			{
				return;
			}
			connectionActive = false;
			sessionMenu.close();
			if (sessionView != null)
				sessionView.removeCallbacks(remoteResizeRunnable);
			reconnectInProgress = false;

			// remove pending move events
			uiHandler.removeMessages(UIHandler.SEND_MOVE_EVENT);

			if (progressDialog != null)
			{
				progressDialog.dismiss();
				progressDialog = null;
			}

			refreshLastConnectionError();
			Log.i(TAG, "OnConnectionFailure lastError='" + lastConnectionError + "'");
			if (lastConnectionError.isEmpty())
			{
				lastConnectionError = "Unknown connection error";
			}
			if (connectCancelledByUser)
			{
				// stopped by the user: nothing failed, so there is nothing to report
				lastConnectionError = "";
			}
			final boolean successResult = isSuccessErrorText(lastConnectionError);
			if (!hasFailureError())
			{
				if (!successResult)
					lastConnectionError = "";
				clearPendingReconnect();
				releaseCurrentSessionFromRegistry();
				closeSessionActivity(successResult ? RESULT_OK : RESULT_CANCELED);
				return;
			}

			// post error message on UI thread
			if (!connectCancelledByUser)
				uiHandler.sendMessage(
				    Message.obtain(null, UIHandler.DISPLAY_TOAST,
				                   getResources().getText(R.string.error_connection_failure) + ": " +
				                       lastConnectionError));
			clearPendingReconnect();
			releaseCurrentSessionFromRegistry();
			closeSessionActivity(RESULT_CANCELED);
		}

		private void OnDisconnected(Context context)
		{
			Log.v(TAG, "OnDisconnected");
			if (continuePendingReconnect())
			{
				return;
			}
			connectionActive = false;
			sessionMenu.close();
			if (sessionView != null)
				sessionView.removeCallbacks(remoteResizeRunnable);
			reconnectInProgress = false;

			// remove pending move events
			uiHandler.removeMessages(UIHandler.SEND_MOVE_EVENT);

			if (progressDialog != null)
			{
				progressDialog.dismiss();
				progressDialog = null;
			}

			refreshLastConnectionError();
			Log.i(TAG, "OnDisconnected lastError='" + lastConnectionError + "'");
			final boolean successResult = isSuccessErrorText(lastConnectionError);
			if (hasFailureError())
			{
				uiHandler.sendMessage(
				    Message.obtain(null, UIHandler.DISPLAY_TOAST,
				                   getResources().getText(R.string.error_connection_failure) + ": " +
				                       lastConnectionError));
				clearPendingReconnect();
				releaseCurrentSessionFromRegistry();
				closeSessionActivity(RESULT_CANCELED);
			}
			else
			{
				if (!successResult)
					lastConnectionError = "";
				clearPendingReconnect();
				releaseCurrentSessionFromRegistry();
				closeSessionActivity(successResult ? RESULT_OK : RESULT_CANCELED);
			}
		}
	}
}
