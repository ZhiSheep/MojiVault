package app.moji.vault;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.util.Arrays;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import org.json.JSONArray;

final class DavConnection {
    private static final String ALIAS = "moji.webdav.connection.v1";
    final String url, user, secret;
    DavConnection(String url, String user, String secret) {
        this.url = url;
        this.user = user;
        this.secret = secret;
    }

    WebDavClient connect() throws IOException { return new WebDavClient(url, user, secret, VaultStore.MAX_BYTES); }
    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences("webdav", Context.MODE_PRIVATE);
    }

    private static SecretKey key(boolean create) throws Exception {
        KeyStore store = KeyStore.getInstance("AndroidKeyStore");
        store.load(null);
        SecretKey existing = (SecretKey)store.getKey(ALIAS, null);
        if (existing != null) return existing;
        if (!create) throw new IOException("本机连接密钥已不可用，请重新设置 WebDAV。");
        KeyGenerator generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        generator.init(new KeyGenParameterSpec.Builder(ALIAS,
                KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256).build());
        return generator.generateKey();
    }

    static synchronized DavConnection read(Context context) throws Exception {
        String stored = prefs(context).getString("cipher", null);
        if (stored == null) return null;
        byte[] data = Base64.decode(stored, Base64.NO_WRAP);
        if (data.length < 29) throw new IOException("网盘连接设置已损坏，请重新设置。");
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, key(false), new GCMParameterSpec(128, data, 0, 12));
        byte[] bytes = cipher.doFinal(data, 12, data.length - 12);
        try {
            JSONArray values = new JSONArray(new String(bytes, StandardCharsets.UTF_8));
            return new DavConnection(values.getString(0), values.getString(1), values.getString(2));
        } finally { Arrays.fill(bytes, (byte)0); }
    }

    void persist(Context context) throws Exception {
        synchronized (DavConnection.class) { write(context); }
    }

    private void write(Context context) throws Exception {
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, key(true));
        byte[] iv = cipher.getIV();
        if (iv.length != 12) throw new IOException("设备不支持此凭据加密方式。");
        byte[] bytes = new JSONArray().put(url).put(user).put(secret).toString().getBytes(StandardCharsets.UTF_8);
        try {
            byte[] payload = cipher.doFinal(bytes);
            byte[] combined = Arrays.copyOf(iv, iv.length + payload.length);
            System.arraycopy(payload, 0, combined, iv.length, payload.length);
            if (!prefs(context).edit().putString("cipher", Base64.encodeToString(combined,Base64.NO_WRAP)).commit())
                throw new IOException("连接凭据未能保存。");
        } finally { Arrays.fill(bytes,(byte)0); }
    }

    static synchronized void clear(Context context) throws Exception {
        if (!prefs(context).edit().clear().commit()) throw new IOException("连接凭据未能清除。");
        KeyStore store = KeyStore.getInstance("AndroidKeyStore");
        store.load(null);
        store.deleteEntry(ALIAS);
    }
}
