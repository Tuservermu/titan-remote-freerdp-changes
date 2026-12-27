# FreeRDP for Android: files changed for Titan Remote Access Desktop

Titan Remote Access Desktop 1.0.0 contains the Android session screen of
[FreeRDP](https://github.com/FreeRDP/FreeRDP). Its files are covered by the Mozilla Public License 2.0.
This repository holds the source code of the ones that were changed for Titan.

It is not the source code of the whole application, and it is not affiliated with the FreeRDP project.

- License: Mozilla Public License 2.0, see [LICENSE](LICENSE). The copyright notices are in each file.
- The changes start from FreeRDP commit [`5c7aae27d0`](https://github.com/FreeRDP/FreeRDP/tree/5c7aae27d0417b42b4806c2a5c583ca39dd9ef1e/client/Android/Studio/freeRDPCore).
  The folders are the same as in FreeRDP.

## Files changed for Titan

- [`cpp/android_event.c`](client/Android/Studio/freeRDPCore/src/main/cpp/android_event.c)
- [`cpp/android_event.h`](client/Android/Studio/freeRDPCore/src/main/cpp/android_event.h)
- [`cpp/android_freerdp.c`](client/Android/Studio/freeRDPCore/src/main/cpp/android_freerdp.c)
- [`cpp/android_freerdp.h`](client/Android/Studio/freeRDPCore/src/main/cpp/android_freerdp.h)
- [`java/com/freerdp/freerdpcore/application/GlobalApp.java`](client/Android/Studio/freeRDPCore/src/main/java/com/freerdp/freerdpcore/application/GlobalApp.java)
- [`java/com/freerdp/freerdpcore/application/SessionState.java`](client/Android/Studio/freeRDPCore/src/main/java/com/freerdp/freerdpcore/application/SessionState.java)
- [`java/com/freerdp/freerdpcore/presentation/SessionActivity.java`](client/Android/Studio/freeRDPCore/src/main/java/com/freerdp/freerdpcore/presentation/SessionActivity.java)
- [`java/com/freerdp/freerdpcore/presentation/SessionView.java`](client/Android/Studio/freeRDPCore/src/main/java/com/freerdp/freerdpcore/presentation/SessionView.java)
- [`java/com/freerdp/freerdpcore/services/LibFreeRDP.java`](client/Android/Studio/freeRDPCore/src/main/java/com/freerdp/freerdpcore/services/LibFreeRDP.java)
- [`java/com/freerdp/freerdpcore/utils/KeyboardMapper.java`](client/Android/Studio/freeRDPCore/src/main/java/com/freerdp/freerdpcore/utils/KeyboardMapper.java)
- [`java/com/freerdp/freerdpcore/utils/Mouse.java`](client/Android/Studio/freeRDPCore/src/main/java/com/freerdp/freerdpcore/utils/Mouse.java)
- [`res/layout/session.xml`](client/Android/Studio/freeRDPCore/src/main/res/layout/session.xml)
- [`res/xml/modifiers_keyboard.xml`](client/Android/Studio/freeRDPCore/src/main/res/xml/modifiers_keyboard.xml)
- [`res/xml/specialkeys_keyboard.xml`](client/Android/Studio/freeRDPCore/src/main/res/xml/specialkeys_keyboard.xml)

## Files used without changes

Titan also uses these files under the same license, exactly as FreeRDP publishes them:

- [`cpp/android_jni_callback.c`](https://github.com/FreeRDP/FreeRDP/blob/5c7aae27d0417b42b4806c2a5c583ca39dd9ef1e/client/Android/Studio/freeRDPCore/src/main/cpp/android_jni_callback.c)
- [`cpp/android_jni_callback.h`](https://github.com/FreeRDP/FreeRDP/blob/61927fa6a2a2176434cf9135bb70a0081da05e48/client/Android/Studio/freeRDPCore/src/main/cpp/android_jni_callback.h)
- [`cpp/android_jni_utils.c`](https://github.com/FreeRDP/FreeRDP/blob/5c7aae27d0417b42b4806c2a5c583ca39dd9ef1e/client/Android/Studio/freeRDPCore/src/main/cpp/android_jni_utils.c)
- [`cpp/android_jni_utils.h`](https://github.com/FreeRDP/FreeRDP/blob/61927fa6a2a2176434cf9135bb70a0081da05e48/client/Android/Studio/freeRDPCore/src/main/cpp/android_jni_utils.h)
- [`java/com/freerdp/freerdpcore/application/NetworkStateReceiver.java`](https://github.com/FreeRDP/FreeRDP/blob/5c7aae27d0417b42b4806c2a5c583ca39dd9ef1e/client/Android/Studio/freeRDPCore/src/main/java/com/freerdp/freerdpcore/application/NetworkStateReceiver.java)
- [`java/com/freerdp/freerdpcore/application/ScreenReceiver.java`](https://github.com/FreeRDP/FreeRDP/blob/61927fa6a2a2176434cf9135bb70a0081da05e48/client/Android/Studio/freeRDPCore/src/main/java/com/freerdp/freerdpcore/application/ScreenReceiver.java)
- [`java/com/freerdp/freerdpcore/domain/BookmarkBase.java`](https://github.com/FreeRDP/FreeRDP/blob/5c7aae27d0417b42b4806c2a5c583ca39dd9ef1e/client/Android/Studio/freeRDPCore/src/main/java/com/freerdp/freerdpcore/domain/BookmarkBase.java)
- [`java/com/freerdp/freerdpcore/domain/ConnectionReference.java`](https://github.com/FreeRDP/FreeRDP/blob/5c7aae27d0417b42b4806c2a5c583ca39dd9ef1e/client/Android/Studio/freeRDPCore/src/main/java/com/freerdp/freerdpcore/domain/ConnectionReference.java)
- [`java/com/freerdp/freerdpcore/domain/ManualBookmark.java`](https://github.com/FreeRDP/FreeRDP/blob/5c7aae27d0417b42b4806c2a5c583ca39dd9ef1e/client/Android/Studio/freeRDPCore/src/main/java/com/freerdp/freerdpcore/domain/ManualBookmark.java)
- [`java/com/freerdp/freerdpcore/domain/PlaceholderBookmark.java`](https://github.com/FreeRDP/FreeRDP/blob/5c7aae27d0417b42b4806c2a5c583ca39dd9ef1e/client/Android/Studio/freeRDPCore/src/main/java/com/freerdp/freerdpcore/domain/PlaceholderBookmark.java)
- [`java/com/freerdp/freerdpcore/domain/QuickConnectBookmark.java`](https://github.com/FreeRDP/FreeRDP/blob/5c7aae27d0417b42b4806c2a5c583ca39dd9ef1e/client/Android/Studio/freeRDPCore/src/main/java/com/freerdp/freerdpcore/domain/QuickConnectBookmark.java)
- [`java/com/freerdp/freerdpcore/presentation/ApplicationSettingsActivity.java`](https://github.com/FreeRDP/FreeRDP/blob/5c7aae27d0417b42b4806c2a5c583ca39dd9ef1e/client/Android/Studio/freeRDPCore/src/main/java/com/freerdp/freerdpcore/presentation/ApplicationSettingsActivity.java)
- [`java/com/freerdp/freerdpcore/presentation/BookmarkActivity.java`](https://github.com/FreeRDP/FreeRDP/blob/5c7aae27d0417b42b4806c2a5c583ca39dd9ef1e/client/Android/Studio/freeRDPCore/src/main/java/com/freerdp/freerdpcore/presentation/BookmarkActivity.java)
- [`java/com/freerdp/freerdpcore/presentation/HelpActivity.java`](https://github.com/FreeRDP/FreeRDP/blob/5c7aae27d0417b42b4806c2a5c583ca39dd9ef1e/client/Android/Studio/freeRDPCore/src/main/java/com/freerdp/freerdpcore/presentation/HelpActivity.java)
- [`java/com/freerdp/freerdpcore/presentation/HomeActivity.java`](https://github.com/FreeRDP/FreeRDP/blob/5c7aae27d0417b42b4806c2a5c583ca39dd9ef1e/client/Android/Studio/freeRDPCore/src/main/java/com/freerdp/freerdpcore/presentation/HomeActivity.java)
- [`java/com/freerdp/freerdpcore/presentation/ShortcutsActivity.java`](https://github.com/FreeRDP/FreeRDP/blob/5c7aae27d0417b42b4806c2a5c583ca39dd9ef1e/client/Android/Studio/freeRDPCore/src/main/java/com/freerdp/freerdpcore/presentation/ShortcutsActivity.java)
- [`java/com/freerdp/freerdpcore/presentation/TouchPointerView.java`](https://github.com/FreeRDP/FreeRDP/blob/5c7aae27d0417b42b4806c2a5c583ca39dd9ef1e/client/Android/Studio/freeRDPCore/src/main/java/com/freerdp/freerdpcore/presentation/TouchPointerView.java)
- [`java/com/freerdp/freerdpcore/services/BookmarkBaseGateway.java`](https://github.com/FreeRDP/FreeRDP/blob/5c7aae27d0417b42b4806c2a5c583ca39dd9ef1e/client/Android/Studio/freeRDPCore/src/main/java/com/freerdp/freerdpcore/services/BookmarkBaseGateway.java)
- [`java/com/freerdp/freerdpcore/services/BookmarkDB.java`](https://github.com/FreeRDP/FreeRDP/blob/5c7aae27d0417b42b4806c2a5c583ca39dd9ef1e/client/Android/Studio/freeRDPCore/src/main/java/com/freerdp/freerdpcore/services/BookmarkDB.java)
- [`java/com/freerdp/freerdpcore/services/FreeRDPSuggestionProvider.java`](https://github.com/FreeRDP/FreeRDP/blob/5c7aae27d0417b42b4806c2a5c583ca39dd9ef1e/client/Android/Studio/freeRDPCore/src/main/java/com/freerdp/freerdpcore/services/FreeRDPSuggestionProvider.java)
- [`java/com/freerdp/freerdpcore/services/HistoryDB.java`](https://github.com/FreeRDP/FreeRDP/blob/5c7aae27d0417b42b4806c2a5c583ca39dd9ef1e/client/Android/Studio/freeRDPCore/src/main/java/com/freerdp/freerdpcore/services/HistoryDB.java)
- [`java/com/freerdp/freerdpcore/services/ManualBookmarkGateway.java`](https://github.com/FreeRDP/FreeRDP/blob/5c7aae27d0417b42b4806c2a5c583ca39dd9ef1e/client/Android/Studio/freeRDPCore/src/main/java/com/freerdp/freerdpcore/services/ManualBookmarkGateway.java)
- [`java/com/freerdp/freerdpcore/services/QuickConnectHistoryGateway.java`](https://github.com/FreeRDP/FreeRDP/blob/5c7aae27d0417b42b4806c2a5c583ca39dd9ef1e/client/Android/Studio/freeRDPCore/src/main/java/com/freerdp/freerdpcore/services/QuickConnectHistoryGateway.java)
- [`java/com/freerdp/freerdpcore/services/SessionRequestHandlerActivity.java`](https://github.com/FreeRDP/FreeRDP/blob/5c7aae27d0417b42b4806c2a5c583ca39dd9ef1e/client/Android/Studio/freeRDPCore/src/main/java/com/freerdp/freerdpcore/services/SessionRequestHandlerActivity.java)
- [`java/com/freerdp/freerdpcore/utils/BookmarkArrayAdapter.java`](https://github.com/FreeRDP/FreeRDP/blob/5c7aae27d0417b42b4806c2a5c583ca39dd9ef1e/client/Android/Studio/freeRDPCore/src/main/java/com/freerdp/freerdpcore/utils/BookmarkArrayAdapter.java)
- [`java/com/freerdp/freerdpcore/utils/ButtonPreference.java`](https://github.com/FreeRDP/FreeRDP/blob/5c7aae27d0417b42b4806c2a5c583ca39dd9ef1e/client/Android/Studio/freeRDPCore/src/main/java/com/freerdp/freerdpcore/utils/ButtonPreference.java)
- [`java/com/freerdp/freerdpcore/utils/DoubleGestureDetector.java`](https://github.com/FreeRDP/FreeRDP/blob/61927fa6a2a2176434cf9135bb70a0081da05e48/client/Android/Studio/freeRDPCore/src/main/java/com/freerdp/freerdpcore/utils/DoubleGestureDetector.java)
- [`java/com/freerdp/freerdpcore/utils/IntEditTextPreference.java`](https://github.com/FreeRDP/FreeRDP/blob/5c7aae27d0417b42b4806c2a5c583ca39dd9ef1e/client/Android/Studio/freeRDPCore/src/main/java/com/freerdp/freerdpcore/utils/IntEditTextPreference.java)
- [`java/com/freerdp/freerdpcore/utils/IntListPreference.java`](https://github.com/FreeRDP/FreeRDP/blob/5c7aae27d0417b42b4806c2a5c583ca39dd9ef1e/client/Android/Studio/freeRDPCore/src/main/java/com/freerdp/freerdpcore/utils/IntListPreference.java)
- [`java/com/freerdp/freerdpcore/utils/RDPFileParser.java`](https://github.com/FreeRDP/FreeRDP/blob/5c7aae27d0417b42b4806c2a5c583ca39dd9ef1e/client/Android/Studio/freeRDPCore/src/main/java/com/freerdp/freerdpcore/utils/RDPFileParser.java)
- [`java/com/freerdp/freerdpcore/utils/SeparatedListAdapter.java`](https://github.com/FreeRDP/FreeRDP/blob/5c7aae27d0417b42b4806c2a5c583ca39dd9ef1e/client/Android/Studio/freeRDPCore/src/main/java/com/freerdp/freerdpcore/utils/SeparatedListAdapter.java)
- [`res/layout/button_preference.xml`](https://github.com/FreeRDP/FreeRDP/blob/5c7aae27d0417b42b4806c2a5c583ca39dd9ef1e/client/Android/Studio/freeRDPCore/src/main/res/layout/button_preference.xml)
- [`res/layout/credentials.xml`](https://github.com/FreeRDP/FreeRDP/blob/5c7aae27d0417b42b4806c2a5c583ca39dd9ef1e/client/Android/Studio/freeRDPCore/src/main/res/layout/credentials.xml)
- [`res/layout/dont_show_again_dialog.xml`](https://github.com/FreeRDP/FreeRDP/blob/5c7aae27d0417b42b4806c2a5c583ca39dd9ef1e/client/Android/Studio/freeRDPCore/src/main/res/layout/dont_show_again_dialog.xml)
- [`res/layout/home.xml`](https://github.com/FreeRDP/FreeRDP/blob/5c7aae27d0417b42b4806c2a5c583ca39dd9ef1e/client/Android/Studio/freeRDPCore/src/main/res/layout/home.xml)
- [`res/layout/list_header.xml`](https://github.com/FreeRDP/FreeRDP/blob/5c7aae27d0417b42b4806c2a5c583ca39dd9ef1e/client/Android/Studio/freeRDPCore/src/main/res/layout/list_header.xml)
- [`res/layout/super_bar.xml`](https://github.com/FreeRDP/FreeRDP/blob/5c7aae27d0417b42b4806c2a5c583ca39dd9ef1e/client/Android/Studio/freeRDPCore/src/main/res/layout/super_bar.xml)
- [`res/xml/advanced_settings.xml`](https://github.com/FreeRDP/FreeRDP/blob/5c7aae27d0417b42b4806c2a5c583ca39dd9ef1e/client/Android/Studio/freeRDPCore/src/main/res/xml/advanced_settings.xml)
- [`res/xml/bookmark_settings.xml`](https://github.com/FreeRDP/FreeRDP/blob/5c7aae27d0417b42b4806c2a5c583ca39dd9ef1e/client/Android/Studio/freeRDPCore/src/main/res/xml/bookmark_settings.xml)
- [`res/xml/credentials_settings.xml`](https://github.com/FreeRDP/FreeRDP/blob/5c7aae27d0417b42b4806c2a5c583ca39dd9ef1e/client/Android/Studio/freeRDPCore/src/main/res/xml/credentials_settings.xml)
- [`res/xml/cursor_keyboard.xml`](https://github.com/FreeRDP/FreeRDP/blob/5c7aae27d0417b42b4806c2a5c583ca39dd9ef1e/client/Android/Studio/freeRDPCore/src/main/res/xml/cursor_keyboard.xml)
- [`res/xml/gateway_settings.xml`](https://github.com/FreeRDP/FreeRDP/blob/5c7aae27d0417b42b4806c2a5c583ca39dd9ef1e/client/Android/Studio/freeRDPCore/src/main/res/xml/gateway_settings.xml)
- [`res/xml/numpad_keyboard.xml`](https://github.com/FreeRDP/FreeRDP/blob/5c7aae27d0417b42b4806c2a5c583ca39dd9ef1e/client/Android/Studio/freeRDPCore/src/main/res/xml/numpad_keyboard.xml)
- [`res/xml/performance_flags.xml`](https://github.com/FreeRDP/FreeRDP/blob/5c7aae27d0417b42b4806c2a5c583ca39dd9ef1e/client/Android/Studio/freeRDPCore/src/main/res/xml/performance_flags.xml)
- [`res/xml/performance_flags_3g.xml`](https://github.com/FreeRDP/FreeRDP/blob/5c7aae27d0417b42b4806c2a5c583ca39dd9ef1e/client/Android/Studio/freeRDPCore/src/main/res/xml/performance_flags_3g.xml)
- [`res/xml/screen_settings.xml`](https://github.com/FreeRDP/FreeRDP/blob/5c7aae27d0417b42b4806c2a5c583ca39dd9ef1e/client/Android/Studio/freeRDPCore/src/main/res/xml/screen_settings.xml)
- [`res/xml/screen_settings_3g.xml`](https://github.com/FreeRDP/FreeRDP/blob/5c7aae27d0417b42b4806c2a5c583ca39dd9ef1e/client/Android/Studio/freeRDPCore/src/main/res/xml/screen_settings_3g.xml)
