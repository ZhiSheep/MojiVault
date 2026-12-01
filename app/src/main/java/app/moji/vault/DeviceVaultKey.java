package app.moji.vault;

import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;

import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.util.Arrays;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/** Non-exportable app key used only to wrap an independently random AES vault key. */
final class DeviceVaultKey {
    private static final String ALIAS = "moji.vault.device.wrap.v1";
    private static final int NONCE = 12;
    static final int SEALED_SIZE = NONCE + 32 + 16;

    private DeviceVaultKey() {}

    private static SecretKey key(boolean create) throws Exception {
        KeyStore store = KeyStore.getInstance("AndroidKeyStore");
        store.load(null);
        if (store.containsAlias(ALIAS)) return (SecretKey) store.getKey(ALIAS, null);
        if (!create) throw new GeneralSecurityException("本机的加密密钥已不可用");
        KeyGenerator generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        generator.init(new KeyGenParameterSpec.Builder(ALIAS,
                KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256).build());
        return generator.generateKey();
    }

    static byte[] seal(byte[] secret, byte[] vaultId) throws Exception {
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, key(true));
        cipher.updateAAD(vaultId);
        byte[] iv = cipher.getIV();
        if (iv.length != NONCE) throw new GeneralSecurityException("本机密钥服务不可用");
        byte[] sealed = Arrays.copyOf(iv, SEALED_SIZE);
        byte[] encrypted = cipher.doFinal(secret);
        System.arraycopy(encrypted, 0, sealed, NONCE, encrypted.length);
        return sealed;
    }

    static byte[] open(byte[] sealed, byte[] vaultId) throws Exception {
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, key(false), new GCMParameterSpec(128, sealed, 0, NONCE));
        cipher.updateAAD(vaultId);
        return cipher.doFinal(sealed, NONCE, sealed.length - NONCE);
    }
}
