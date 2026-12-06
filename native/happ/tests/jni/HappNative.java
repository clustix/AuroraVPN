package dev.clustix.aurora.crypto;
public class HappNative {
    native String resolve(String input);
    native byte[] decodeBody(String url, byte[] body, String tag);
    native String convert(String input);
    public static void main(String[] args) {
        System.load(args[0]);
        HappNative api = new HappNative();
        String result = api.resolve("happ://add/https://example.org/sub");
        if (!result.equals("https://example.org/sub")) throw new AssertionError("wrapper resolution");
        boolean rejected = false;
        try { api.resolve("happ://crypt5/invalid"); } catch (IllegalArgumentException e) { rejected = true; }
        if (!rejected) throw new AssertionError("invalid crypt5 accepted");
        rejected = false;
        try { api.decodeBody("https://example.org/sub?key=key1", new byte[] {1,2,3}, "invalid"); } catch (IllegalArgumentException e) { rejected = true; }
        if (!rejected) throw new AssertionError("invalid response accepted");
        String converted = api.convert("{\"outbounds\":[{\"protocol\":\"trojan\",\"settings\":{\"servers\":[{\"address\":\"example.org\",\"port\":443,\"password\":\"test\"}]}}]}");
        if (!converted.contains("trojan") || !converted.contains("server_port")) throw new AssertionError("Xray conversion");
        System.out.println("JNI integration: 4 checks passed");
    }
}
