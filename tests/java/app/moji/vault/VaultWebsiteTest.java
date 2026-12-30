package app.moji.vault;

import android.content.Context;
import java.io.File;
import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;

public final class VaultWebsiteTest {
    private static void check(boolean value, String message) { if (!value) throw new AssertionError(message); }
    private static void bad(RunnableWithException work) throws Exception {
        try { work.run(); } catch (IOException expected) { return; }
        throw new AssertionError("invalid change was accepted");
    }
    private interface RunnableWithException { void run() throws Exception; }
    @SuppressWarnings("unchecked") private static List<VaultStore.Account> decode(byte[] json) throws Exception {
        Method method = VaultStore.class.getDeclaredMethod("decode", byte[].class);
        method.setAccessible(true);
        return (List<VaultStore.Account>) method.invoke(null, (Object) json);
    }
    public static void main(String[] args) throws Exception {
        final File dir = Files.createTempDirectory("vault-website-test").toFile();
        Context context = new Context() { public File getNoBackupFilesDir() { return dir; } };
        char[] master = "fixture-password".toCharArray();
        char[] oldPassword = "old-fixture-password".toCharArray();
        byte[] legacy = ("{\"schema\":1,\"accounts\":[{\"id\":\"legacy\",\"service\":\"Old\",\"user\":\"u\",\"star\":false,"
            + "\"versions\":[{\"id\":\"v1\",\"at\":1,\"source\":\"manual\",\"password\":\"secret\"}]}]}").getBytes(StandardCharsets.UTF_8);
        check(decode(legacy).get(0).website.isEmpty(), "legacy account must load without URL");
        try (VaultStore.Session s = VaultStore.create(context, master)) {
            String id = VaultStore.save(context, s, null, "Service", "person", "password", "", "manual");
            VaultStore.save(context, s, id, "Service", "person", "password", "accounts.example.org", "manual");
            VaultStore.Account account = VaultStore.list(context, s).get(0);
            check(account.website.equals("https://accounts.example.org/"), "URL normalization");
            check(account.versions.size() == 1, "URL-only change created password history");
            check(VaultSearch.identity("accounts.example.org", account) > 0, "search by URL");
            String ciphertext = new String(Files.readAllBytes(new File(dir, "vault-v1.moji").toPath()), StandardCharsets.ISO_8859_1);
            check(!ciphertext.contains("accounts.example.org") && !ciphertext.contains("password"), "vault must encrypt URL and password");
            VaultStore.save(context, s, null, "Service", "person", "password", "", "import");
            check(VaultStore.list(context, s).get(0).website.equals(account.website), "duplicate import erased URL");
            bad(() -> VaultStore.save(context, s, id, "Service", "person", "password", "javascript:alert(1)", "manual"));
            bad(() -> VaultStore.save(context, s, id, "Service", "person", "password", "https://user:pass@example.org", "manual"));
            check(VaultStore.list(context, s).get(0).website.equals(account.website), "invalid URL changed data");
            byte[] portable = VaultStore.archiveAccounts(context, master);
            // Portable MOJIVLT1 fixture uses the old schema without a website field.
            byte[] oldFile=java.util.Base64.getDecoder().decode(
                "TU9KSVZMVDEAAQIDBAUGBwgJCgsMDQ4PEBESExQVFhcYGRobGQsXZqe94HchOTv/MEvctr0ykQJEna+FsODNkgziVc0ptMRX58nESmPcFyOIcS3mxzaKjfM0o7hO9ZZ1UjfS6KcjwoVGdYqbtGSTgFzRjuEiQ+wq+/XG8TBbnlAlXXTHj9P8hbsphZhIeb6PiTcqmRePetsPaymHZ7NKkMUnggc6LzzVMtNzTF7K00kW65IR+3OhdWuwsfVdg0nPuNL/bL4EBV6+3O2JVWD61GU6/ulnNT5Sgu/+vcxYBAfjtQ9/D1Y3uTzDk0ZdqhCTcIDN+bwF8qHB9wCCY9ecGc3p7CP9nuj2TWhGAgByHJeO1Ijw6qntTRJCmWZ1sb0xclOzaKjj9v4FM6mnkoCo4DQrO0grf522BMOgw+9uWLqA2X0enN5BRP9Xs78BxeBT64NRDKZfDO72RKgXhL8OwzQZCCQV4+RTLyOQ3I+ltyYIBjxeHZqv8pqAdjf1sYwuyNleSmMmlvW8agRlvKuf30Xed6M2qQokbAfirum3UJOOII0XQQh4iOXFdLxsPAGMU+L7oGZzxhb0emCrZ33dIv2c+eAXxHiF76Jmcs/YCtXxnLX1QRxosfCCPb3c");
            byte[] priorBytes=Files.readAllBytes(new File(dir,"vault-v1.moji").toPath());
            check(VaultStore.archiveCount(portable)==1,"archive preview count");
            check(VaultStore.previewLegacy(oldFile,oldPassword)==2,"legacy preview count");
            check(java.util.Arrays.equals(priorBytes,Files.readAllBytes(new File(dir,"vault-v1.moji").toPath())),"preview wrote to vault");
            try { VaultStore.restoreLegacy(context,oldFile,"incorrect-password".toCharArray(),master); throw new AssertionError("accepted wrong legacy password"); }
            catch(java.security.GeneralSecurityException expected) {}
            check(VaultStore.list(context,s).size()==1,"bad legacy import changed local vault");
            try { VaultStore.restoreLegacy(context,oldFile,oldPassword,"incorrect-local-password".toCharArray()); throw new AssertionError("accepted wrong local password"); }
            catch(java.security.GeneralSecurityException expected) {}
            check(VaultStore.list(context,s).size()==1,"bad local password changed local vault");
            check(VaultStore.restoreLegacy(context,oldFile,oldPassword,master)==3,"legacy merge count");
            List<VaultStore.Account> merged=VaultStore.list(context,s);
            VaultStore.Account existing=merged.stream().filter(a->a.service.equals("Service")).findFirst().orElseThrow();
            check(existing.versions.size()==3 && existing.versions.get(0).password.equals("password"),"legacy import replaced current password");
            check(existing.website.equals(account.website) && merged.size()==2,"legacy import lost website or account");
            check(VaultStore.restoreLegacy(context,oldFile,oldPassword,master)==0,"legacy import is not idempotent");
            VaultStore.writeEnvelope(context, VaultStore.prepareArchiveRestore(context, portable, master));
            VaultStore.save(context, s, id, "Service", "person", "password", "", "manual");
            check(VaultStore.list(context, s).get(0).website.isEmpty(), "clear URL");
            VaultStore.writeEnvelope(context, VaultStore.prepareArchiveRestore(context, portable, master));
            check(VaultStore.list(context, s).get(0).website.equals(account.website), "portable backup restore");

            VaultStore.favorite(context, s, id, true);
            String otherId = VaultStore.save(context, s, null, "Taken", "person", "other password", "", "manual");
            check(VaultStore.save(context, s, id, "  Renamed Service  ", "person", "password", account.website, "manual").equals(id),
                "renaming changed the account ID");
            VaultStore.Account renamed = VaultStore.list(context, s).stream().filter(a -> a.id.equals(id)).findFirst().orElseThrow();
            check(renamed.service.equals("Renamed Service") && renamed.favorite && renamed.website.equals(account.website),
                "renaming lost the name, favorite or URL");
            check(renamed.versions.size() == 1 && renamed.versions.get(0).id.equals(account.versions.get(0).id),
                "renaming changed password history");
            check(VaultSearch.identity("Renamed", renamed) > 0, "renamed account is not searchable");
            try (VaultStore.Session reopened = VaultStore.unlock(context, master)) {
                check(VaultStore.list(context, reopened).stream().anyMatch(a -> a.id.equals(id) && a.service.equals("Renamed Service")),
                    "renamed account was not persisted");
            }
            byte[] beforeConflict = Files.readAllBytes(new File(dir, "vault-v1.moji").toPath());
            bad(() -> VaultStore.save(context, s, id, "ＴＡＫＥＮ", "person", "changed password", "elsewhere.example", "manual"));
            check(java.util.Arrays.equals(beforeConflict, Files.readAllBytes(new File(dir, "vault-v1.moji").toPath())),
                "a conflicting rename changed the encrypted vault");
            check(VaultStore.list(context, s).stream().anyMatch(a -> a.id.equals(otherId) && a.service.equals("Taken")),
                "a conflicting rename changed another account");
            String differentUser = VaultStore.save(context, s, null, "Third", "another person", "password3", "", "manual");
            VaultStore.save(context, s, differentUser, "Taken", "another person", "password3", "", "manual");
            check(VaultStore.list(context, s).stream().filter(a -> a.service.equals("Taken")).count() == 2,
                "the same name should be allowed for different accounts");
            byte[] renamedBackup = VaultStore.archiveAccounts(context, master);
            VaultStore.save(context, s, id, "Another Service", "person", "new password", "new.example", "manual");
            VaultStore.Account changed = VaultStore.list(context, s).stream().filter(a -> a.id.equals(id)).findFirst().orElseThrow();
            check(changed.versions.size() == 2 && changed.versions.get(0).password.equals("new password")
                && changed.versions.get(1).password.equals("password"), "simultaneous rename and password change lost history");
            VaultStore.writeEnvelope(context, VaultStore.prepareArchiveRestore(context, renamedBackup, master));
            VaultStore.Account restored = VaultStore.list(context, s).stream().filter(a -> a.id.equals(id)).findFirst().orElseThrow();
            check(restored.service.equals("Renamed Service") && restored.favorite && restored.website.equals(account.website)
                && restored.versions.size() == 1, "backup did not restore the renamed account");

            VaultStore.writeEnvelope(context, VaultStore.prepareArchiveRestore(context, legacy, master));
            check(VaultStore.list(context, s).get(0).website.isEmpty(), "restore legacy backup");
        } finally {
            Files.deleteIfExists(new File(dir, "vault-v1.moji").toPath());
            Files.deleteIfExists(dir.toPath());
        }
        System.out.println("PASS: encrypted vault URLs, renames, collision protection, history and backups");
    }
}
