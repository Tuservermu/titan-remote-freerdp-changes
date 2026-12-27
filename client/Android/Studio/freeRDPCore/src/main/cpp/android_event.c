/**
 * FreeRDP: A Remote Desktop Protocol Implementation
 * Android Event System
 *
 * Copyright 2010-2012 Marc-Andre Moreau <marcandre.moreau@gmail.com>
 * Copyright 2013 Thincast Technologies GmbH, Author: Martin Fleisz
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 */

#include <freerdp/config.h>

#include <winpr/crt.h>

#include <freerdp/freerdp.h>
#include <freerdp/display.h>
#include <freerdp/settings.h>
#include <freerdp/log.h>

#define TAG CLIENT_TAG("android")

#include "android_freerdp.h"
#include "android_cliprdr.h"

BOOL android_push_event(freerdp* inst, ANDROID_EVENT* event)
{
	androidContext* aCtx;
	ANDROID_EVENT_QUEUE* queue;
	BOOL rc = FALSE;

	if (!inst || !inst->context || !event)
		return FALSE;

	aCtx = (androidContext*)inst->context;
	queue = aCtx->event_queue;
	if (!queue || !queue->isSet || !queue->events)
		return FALSE;

	if (queue->lockInitialized)
		EnterCriticalSection(&queue->lock);

	if (queue->count >= queue->size)
	{
		int new_size;
		void* new_events;
		new_size = queue->size * 2;
		new_events = realloc((void*)queue->events, sizeof(ANDROID_EVENT*) * new_size);

		if (!new_events)
			goto out;

		queue->events = new_events;
		queue->size = new_size;
	}

	queue->events[(queue->count)++] = event;
	rc = SetEvent(queue->isSet);

out:
	if (queue->lockInitialized)
		LeaveCriticalSection(&queue->lock);
	return rc;
}

static ANDROID_EVENT* android_pop_event(ANDROID_EVENT_QUEUE* queue)
{
	ANDROID_EVENT* event;

	if (queue->count < 1)
		return NULL;

	event = queue->events[0];
	(queue->count)--;

	for (size_t i = 0; i < queue->count; i++)
	{
		queue->events[i] = queue->events[i + 1];
	}

	return event;
}

static BOOL android_process_event(ANDROID_EVENT_QUEUE* queue, freerdp* inst)
{
	rdpContext* context;

	WINPR_ASSERT(queue);
	WINPR_ASSERT(inst);

	context = inst->context;
	WINPR_ASSERT(context);

	while (TRUE)
	{
		BOOL rc = FALSE;
		androidContext* afc = (androidContext*)context;
		ANDROID_EVENT* event = NULL;

		if (queue->lockInitialized)
			EnterCriticalSection(&queue->lock);
		event = android_pop_event(queue);
		if (queue->lockInitialized)
			LeaveCriticalSection(&queue->lock);

		if (!event)
			break;

		WINPR_ASSERT(event);

		switch (event->type)
		{
			case EVENT_TYPE_KEY:
			{
				ANDROID_EVENT_KEY* key_event = (ANDROID_EVENT_KEY*)event;

				rc = freerdp_input_send_keyboard_event(context->input, key_event->flags,
				                                       key_event->scancode);
			}
			break;

			case EVENT_TYPE_KEY_UNICODE:
			{
				ANDROID_EVENT_KEY* key_event = (ANDROID_EVENT_KEY*)event;

				// FreeRDP answers with an error if the server does not accept text, and an error
				// here ends the session: a character is never a reason for that
				rc = !freerdp_settings_get_bool(context->settings, FreeRDP_UnicodeInput) ||
				     freerdp_input_send_unicode_keyboard_event(context->input, key_event->flags,
				                                               key_event->scancode);
			}
			break;

			case EVENT_TYPE_CURSOR:
			{
				ANDROID_EVENT_CURSOR* cursor_event = (ANDROID_EVENT_CURSOR*)event;

				rc = freerdp_input_send_mouse_event(context->input, cursor_event->flags,
				                                    cursor_event->x, cursor_event->y);
			}
			break;

			case EVENT_TYPE_CLIPBOARD:
			{
				ANDROID_EVENT_CLIPBOARD* clipboard_event = (ANDROID_EVENT_CLIPBOARD*)event;
				android_cliprdr_offer_text(afc, clipboard_event->data,
				                           clipboard_event->data_length);

				// copying text is never a reason to end the session
				rc = TRUE;
			}
			break;

			case EVENT_TYPE_MONITOR_LAYOUT:
			{
				ANDROID_EVENT_MONITOR_LAYOUT* resize_event = (ANDROID_EVENT_MONITOR_LAYOUT*)event;
				const UINT32 width = MAX(320u, resize_event->width);
				const UINT32 height = MAX(320u, resize_event->height);
				MONITOR_DEF monitor = { 0 };
				rdpSettings* settings = context->settings;

				monitor.left = 0;
				monitor.top = 0;
				monitor.right = (INT32)width - 1;
				monitor.bottom = (INT32)height - 1;
				monitor.flags = MONITOR_PRIMARY;

				if (!settings)
				{
					rc = TRUE;
					break;
				}

				if (!freerdp_settings_get_bool(settings, FreeRDP_SupportDisplayControl))
				{
					WLog_INFO(TAG, "DisplayControl not supported by server - ignoring monitor layout");
					rc = TRUE;
					break;
				}

				if (!freerdp_settings_set_uint32(settings, FreeRDP_DesktopWidth, width) ||
				    !freerdp_settings_set_uint32(settings, FreeRDP_DesktopHeight, height))
				{
					WLog_WARN(TAG, "Failed to update desktop size in settings");
					rc = TRUE;
					break;
				}

				if (!freerdp_display_send_monitor_layout(context, 1, &monitor))
				{
					WLog_WARN(TAG, "freerdp_display_send_monitor_layout failed");
				}

				// Resize requests are best-effort and should never terminate a session.
				rc = TRUE;
			}
			break;

			case EVENT_TYPE_DISCONNECT:
			default:
				break;
		}

		android_event_free(event);

		if (!rc)
			return FALSE;
	}

	return TRUE;
}

HANDLE android_get_handle(freerdp* inst)
{
	androidContext* aCtx;

	if (!inst || !inst->context)
		return NULL;

	aCtx = (androidContext*)inst->context;

	if (!aCtx->event_queue || !aCtx->event_queue->isSet)
		return NULL;

	return aCtx->event_queue->isSet;
}

BOOL android_check_handle(freerdp* inst)
{
	androidContext* aCtx;

	if (!inst || !inst->context)
		return FALSE;

	aCtx = (androidContext*)inst->context;

	if (!aCtx->event_queue || !aCtx->event_queue->isSet)
		return FALSE;

	if (WaitForSingleObject(aCtx->event_queue->isSet, 0) == WAIT_OBJECT_0)
	{
		if (!ResetEvent(aCtx->event_queue->isSet))
			return FALSE;

		if (!android_process_event(aCtx->event_queue, inst))
			return FALSE;
	}

	return TRUE;
}

ANDROID_EVENT_KEY* android_event_key_new(int flags, UINT16 scancode)
{
	ANDROID_EVENT_KEY* event = (ANDROID_EVENT_KEY*)calloc(1, sizeof(ANDROID_EVENT_KEY));

	if (!event)
		return NULL;

	event->type = EVENT_TYPE_KEY;
	event->flags = flags;
	event->scancode = scancode;
	return event;
}

static void android_event_key_free(ANDROID_EVENT_KEY* event)
{
	free(event);
}

ANDROID_EVENT_KEY* android_event_unicodekey_new(UINT16 flags, UINT16 key)
{
	ANDROID_EVENT_KEY* event;
	event = (ANDROID_EVENT_KEY*)calloc(1, sizeof(ANDROID_EVENT_KEY));

	if (!event)
		return NULL;

	event->type = EVENT_TYPE_KEY_UNICODE;
	event->flags = flags;
	event->scancode = key;
	return event;
}

static void android_event_unicodekey_free(ANDROID_EVENT_KEY* event)
{
	free(event);
}

ANDROID_EVENT_CURSOR* android_event_cursor_new(UINT16 flags, UINT16 x, UINT16 y)
{
	ANDROID_EVENT_CURSOR* event;
	event = (ANDROID_EVENT_CURSOR*)calloc(1, sizeof(ANDROID_EVENT_CURSOR));

	if (!event)
		return NULL;

	event->type = EVENT_TYPE_CURSOR;
	event->x = x;
	event->y = y;
	event->flags = flags;
	return event;
}

static void android_event_cursor_free(ANDROID_EVENT_CURSOR* event)
{
	free(event);
}

ANDROID_EVENT_MONITOR_LAYOUT* android_event_monitor_layout_new(UINT32 width, UINT32 height,
                                                               UINT32 orientation)
{
	ANDROID_EVENT_MONITOR_LAYOUT* event;
	event = (ANDROID_EVENT_MONITOR_LAYOUT*)calloc(1, sizeof(ANDROID_EVENT_MONITOR_LAYOUT));

	if (!event)
		return NULL;

	event->type = EVENT_TYPE_MONITOR_LAYOUT;
	event->width = width;
	event->height = height;
	event->orientation = orientation;
	return event;
}

static void android_event_monitor_layout_free(ANDROID_EVENT_MONITOR_LAYOUT* event)
{
	free(event);
}

ANDROID_EVENT* android_event_disconnect_new(void)
{
	ANDROID_EVENT* event;
	event = (ANDROID_EVENT*)calloc(1, sizeof(ANDROID_EVENT));

	if (!event)
		return NULL;

	event->type = EVENT_TYPE_DISCONNECT;
	return event;
}

static void android_event_disconnect_free(ANDROID_EVENT* event)
{
	free(event);
}

ANDROID_EVENT_CLIPBOARD* android_event_clipboard_new(const void* data, size_t data_length)
{
	ANDROID_EVENT_CLIPBOARD* event;
	event = (ANDROID_EVENT_CLIPBOARD*)calloc(1, sizeof(ANDROID_EVENT_CLIPBOARD));

	if (!event)
		return NULL;

	event->type = EVENT_TYPE_CLIPBOARD;

	if (data)
	{
		event->data = calloc(data_length + 1, sizeof(char));

		if (!event->data)
		{
			free(event);
			return NULL;
		}

		memcpy(event->data, data, data_length);
		event->data_length = data_length + 1;
	}

	return event;
}

static void android_event_clipboard_free(ANDROID_EVENT_CLIPBOARD* event)
{
	if (event)
	{
		free(event->data);
		free(event);
	}
}

BOOL android_event_queue_init(freerdp* inst)
{
	androidContext* aCtx;
	ANDROID_EVENT_QUEUE* queue;

	if (!inst || !inst->context)
		return FALSE;

	aCtx = (androidContext*)inst->context;
	queue = (ANDROID_EVENT_QUEUE*)calloc(1, sizeof(ANDROID_EVENT_QUEUE));

	if (!queue)
	{
		WLog_ERR(TAG, "android_event_queue_init: memory allocation failed");
		return FALSE;
	}

	queue->size = 16;
	queue->count = 0;
	queue->lockInitialized = InitializeCriticalSectionAndSpinCount(&queue->lock, 4000);
	if (!queue->lockInitialized)
	{
		free(queue);
		return FALSE;
	}
	queue->isSet = CreateEventA(NULL, TRUE, FALSE, NULL);

	if (!queue->isSet)
	{
		DeleteCriticalSection(&queue->lock);
		free(queue);
		return FALSE;
	}

	queue->events = (ANDROID_EVENT**)calloc(queue->size, sizeof(ANDROID_EVENT*));

	if (!queue->events)
	{
		WLog_ERR(TAG, "android_event_queue_init: memory allocation failed");
		(void)CloseHandle(queue->isSet);
		DeleteCriticalSection(&queue->lock);
		free(queue);
		return FALSE;
	}

	aCtx->event_queue = queue;
	return TRUE;
}

void android_event_queue_uninit(freerdp* inst)
{
	androidContext* aCtx;
	ANDROID_EVENT_QUEUE* queue;

	if (!inst || !inst->context)
		return;

	aCtx = (androidContext*)inst->context;
	queue = aCtx->event_queue;
	aCtx->event_queue = NULL;

	if (queue)
	{
		if (queue->lockInitialized)
			EnterCriticalSection(&queue->lock);

		if (queue->events)
		{
			ANDROID_EVENT* event = NULL;
			while ((event = android_pop_event(queue)) != NULL)
				android_event_free(event);
		}

		if (queue->lockInitialized)
			LeaveCriticalSection(&queue->lock);

		if (queue->isSet)
		{
			(void)CloseHandle(queue->isSet);
			queue->isSet = NULL;
		}

		if (queue->events)
		{
			free(queue->events);
			queue->events = NULL;
			queue->size = 0;
			queue->count = 0;
		}
		if (queue->lockInitialized)
		{
			DeleteCriticalSection(&queue->lock);
			queue->lockInitialized = FALSE;
		}

		free(queue);
	}
}

void android_event_free(ANDROID_EVENT* event)
{
	if (!event)
		return;

	switch (event->type)
	{
		case EVENT_TYPE_KEY:
			android_event_key_free((ANDROID_EVENT_KEY*)event);
			break;

		case EVENT_TYPE_KEY_UNICODE:
			android_event_unicodekey_free((ANDROID_EVENT_KEY*)event);
			break;

		case EVENT_TYPE_CURSOR:
			android_event_cursor_free((ANDROID_EVENT_CURSOR*)event);
			break;

		case EVENT_TYPE_DISCONNECT:
			android_event_disconnect_free((ANDROID_EVENT*)event);
			break;

		case EVENT_TYPE_CLIPBOARD:
			android_event_clipboard_free((ANDROID_EVENT_CLIPBOARD*)event);
			break;

		case EVENT_TYPE_MONITOR_LAYOUT:
			android_event_monitor_layout_free((ANDROID_EVENT_MONITOR_LAYOUT*)event);
			break;

		default:
			break;
	}
}
