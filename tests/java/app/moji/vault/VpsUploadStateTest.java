package app.moji.vault;

import android.content.SharedPreferences;
import java.io.File;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

public final class VpsUploadStateTest {
    private static void check(boolean ok, String message) { if (!ok) throw new AssertionError(message); }
    private static final class Prefs implements SharedPreferences, SharedPreferences.Editor {
        final Map<String,String> data = new HashMap<>();
        public String getString(String key,String fallback) { return data.getOrDefault(key,fallback); }
        public Editor edit() { return this; }
        public Editor putString(String key,String value) { data.put(key,value); return this; }
        public Editor remove(String key) { data.remove(key); return this; }
        public boolean commit() { return true; }
    }
    public static void main(String[] args) throws Exception {
        Prefs prefs = new Prefs();
        VpsClient server = new VpsClient();
        VpsDeviceState state = new VpsDeviceState(prefs,server);
        File first = new File("first.mojibak"), next = new File("next.mojibak");
        server.fail=true;
        try { state.upload(first); throw new AssertionError("failed upload must fail"); }
        catch(Exception expected) { check(expected instanceof IOException,"unexpected upload error"); }
        check("first.mojibak".equals(prefs.getString("outgoing",null)),"original retry marker lost");
        check(server.calls==1 && !prefs.data.containsKey("base"),"failed upload changed the baseline");
        server.fail=false;
        try { state.upload(next); throw new AssertionError("new upload replaced pending upload"); }
        catch(Exception expected) { check(expected instanceof IOException,"unexpected guard error"); }
        check(server.calls==1 && "first.mojibak".equals(prefs.getString("outgoing",null)),"guard changed pending data or sent a request");
        state.upload(first);
        check(server.calls==2 && !prefs.data.containsKey("outgoing") && "ack-first.mojibak".equals(prefs.getString("base",null)),"retry did not acknowledge first upload");
        state.upload(next);
        check(server.calls==3 && "ack-first.mojibak".equals(server.parent) && "ack-next.mojibak".equals(prefs.getString("base",null)),"next upload used wrong baseline");
        server.fail=true;
        try { state.upload(first); throw new AssertionError(); } catch(Exception expected) {}
        String originalBase=prefs.getString("base",null);
        try { state.appendConfirmed(next,"other"); throw new AssertionError(); }
        catch(IllegalStateException expected) {}
        int count=server.calls;
        try { state.appendConfirmed(first,"head1"); throw new AssertionError(); } catch(Exception expected) {}
        check(server.calls==count+1 && "head1".equals(server.parent),"must not auto retry on conflict");
        check(originalBase.equals(prefs.getString("base",null)) && first.getName().equals(prefs.getString("outgoing",null)),"conflict must keep baseline and file");
        server.fail=false;
        state.appendConfirmed(first,"head2");
        check("head2".equals(server.parent) && !prefs.data.containsKey("outgoing"),"explicit re-approval did not append");
        System.out.println("PASS: preserve unresolved VPS upload and retry before new upload");
    }
}
