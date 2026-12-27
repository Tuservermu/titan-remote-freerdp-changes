/*
   Session State class

   Copyright 2013 Thincast Technologies GmbH, Author: Martin Fleisz

   This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
   If a copy of the MPL was not distributed with this file, You can obtain one at
   http://mozilla.org/MPL/2.0/.
*/

package com.freerdp.freerdpcore.application;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.drawable.BitmapDrawable;
import android.net.Uri;
import android.os.Parcel;
import android.os.Parcelable;
import android.util.Log;

import com.freerdp.freerdpcore.domain.BookmarkBase;
import com.freerdp.freerdpcore.services.LibFreeRDP;

import java.util.Locale;

public class SessionState implements Parcelable
{
	private static final String DEFAULT_MOUSE_INPUT_MODE = "classic";
	// part of the connection address when the sound is wanted
	public static final String QUERY_SOUND = "sound";
	// Windows sends less data when the network is slow
	public static final String SOUND_OPTIONS = "quality:dynamic";
	public static final Parcelable.Creator<SessionState> CREATOR =
	    new Parcelable.Creator<SessionState>() {
		    public SessionState createFromParcel(Parcel in)
		    {
			    return new SessionState(in);
		    }

		    @Override public SessionState[] newArray(int size)
		    {
			    return new SessionState[size];
		    }
	    };
	private final long instance;
	private final BookmarkBase bookmark;
	private final Uri openUri;
	private BitmapDrawable surface;
	private LibFreeRDP.UIEventListener uiEventListener;
	private String mouseInputMode;
	private volatile boolean textCursor;
	private boolean soundOn;

	/** Does the server show the cursor for text? */
	public boolean isTextCursor()
	{
		return textCursor;
	}

	public void setTextCursor(boolean text)
	{
		textCursor = text;
	}

	/** Did this connection ask the server for its sound? */
	public boolean hasSound()
	{
		return openUri != null && openUri.getQueryParameter(QUERY_SOUND) != null;
	}

	/** Does the user want to hear it? */
	public boolean isSoundOn()
	{
		return soundOn;
	}

	public void setSoundOn(boolean on)
	{
		soundOn = on;
	}

	public SessionState(Parcel parcel)
	{
		instance = parcel.readLong();
		bookmark = parcel.readParcelable(null);
		openUri = parcel.readParcelable(null);

		Bitmap bitmap = parcel.readParcelable(null);
		surface = new BitmapDrawable(bitmap);
		if (parcel.dataAvail() > 0)
			setMouseInputMode(parcel.readString());
		else
			setMouseInputMode(null);
		soundOn = hasSound();
	}

	public SessionState(long instance, BookmarkBase bookmark)
	{
		this.instance = instance;
		this.bookmark = bookmark;
		this.openUri = null;
		this.uiEventListener = null;
		this.mouseInputMode = DEFAULT_MOUSE_INPUT_MODE;
	}

	public SessionState(long instance, Uri openUri)
	{
		this.instance = instance;
		this.bookmark = null;
		this.openUri = openUri;
		this.uiEventListener = null;
		this.mouseInputMode = DEFAULT_MOUSE_INPUT_MODE;
		this.soundOn = hasSound();
	}

	public void connect(Context context)
	{
		if (bookmark != null)
		{
			LibFreeRDP.setConnectionInfo(context, instance, bookmark);
		}
		else
		{
			LibFreeRDP.setConnectionInfo(context, instance, openUri);
		}
		Log.i("RDPCLIENT", "freerdp_connect starting");
		LibFreeRDP.connect(instance);
	}

	public long getInstance()
	{
		return instance;
	}

	public BookmarkBase getBookmark()
	{
		return bookmark;
	}

	public Uri getOpenUri()
	{
		return openUri;
	}

	public LibFreeRDP.UIEventListener getUIEventListener()
	{
		return uiEventListener;
	}

	public void setUIEventListener(LibFreeRDP.UIEventListener uiEventListener)
	{
		this.uiEventListener = uiEventListener;
	}

	public BitmapDrawable getSurface()
	{
		return surface;
	}

	public void setSurface(BitmapDrawable surface)
	{
		this.surface = surface;
	}

	public String getMouseInputMode()
	{
		return mouseInputMode;
	}

	public void setMouseInputMode(String mouseInputMode)
	{
		if (mouseInputMode == null || mouseInputMode.trim().isEmpty())
			this.mouseInputMode = DEFAULT_MOUSE_INPUT_MODE;
		else
			this.mouseInputMode = mouseInputMode.trim().toLowerCase(Locale.US);
	}

	@Override public int describeContents()
	{
		return 0;
	}

	@Override public void writeToParcel(Parcel out, int flags)
	{
		out.writeLong(instance);
		out.writeParcelable(bookmark, flags);
		out.writeParcelable(openUri, flags);
		out.writeParcelable(surface.getBitmap(), flags);
		out.writeString(mouseInputMode);
	}
}
