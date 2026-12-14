package com.scancart.hissabbuddy;
import java.net.URI;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.io.UnsupportedEncodingException;

public final class Upi {
    private Upi() {}
    public static boolean validVpa(String s) {
        return s != null && s.trim().matches("[a-zA-Z0-9._-]{1,128}@[a-zA-Z0-9.-]{1,64}");
    }
    private static String encode(String s) {
        try { return URLEncoder.encode(s, "UTF-8").replace("+", "%20"); }
        catch (UnsupportedEncodingException e) { throw new AssertionError(e); }
    }
    private static String decode(String s) {
        try { return URLDecoder.decode(s, "UTF-8"); }
        catch (UnsupportedEncodingException e) { throw new AssertionError(e); }
    }
    public static String link(Map<String,String> fields) {
        StringBuilder b = new StringBuilder("upi://pay?");
        for (Map.Entry<String,String> e : fields.entrySet()) {
            if (b.length() > 10) b.append('&');
            b.append(encode(e.getKey())).append('=').append(encode(e.getValue()));
        }
        return b.toString();
    }
    public static Target manual(String vpa, String name) {
        if (!validVpa(vpa)) throw new IllegalArgumentException("Enter a valid UPI ID.");
        Map<String,String> p = new LinkedHashMap<>();
        p.put("pa", vpa.trim()); p.put("pn", name.trim().isEmpty() ? vpa.trim() : name.trim()); p.put("cu", "INR");
        return new Target(p);
    }
    public static Target parse(String raw) {
        if (raw == null || raw.length() > 4096) throw new IllegalArgumentException("Invalid QR.");
        URI uri;
        try { uri = URI.create(raw.trim()); }
        catch (RuntimeException e) { throw new IllegalArgumentException("This is not a valid UPI QR."); }
        if (!"upi".equalsIgnoreCase(uri.getScheme()) || !"pay".equalsIgnoreCase(uri.getRawAuthority()) || uri.getRawQuery() == null || uri.getRawFragment() != null || (uri.getRawPath() != null && !uri.getRawPath().isEmpty()))
            throw new IllegalArgumentException("Scan a standard UPI payment QR.");
        Map<String,String> p = new LinkedHashMap<>();
        for (String entry : uri.getRawQuery().split("&", -1)) {
            int i = entry.indexOf('=');
            if (i <= 0) throw new IllegalArgumentException("Invalid QR parameter.");
            String key = decode(entry.substring(0, i)).toLowerCase(Locale.ROOT);
            String val = decode(entry.substring(i+1));
            if (!key.matches("[a-z][a-z0-9_]*") || val.length() > 1024 || p.containsKey(key)) throw new IllegalArgumentException("Ambiguous UPI QR.");
            p.put(key, val);
        }
        if (!validVpa(p.get("pa"))) throw new IllegalArgumentException("Invalid recipient UPI ID.");
        if (!"INR".equalsIgnoreCase(p.getOrDefault("cu", "INR"))) throw new IllegalArgumentException("Only INR is supported.");
        if (p.containsKey("sign") || p.containsKey("signature") || p.containsKey("mam")) throw new IllegalArgumentException("Signed/special-amount QR: use your UPI app directly and add the expense manually.");
        if (p.containsKey("am")) Money.parse(p.get("am"));
        return new Target(p);
    }
    public static final class Target {
        private final Map<String,String> fields;
        private Target(Map<String,String> p) { fields = new LinkedHashMap<>(p); }
        public String vpa() { return fields.get("pa").trim(); }
        public String name() { String n = fields.getOrDefault("pn", "").trim(); return n.isEmpty() ? vpa() : n; }
        public Long fixedPaise() { return fields.containsKey("am") ? Money.parse(fields.get("am")) : null; }
        public String note() { return fields.getOrDefault("tn", ""); }
        public String payment(long paise, String note) {
            if (paise <= 0) throw new IllegalArgumentException("Invalid amount.");
            Long fixed = fixedPaise();
            if (fixed != null && fixed != paise) throw new IllegalArgumentException("The QR amount cannot be changed.");
            Map<String,String> p = new LinkedHashMap<>(fields);
            p.put("pa", vpa()); p.put("pn", name()); p.put("am", Money.decimal(paise)); p.put("cu", "INR");
            if (note().isEmpty()) p.put("tn", note);
            return link(p);
        }
    }
}
