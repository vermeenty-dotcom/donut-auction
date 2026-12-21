package nl.donutveiling;

import java.util.Locale;

/** Bedragen lezen ("1.5k", "$2,000,000", "3M") en mooi tonen ("$1.5K"). */
public final class MoneyUtil {
    private MoneyUtil() {}

    public static double parse(String raw) {
        if (raw == null) return -1;
        String s = raw.trim().replace("$", "").replace(" ", "").toLowerCase(Locale.ROOT);
        if (s.isEmpty()) return -1;
        double mult = 1;
        char last = s.charAt(s.length() - 1);
        switch (last) {
            case 'k' -> mult = 1e3;
            case 'm' -> mult = 1e6;
            case 'b' -> mult = 1e9;
            case 't' -> mult = 1e12;
            default -> { }
        }
        if (mult != 1) s = s.substring(0, s.length() - 1);
        // "1,5" (Nederlands) -> 1.5 ; "1,500,000" -> 1500000
        if (s.contains(",") && !s.contains(".") && s.matches("\\d+,\\d{1,2}")) {
            s = s.replace(',', '.');
        } else {
            s = s.replace(",", "");
        }
        try {
            return Double.parseDouble(s) * mult;
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    public static String format(double v) {
        String[] suf = {"", "K", "M", "B", "T"};
        int i = 0;
        double n = v;
        while (Math.abs(n) >= 1000 && i < suf.length - 1) {
            n /= 1000;
            i++;
        }
        String num;
        if (i == 0) num = String.valueOf((long) Math.round(n));
        else {
            num = String.format(Locale.ROOT, "%.2f", n);
            num = num.replaceAll("0+$", "").replaceAll("\\.$", "");
        }
        return "$" + num + suf[i];
    }
}
