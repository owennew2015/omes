package com.omes.quicklogin;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/** Stores the accounts and the shared Wi-Fi password encrypted, with a key that never leaves the phone's Keystore. */
final class Vault {
    private static final String KEY = "accounts", STORE = "AndroidKeyStore", CIPHER = "AES/GCM/NoPadding";

    private Vault() {}

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences("vault", Context.MODE_PRIVATE);
    }

    /** Throws when saved accounts exist but can't be decrypted. */
    static AccountList load(Context context) throws Exception {
        String json = read(context, KEY);
        return json == null ? new AccountList() : AccountList.fromJson(json);
    }

    static void save(Context context, AccountList accounts) throws Exception {
        write(context, KEY, accounts.toJson());
    }

    /** The Wi-Fi password everybody shares: the one saved here, or else the one the app was built with. */
    static String wifiPassword(Context context) {
        try {
            String saved = read(context, "wifi");
            if (saved != null) return saved;
        } catch (Exception e) {
            // unreadable; the built-in one may still work, and otherwise the person is asked again
        }
        return BuildInfo.WIFI_PASSWORD;
    }

    static void saveWifiPassword(Context context, String password) throws Exception {
        write(context, "wifi", password);
    }

    private static String read(Context context, String name) throws Exception {
        String saved = prefs(context).getString(name, null);
        if (saved == null) return null;
        byte[] all = Base64.decode(saved, Base64.NO_WRAP);
        int ivLength = all[0];
        Cipher cipher = Cipher.getInstance(CIPHER);
        cipher.init(Cipher.DECRYPT_MODE, key(), new GCMParameterSpec(128, all, 1, ivLength));
        byte[] plain = cipher.doFinal(all, 1 + ivLength, all.length - 1 - ivLength);
        return new String(plain, "UTF-8");
    }

    private static void write(Context context, String name, String text) throws Exception {
        Cipher cipher = Cipher.getInstance(CIPHER);
        cipher.init(Cipher.ENCRYPT_MODE, key());
        byte[] iv = cipher.getIV(), sealed = cipher.doFinal(text.getBytes("UTF-8"));
        byte[] all = new byte[1 + iv.length + sealed.length];
        all[0] = (byte) iv.length;
        System.arraycopy(iv, 0, all, 1, iv.length);
        System.arraycopy(sealed, 0, all, 1 + iv.length, sealed.length);
        if (!prefs(context).edit().putString(name, Base64.encodeToString(all, Base64.NO_WRAP)).commit()) {
            throw new GeneralSecurityException("not written");
        }
    }

    private static SecretKey key() throws Exception {
        KeyStore store = KeyStore.getInstance(STORE);
        store.load(null);
        SecretKey existing = (SecretKey) store.getKey(KEY, null);
        if (existing != null) return existing;
        KeyGenerator generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, STORE);
        generator.init(new KeyGenParameterSpec.Builder(KEY, KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build());
        return generator.generateKey();
    }
}
