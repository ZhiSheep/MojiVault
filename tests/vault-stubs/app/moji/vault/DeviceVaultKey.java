package app.moji.vault;

/** Device keystore is exercised by the Android integration suite, not this JVM test. */
final class DeviceVaultKey {
    static final int SEALED_SIZE = 60;
    static byte[] seal(byte[] key, byte[] salt) { throw new UnsupportedOperationException(); }
    static byte[] open(byte[] sealed, byte[] salt) { throw new UnsupportedOperationException(); }
}
