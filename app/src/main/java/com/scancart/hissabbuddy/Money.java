package com.scancart.hissabbuddy;
import java.util.Locale;
public final class Money {
    private Money() {}
    public static long parse(String input) {
        String s = input == null ? "" : input.trim();
        if (!s.matches("[0-9]{1,8}(\\.[0-9]{1,2})?"))
            throw new IllegalArgumentException("Enter a valid amount (up to 2 decimal places).");
        String[] p = s.split("\\.");
        long value = Long.parseLong(p[0]) * 100;
        if (p.length == 2) value += Long.parseLong(p[1].length() == 1 ? p[1] + "0" : p[1]);
        if (value <= 0) throw new IllegalArgumentException("Amount must be greater than zero.");
        return value;
    }
    public static String decimal(long paise) {
        return String.format(Locale.US, "%d.%02d", paise / 100, paise % 100);
    }
    public static String display(long paise) { return "₹" + decimal(paise); }
    public static long buddy(long total) { return total / 2; }
    public static long mine(long total) { return total - buddy(total); }
    public static final String[] CATEGORIES = {"Auto", "Food & Dining", "Grocery", "Travel", "Shopping", "Bills", "Health", "Other"};
    public static String category(String note) {
        String s = note.toLowerCase(Locale.ROOT);
        if (s.matches("(?s).*(grocery|grocer|vegetable|supermarket|mart|kirana|sabzi|milk|dmart).*")) return "Grocery";
        if (s.matches("(?s).*(burger|coffee|chai|tea|pizza|food|restaurant|cafe|café|dining|swiggy|zomato|snack).*")) return "Food & Dining";
        if (s.matches("(?s).*(petrol|diesel|fuel|uber|ola|metro|bus|train|parking|auto|travel).*")) return "Travel";
        if (s.matches("(?s).*(electric|recharge|rent|water|internet|bill).*")) return "Bills";
        if (s.matches("(?s).*(pharmacy|medical|doctor|hospital|medicine).*")) return "Health";
        if (s.matches("(?s).*(amazon|flipkart|clothes|shopping).*")) return "Shopping";
        return "Other";
    }
}

