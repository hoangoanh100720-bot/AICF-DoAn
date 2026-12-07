package vn.aicf.mobile.ui.common;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import vn.aicf.mobile.db.Session;

public final class Fmt {

    public static final Map<String, String> ROLES = new LinkedHashMap<>();
    public static final List<String> STAFF_ROLES = Arrays.asList("CASHIER", "BARISTA", "WAITER", "DELIVERY");

    static {
        ROLES.put("ADMIN", "Chủ quán");
        ROLES.put("MANAGER", "Quản lý");
        ROLES.put("CASHIER", "Thu ngân");
        ROLES.put("BARISTA", "Pha chế");
        ROLES.put("WAITER", "Phục vụ");
        ROLES.put("DELIVERY", "Giao hàng");
    }

    private static final DecimalFormatSymbols VI = new DecimalFormatSymbols(new Locale("vi", "VN"));

    private Fmt() {
    }

    public static String money(long v) {
        return new DecimalFormat("#,###", VI).format(v) + "đ";
    }

    public static String shortMoney(long v) {
        long a = Math.abs(v);
        if (a >= 1_000_000) {
            return qty(v / 1_000_000.0) + "tr";
        }
        return a >= 1000 ? qty(v / 1000.0) + "k" : String.valueOf(v);
    }

    public static String qty(double v) {
        return new DecimalFormat("#,##0.##", VI).format(v);
    }

    // "200000", "200.000", "200k", "1,5tr" -> số đồng; -1 = gõ sai, 0 = để trống
    public static long parseMoney(String text) {
        String s = text == null ? "" : text.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", "").replaceAll("(đồng|đ|vnd)$", "");
        if (s.isEmpty()) {
            return 0;
        }
        double mult = 1;
        if (s.endsWith("tr")) {
            mult = 1e6;
            s = s.substring(0, s.length() - 2);
        } else if (s.endsWith("k")) {
            mult = 1e3;
            s = s.substring(0, s.length() - 1);
        }
        if (!s.matches("\\d[\\d.,]*")) {
            return -1;
        }
        s = mult > 1 ? s.replace(',', '.') : s.replaceAll("[.,]", "");
        try {
            return Math.round(Double.parseDouble(s) * mult);
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    public static String hm(String iso) {
        if (iso == null) {
            return "";
        }
        int t = iso.indexOf('T');
        String time = t >= 0 ? iso.substring(t + 1) : iso;
        return time.length() >= 5 ? time.substring(0, 5) : time;
    }

    public static String dm(String isoDate) {
        return isoDate == null || isoDate.length() < 10 ? "" : isoDate.substring(8, 10) + "/" + isoDate.substring(5, 7);
    }

    public static String dateTime(String iso) {
        if (iso == null) {
            return "";
        }
        return iso.startsWith(today()) ? hm(iso) : hm(iso) + " " + dm(iso);
    }

    public static String today() {
        return LocalDate.now().toString();
    }

    public static int minutesSince(String iso) {
        try {
            return (int) Math.max(0, Duration.between(LocalDateTime.parse(iso), LocalDateTime.now()).toMinutes());
        } catch (Exception e) {
            return 0;
        }
    }

    public static String duration(int minutes) {
        return minutes < 60 ? minutes + " phút" : minutes / 60 + "g" + String.format(Locale.ROOT, "%02d", minutes % 60);
    }

    public static String statusKind(String status) {
        switch (status == null ? "" : status) {
            case "NEW":
                return "bad";
            case "PREPARING":
                return "warn";
            case "READY":
                return "info";
            case "SERVED":
            case "COMPLETED":
                return "ok";
            default:
                return "";
        }
    }

    public static String payment(String method) {
        return "CASH".equals(method) ? "Tiền mặt" : "BANK_TRANSFER".equals(method) ? "Chuyển khoản" : "";
    }

    public static String mediaUrl(String url) {
        return url != null && url.startsWith("/") ? Session.serverUrl() + url : url;
    }
}
