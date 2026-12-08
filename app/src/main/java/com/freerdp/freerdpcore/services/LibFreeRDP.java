/*
   Pont Java <-> bibliothèque native FreeRDP (libfreerdp-android.so).

   Le code natif de FreeRDP (client/Android/.../cpp/android_freerdp.c) cherche cette classe
   exactement à cet emplacement : com/freerdp/freerdpcore/services/LibFreeRDP.
   Les noms et signatures des méthodes "native" et des callbacks "On..." ne doivent donc
   pas être modifiés. Ce fichier est une version allégée du LibFreeRDP.java de aFreeRDP
   (FreeRDP 3.34, licence Apache 2.0 / MPL 2.0) : il ne fait que transmettre les
   événements à l'application via l'interface Callbacks.
*/

package com.freerdp.freerdpcore.services;

import android.content.Context;
import android.graphics.Bitmap;
import android.util.Log;

import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class LibFreeRDP
{
	private static final String TAG = "LibFreeRDP";

	// Modificateurs clavier (FREERDP_CLIENT_KBD_MOD dans freerdp/client.h)
	public static final int KBD_MOD_LSHIFT = 0x01;
	public static final int KBD_MOD_RSHIFT = 0x02;
	public static final int KBD_MOD_LMENU = 0x04;
	public static final int KBD_MOD_RMENU = 0x08;
	public static final int KBD_MOD_LCONTROL = 0x10;
	public static final int KBD_MOD_RCONTROL = 0x20;
	public static final int KBD_MOD_LWIN = 0x40;
	public static final int KBD_MOD_RWIN = 0x80;

	// Valeurs de retour de la vérification de certificat
	public static final int CERT_REJECT = 0;
	public static final int CERT_ACCEPT_PERMANENTLY = 1;
	public static final int CERT_ACCEPT_TEMPORARILY = 2;

	/** Événements remontés par la bibliothèque native (appelés depuis un thread natif). */
	public interface Callbacks
	{
		void onPreConnect(long inst);
		void onConnectionSuccess(long inst);
		void onConnectionFailure(long inst);
		void onDisconnecting(long inst);
		void onDisconnected(long inst);
		void onReconnecting(long inst);
		void onSettingsChanged(long inst, int width, int height, int bpp);
		boolean onAuthenticate(long inst, boolean gateway, StringBuilder username,
		                       StringBuilder domain, StringBuilder password);
		int onVerifyCertificate(long inst, String host, long port, String commonName,
		                        String subject, String issuer, String fingerprint,
		                        boolean changed, String oldFingerprint, long flags);
		void onGraphicsUpdate(long inst, int x, int y, int width, int height);
		void onGraphicsResize(long inst, int width, int height, int bpp);
		void onRemoteClipboardChanged(long inst, String data);
		void onPointerSet(long inst, int[] pixels, int width, int height, int hotX, int hotY);
		void onPointerSetNull(long inst);
		void onPointerSetDefault(long inst);
	}

	private static volatile Callbacks callbacks;
	private static boolean available = false;
	private static String loadError = null;
	private static String nativeVersion = "";
	private static final Map<Long, Boolean> connected = new HashMap<>();

	static
	{
		try
		{
			System.loadLibrary("freerdp-android");
			String version = freerdp_get_jni_version();
			String[] parts = version.split("[\\.-]");
			if (parts.length > 0)
			{
				/* Charge aussi les dépendances pour déclencher leurs JNI_OnLoad */
				System.loadLibrary("freerdp-client" + parts[0]);
				System.loadLibrary("freerdp" + parts[0]);
				System.loadLibrary("winpr" + parts[0]);
			}
			Matcher m = Pattern.compile("^(\\d+)\\.(\\d+)\\.(\\d+).*").matcher(version);
			if (!m.matches())
				throw new IllegalStateException("Version native inattendue : " + version);
			nativeVersion = version;
			available = true;
			Log.i(TAG, "FreeRDP " + version + " chargé");
		}
		catch (Throwable t)
		{
			available = false;
			loadError = t.toString();
			Log.e(TAG, "Bibliothèque FreeRDP indisponible : " + t);
		}
	}

	private LibFreeRDP()
	{
	}

	public static boolean isAvailable()
	{
		return available;
	}

	public static String getLoadError()
	{
		return loadError;
	}

	public static String getNativeVersion()
	{
		return nativeVersion;
	}

	public static void setCallbacks(Callbacks c)
	{
		callbacks = c;
	}

	// ---------------------------------------------------------------- natives

	private static native boolean freerdp_has_h264();

	private static native boolean freerdp_has_camera_redirection();

	private static native String freerdp_get_jni_version();

	private static native String freerdp_get_version();

	private static native String freerdp_get_build_revision();

	private static native String freerdp_get_build_config();

	private static native long freerdp_new(Context context);

	private static native void freerdp_free(long inst);

	private static native boolean freerdp_parse_arguments(long inst, String[] args);

	private static native boolean freerdp_connect(long inst);

	private static native boolean freerdp_disconnect(long inst);

	private static native void freerdp_set_foreground(long inst, boolean foreground);

	private static native boolean freerdp_update_graphics(long inst, Bitmap bitmap, int x, int y,
	                                                      int width, int height);

	private static native boolean freerdp_send_cursor_event(long inst, int x, int y, int flags);

	private static native boolean freerdp_send_key_event(long inst, int keycode, boolean down);

	private static native boolean freerdp_send_unicodekey_event(long inst, int keycode,
	                                                            boolean down);

	private static native boolean freerdp_send_key_as_unicode_event(long inst, int keycode,
	                                                                String text, int modmask,
	                                                                boolean down);

	private static native boolean freerdp_is_unicode_input_supported(long inst);

	private static native boolean freerdp_send_clipboard_data(long inst, String data);

	private static native boolean freerdp_send_clipboard_image_data(long inst, byte[] data,
	                                                                String mimeType);

	private static native boolean freerdp_send_monitor_layout(long inst, int width, int height);

	private static native String freerdp_get_last_error_string(long inst);

	// ---------------------------------------------------------------- API publique

	public static boolean hasH264()
	{
		return available && freerdp_has_h264();
	}

	public static long newInstance(Context context)
	{
		return freerdp_new(context);
	}

	public static boolean parseArguments(long inst, String[] args)
	{
		return freerdp_parse_arguments(inst, args);
	}

	public static boolean connect(long inst)
	{
		return freerdp_connect(inst);
	}

	/** Demande la déconnexion (ou annule une connexion en cours). Non bloquant. */
	public static boolean disconnect(long inst)
	{
		return freerdp_disconnect(inst);
	}

	/** Libère l'instance ; attend d'abord la fin de la session si elle est encore connectée. */
	public static void freeInstance(long inst)
	{
		synchronized (connected)
		{
			if (Boolean.TRUE.equals(connected.get(inst)))
				freerdp_disconnect(inst);
			long deadline = System.currentTimeMillis() + 10000;
			while (Boolean.TRUE.equals(connected.get(inst)) &&
			       System.currentTimeMillis() < deadline)
			{
				try
				{
					connected.wait(500);
				}
				catch (InterruptedException e)
				{
					Thread.currentThread().interrupt();
					break;
				}
			}
		}
		freerdp_free(inst);
	}

	public static void setForeground(long inst, boolean foreground)
	{
		freerdp_set_foreground(inst, foreground);
	}

	public static boolean updateGraphics(long inst, Bitmap bitmap, int x, int y, int width,
	                                     int height)
	{
		return freerdp_update_graphics(inst, bitmap, x, y, width, height);
	}

	public static boolean sendCursorEvent(long inst, int x, int y, int flags)
	{
		return freerdp_send_cursor_event(inst, x, y, flags);
	}

	/** keycode = code de touche virtuelle Windows (VK_*). */
	public static boolean sendKeyEvent(long inst, int keycode, boolean down)
	{
		return freerdp_send_key_event(inst, keycode, down);
	}

	/** keycode = unité UTF-16. */
	public static boolean sendUnicodeKeyEvent(long inst, int keycode, boolean down)
	{
		return freerdp_send_unicodekey_event(inst, keycode, down);
	}

	public static boolean sendKeyAsUnicodeEvent(long inst, int vk, String text, int modmask,
	                                            boolean down)
	{
		return freerdp_send_key_as_unicode_event(inst, vk, text == null ? "" : text, modmask,
		                                         down);
	}

	public static boolean sendClipboardData(long inst, String data)
	{
		return freerdp_send_clipboard_data(inst, data);
	}

	public static boolean sendMonitorLayout(long inst, int width, int height)
	{
		return freerdp_send_monitor_layout(inst, width, height);
	}

	public static String getLastErrorString(long inst)
	{
		try
		{
			return freerdp_get_last_error_string(inst);
		}
		catch (Throwable t)
		{
			return null;
		}
	}

	public static String getVersion()
	{
		return available ? freerdp_get_version() : "";
	}

	// ---------------------------------------------------------------- callbacks natifs
	// Appelés par android_freerdp.c / android_jni_callback.c : NE PAS RENOMMER.

	private static void OnConnectionSuccess(long inst)
	{
		synchronized (connected)
		{
			connected.put(inst, true);
			connected.notifyAll();
		}
		Callbacks c = callbacks;
		if (c != null)
			c.onConnectionSuccess(inst);
	}

	private static void OnConnectionFailure(long inst)
	{
		synchronized (connected)
		{
			connected.remove(inst);
			connected.notifyAll();
		}
		Callbacks c = callbacks;
		if (c != null)
			c.onConnectionFailure(inst);
	}

	private static void OnPreConnect(long inst)
	{
		Callbacks c = callbacks;
		if (c != null)
			c.onPreConnect(inst);
	}

	private static void OnDisconnecting(long inst)
	{
		Callbacks c = callbacks;
		if (c != null)
			c.onDisconnecting(inst);
	}

	private static void OnDisconnected(long inst)
	{
		synchronized (connected)
		{
			connected.remove(inst);
			connected.notifyAll();
		}
		Callbacks c = callbacks;
		if (c != null)
			c.onDisconnected(inst);
	}

	private static void OnReconnecting(long inst)
	{
		Callbacks c = callbacks;
		if (c != null)
			c.onReconnecting(inst);
	}

	private static void OnSettingsChanged(long inst, int width, int height, int bpp)
	{
		Callbacks c = callbacks;
		if (c != null)
			c.onSettingsChanged(inst, width, height, bpp);
	}

	private static boolean OnAuthenticate(long inst, StringBuilder username, StringBuilder domain,
	                                      StringBuilder password)
	{
		Callbacks c = callbacks;
		return c != null && c.onAuthenticate(inst, false, username, domain, password);
	}

	private static boolean OnGatewayAuthenticate(long inst, StringBuilder username,
	                                             StringBuilder domain, StringBuilder password)
	{
		Callbacks c = callbacks;
		return c != null && c.onAuthenticate(inst, true, username, domain, password);
	}

	private static int OnVerifyCertificateEx(long inst, String host, long port, String commonName,
	                                         String subject, String issuer, String fingerprint,
	                                         long flags)
	{
		Callbacks c = callbacks;
		if (c == null)
			return CERT_REJECT;
		return c.onVerifyCertificate(inst, host, port, commonName, subject, issuer, fingerprint,
		                             false, null, flags);
	}

	private static int OnVerifyChangedCertificateEx(long inst, String host, long port,
	                                                String commonName, String subject,
	                                                String issuer, String fingerprint,
	                                                String oldSubject, String oldIssuer,
	                                                String oldFingerprint, long flags)
	{
		Callbacks c = callbacks;
		if (c == null)
			return CERT_REJECT;
		return c.onVerifyCertificate(inst, host, port, commonName, subject, issuer, fingerprint,
		                             true, oldFingerprint, flags);
	}

	private static boolean OnExperimentalFeature(long inst, int feature)
	{
		// RemoteApp / caméra : non gérés dans cette version.
		return false;
	}

	private static void OnGraphicsUpdate(long inst, int x, int y, int width, int height)
	{
		Callbacks c = callbacks;
		if (c != null)
			c.onGraphicsUpdate(inst, x, y, width, height);
	}

	private static void OnGraphicsResize(long inst, int width, int height, int bpp)
	{
		Callbacks c = callbacks;
		if (c != null)
			c.onGraphicsResize(inst, width, height, bpp);
	}

	private static void OnRemoteClipboardChanged(long inst, String data)
	{
		Callbacks c = callbacks;
		if (c != null)
			c.onRemoteClipboardChanged(inst, data);
	}

	private static void OnRemoteClipboardHtmlChanged(long inst, String text, String html)
	{
		Callbacks c = callbacks;
		if (c != null && text != null)
			c.onRemoteClipboardChanged(inst, text);
	}

	private static void OnRemoteClipboardImageChanged(long inst, byte[] data)
	{
		// Images du presse-papiers : non gérées dans cette version.
	}

	private static void OnPointerSet(long inst, int[] pixels, int width, int height, int hotX,
	                                 int hotY)
	{
		Callbacks c = callbacks;
		if (c != null)
			c.onPointerSet(inst, pixels, width, height, hotX, hotY);
	}

	private static void OnPointerSetNull(long inst)
	{
		Callbacks c = callbacks;
		if (c != null)
			c.onPointerSetNull(inst);
	}

	private static void OnPointerSetDefault(long inst)
	{
		Callbacks c = callbacks;
		if (c != null)
			c.onPointerSetDefault(inst);
	}

	// RemoteApp (RAIL) : non géré, mais les méthodes doivent exister pour le code natif.
	private static void OnRailWindowUpdate(long inst, long windowId, int width, int height,
	                                       int[] pixels)
	{
	}

	private static void OnRailWindowMove(long inst, long windowId, int x, int y, int w, int h)
	{
	}

	private static void OnRailWindowHide(long inst, long windowId)
	{
	}

	private static void OnRailWindowDestroy(long inst, long windowId)
	{
	}

	private static void OnRailSessionEnd(long inst)
	{
	}

	private static void OnRailMonitoredDesktop(long inst, long[] windowIds, long activeWindowId)
	{
	}
}
