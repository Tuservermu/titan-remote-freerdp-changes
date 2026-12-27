/*
   Android FreeRDP JNI Wrapper

   Copyright 2013 Thincast Technologies GmbH, Author: Martin Fleisz

   This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
   If a copy of the MPL was not distributed with this file, You can obtain one at
   http://mozilla.org/MPL/2.0/.
*/

package com.freerdp.freerdpcore.services;

import android.content.Context;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import androidx.collection.LongSparseArray;

import com.freerdp.freerdpcore.application.GlobalApp;
import com.freerdp.freerdpcore.application.SessionState;
import com.freerdp.freerdpcore.domain.BookmarkBase;
import com.freerdp.freerdpcore.domain.ManualBookmark;
import com.freerdp.freerdpcore.presentation.ApplicationSettingsActivity;

import java.util.ArrayList;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class LibFreeRDP
{
	private static final String TAG = "LibFreeRDP";
	private static final String ARG_DYNAMIC_RESOLUTION = "/dynamic-resolution";
	private static final String ARG_AUTO_RECONNECT = "/auto-reconnect";
	private static final String ARG_AUTO_RECONNECT_MAX_RETRIES =
	    "/auto-reconnect-max-retries:20";
	private static final String ARG_HEARTBEAT = "/heartbeat";
	private static final String ARG_KBD_UNICODE_ON = "/kbd:unicode:on";
	private static EventListener listener;
	private static boolean mHasH264 = false;

	private static final LongSparseArray<Boolean> mInstanceState = new LongSparseArray<>();
	private static final LongSparseArray<Boolean> mInstanceInputEnabled = new LongSparseArray<>();
	private static final LongSparseArray<String> mInstanceError = new LongSparseArray<>();
	// Instances whose connection thread is running, from "Connecting" to its last callback. The
	// thread uses the native instance all this time, so the instance must not be freed.
	private static final LongSparseArray<Boolean> mInstanceBusy = new LongSparseArray<>();
	// Busy instances that nobody needs any more; they are freed when their thread ends.
	private static final LongSparseArray<Boolean> mInstanceToFree = new LongSparseArray<>();

	public static final long VERIFY_CERT_FLAG_NONE = 0x00;
	public static final long VERIFY_CERT_FLAG_LEGACY = 0x02;
	public static final long VERIFY_CERT_FLAG_REDIRECT = 0x10;
	public static final long VERIFY_CERT_FLAG_GATEWAY = 0x20;
	public static final long VERIFY_CERT_FLAG_CHANGED = 0x40;
	public static final long VERIFY_CERT_FLAG_MISMATCH = 0x80;
	public static final long VERIFY_CERT_FLAG_MATCH_LEGACY_SHA1 = 0x100;
	public static final long VERIFY_CERT_FLAG_FP_IS_PEM = 0x200;

	private static boolean tryLoad(String[] libraries)
	{
		boolean success = false;
		final String LD_PATH = System.getProperty("java.library.path");
		for (String lib : libraries)
		{
			try
			{
				Log.v(TAG, "Trying to load library " + lib + " from LD_PATH: " + LD_PATH);
				System.loadLibrary(lib);
				success = true;
			}
			catch (UnsatisfiedLinkError e)
			{
				Log.e(TAG, "Failed to load library " + lib + ": " + e);
				success = false;
				break;
			}
		}

		return success;
	}

	private static boolean tryLoad(String library)
	{
		return tryLoad(new String[] { library });
	}

	static
	{
		try
		{
			System.loadLibrary("freerdp-android");

			/* Load dependent libraries too to trigger JNI_OnLoad calls */
			String version = freerdp_get_jni_version();
			String[] versions = version.split("[\\.-]");
			if (versions.length > 0)
			{
				if (!tryLoad(new String[] { "freerdp-client" + versions[0], "freerdp" + versions[0],
					                    "winpr" + versions[0] }))
				{
					if (!tryLoad(new String[] { "freerdp-client", "freerdp", "winpr" }))
						throw new UnsatisfiedLinkError("Failed to load dependent FreeRDP libraries");
				}
			}
			Pattern pattern = Pattern.compile("^(\\d+)\\.(\\d+)\\.(\\d+).*");
			Matcher matcher = pattern.matcher(version);
			if (!matcher.matches() || (matcher.groupCount() < 3))
				throw new RuntimeException("APK broken: native library version " + version +
				                           " does not meet requirements!");
			int major = Integer.parseInt(Objects.requireNonNull(matcher.group(1)));
			int minor = Integer.parseInt(Objects.requireNonNull(matcher.group(2)));
			int patch = Integer.parseInt(Objects.requireNonNull(matcher.group(3)));

			if (major > 2)
				mHasH264 = freerdp_has_h264();
			else if (minor > 5)
				mHasH264 = freerdp_has_h264();
			else if ((minor == 5) && (patch >= 1))
				mHasH264 = freerdp_has_h264();
			else
				throw new RuntimeException("APK broken: native library version " + version +
				                           " does not meet requirements!");
			Log.i(TAG, "Successfully loaded native library. H264 is " +
			               (mHasH264 ? "supported" : "not available"));
		}
		catch (UnsatisfiedLinkError e)
		{
			Log.e(TAG, "Failed to load library: " + e);
			throw e;
		}
	}

	public static boolean hasH264Support()
	{
		return mHasH264;
	}

	private static native boolean freerdp_has_h264();

	private static native String freerdp_get_jni_version();

	private static native String freerdp_get_version();

	private static native String freerdp_get_build_revision();

	private static native String freerdp_get_build_config();

	private static native long freerdp_new(Context context);

	private static native void freerdp_free(long inst);

	private static native boolean freerdp_parse_arguments(long inst, String[] args);

	private static native boolean freerdp_connect(long inst);

	private static native boolean freerdp_disconnect(long inst);

	private static native boolean freerdp_update_graphics(long inst, Bitmap bitmap, int x, int y,
	                                                      int width, int height);

	private static native boolean freerdp_send_cursor_event(long inst, int x, int y, int flags);

	private static native boolean freerdp_send_monitor_layout(long inst, int width, int height);
	private static native boolean freerdp_supports_monitor_layout(long inst);

	private static native boolean freerdp_send_key_event(long inst, int keycode, boolean down);

	private static native boolean freerdp_send_unicodekey_event(long inst, int keycode,
	                                                            boolean down);

	private static native boolean freerdp_send_clipboard_data(long inst, String data);

	private static native void freerdp_set_sound_on(long inst, boolean on);

	private static native String freerdp_get_last_error_string(long inst);

	public static String getLastError(long inst)
	{
		String overriddenError = getInstanceError(inst);
		if (overriddenError != null && !overriddenError.isEmpty())
		{
			return overriddenError;
		}
		String nativeError = freerdp_get_last_error_string(inst);
		if (nativeError == null)
		{
			return "";
		}
		return nativeError;
	}

	private static void setInstanceError(long inst, String error)
	{
		synchronized (mInstanceError)
		{
			if ((error == null) || error.isEmpty())
			{
				mInstanceError.remove(inst);
			}
			else
			{
				mInstanceError.put(inst, error);
			}
		}
	}

	private static void clearInstanceError(long inst)
	{
		setInstanceError(inst, null);
	}

	private static String getInstanceError(long inst)
	{
		synchronized (mInstanceError)
		{
			return mInstanceError.get(inst);
		}
	}

	public static void setEventListener(EventListener l)
	{
		listener = l;
	}

	public static long newInstance(Context context)
	{
		return freerdp_new(context);
	}

	public static void freeInstance(long inst)
	{
		synchronized (mInstanceState)
		{
			setInputEnabledLocked(inst, false);
			if (mInstanceBusy.get(inst, false) && !mInstanceState.get(inst, false))
			{
				// Still connecting. Waiting here could block the screen, and the thread may itself
				// wait for an answer from the screen, so the end of the thread frees the instance.
				mInstanceToFree.put(inst, true);
				freerdp_disconnect(inst);
				return;
			}
			if (mInstanceState.get(inst, false))
			{
				freerdp_disconnect(inst);
			}
			// Also wait for the last callback: a new instance may get the same address.
			while (mInstanceState.get(inst, false) || mInstanceBusy.get(inst, false))
			{
				try
				{
					mInstanceState.wait();
				}
				catch (InterruptedException e)
				{
					throw new RuntimeException();
				}
			}
			mInstanceState.remove(inst);
			mInstanceInputEnabled.remove(inst);
		}
		clearInstanceError(inst);
		freerdp_free(inst);
	}

	/** Call before the thread that connects is started. */
	public static void beginConnection(long inst)
	{
		synchronized (mInstanceState)
		{
			mInstanceBusy.put(inst, true);
		}
	}

	/** Is the instance connecting, connected or closing? */
	public static boolean isInstanceBusy(long inst)
	{
		synchronized (mInstanceState)
		{
			return mInstanceBusy.get(inst, false) || mInstanceState.get(inst, false);
		}
	}

	// The connection thread does not use the instance after its last callback.
	private static void endConnection(final long inst)
	{
		final boolean free;
		synchronized (mInstanceState)
		{
			mInstanceBusy.remove(inst);
			free = mInstanceToFree.get(inst, false);
			mInstanceToFree.remove(inst);
			mInstanceState.notifyAll();
		}
		if (free)
		{
			clearInstanceError(inst);
			new Handler(Looper.getMainLooper()).post(() -> freerdp_free(inst));
		}
	}

	public static boolean connect(long inst)
	{
		final boolean unwanted;
		synchronized (mInstanceState)
		{
			mInstanceBusy.put(inst, true);
			unwanted = mInstanceToFree.get(inst, false);
			if (mInstanceState.get(inst, false))
			{
				throw new RuntimeException("instance already connected");
			}
			setInputEnabledLocked(inst, false);
		}
		String configError = getInstanceError(inst);
		if ((configError != null) && !configError.isEmpty())
		{
			Log.w(TAG, "connect aborted: " + configError);
			OnConnectionFailure(inst);
			return false;
		}
		if (unwanted || !freerdp_connect(inst))
		{
			OnConnectionFailure(inst);
			return false;
		}
		return true;
	}

	public static boolean disconnect(long inst)
	{
		synchronized (mInstanceState)
		{
			setInputEnabledLocked(inst, false);
			if (mInstanceState.get(inst, false))
			{
				return freerdp_disconnect(inst);
			}
			return true;
		}
	}

	public static boolean cancelConnection(long inst)
	{
		synchronized (mInstanceState)
		{
			setInputEnabledLocked(inst, false);
			if (mInstanceBusy.get(inst, false) || mInstanceState.get(inst, false))
			{
				return freerdp_disconnect(inst);
			}
			return true;
		}
	}

	public static boolean isInstanceConnected(long inst)
	{
		synchronized (mInstanceState)
		{
			return mInstanceState.get(inst, false);
		}
	}

	private static String addFlag(String name, boolean enabled)
	{
		if (enabled)
		{
			return "+" + name;
		}
		return "-" + name;
	}

	private static boolean hasOption(ArrayList<String> args, String optionName)
	{
		final String optionPrefix = "/" + optionName;
		for (String arg : args)
		{
			if (arg == null)
				continue;
			if (arg.equals(optionPrefix) || arg.startsWith(optionPrefix + ":"))
				return true;
		}
		return false;
	}

	private static void appendDefaultStabilityArgs(ArrayList<String> args)
	{
		if (!hasOption(args, "auto-reconnect"))
			args.add(ARG_AUTO_RECONNECT);
		if (!hasOption(args, "auto-reconnect-max-retries"))
			args.add(ARG_AUTO_RECONNECT_MAX_RETRIES);
		if (!hasOption(args, "heartbeat"))
			args.add(ARG_HEARTBEAT);
	}

	private static boolean parseWithDynamicResolutionFallback(long inst, ArrayList<String> args,
	                                                          String source)
	{
		boolean addedDynamicResolution = false;
		if (!args.contains(ARG_DYNAMIC_RESOLUTION))
		{
			args.add(ARG_DYNAMIC_RESOLUTION);
			addedDynamicResolution = true;
		}

		String[] arrayArgs = args.toArray(new String[0]);
		// The arguments hold the password, so they never go to the log.
		boolean parsed = freerdp_parse_arguments(inst, arrayArgs);
		Log.i(TAG, source + " parsed=" + parsed);

		if (!parsed && addedDynamicResolution)
		{
			// Keep compatibility with older builds that might not understand this option.
			args.remove(ARG_DYNAMIC_RESOLUTION);
			arrayArgs = args.toArray(new String[0]);
			Log.w(TAG, source + " retry without " + ARG_DYNAMIC_RESOLUTION);
			parsed = freerdp_parse_arguments(inst, arrayArgs);
			Log.i(TAG, source + " parsed(retry)=" + parsed);
		}

		return parsed;
	}

	public static boolean setConnectionInfo(Context context, long inst, BookmarkBase bookmark)
	{
		clearInstanceError(inst);

		BookmarkBase.ScreenSettings screenSettings = bookmark.getActiveScreenSettings();
		BookmarkBase.AdvancedSettings advanced = bookmark.getAdvancedSettings();
		BookmarkBase.DebugSettings debug = bookmark.getDebugSettings();

		String arg;
		ArrayList<String> args = new ArrayList<>();

		args.add(TAG);
		args.add("/gdi:sw");

		final String clientName = ApplicationSettingsActivity.getClientName(context);
		if (!clientName.isEmpty())
		{
			args.add("/client-hostname:" + clientName);
		}
		String certName = "";
		if (bookmark.getType() != BookmarkBase.TYPE_MANUAL)
		{
			setInstanceError(inst, "Unsupported bookmark type for FreeRDP connection.");
			return false;
		}

		int port = bookmark.<ManualBookmark>get().getPort();
		String hostname = bookmark.<ManualBookmark>get().getHostname();

		args.add("/v:" + hostname);
		args.add("/port:" + port);

		arg = bookmark.getUsername();
		if (!arg.isEmpty())
		{
			args.add("/u:" + arg);
		}
		arg = bookmark.getDomain();
		if (!arg.isEmpty())
		{
			args.add("/d:" + arg);
		}
		arg = bookmark.getPassword();
		if (!arg.isEmpty())
		{
			args.add("/p:" + arg);
		}

		args.add(
		    String.format("/size:%dx%d", screenSettings.getWidth(), screenSettings.getHeight()));
		args.add("/bpp:" + screenSettings.getColors());

		if (advanced.getConsoleMode())
		{
			args.add("/admin");
		}

		switch (advanced.getSecurity())
		{
			case 3: // NLA
				args.add("/sec:nla");
				break;
			case 2: // TLS
				args.add("/sec:tls");
				break;
			case 1: // RDP
				args.add("/sec:rdp");
				break;
			default:
				break;
		}

		if (!certName.isEmpty())
		{
			args.add("/cert-name:" + certName);
		}

		BookmarkBase.PerformanceFlags flags = bookmark.getActivePerformanceFlags();
		if (flags.getRemoteFX())
		{
			args.add("/rfx");
			args.add("/network:auto");
		}

		if (flags.getGfx())
		{
			args.add("/gfx");
			args.add("/network:auto");
		}

		if (flags.getH264() && mHasH264)
		{
			args.add("/gfx:AVC444");
			args.add("/network:auto");
		}

		args.add(addFlag("wallpaper", flags.getWallpaper()));
		args.add(addFlag("window-drag", flags.getFullWindowDrag()));
		args.add(addFlag("menu-anims", flags.getMenuAnimations()));
		args.add(addFlag("themes", flags.getTheming()));
		args.add(addFlag("fonts", flags.getFontSmoothing()));
		args.add(addFlag("aero", flags.getDesktopComposition()));

		if (!advanced.getRemoteProgram().isEmpty())
		{
			args.add("/shell:" + advanced.getRemoteProgram());
		}

		if (!advanced.getWorkDir().isEmpty())
		{
			args.add("/shell-dir:" + advanced.getWorkDir());
		}

		args.add(addFlag("async-channels", debug.getAsyncChannel()));
		args.add(addFlag("async-update", debug.getAsyncUpdate()));

		if (advanced.getRedirectSDCard())
		{
			String path = android.os.Environment.getExternalStorageDirectory().getPath();
			args.add("/drive:sdcard," + path);
		}

		args.add("/clipboard");

		// Gateway enabled?
		if (bookmark.getType() == BookmarkBase.TYPE_MANUAL &&
		    bookmark.<ManualBookmark>get().getEnableGatewaySettings())
		{
			ManualBookmark.GatewaySettings gateway =
			    bookmark.<ManualBookmark>get().getGatewaySettings();

			StringBuilder carg = new StringBuilder();
			carg.append(
			    String.format("/gateway:g:%s:%d", gateway.getHostname(), gateway.getPort()));

			arg = gateway.getUsername();
			if (!arg.isEmpty())
			{
				carg.append(",u:" + arg);
			}
			arg = gateway.getDomain();
			if (!arg.isEmpty())
			{
				carg.append(",d:" + arg);
			}
			arg = gateway.getPassword();
			if (!arg.isEmpty())
			{
				carg.append(",p:" + arg);
			}
			args.add(carg.toString());
		}

		/* 0 ... local
		   1 ... remote
		   2 ... disable */
		args.add("/audio-mode:" + advanced.getRedirectSound());
		if (advanced.getRedirectSound() == 0)
		{
			args.add("/sound");
		}

		if (advanced.getRedirectMicrophone())
		{
			args.add("/microphone");
		}

		appendDefaultStabilityArgs(args);
		args.add(ARG_KBD_UNICODE_ON);
		args.add("/log-level:" + debug.getDebugLevel());
		boolean parsed =
		    parseWithDynamicResolutionFallback(inst, args, "setConnectionInfo(bookmark)");
		if (!parsed)
		{
			setInstanceError(inst, "Failed to parse FreeRDP bookmark arguments.");
		}
		return parsed;
	}

	public static boolean setConnectionInfo(Context context, long inst, Uri openUri)
	{
		clearInstanceError(inst);

		ArrayList<String> args = new ArrayList<>();

		// Parse URI from query string. Same key overwrite previous one
		// freerdp://user@ip:port/connect?sound=&rfx=&p=password&clipboard=%2b&themes=-

		// Now we only support Software GDI
		args.add(TAG);
		args.add("/gdi:sw");

		final String clientName = ApplicationSettingsActivity.getClientName(context);
		if (!clientName.isEmpty())
		{
			args.add("/client-hostname:" + clientName);
		}

		// Parse hostname/port. Some Android Uri variants may report null host for
		// custom schemes, so keep a robust fallback chain.
		String target = null;
		String hostname = openUri.getHost();
		int port = openUri.getPort();
		if (hostname != null && !hostname.isEmpty())
		{
			target = hostname + ((port == -1) ? "" : (":" + port));
		}

		if (target == null || target.isEmpty())
		{
			String authority = openUri.getEncodedAuthority();
			if (authority != null && !authority.isEmpty())
			{
				authority = Uri.decode(authority);
				int atIndex = authority.lastIndexOf('@');
				if (atIndex >= 0 && atIndex + 1 < authority.length())
				{
					authority = authority.substring(atIndex + 1);
				}
				if (!authority.isEmpty())
				{
					target = authority;
				}
			}
		}

		String explicitTarget = openUri.getQueryParameter("v");
		if (explicitTarget != null && !explicitTarget.isEmpty())
		{
			target = explicitTarget;
		}

		if (target != null && !target.isEmpty())
		{
			args.add("/v:" + target);
		}

		String user = openUri.getUserInfo();
		if (user != null)
		{
			args.add("/u:" + user);
		}

		for (String key : openUri.getQueryParameterNames())
		{
			String value = openUri.getQueryParameter(key);
			if (key.equals("v"))
			{
				// /v is handled explicitly to avoid duplicate targets in argv.
				continue;
			}
			if (key.equals("sec") && "auto".equalsIgnoreCase(value))
			{
				// "auto" is not a valid /sec value in FreeRDP.
				continue;
			}

			if ((value == null) || value.isEmpty())
			{
				// Query: key=
				// To freerdp argument: /key
				args.add("/" + key);
			}
			else if (value.equals("-") || value.equals("+"))
			{
				// Query: key=+ (or key=-) is treated as a boolean toggle.
				// +key/-key syntax is not accepted by all FreeRDP options, use /key form.
				args.add("/" + key);
			}
			else
			{
				// Query: key=value
				// To freerdp argument: /key:value
				if (key.equals("drive") && value.equals("sdcard"))
				{
					// Special for sdcard redirect
					String path = android.os.Environment.getExternalStorageDirectory().getPath();
					value = "sdcard," + path;
				}

				args.add("/" + key + ":" + value);
			}
		}

		appendDefaultStabilityArgs(args);
		if (!hasOption(args, "kbd"))
			args.add(ARG_KBD_UNICODE_ON);
		boolean parsed = parseWithDynamicResolutionFallback(inst, args, "setConnectionInfo(openUri)");
		if (!parsed)
		{
			setInstanceError(inst, "Failed to parse FreeRDP URI arguments.");
		}
		return parsed;
	}

	public static boolean updateGraphics(long inst, Bitmap bitmap, int x, int y, int width,
	                                     int height)
	{
		return freerdp_update_graphics(inst, bitmap, x, y, width, height);
	}

	public static boolean sendCursorEvent(long inst, int x, int y, int flags)
	{
		synchronized (mInstanceState)
		{
			if (!canSendInputLocked(inst))
				return false;
			return freerdp_send_cursor_event(inst, x, y, flags);
		}
	}

	/** Sound is silent until this is called. It has an effect only if the connection asked for sound. */
	public static void setSoundOn(long inst, boolean on)
	{
		synchronized (mInstanceState)
		{
			if (mInstanceState.get(inst, false))
				freerdp_set_sound_on(inst, on);
		}
	}

	public static boolean sendMonitorLayout(long inst, int width, int height)
	{
		if (width <= 0 || height <= 0)
			return false;
		return freerdp_send_monitor_layout(inst, width, height);
	}

	public static boolean supportsMonitorLayout(long inst)
	{
		return freerdp_supports_monitor_layout(inst);
	}

	public static boolean sendKeyEvent(long inst, int keycode, boolean down)
	{
		synchronized (mInstanceState)
		{
			if (!canSendInputLocked(inst))
				return false;
			return freerdp_send_key_event(inst, keycode, down);
		}
	}

	public static boolean sendUnicodeKeyEvent(long inst, int keycode, boolean down)
	{
		synchronized (mInstanceState)
		{
			if (!canSendInputLocked(inst))
				return false;
			return freerdp_send_unicodekey_event(inst, keycode, down);
		}
	}

	public static boolean sendClipboardData(long inst, String data)
	{
		synchronized (mInstanceState)
		{
			if (!canSendInputLocked(inst))
				return false;
			return freerdp_send_clipboard_data(inst, data);
		}
	}

	private static void setInputEnabledLocked(long inst, boolean enabled)
	{
		if (enabled)
			mInstanceInputEnabled.put(inst, true);
		else
			mInstanceInputEnabled.remove(inst);
	}

	private static boolean canSendInputLocked(long inst)
	{
		return inst != 0 && mInstanceState.get(inst, false) && mInstanceInputEnabled.get(inst, false);
	}

	private static void OnConnectionSuccess(long inst)
	{
		clearInstanceError(inst);
		synchronized (mInstanceState)
		{
			if (mInstanceToFree.get(inst, false))
			{
				freerdp_disconnect(inst);
				return;
			}
			// Publish connected state before app callbacks (service/state observers
			// rely on this to make foreground-service decisions).
			mInstanceState.put(inst, true);
			setInputEnabledLocked(inst, true);
			mInstanceState.notifyAll();
		}
		if (listener != null)
			listener.OnConnectionSuccess(inst);
	}

	private static void OnConnectionFailure(long inst)
	{
		Log.i(TAG, "JNI OnConnectionFailure inst=" + inst);
		synchronized (mInstanceState)
		{
			// Clear connected state before app callbacks so disconnect handling does
			// not incorrectly treat this instance as still connected.
			mInstanceState.remove(inst);
			mInstanceInputEnabled.remove(inst);
			mInstanceState.notifyAll();
		}
		if (listener != null)
			listener.OnConnectionFailure(inst);
		endConnection(inst);
	}

	private static void OnPreConnect(long inst)
	{
		if (listener != null)
			listener.OnPreConnect(inst);
	}

	private static void OnDisconnecting(long inst)
	{
		synchronized (mInstanceState)
		{
			setInputEnabledLocked(inst, false);
		}
		if (listener != null)
			listener.OnDisconnecting(inst);
	}

	private static void OnDisconnected(long inst)
	{
		Log.i(TAG, "JNI OnDisconnected inst=" + inst);
		clearInstanceError(inst);
		synchronized (mInstanceState)
		{
			// Clear connected state before app callbacks for consistent lifecycle state.
			mInstanceState.remove(inst);
			mInstanceInputEnabled.remove(inst);
			mInstanceState.notifyAll();
		}
		if (listener != null)
			listener.OnDisconnected(inst);
		endConnection(inst);
	}

	private static void OnSettingsChanged(long inst, int width, int height, int bpp)
	{
		SessionState s = GlobalApp.getSession(inst);
		if (s == null)
			return;
		UIEventListener uiEventListener = s.getUIEventListener();
		if (uiEventListener != null)
			uiEventListener.OnSettingsChanged(width, height, bpp);
	}

	private static boolean OnAuthenticate(long inst, StringBuilder username, StringBuilder domain,
	                                      StringBuilder password)
	{
		SessionState s = GlobalApp.getSession(inst);
		if (s == null)
			return false;
		UIEventListener uiEventListener = s.getUIEventListener();
		if (uiEventListener != null)
			return uiEventListener.OnAuthenticate(username, domain, password);
		return false;
	}

	private static boolean OnGatewayAuthenticate(long inst, StringBuilder username,
	                                             StringBuilder domain, StringBuilder password)
	{
		SessionState s = GlobalApp.getSession(inst);
		if (s == null)
			return false;
		UIEventListener uiEventListener = s.getUIEventListener();
		if (uiEventListener != null)
			return uiEventListener.OnGatewayAuthenticate(username, domain, password);
		return false;
	}

	private static int OnVerifyCertificateEx(long inst, String host, long port, String commonName,
	                                       String subject, String issuer, String fingerprint,
	                                       long flags)
	{
		SessionState s = GlobalApp.getSession(inst);
		if (s == null)
			return 0;
		UIEventListener uiEventListener = s.getUIEventListener();
		if (uiEventListener != null)
			return uiEventListener.OnVerifiyCertificateEx(host, port, commonName, subject, issuer,
			                                              fingerprint, flags);
		return 0;
	}

	private static int OnVerifyChangedCertificateEx(long inst, String host, long port,
	                                                String commonName, String subject,
	                                                String issuer, String fingerprint,
	                                                String oldSubject, String oldIssuer,
	                                                String oldFingerprint, long flags)
	{
		SessionState s = GlobalApp.getSession(inst);
		if (s == null)
			return 0;
		UIEventListener uiEventListener = s.getUIEventListener();
		if (uiEventListener != null)
			return uiEventListener.OnVerifyChangedCertificateEx(host, port, commonName, subject,
			                                                    issuer, fingerprint, oldSubject,
			                                                    oldIssuer, oldFingerprint, flags);
		return 0;
	}

	private static void OnGraphicsUpdate(long inst, int x, int y, int width, int height)
	{
		SessionState s = GlobalApp.getSession(inst);
		if (s == null)
			return;
		UIEventListener uiEventListener = s.getUIEventListener();
		if (uiEventListener != null)
			uiEventListener.OnGraphicsUpdate(x, y, width, height);
	}

	private static void OnGraphicsResize(long inst, int width, int height, int bpp)
	{
		SessionState s = GlobalApp.getSession(inst);
		if (s == null)
			return;
		UIEventListener uiEventListener = s.getUIEventListener();
		if (uiEventListener != null)
			uiEventListener.OnGraphicsResize(width, height, bpp);
	}

	private static void OnRemoteClipboardChanged(long inst, String data)
	{
		SessionState s = GlobalApp.getSession(inst);
		if (s == null)
			return;
		UIEventListener uiEventListener = s.getUIEventListener();
		if (uiEventListener != null)
			uiEventListener.OnRemoteClipboardChanged(data);
	}

	private static void OnClipboardReady(long inst)
	{
		SessionState s = GlobalApp.getSession(inst);
		if (s == null)
			return;
		UIEventListener uiEventListener = s.getUIEventListener();
		if (uiEventListener != null)
			uiEventListener.OnClipboardReady();
	}

	private static void OnCursorChanged(long inst, boolean text)
	{
		SessionState s = GlobalApp.getSession(inst);
		if (s == null)
			return;
		s.setTextCursor(text);
		UIEventListener uiEventListener = s.getUIEventListener();
		if (uiEventListener != null)
			uiEventListener.OnCursorChanged();
	}

	public static String getVersion()
	{
		return freerdp_get_version();
	}

	public interface EventListener
	{
		void OnPreConnect(long instance);

		void OnConnectionSuccess(long instance);

		void OnConnectionFailure(long instance);

		void OnDisconnecting(long instance);

		void OnDisconnected(long instance);
	}

	public interface UIEventListener
	{
		void OnSettingsChanged(int width, int height, int bpp);

		boolean OnAuthenticate(StringBuilder username, StringBuilder domain,
		                       StringBuilder password);

		boolean OnGatewayAuthenticate(StringBuilder username, StringBuilder domain,
		                              StringBuilder password);

		int OnVerifiyCertificateEx(String host, long port, String commonName, String subject, String issuer,
		                         String fingerprint, long flags);

		int OnVerifyChangedCertificateEx(String host, long port, String commonName, String subject, String issuer,
		                               String fingerprint, String oldSubject, String oldIssuer,
		                               String oldFingerprint, long flags);

		void OnGraphicsUpdate(int x, int y, int width, int height);

		void OnGraphicsResize(int width, int height, int bpp);

		void OnRemoteClipboardChanged(String data);

		/** The server can receive text that is copied on the phone. */
		void OnClipboardReady();

		/** The server shows a cursor of another kind, see SessionState.isTextCursor(). */
		void OnCursorChanged();
	}
}
