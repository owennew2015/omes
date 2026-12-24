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

/** Stores the account list encrypted, with a key that never leaves the phone's Keystore. */
final class Vault {
    private static final String KEY = "accounts", STORE = "AndroidKeyStore", CIPHER = "AES/GCM/NoPadding";

    private Vault() {}

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences("vault", Context.MODE_PRIVATE);
    }

    /** Throws when saved accounts exist but can't be decrypted. */
    static AccountList load(Context context) throws Exception {
        String saved = prefs(context).getString(KEY, null);
        if (saved == null) return new AccountList();
        byte[] all = Base64.decode(saved, Base64.NO_WRAP);
        int ivLength = all[0];
        Cipher cipher = Cipher.getInstance(CIPHER);
        cipher.init(Cipher.DECRYPT_MODE, key(), new GCMParameterSpec(128, all, 1, ivLength));
        byte[] plain = cipher.doFinal(all, 1 + ivLength, all.length - 1 - ivLength);
        return AccountList.fromJson(new String(plain, "UTF-8"));
    }

    static void save(Context context, AccountList accounts) throws Exception {
        Cipher cipher = Cipher.getInstance(CIPHER);
        cipher.init(Cipher.ENCRYPT_MODE, key());
        byte[] iv = cipher.getIV(), sealed = cipher.doFinal(accounts.toJson().getBytes("UTF-8"));
        byte[] all = new byte[1 + iv.length + sealed.length];
        all[0] = (byte) iv.length;
        System.arraycopy(iv, 0, all, 1, iv.length);
        System.arraycopy(sealed, 0, all, 1 + iv.length, sealed.length);
        if (!prefs(context).edit().putString(KEY, Base64.encodeToString(all, Base64.NO_WRAP)).commit()) {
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
